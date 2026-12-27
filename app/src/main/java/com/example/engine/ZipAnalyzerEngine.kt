package com.example.engine

import com.example.model.AuditItem
import com.example.model.AuditSeverity
import com.example.model.FileCategory
import com.example.model.GuideRequirement
import com.example.model.ProjectFileEntry
import com.example.model.ZipAnalysisResult
import com.example.model.ZipProjectType
import com.example.model.ZipTypeGuide
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.roundToInt

object ZipAnalyzerEngine {

    private const val MAX_FILES = 3000
    private const val MAX_UNCOMPRESSED_BYTES = 200L * 1024L * 1024L // 200 MB zip-bomb safety cap
    private const val BUFFER_SIZE = 8192

    private val IGNORE_PREFIXES = listOf("__MACOSX/", ".DS_Store", "Thumbs.db")

    /**
     * Safely extracts a ZIP InputStream into targetDir with Zip Slip & Zip Bomb protection.
     */
    fun extractZipSafely(inputStream: InputStream, targetDir: File): Int {
        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()

        val canonicalTarget = targetDir.canonicalPath
        var fileCount = 0
        var totalBytes = 0L
        val buffer = ByteArray(BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/')
                if (IGNORE_PREFIXES.any { rawName.startsWith(it) || rawName.endsWith("/.DS_Store") }) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }
                if (rawName.isBlank() || rawName.startsWith("/")) {
                    zis.closeEntry()
                    entry = zis.nextEntry
                    continue
                }

                val outFile = File(targetDir, rawName)
                val canonicalOut = outFile.canonicalPath
                if (!canonicalOut.startsWith(canonicalTarget + File.separator) && canonicalOut != canonicalTarget) {
                    throw SecurityException("অনিরাপদ ZIP পাথ শনাক্ত হয়েছে: $rawName")
                }

                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    fileCount++
                    if (fileCount > MAX_FILES) {
                        throw IllegalStateException("ZIP ফাইলে সর্বোচ্চ $MAX_FILES টি ফাইল সমর্থিত।")
                    }
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        var read = zis.read(buffer)
                        while (read != -1) {
                            totalBytes += read
                            if (totalBytes > MAX_UNCOMPRESSED_BYTES) {
                                throw IllegalStateException("ZIP ফাইলের আনকমপ্রেসড সাইজ সীমা (200 MB) অতিক্রম করেছে।")
                            }
                            fos.write(buffer, 0, read)
                            read = zis.read(buffer)
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return fileCount
    }

    /**
     * Detects whether all extracted files sit inside a single top-level wrapper folder.
     */
    fun detectRootSubPath(sourceDir: File): String {
        val children = sourceDir.listFiles()?.filter {
            !it.name.startsWith(".") && it.name != "__MACOSX"
        } ?: return ""

        if (children.size == 1 && children[0].isDirectory) {
            val nested = detectRootSubPath(children[0])
            return if (nested.isEmpty()) children[0].name else "${children[0].name}/$nested"
        }
        return ""
    }

    fun resolveProjectRoot(sourceDir: File, rootSubPath: String): File {
        return if (rootSubPath.isBlank()) sourceDir else File(sourceDir, rootSubPath)
    }

    /**
     * Performs full structural & missing-material analysis on an extracted directory.
     */
    fun analyzeDirectory(sourceDir: File): ZipAnalysisResult {
        val rootSubPath = detectRootSubPath(sourceDir)
        val projectRoot = resolveProjectRoot(sourceDir, rootSubPath)
        val allFiles = collectFiles(projectRoot)
        val totalBytes = allFiles.sumOf { it.sizeBytes }
        val lowerMap = allFiles.associateBy { it.relativePath.lowercase(Locale.ROOT) }
        val fileNamesLower = allFiles.map { it.name.lowercase(Locale.ROOT) }.toSet()

        val projectType = detectProjectType(allFiles, lowerMap, fileNamesLower)
        val brokenReferences = mutableListOf<String>()
        var detectedTitle: String? = null
        var entryPoint: String? = null

        val auditItems = when (projectType) {
            ZipProjectType.WEB_APP -> {
                val htmlEntry = findWebEntryPoint(allFiles)
                entryPoint = htmlEntry?.relativePath
                val htmlText = htmlEntry?.let { safeReadText(File(projectRoot, it.relativePath)) }
                if (htmlText != null) {
                    detectedTitle = extractHtmlTitle(htmlText)
                }
                auditWebApp(projectRoot, allFiles, htmlEntry, htmlText, brokenReferences)
            }
            ZipProjectType.ANDROID_PROJECT -> {
                entryPoint = allFiles.firstOrNull { it.name.equals("AndroidManifest.xml", true) }?.relativePath
                detectedTitle = extractAndroidAppName(projectRoot, allFiles)
                auditAndroidProject(allFiles)
            }
            ZipProjectType.FLUTTER_PROJECT -> {
                entryPoint = allFiles.firstOrNull { it.relativePath.equals("lib/main.dart", true) }?.relativePath
                auditFlutterProject(allFiles)
            }
            ZipProjectType.REACT_WEB -> {
                val builtHtml = allFiles.firstOrNull {
                    val lower = it.relativePath.lowercase(Locale.ROOT)
                    lower == "dist/index.html" || lower == "build/index.html" || lower == "index.html"
                }
                entryPoint = builtHtml?.relativePath
                val htmlText = builtHtml?.let { safeReadText(File(projectRoot, it.relativePath)) }
                if (htmlText != null) detectedTitle = extractHtmlTitle(htmlText)
                auditReactProject(projectRoot, allFiles, builtHtml, brokenReferences)
            }
            ZipProjectType.ASSET_BUNDLE -> {
                entryPoint = allFiles.firstOrNull { it.name.equals("index.html", true) }?.relativePath
                auditAssetBundle(allFiles)
            }
            ZipProjectType.SCRIPT_ARCHIVE -> {
                entryPoint = allFiles.firstOrNull { it.extension in listOf("py", "js", "sh", "kt") }?.relativePath
                auditScriptArchive(allFiles)
            }
            ZipProjectType.UNKNOWN -> auditUnknownArchive(allFiles)
        }

        val requiredItems = auditItems.filter { it.severity == AuditSeverity.REQUIRED }
        val recommendedItems = auditItems.filter { it.severity == AuditSeverity.RECOMMENDED }

        val reqScore = if (requiredItems.isEmpty()) 70.0
        else (requiredItems.count { it.isPresent }.toDouble() / requiredItems.size) * 70.0

        val recScore = if (recommendedItems.isEmpty()) 30.0
        else (recommendedItems.count { it.isPresent }.toDouble() / recommendedItems.size) * 30.0

        val readinessScore = (reqScore + recScore).roundToInt().coerceIn(0, 100)

        return ZipAnalysisResult(
            projectType = projectType,
            readinessScore = readinessScore,
            entryPointPath = entryPoint,
            rootSubPath = rootSubPath,
            totalFiles = allFiles.size,
            totalBytes = totalBytes,
            detectedAppTitle = detectedTitle,
            missingRequiredCount = requiredItems.count { !it.isPresent },
            missingRecommendedCount = recommendedItems.count { !it.isPresent },
            brokenReferences = brokenReferences.distinct(),
            auditItems = auditItems,
            files = allFiles.sortedBy { it.relativePath.lowercase(Locale.ROOT) }
        )
    }

    private fun collectFiles(root: File): List<ProjectFileEntry> {
        if (!root.exists()) return emptyList()
        val result = mutableListOf<ProjectFileEntry>()
        root.walkTopDown()
            .filter { it.isFile && !it.name.startsWith(".") }
            .forEach { file ->
                val rel = file.relativeTo(root).path.replace('\\', '/')
                val ext = file.extension.lowercase(Locale.ROOT)
                result.add(
                    ProjectFileEntry(
                        relativePath = rel,
                        name = file.name,
                        sizeBytes = file.length(),
                        extension = ext,
                        category = classifyExtension(ext)
                    )
                )
            }
        return result
    }

    private fun classifyExtension(ext: String): FileCategory = when (ext) {
        "html", "htm", "css", "js", "mjs", "ts", "tsx", "jsx", "kt", "java", "dart", "py", "sh", "php", "sql" -> FileCategory.CODE
        "png", "jpg", "jpeg", "webp", "gif", "svg", "ico", "mp3", "wav", "ogg", "mp4", "webm", "ttf", "otf", "woff", "woff2" -> FileCategory.MEDIA
        "xml", "json", "yaml", "yml", "gradle", "kts", "properties", "toml", "pro", "env", "gitignore" -> FileCategory.CONFIG
        "md", "txt", "pdf", "csv", "license" -> FileCategory.DOC
        else -> FileCategory.OTHER
    }

    private fun detectProjectType(
        files: List<ProjectFileEntry>,
        lowerMap: Map<String, ProjectFileEntry>,
        namesLower: Set<String>
    ): ZipProjectType {
        val hasManifest = files.any { it.name.equals("AndroidManifest.xml", true) }
        val hasGradle = files.any {
            it.name.equals("build.gradle.kts", true) || it.name.equals("build.gradle", true)
        }
        val hasPubspec = "pubspec.yaml" in namesLower
        val hasPackageJson = "package.json" in namesLower
        val hasHtml = files.any { it.extension == "html" || it.extension == "htm" }
        val hasIndexHtml = lowerMap.containsKey("index.html")
        val mediaCount = files.count { it.category == FileCategory.MEDIA }
        val scriptCount = files.count { it.extension in listOf("py", "sh", "rb", "go", "c", "cpp") }

        return when {
            hasPubspec -> ZipProjectType.FLUTTER_PROJECT
            hasManifest && hasGradle -> ZipProjectType.ANDROID_PROJECT
            hasPackageJson && !hasIndexHtml -> ZipProjectType.REACT_WEB
            hasPackageJson && files.any { it.relativePath.contains("src/", true) && it.extension in listOf("tsx", "jsx", "vue") } -> ZipProjectType.REACT_WEB
            hasHtml -> ZipProjectType.WEB_APP
            mediaCount > 0 && mediaCount >= (files.size * 0.5) -> ZipProjectType.ASSET_BUNDLE
            scriptCount > 0 -> ZipProjectType.SCRIPT_ARCHIVE
            files.isNotEmpty() -> ZipProjectType.UNKNOWN
            else -> ZipProjectType.UNKNOWN
        }
    }

    private fun findWebEntryPoint(files: List<ProjectFileEntry>): ProjectFileEntry? {
        return files.firstOrNull { it.relativePath.equals("index.html", true) }
            ?: files.firstOrNull { it.name.equals("index.html", true) }
            ?: files.firstOrNull { it.extension == "html" || it.extension == "htm" }
    }

    private fun auditWebApp(
        projectRoot: File,
        files: List<ProjectFileEntry>,
        entryFile: ProjectFileEntry?,
        htmlText: String?,
        brokenRefsOut: MutableList<String>
    ): List<AuditItem> {
        val items = mutableListOf<AuditItem>()
        val hasRootIndex = files.any { it.relativePath.equals("index.html", true) }
        val hasCss = files.any { it.extension == "css" } || (htmlText?.contains("<style", true) == true)
        val hasJs = files.any { it.extension == "js" || it.extension == "mjs" } || (htmlText?.contains("<script", true) == true)
        val hasManifest = files.any { it.name.equals("manifest.json", true) || it.name.equals("manifest.webmanifest", true) }
        val hasIcon = files.any {
            val l = it.name.lowercase(Locale.ROOT)
            (l.contains("icon") || l.contains("favicon") || l.contains("logo")) &&
                it.extension in listOf("png", "jpg", "jpeg", "svg", "ico", "webp")
        }
        val hasViewport = htmlText?.contains("name=\"viewport\"", true) == true ||
            htmlText?.contains("name='viewport'", true) == true
        val hasCharset = htmlText?.contains("charset=", true) == true
        val hasTitle = htmlText?.let { !extractHtmlTitle(it).isNullOrBlank() } == true

        items.add(
            AuditItem(
                id = "web_index",
                titleBn = "মূল HTML এন্ট্রি (index.html)",
                detailBn = if (hasRootIndex) "রুট ফোল্ডারে index.html পাওয়া গেছে।" else "অ্যান্ড্রয়েড অ্যাপ চালু হওয়ার জন্য রুট ফোল্ডারে index.html আবশ্যক।",
                targetPath = "index.html",
                severity = AuditSeverity.REQUIRED,
                isPresent = hasRootIndex,
                canAutoFix = true,
                foundPath = entryFile?.relativePath,
                fixHintBn = "অটো-ফিক্স করলে স্টার্টার index.html তৈরি হবে বা বর্তমান HTML পেজ রুট-এ যুক্ত হবে।"
            )
        )

        items.add(
            AuditItem(
                id = "web_viewport",
                titleBn = "মোবাইল Viewport মেটা ট্যাগ",
                detailBn = if (hasViewport) "মোবাইল স্ক্রিনে সুন্দরভাবে ফিট হওয়ার কনফিগ আছে।" else "এই ট্যাগ না থাকলে ফোনে লেখা ও বাটন অনেক ছোট দেখাবে।",
                targetPath = "<meta name=\"viewport\">",
                severity = AuditSeverity.REQUIRED,
                isPresent = hasViewport,
                canAutoFix = true,
                foundPath = if (hasViewport) entryFile?.relativePath else null,
                fixHintBn = "অটো-ফিক্স স্বয়ংক্রিয়ভাবে index.html-এ viewport যুক্ত করবে।"
            )
        )

        // Check actual broken local references inside index.html
        if (entryFile != null && htmlText != null) {
            val missingAssets = findBrokenLocalRefs(projectRoot, entryFile.relativePath, htmlText)
            brokenRefsOut.addAll(missingAssets)
            items.add(
                AuditItem(
                    id = "web_refs",
                    titleBn = "রেফারেন্স করা CSS / JS / ছবি ম্যাটেরিয়াল",
                    detailBn = if (missingAssets.isEmpty()) {
                        "HTML-এ যুক্ত সব লোকাল ফাইল ZIP-এর ভেতরে পাওয়া গেছে।"
                    } else {
                        "HTML-এ উল্লেখ আছে কিন্তু ZIP-এ নেই: ${missingAssets.take(4).joinToString(", ")}${if (missingAssets.size > 4) " ..." else ""}"
                    },
                    targetPath = "local href/src",
                    severity = AuditSeverity.REQUIRED,
                    isPresent = missingAssets.isEmpty(),
                    canAutoFix = missingAssets.all { it.endsWith(".css", true) || it.endsWith(".js", true) },
                    fixHintBn = "মিসিং CSS বা JS ফাইলগুলো অটো-ফিক্স দিয়ে ফাঁকা স্টার্টার হিসেবে তৈরি করা যাবে।"
                )
            )
        }

        items.add(
            AuditItem(
                id = "web_charset",
                titleBn = "UTF-8 ক্যারেক্টার এনকোডিং (বাংলা সাপোর্ট)",
                detailBn = if (hasCharset) "বাংলা ও ইউনিকোড লেখা সঠিকভাবে দেখাবে।" else "UTF-8 না থাকলে বাংলা অক্ষর ভেঙে যেতে পারে।",
                targetPath = "<meta charset=\"UTF-8\">",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = hasCharset,
                canAutoFix = true
            )
        )

        items.add(
            AuditItem(
                id = "web_css",
                titleBn = "ডিজাইন ও স্টাইলশিট (CSS)",
                detailBn = if (hasCss) "অ্যাপের স্টাইল ফাইল বা ইনলাইন CSS পাওয়া গেছে।" else "কোনো CSS পাওয়া যায়নি; অটো-ফিক্সে রেসপন্সিভ style.css যোগ হবে।",
                targetPath = "style.css",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = hasCss,
                canAutoFix = true
            )
        )

        items.add(
            AuditItem(
                id = "web_js",
                titleBn = "ইন্টারেক্টিভ স্ক্রিপ্ট (JavaScript)",
                detailBn = if (hasJs) "স্ক্রিপ্ট ফাইল বা ইনলাইন JS পাওয়া গেছে।" else "কোনো JS স্ক্রিপ্ট নেই (স্ট্যাটিক পেজ হলে সমস্যা নেই)।",
                targetPath = "app.js",
                severity = AuditSeverity.OPTIONAL,
                isPresent = hasJs,
                canAutoFix = true
            )
        )

        items.add(
            AuditItem(
                id = "web_manifest",
                titleBn = "ওয়েব অ্যাপ ম্যানিফেস্ট (manifest.json)",
                detailBn = if (hasManifest) "PWA/অ্যাপ মেটাডেটা পাওয়া গেছে।" else "অ্যাপের নাম, থিম কালার ও আইকনের জন্য manifest.json থাকলে ভালো।",
                targetPath = "manifest.json",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = hasManifest,
                canAutoFix = true
            )
        )

        items.add(
            AuditItem(
                id = "web_icon",
                titleBn = "অ্যাপ আইকন / ফেভিকন (PNG/SVG)",
                detailBn = if (hasIcon) "আইকন ফাইল শনাক্ত হয়েছে।" else "ZIP-এ কোনো আইকন নেই। কনফিগ ট্যাব থেকে গ্যালারি দিয়ে আইকন দিতে পারেন বা অটো-ফিক্স ব্যবহার করুন।",
                targetPath = "icon.png",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = hasIcon,
                canAutoFix = true
            )
        )

        items.add(
            AuditItem(
                id = "web_title",
                titleBn = "HTML টাইটেল (<title>)",
                detailBn = if (hasTitle) "শিরোনাম পাওয়া গেছে: ${extractHtmlTitle(htmlText.orEmpty())}" else "HTML-এ অ্যাপের টাইটেল ট্যাগ অনুপস্থিত।",
                targetPath = "<title>",
                severity = AuditSeverity.OPTIONAL,
                isPresent = hasTitle,
                canAutoFix = true
            )
        )

        return items
    }

    private fun auditAndroidProject(files: List<ProjectFileEntry>): List<AuditItem> {
        fun find(predicate: (ProjectFileEntry) -> Boolean) = files.firstOrNull(predicate)
        val manifest = find { it.name.equals("AndroidManifest.xml", true) }
        val settingsGradle = find { it.name.equals("settings.gradle.kts", true) || it.name.equals("settings.gradle", true) }
        val appGradle = find { it.relativePath.endsWith("app/build.gradle.kts", true) || it.relativePath.endsWith("app/build.gradle", true) }
        val mainActivity = find { it.name.equals("MainActivity.kt", true) || it.name.equals("MainActivity.java", true) }
        val stringsXml = find { it.relativePath.endsWith("res/values/strings.xml", true) }
        val launcherIcon = find { it.relativePath.contains("res/mipmap", true) || it.name.contains("ic_launcher", true) }
        val gradlew = find { it.name.equals("gradlew", true) || it.name.equals("gradle-wrapper.properties", true) }
        val proguard = find { it.name.equals("proguard-rules.pro", true) }

        return listOf(
            AuditItem("and_manifest", "AndroidManifest.xml", if (manifest != null) "পাওয়া গেছে।" else "অ্যান্ড্রয়েড অ্যাপের মূল কনফিগ ফাইল অনুপস্থিত!", "app/src/main/AndroidManifest.xml", AuditSeverity.REQUIRED, manifest != null, foundPath = manifest?.relativePath),
            AuditItem("and_app_gradle", "app/build.gradle(.kts)", if (appGradle != null) "মডিউল বিল্ড স্ক্রিপ্ট উপস্থিত।" else "ডিপেন্ডেন্সি ও SDK কনফিগের জন্য আবশ্যক।", "app/build.gradle.kts", AuditSeverity.REQUIRED, appGradle != null, foundPath = appGradle?.relativePath),
            AuditItem("and_settings", "settings.gradle(.kts)", if (settingsGradle != null) "প্রজেক্ট সেটিংস ফাইল পাওয়া গেছে।" else "Gradle বিল্ডের জন্য settings.gradle.kts থাকা জরুরি।", "settings.gradle.kts", AuditSeverity.REQUIRED, settingsGradle != null, foundPath = settingsGradle?.relativePath),
            AuditItem("and_main", "MainActivity (.kt / .java)", if (mainActivity != null) "এন্ট্রি অ্যাক্টিভিটি পাওয়া গেছে।" else "অ্যাপ চালু হওয়ার মূল অ্যাক্টিভিটি পাওয়া যায়নি।", "MainActivity.kt", AuditSeverity.REQUIRED, mainActivity != null, foundPath = mainActivity?.relativePath),
            AuditItem("and_strings", "strings.xml রিসোর্স", if (stringsXml != null) "অ্যাপের নাম ও টেক্সট রিসোর্স উপস্থিত।" else "app_name ডিফাইন করার জন্য strings.xml প্রয়োজন।", "res/values/strings.xml", AuditSeverity.RECOMMENDED, stringsXml != null, foundPath = stringsXml?.relativePath),
            AuditItem("and_icon", "লঞ্চার আইকন (mipmap/ic_launcher)", if (launcherIcon != null) "লঞ্চার আইকন অ্যাসেট পাওয়া গেছে।" else "কাস্টম অ্যাপ আইকন রিসোর্স পাওয়া যায়নি।", "res/mipmap-*/ic_launcher", AuditSeverity.RECOMMENDED, launcherIcon != null, foundPath = launcherIcon?.relativePath),
            AuditItem("and_wrapper", "Gradle Wrapper (gradlew)", if (gradlew != null) "Gradle Wrapper কনফিগ আছে।" else "স্বয়ংক্রিয়ভাবে বিল্ড করতে gradle-wrapper.properties থাকা ভালো।", "gradle/wrapper/gradle-wrapper.properties", AuditSeverity.RECOMMENDED, gradlew != null, foundPath = gradlew?.relativePath),
            AuditItem("and_proguard", "ProGuard / R8 রুলস", if (proguard != null) "proguard-rules.pro পাওয়া গেছে।" else "রিলিজ বিল্ডের জন্য ঐচ্ছিক।", "app/proguard-rules.pro", AuditSeverity.OPTIONAL, proguard != null, foundPath = proguard?.relativePath)
        )
    }

    private fun auditFlutterProject(files: List<ProjectFileEntry>): List<AuditItem> {
        fun has(check: (ProjectFileEntry) -> Boolean) = files.firstOrNull(check)
        val pubspec = has { it.name.equals("pubspec.yaml", true) }
        val mainDart = has { it.relativePath.endsWith("lib/main.dart", true) }
        val androidDir = has { it.relativePath.startsWith("android/", true) }
        val assetsDir = has { it.relativePath.startsWith("assets/", true) }
        val readme = has { it.name.equals("README.md", true) }
        return listOf(
            AuditItem("fl_pubspec", "pubspec.yaml", if (pubspec != null) "ফ্লাটার প্যাকেজ কনফিগ পাওয়া গেছে।" else "ফ্লাটার প্রজেক্টের মূল কনফিগ ফাইল নেই!", "pubspec.yaml", AuditSeverity.REQUIRED, pubspec != null, foundPath = pubspec?.relativePath),
            AuditItem("fl_main", "lib/main.dart", if (mainDart != null) "এন্ট্রি ডার্ট ফাইল উপস্থিত।" else "lib/main.dart ছাড়া ফ্লাটার অ্যাপ রান হবে না।", "lib/main.dart", AuditSeverity.REQUIRED, mainDart != null, foundPath = mainDart?.relativePath),
            AuditItem("fl_android", "android/ প্ল্যাটফর্ম ফোল্ডার", if (androidDir != null) "Android বিল্ড কনফিগ উপস্থিত।" else "APK বিল্ড করার জন্য android/ ফোল্ডার দরকার (flutter create .)।", "android/", AuditSeverity.REQUIRED, androidDir != null, foundPath = androidDir?.relativePath),
            AuditItem("fl_assets", "assets/ রিসোর্স ফোল্ডার", if (assetsDir != null) "ইমেজ বা ফন্ট অ্যাসেট পাওয়া গেছে।" else "ইমেজ/ফন্ট থাকলে assets/ ফোল্ডারে রাখুন।", "assets/", AuditSeverity.OPTIONAL, assetsDir != null, foundPath = assetsDir?.relativePath),
            AuditItem("fl_readme", "README.md", if (readme != null) "ডকুমেন্টেশন উপস্থিত।" else "ঐচ্ছিক ডকুমেন্টেশন ফাইল।", "README.md", AuditSeverity.OPTIONAL, readme != null, foundPath = readme?.relativePath)
        )
    }

    private fun auditReactProject(
        projectRoot: File,
        files: List<ProjectFileEntry>,
        builtHtml: ProjectFileEntry?,
        brokenRefsOut: MutableList<String>
    ): List<AuditItem> {
        val pkg = files.firstOrNull { it.name.equals("package.json", true) }
        val distHtml = files.firstOrNull {
            val l = it.relativePath.lowercase(Locale.ROOT)
            l == "dist/index.html" || l == "build/index.html"
        }
        val srcEntry = files.firstOrNull {
            it.relativePath.startsWith("src/", true) && it.extension in listOf("tsx", "jsx", "ts", "js", "vue")
        }
        val lock = files.firstOrNull { it.name.equals("package-lock.json", true) || it.name.equals("yarn.lock", true) }
        val icon = files.firstOrNull { it.category == FileCategory.MEDIA && it.name.contains("icon", true) }

        if (builtHtml != null) {
            val htmlText = safeReadText(File(projectRoot, builtHtml.relativePath))
            if (htmlText != null) {
                brokenRefsOut.addAll(findBrokenLocalRefs(projectRoot, builtHtml.relativePath, htmlText))
            }
        }

        return listOf(
            AuditItem("rn_pkg", "package.json", if (pkg != null) "নোড ডিপেন্ডেন্সি ম্যানিফেস্ট পাওয়া গেছে।" else "package.json নেই।", "package.json", AuditSeverity.REQUIRED, pkg != null, foundPath = pkg?.relativePath),
            AuditItem("rn_dist", "বিল্ড করা ফোল্ডার (dist/ বা build/)", if (distHtml != null) "রেডি ওয়েব বিল্ড পাওয়া গেছে — সরাসরি প্রিভিউ চলবে!" else "React/Vite সোর্স সরাসরি Android WebView-তে চলে না। কম্পিউটারে 'npm run build' দিয়ে dist/ ফোল্ডারসহ ZIP করুন।", "dist/index.html", AuditSeverity.REQUIRED, distHtml != null, foundPath = distHtml?.relativePath),
            AuditItem("rn_src", "সোর্স কোড (src/)", if (srcEntry != null) "সোর্স ফাইল উপস্থিত।" else "src/ ফোল্ডার পাওয়া যায়নি।", "src/", AuditSeverity.RECOMMENDED, srcEntry != null, foundPath = srcEntry?.relativePath),
            AuditItem("rn_lock", "Lock ফাইল (package-lock.json)", if (lock != null) "ভার্সন লক ফাইল উপস্থিত।" else "স্থির বিল্ডের জন্য lock ফাইল রাখা ভালো।", "package-lock.json", AuditSeverity.OPTIONAL, lock != null, foundPath = lock?.relativePath),
            AuditItem("rn_icon", "অ্যাপ আইকন ইমেজ", if (icon != null) "আইকন পাওয়া গেছে।" else "কাস্টম আইকন পাওয়া যায়নি।", "public/icon.png", AuditSeverity.RECOMMENDED, icon != null, foundPath = icon?.relativePath)
        )
    }

    private fun auditAssetBundle(files: List<ProjectFileEntry>): List<AuditItem> {
        val hasIndex = files.any { it.relativePath.equals("index.html", true) }
        val images = files.count { it.extension in listOf("png", "jpg", "jpeg", "webp", "svg", "gif") }
        val fonts = files.count { it.extension in listOf("ttf", "otf", "woff", "woff2") }
        val audio = files.count { it.extension in listOf("mp3", "wav", "ogg") }

        return listOf(
            AuditItem(
                id = "asset_index",
                titleBn = "অ্যাপ ভিউয়ার পেজ (index.html)",
                detailBn = if (hasIndex) "অ্যাসেট দেখানোর index.html উপস্থিত।" else "শুধু ছবি/মিডিয়া ফাইল আছে। অটো-ফিক্সে সব ফাইল নিয়ে সুন্দর গ্যালারি অ্যাপ তৈরি হবে!",
                targetPath = "index.html",
                severity = AuditSeverity.REQUIRED,
                isPresent = hasIndex,
                canAutoFix = true,
                fixHintBn = "এক ক্লিকেই সব ছবি, অডিও ও ডকুমেন্ট নিয়ে ইন্টারেক্টিভ Android অ্যাপ UI তৈরি হবে।"
            ),
            AuditItem(
                id = "asset_images",
                titleBn = "ছবি / আইকন ম্যাটেরিয়াল",
                detailBn = "$images টি ইমেজ ফাইল পাওয়া গেছে।",
                targetPath = "*.png / *.jpg / *.svg",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = images > 0
            ),
            AuditItem(
                id = "asset_fonts",
                titleBn = "ফন্ট / অডিও ফাইল",
                detailBn = "$fonts টি ফন্ট ও $audio টি অডিও ফাইল পাওয়া গেছে।",
                targetPath = "fonts/ বা audio/",
                severity = AuditSeverity.OPTIONAL,
                isPresent = fonts > 0 || audio > 0
            )
        )
    }

    private fun auditScriptArchive(files: List<ProjectFileEntry>): List<AuditItem> {
        val hasReadme = files.any { it.name.equals("README.md", true) }
        val hasReq = files.any { it.name.equals("requirements.txt", true) }
        val hasIndex = files.any { it.relativePath.equals("index.html", true) }
        return listOf(
            AuditItem(
                id = "scr_entry",
                titleBn = "অ্যান্ড্রয়েড অ্যাপ UI (index.html)",
                detailBn = if (hasIndex) "HTML ইন্টারফেস পাওয়া গেছে।" else "স্ক্রিপ্ট ফাইল সরাসরি Android UI হিসেবে দেখানো যায় না; অটো-ফিক্সে কোড ভিউয়ার অ্যাপ তৈরি করতে পারবেন।",
                targetPath = "index.html",
                severity = AuditSeverity.REQUIRED,
                isPresent = hasIndex,
                canAutoFix = true
            ),
            AuditItem("scr_req", "ডিপেন্ডেন্সি লিস্ট (requirements.txt)", if (hasReq) "ডিপেন্ডেন্সি ফাইল উপস্থিত।" else "লাইব্রেরি তালিকা না থাকলে রান করতে সমস্যা হতে পারে।", "requirements.txt", AuditSeverity.RECOMMENDED, hasReq),
            AuditItem("scr_readme", "README.md নির্দেশিকা", if (hasReadme) "পাওয়া গেছে।" else "ব্যবহারবিধি যুক্ত করা ভালো।", "README.md", AuditSeverity.OPTIONAL, hasReadme)
        )
    }

    private fun auditUnknownArchive(files: List<ProjectFileEntry>): List<AuditItem> {
        val hasIndex = files.any { it.relativePath.equals("index.html", true) }
        return listOf(
            AuditItem(
                id = "unk_index",
                titleBn = "অ্যাপ এন্ট্রি পয়েন্ট (index.html বা AndroidManifest.xml)",
                detailBn = "এই ZIP-এ চেনা কোনো ওয়েব বা অ্যান্ড্রয়েড প্রজেক্ট স্ট্রাকচার পাওয়া যায়নি।",
                targetPath = "index.html",
                severity = AuditSeverity.REQUIRED,
                isPresent = hasIndex,
                canAutoFix = true,
                fixHintBn = "অটো-ফিক্সে ফাইলগুলোর জন্য একটি স্টার্টার অ্যান্ড্রয়েড ওয়েব অ্যাপ ফ্রেম তৈরি হবে।"
            ),
            AuditItem(
                id = "unk_files",
                titleBn = "বৈধ কনটেন্ট ফাইল",
                detailBn = "মোট ${files.size} টি ফাইল পাওয়া গেছে।",
                targetPath = "*.*",
                severity = AuditSeverity.RECOMMENDED,
                isPresent = files.isNotEmpty()
            )
        )
    }

    /**
     * Parses local src="..." and href="..." references in HTML to detect missing files/materials.
     */
    private fun findBrokenLocalRefs(projectRoot: File, htmlRelPath: String, htmlText: String): List<String> {
        val htmlParent = File(projectRoot, htmlRelPath).parentFile ?: projectRoot
        val attrRegex = Regex("""(?:src|href)\s*=\s*["']([^"'#?]+)""", RegexOption.IGNORE_CASE)
        val missing = mutableListOf<String>()
        attrRegex.findAll(htmlText).forEach { match ->
            val rawRef = match.groupValues[1].trim()
            if (rawRef.isEmpty() ||
                rawRef.startsWith("http://", true) ||
                rawRef.startsWith("https://", true) ||
                rawRef.startsWith("data:", true) ||
                rawRef.startsWith("mailto:", true) ||
                rawRef.startsWith("tel:", true) ||
                rawRef.startsWith("javascript:", true) ||
                rawRef.startsWith("blob:", true) ||
                rawRef.startsWith("//")
            ) {
                return@forEach
            }
            val cleaned = rawRef.removePrefix("./").removePrefix("/")
            val candidate = if (rawRef.startsWith("/")) File(projectRoot, cleaned) else File(htmlParent, cleaned)
            if (!candidate.exists()) {
                missing.add(rawRef)
            }
        }
        return missing.distinct()
    }

    private fun extractHtmlTitle(html: String): String? {
        val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(html)?.groupValues?.get(1)?.trim()?.take(60)?.takeIf { it.isNotBlank() }
    }

    private fun extractAndroidAppName(projectRoot: File, files: List<ProjectFileEntry>): String? {
        val strings = files.firstOrNull { it.relativePath.endsWith("res/values/strings.xml", true) } ?: return null
        val content = safeReadText(File(projectRoot, strings.relativePath)) ?: return null
        val regex = Regex("""<string\s+name="app_name"[^>]*>(.*?)</string>""", RegexOption.IGNORE_CASE)
        return regex.find(content)?.groupValues?.get(1)?.trim()?.take(50)
    }

    fun safeReadText(file: File, maxBytes: Int = 256 * 1024): String? {
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val size = file.length().coerceAtMost(maxBytes.toLong()).toInt()
            val bytes = ByteArray(size)
            file.inputStream().use { input ->
                var total = 0
                while (total < size) {
                    val r = input.read(bytes, total, size - total)
                    if (r == -1) break
                    total += r
                }
                String(bytes, 0, total, Charsets.UTF_8)
            }
        }.getOrNull()
    }

    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }
}

