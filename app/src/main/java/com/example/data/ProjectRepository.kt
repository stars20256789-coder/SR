package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.engine.ExportProjectConfig
import com.example.engine.ZipAnalyzerEngine
import com.example.engine.ZipRepairAndExportEngine
import com.example.model.ZipAnalysisResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val dao: ZipProjectDao
) {
    val allProjects: Flow<List<ZipProjectEntity>> = dao.observeAllProjects()

    private val projectsBaseDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    suspend fun importZipUri(uri: Uri, packagePrefix: String, defaultOrientation: String): Result<Pair<ZipProjectEntity, ZipAnalysisResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val fileName = resolveDisplayName(uri) ?: "imported_project.zip"
                val id = UUID.randomUUID().toString()
                val extractDir = File(projectsBaseDir, id)
                val sourceDir = File(extractDir, "source")

                context.contentResolver.openInputStream(uri)?.use { stream ->
                    ZipAnalyzerEngine.extractZipSafely(stream, sourceDir)
                } ?: error("ZIP ফাইলটি খোলা যায়নি।")

                val analysis = ZipAnalyzerEngine.analyzeDirectory(sourceDir)
                val baseName = fileName.substringBeforeLast('.').replace(Regex("[_-]+"), " ").trim()
                    .ifBlank { "My App" }
                val appName = analysis.detectedAppTitle?.take(30)?.ifBlank { null } ?: baseName.take(30)
                val pkgSlug = baseName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "").take(16).ifBlank { "myapp" }
                val prefix = packagePrefix.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9.]"), "").trim('.').ifBlank { "com.zipforge" }
                val now = System.currentTimeMillis()

                val entity = ZipProjectEntity(
                    id = id,
                    sourceFileName = fileName,
                    appName = appName,
                    packageName = "$prefix.$pkgSlug",
                    versionName = "1.0.0",
                    versionCode = 1,
                    projectTypeKey = analysis.projectType.name,
                    readinessScore = analysis.readinessScore,
                    missingRequiredCount = analysis.missingRequiredCount,
                    missingRecommendedCount = analysis.missingRecommendedCount,
                    totalFiles = analysis.totalFiles,
                    totalBytes = analysis.totalBytes,
                    extractedDirPath = sourceDir.absolutePath,
                    rootSubPath = analysis.rootSubPath,
                    entryPointPath = analysis.entryPointPath,
                    primaryColorHex = "#0B875B",
                    orientation = defaultOrientation,
                    fullscreen = false,
                    enableJs = true,
                    enableDomStorage = true,
                    enableZoom = false,
                    allowInternet = true,
                    customIconPath = null,
                    createdAt = now,
                    updatedAt = now
                )
                dao.upsertProject(entity)
                entity to analysis
            }
        }

    suspend fun importSampleZip(incomplete: Boolean, packagePrefix: String, defaultOrientation: String): Result<Pair<ZipProjectEntity, ZipAnalysisResult>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sampleFile = ZipRepairAndExportEngine.createSampleZip(context, incomplete)
                importZipUri(Uri.fromFile(sampleFile), packagePrefix, defaultOrientation).getOrThrow()
            }
        }

    suspend fun analyzeProject(entity: ZipProjectEntity): ZipAnalysisResult = withContext(Dispatchers.IO) {
        ZipAnalyzerEngine.analyzeDirectory(File(entity.extractedDirPath))
    }

    suspend fun repairProject(entity: ZipProjectEntity, analysis: ZipAnalysisResult): Pair<ZipProjectEntity, Pair<ZipAnalysisResult, List<String>>> =
        withContext(Dispatchers.IO) {
            val root = ZipAnalyzerEngine.resolveProjectRoot(File(entity.extractedDirPath), analysis.rootSubPath)
            val actions = ZipRepairAndExportEngine.autoRepairProject(
                projectRoot = root,
                analysis = analysis,
                appName = entity.appName,
                themeColorHex = entity.primaryColorHex
            )
            val updatedAnalysis = ZipAnalyzerEngine.analyzeDirectory(File(entity.extractedDirPath))
            val updatedEntity = entity.copy(
                projectTypeKey = updatedAnalysis.projectType.name,
                readinessScore = updatedAnalysis.readinessScore,
                missingRequiredCount = updatedAnalysis.missingRequiredCount,
                missingRecommendedCount = updatedAnalysis.missingRecommendedCount,
                totalFiles = updatedAnalysis.totalFiles,
                totalBytes = updatedAnalysis.totalBytes,
                rootSubPath = updatedAnalysis.rootSubPath,
                entryPointPath = updatedAnalysis.entryPointPath,
                updatedAt = System.currentTimeMillis()
            )
            dao.updateProject(updatedEntity)
            updatedEntity to (updatedAnalysis to actions)
        }

    suspend fun updateProjectConfig(entity: ZipProjectEntity) = withContext(Dispatchers.IO) {
        dao.updateProject(entity.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun setCustomIcon(entity: ZipProjectEntity, imageUri: Uri): ZipProjectEntity? = withContext(Dispatchers.IO) {
        val iconDest = File(File(projectsBaseDir, entity.id), "custom_icon.png")
        val ok = ZipRepairAndExportEngine.copyIconFromUri(context, imageUri, iconDest)
        if (!ok) return@withContext null
        val updated = entity.copy(customIconPath = iconDest.absolutePath, updatedAt = System.currentTimeMillis())
        dao.updateProject(updated)
        updated
    }

    suspend fun readFileContent(entity: ZipProjectEntity, rootSubPath: String, relativePath: String): String? =
        withContext(Dispatchers.IO) {
            val root = ZipAnalyzerEngine.resolveProjectRoot(File(entity.extractedDirPath), rootSubPath)
            val target = File(root, relativePath)
            if (!target.canonicalPath.startsWith(root.canonicalPath + File.separator)) return@withContext null
            ZipAnalyzerEngine.safeReadText(target, 200 * 1024)
        }

    suspend fun exportAndroidStudioZipToUri(entity: ZipProjectEntity, rootSubPath: String, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = ZipAnalyzerEngine.resolveProjectRoot(File(entity.extractedDirPath), rootSubPath)
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    ZipRepairAndExportEngine.exportAndroidStudioProjectZip(root, entity.toExportConfig(), out)
                } ?: error("ফাইল সংরক্ষণ করা যায়নি।")
            }
        }

    suspend fun exportRepairedWebZipToUri(entity: ZipProjectEntity, rootSubPath: String, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val root = ZipAnalyzerEngine.resolveProjectRoot(File(entity.extractedDirPath), rootSubPath)
                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    ZipRepairAndExportEngine.exportRepairedWebZip(root, out)
                } ?: error("ZIP ফাইল সংরক্ষণ করা যায়নি।")
            }
        }

    suspend fun createShareIntentForAndroidZip(entity: ZipProjectEntity, rootSubPath: String): Result<Intent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = entity.appName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "zipforge_app" }
                val outFile = File(exportsDir, "${safeName}_android_studio.zip")
                val root = ZipAnalyzerEngine.resolveProjectRoot(File(entity.extractedDirPath), rootSubPath)
                FileOutputStream(outFile).use { fos ->
                    ZipRepairAndExportEngine.exportAndroidStudioProjectZip(root, entity.toExportConfig(), fos)
                }
                val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, "${entity.appName} — Android Studio Project ZIP")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }

    suspend fun deleteProject(entity: ZipProjectEntity) = withContext(Dispatchers.IO) {
        File(projectsBaseDir, entity.id).deleteRecursively()
        dao.deleteProjectById(entity.id)
    }

    suspend fun clearExportCache(): Long = withContext(Dispatchers.IO) {
        val size = (exportsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) +
            (File(context.cacheDir, "samples").walkTopDown().filter { it.isFile }.sumOf { it.length() })
        exportsDir.deleteRecursively()
        File(context.cacheDir, "samples").deleteRecursively()
        size
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private fun ZipProjectEntity.toExportConfig() = ExportProjectConfig(
        appName = appName,
        packageName = packageName,
        versionName = versionName,
        versionCode = versionCode,
        primaryColorHex = primaryColorHex,
        orientation = orientation,
        fullscreen = fullscreen,
        enableJs = enableJs,
        enableDomStorage = enableDomStorage,
        enableZoom = enableZoom,
        allowInternet = allowInternet,
        customIconPath = customIconPath
    )
}