object ZipGuideRepository {
    val guides: List<ZipTypeGuide> = listOf(
        ZipTypeGuide(
            id = "guide_web",
            type = ZipProjectType.WEB_APP,
            summaryBn = "HTML, CSS ও JavaScript দিয়ে বানানো যেকোনো ওয়েবসাইট বা ওয়েব অ্যাপ সরাসরি লাইভ প্রিভিউ এবং পূর্ণাঙ্গ Android Studio অ্যাপে রূপান্তর করা যায়।",
            treePreview = """
                my-app.zip
                ├── index.html        (আবশ্যক)
                ├── style.css         (সুপারিশকৃত)
                ├── app.js            (ঐচ্ছিক)
                ├── manifest.json     (সুপারিশকৃত)
                ├── icon.png          (512x512 আইকন)
                └── assets/           (ছবি, ফন্ট, অডিও)
            """.trimIndent(),
            requirements = listOf(
                GuideRequirement("index.html", "রুট ফোল্ডারে মূল HTML পেজ, অবশ্যই viewport ও UTF-8 মেটা ট্যাগসহ।", AuditSeverity.REQUIRED),
                GuideRequirement("style.css ও local assets", "HTML-এ যেসব CSS, JS বা ছবি <link>/<img>/<script> দিয়ে যুক্ত, সেগুলো একই রিলেটিভ পাথে থাকতে হবে।", AuditSeverity.REQUIRED),
                GuideRequirement("manifest.json", "অ্যাপের নাম, স্টার্ট URL, থিম কালার ও ডিসপ্লে মোড নির্ধারণ করে।", AuditSeverity.RECOMMENDED),
                GuideRequirement("icon.png (512×512)", "লঞ্চার আইকন ও ফেভিকন হিসেবে ব্যবহৃত হয়।", AuditSeverity.RECOMMENDED),
                GuideRequirement("app.js", "অ্যাপের বাটন, ফর্ম ও ইন্টারেক্টিভ লজিক।", AuditSeverity.OPTIONAL)
            ),
            tipsBn = listOf(
                "ফাইলের পাথে কখনো 'C:\\...' বা সম্পূর্ণ লোকাল পাথ দেবেন না; সর্বদা './style.css' বা 'assets/pic.png' ব্যবহার করুন।",
                "বাংলা লেখা সঠিকভাবে দেখাতে <meta charset=\"UTF-8\"> অবশ্যই যোগ করুন।",
                "অফলাইনে অ্যাপ চালাতে চাইলে Google Fonts/CDN লিঙ্কের বদলে লোকাল ফন্ট/স্ক্রিপ্ট ZIP-এর ভেতরে রাখুন।"
            )
        ),
        ZipTypeGuide(
            id = "guide_android",
            type = ZipProjectType.ANDROID_PROJECT,
            summaryBn = "Android Studio (Kotlin/Java + Gradle) সোর্স কোড ZIP দিলে ZipForge সব মিসিং কনফিগ, রিসোর্স ও আইকন পরীক্ষা করে দেখাবে।",
            treePreview = """
                android-app.zip
                ├── settings.gradle.kts
                ├── build.gradle.kts
                ├── gradle/wrapper/gradle-wrapper.properties
                └── app/
                    ├── build.gradle.kts
                    └── src/main/
                        ├── AndroidManifest.xml
                        ├── java/.../MainActivity.kt
                        └── res/values/strings.xml
            """.trimIndent(),
            requirements = listOf(
                GuideRequirement("AndroidManifest.xml", "অ্যাপের প্যাকেজ, পারমিশন ও MainActivity ডিক্লেয়ারেশন।", AuditSeverity.REQUIRED),
                GuideRequirement("app/build.gradle(.kts)", "compileSdk, minSdk, applicationId ও লাইব্রেরি ডিপেন্ডেন্সি।", AuditSeverity.REQUIRED),
                GuideRequirement("settings.gradle(.kts)", "Gradle মডিউল এবং রিপোজিটরি কনফিগারেশন।", AuditSeverity.REQUIRED),
                GuideRequirement("MainActivity.kt / .java", "অ্যাপ চালু হওয়ার প্রধান অ্যাক্টিভিটি।", AuditSeverity.REQUIRED),
                GuideRequirement("res/mipmap-*/ic_launcher", "অ্যাপের অ্যাডাপটিভ বা স্ট্যান্ডার্ড লঞ্চার আইকন।", AuditSeverity.RECOMMENDED),
                GuideRequirement("res/values/strings.xml", "লঞ্চারে দেখানো অ্যাপের নাম (app_name)।", AuditSeverity.RECOMMENDED)
            ),
            tipsBn = listOf(
                "ZIP করার আগে build/ ও .gradle/ ফোল্ডার বাদ দিলে ফাইলের সাইজ অনেক ছোট থাকবে।",
                "GitHub Actions বা Android Studio দিয়ে বিল্ড করার সময় gradle-wrapper.properties থাকা খুব দরকারি।"
            )
        ),
        ZipTypeGuide(
            id = "guide_flutter",
            type = ZipProjectType.FLUTTER_PROJECT,
            summaryBn = "Flutter প্রজেক্টের ZIP যাচাই করে দেখে যে APK বিল্ডের জন্য দরকারি pubspec.yaml, main.dart ও android/ ফোল্ডার ঠিক আছে কি না।",
            treePreview = """
                flutter-app.zip
                ├── pubspec.yaml      (আবশ্যক)
                ├── lib/
                │   └── main.dart     (আবশ্যক)
                ├── android/          (APK বিল্ডের জন্য)
                └── assets/           (ছবি/ফন্ট)
            """.trimIndent(),
            requirements = listOf(
                GuideRequirement("pubspec.yaml", "ফ্লাটার ডিপেন্ডেন্সি ও অ্যাসেট ডিক্লেয়ারেশন।", AuditSeverity.REQUIRED),
                GuideRequirement("lib/main.dart", "ফ্লাটার অ্যাপের এন্ট্রি পয়েন্ট।", AuditSeverity.REQUIRED),
                GuideRequirement("android/ ফোল্ডার", "Android APK তৈরি করতে এই ফোল্ডার আবশ্যক।", AuditSeverity.REQUIRED),
                GuideRequirement("assets/", "অ্যাপে ব্যবহৃত ইমেজ ও ফন্ট ফাইলসমূহ।", AuditSeverity.OPTIONAL)
            ),
            tipsBn = listOf(
                "ফ্লাটার প্রজেক্ট ZIP থেকে android/ ফোল্ডার মিসিং থাকলে পিসিতে 'flutter create .' চালিয়ে তৈরি করে নিন।"
            )
        ),
        ZipTypeGuide(
            id = "guide_react",
            type = ZipProjectType.REACT_WEB,
            summaryBn = "React, Vite বা Vue প্রজেক্টকে Android অ্যাপে নিতে হলে অবশ্যই প্রোডাকশন বিল্ড (dist/ বা build/) ফোল্ডারসহ ZIP করুন।",
            treePreview = """
                react-app.zip
                ├── package.json
                ├── dist/             (npm run build এর আউটপুট!)
                │   ├── index.html
                │   └── assets/
                └── src/
            """.trimIndent(),
            requirements = listOf(
                GuideRequirement("package.json", "প্রজেক্টের স্ক্রিপ্ট ও ডিপেন্ডেন্সি তালিকা।", AuditSeverity.REQUIRED),
                GuideRequirement("dist/index.html বা build/index.html", "অ্যান্ড্রয়েড WebView সরাসরি JSX/TSX চালাতে পারে না; বিল্ড করা ফাইল লাগবে।", AuditSeverity.REQUIRED),
                GuideRequirement("public/icon.png", "অ্যাপ আইকন ও ফেভিকন।", AuditSeverity.RECOMMENDED)
            ),
            tipsBn = listOf(
                "Vite ব্যবহার করলে vite.config.js-এ base: './' সেট করে 'npm run build' চালান — তবেই Android WebView-তে সব ছবি ও JS ঠিকভাবে লোড হবে!",
                "node_modules/ ফোল্ডার কখনোই ZIP-এ ঢোকাবেন না।"
            )
        ),
        ZipTypeGuide(
            id = "guide_assets",
            type = ZipProjectType.ASSET_BUNDLE,
            summaryBn = "শুধু ছবি, গান, ফন্ট বা ডকুমেন্ট ফোল্ডার ZIP করলেও ZipForge অটো-ফিক্সের মাধ্যমে সেগুলোকে একটি গ্যালারি/ভিউয়ার অ্যান্ড্রয়েড অ্যাপে সাজিয়ে দিতে পারবে।",
            treePreview = """
                photos.zip
                ├── photo1.jpg
                ├── photo2.png
                └── audio.mp3
            """.trimIndent(),
            requirements = listOf(
                GuideRequirement("index.html", "অটো-ফিক্স ক্লিক করলেই ZipForge নিজেই গ্যালারি অ্যাপ পেজ বানিয়ে দেবে।", AuditSeverity.REQUIRED),
                GuideRequirement("PNG / JPG / WEBP / MP3", "সাপোর্টেড মিডিয়া ফরম্যাট।", AuditSeverity.RECOMMENDED)
            ),
            tipsBn = listOf(
                "কোনো কোড না জেনেও নিজের ছবির অ্যালবাম বা ডকুমেন্টের কালেকশন ZIP করে মুহূর্তেই অ্যাপ প্রিভিউ ও এক্সপোর্ট করতে পারবেন!"
            )
        )
    )
}
