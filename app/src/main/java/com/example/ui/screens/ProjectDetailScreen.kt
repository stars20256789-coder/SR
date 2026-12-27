package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.ZipProjectEntity
import com.example.engine.ZipAnalyzerEngine
import com.example.model.AuditItem
import com.example.model.AuditSeverity
import com.example.model.FileCategory
import com.example.model.ORIENTATION_OPTIONS
import com.example.model.ProjectFileEntry
import com.example.model.THEME_COLOR_SWATCHES
import com.example.model.ZipAnalysisResult
import com.example.ui.components.ProjectIconAvatar
import com.example.ui.components.ProjectTypeBadge
import com.example.ui.components.ReadinessScoreRing
import com.example.ui.components.parseHexColor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusInfoBlue
import com.example.ui.theme.StatusMissingRed
import com.example.ui.theme.StatusReadyGreen
import com.example.ui.theme.StatusWarnAmber
import java.io.File

@Composable
fun ProjectDetailScreen(
    project: ZipProjectEntity,
    analysis: ZipAnalysisResult,
    lastRepairActions: List<String>,
    previewFileEntry: ProjectFileEntry?,
    previewFileContent: String?,
    onBack: () -> Unit,
    onAutoRepair: () -> Unit,
    onLaunchPreview: () -> Unit,
    onPickCustomIcon: () -> Unit,
    onSaveConfig: (ZipProjectEntity) -> Unit,
    onOpenFile: (ProjectFileEntry) -> Unit,
    onDismissFilePreview: () -> Unit,
    onExportAndroidStudioZip: () -> Unit,
    onExportRepairedWebZip: () -> Unit,
    onShareAndroidZip: () -> Unit,
    onDeleteProject: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableIntStateOf(0) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val tabTitles = listOf("মিসিং চেক", "ফাইল", "কনফিগ", "এক্সপোর্ট")

    Column(modifier = modifier.fillMaxSize()) {
        // Top Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "ফিরে যান")
                    }
                    ProjectIconAvatar(
                        appName = project.appName,
                        colorHex = project.primaryColorHex,
                        customIconPath = project.customIconPath,
                        size = 42.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = project.appName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ProjectTypeBadge(type = analysis.projectType)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${analysis.totalFiles} ফাইল • ${ZipAnalyzerEngine.formatBytes(analysis.totalBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    ReadinessScoreRing(score = analysis.readinessScore, size = 48.dp, strokeWidth = 4.5.dp)
                    IconButton(
                        onClick = { showDeleteDialog = true },
                        modifier = Modifier.testTag("detail_delete_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "প্রজেক্ট মুছুন")
                    }
                }

                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabTitles.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = { Text(title, maxLines = 1, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("detail_tab_$index")
                        )
                    }
                }
            }
        }

        // Tab Body
        when (selectedTab) {
            0 -> AuditTabContent(
                analysis = analysis,
                lastRepairActions = lastRepairActions,
                onAutoRepair = onAutoRepair,
                onLaunchPreview = onLaunchPreview,
                onGoToExport = { selectedTab = 3 }
            )
            1 -> FilesTabContent(
                files = analysis.files,
                onOpenFile = onOpenFile
            )
            2 -> ConfigTabContent(
                project = project,
                onPickCustomIcon = onPickCustomIcon,
                onSaveConfig = onSaveConfig
            )
            3 -> ExportTabContent(
                project = project,
                analysis = analysis,
                onLaunchPreview = onLaunchPreview,
                onExportAndroidStudioZip = onExportAndroidStudioZip,
                onExportRepairedWebZip = onExportRepairedWebZip,
                onShareAndroidZip = onShareAndroidZip
            )
        }
    }

    // File Preview Dialog
    if (previewFileEntry != null) {
        val root = ZipAnalyzerEngine.resolveProjectRoot(File(project.extractedDirPath), analysis.rootSubPath)
        val fileObj = File(root, previewFileEntry.relativePath)
        val isImage = previewFileEntry.extension in listOf("png", "jpg", "jpeg", "webp", "gif")

        AlertDialog(
            onDismissRequest = onDismissFilePreview,
            title = {
                Column {
                    Text(previewFileEntry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${previewFileEntry.relativePath} • ${ZipAnalyzerEngine.formatBytes(previewFileEntry.sizeBytes)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                if (isImage && fileObj.exists()) {
                    AsyncImage(
                        model = fileObj,
                        contentDescription = previewFileEntry.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        Text(
                            text = previewFileContent ?: "লোড হচ্ছে...",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissFilePreview) { Text("বন্ধ করুন") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("প্রজেক্ট মুছে ফেলবেন?") },
            text = { Text("'${project.appName}' ডিভাইস থেকে স্থায়ীভাবে মুছে যাবে।") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteProject()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("মুছুন") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("বাতিল") }
            }
        )
    }
}

@Composable
private fun AuditTabContent(
    analysis: ZipAnalysisResult,
    lastRepairActions: List<String>,
    onAutoRepair: () -> Unit,
    onLaunchPreview: () -> Unit,
    onGoToExport: () -> Unit
) {
    val missingRequired = analysis.auditItems.filter { !it.isPresent && it.severity == AuditSeverity.REQUIRED }
    val missingRecommended = analysis.auditItems.filter { !it.isPresent && it.severity != AuditSeverity.REQUIRED }
    val presentItems = analysis.auditItems.filter { it.isPresent }
    val canAnyAutoFix = analysis.auditItems.any { !it.isPresent && it.canAutoFix }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Readiness Summary Hero Card
        item {
            val summaryColor = when {
                analysis.readinessScore >= 85 -> StatusReadyGreen
                analysis.readinessScore >= 55 -> StatusWarnAmber
                else -> StatusMissingRed
            }
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = summaryColor.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, summaryColor.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ReadinessScoreRing(score = analysis.readinessScore, size = 68.dp, strokeWidth = 6.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    analysis.missingRequiredCount == 0 && analysis.missingRecommendedCount == 0 -> "চমৎকার! সব ম্যাটেরিয়াল প্রস্তুত"
                                    analysis.missingRequiredCount == 0 -> "রান ও এক্সপোর্টের জন্য প্রস্তুত!"
                                    else -> "${analysis.missingRequiredCount} টি জরুরি ফাইল অনুপস্থিত!"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "শনাক্তকৃত ধরন: ${analysis.projectType.titleBn}" +
                                    (if (analysis.entryPointPath != null) "\nএন্ট্রি: ${analysis.entryPointPath}" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (canAnyAutoFix) {
                            Button(
                                onClick = onAutoRepair,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auto_repair_button")
                            ) {
                                Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("অটো-ফিক্স করুন")
                            }
                        }
                        if (analysis.projectType.canRunLivePreview) {
                            OutlinedButton(
                                onClick = onLaunchPreview,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("audit_live_preview_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("লাইভ রান")
                            }
                        } else {
                            OutlinedButton(
                                onClick = onGoToExport,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("এক্সপোর্ট অপশন")
                            }
                        }
                    }
                }
            }
        }

        // Last repair actions feedback
        if (lastRepairActions.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "অটো-ফিক্সে যা যা তৈরি/মেরামত হয়েছে:",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        lastRepairActions.forEach { act ->
                            Text(
                                text = "✓ $act",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Broken HTML local references card
        if (analysis.brokenReferences.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "HTML-এ উল্লেখ আছে কিন্তু ZIP-এ অনুপস্থিত (${analysis.brokenReferences.size}):",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        analysis.brokenReferences.forEach { ref ->
                            Text(
                                text = "• $ref",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        if (missingRequired.isNotEmpty()) {
            item {
                Text(
                    text = "অনুপস্থিত জরুরি ম্যাটেরিয়াল (${missingRequired.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusMissingRed
                )
            }
            items(missingRequired, key = { it.id }) { AuditItemCard(it) }
        }

        if (missingRecommended.isNotEmpty()) {
            item {
                Text(
                    text = "সুপারিশকৃত / ঐচ্ছিক অনুপস্থিত (${missingRecommended.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusWarnAmber
                )
            }
            items(missingRecommended, key = { it.id }) { AuditItemCard(it) }
        }

        if (presentItems.isNotEmpty()) {
            item {
                Text(
                    text = "ZIP-এ উপস্থিত ও সঠিক (${presentItems.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusReadyGreen
                )
            }
            items(presentItems, key = { it.id }) { AuditItemCard(it) }
        }
    }
}

@Composable
private fun AuditItemCard(item: AuditItem) {
    val (icon, tint) = when {
        item.isPresent -> Icons.Rounded.CheckCircle to StatusReadyGreen
        item.severity == AuditSeverity.REQUIRED -> Icons.Rounded.ErrorOutline to StatusMissingRed
        item.severity == AuditSeverity.RECOMMENDED -> Icons.Rounded.WarningAmber to StatusWarnAmber
        else -> Icons.Rounded.WarningAmber to StatusInfoBlue
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (!item.isPresent && item.severity == AuditSeverity.REQUIRED) StatusMissingRed.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.titleBn, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = item.foundPath ?: item.targetPath,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = item.detailBn,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!item.isPresent && !item.fixHintBn.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "💡 ${item.fixHintBn}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (!item.isPresent && item.canAutoFix) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "অটো-ফিক্স",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilesTabContent(
    files: List<ProjectFileEntry>,
    onOpenFile: (ProjectFileEntry) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCat by remember { mutableStateOf<FileCategory?>(null) }

    val filtered = remember(files, query, selectedCat) {
        files.filter { f ->
            (query.isBlank() || f.relativePath.contains(query, true)) &&
                (selectedCat == null || f.category == selectedCat)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ফাইলের নাম খুঁজুন...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "মুছুন") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCat == null,
                        onClick = { selectedCat = null },
                        label = { Text("সব (${files.size})") }
                    )
                }
                items(FileCategory.entries) { cat ->
                    val count = files.count { it.category == cat }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedCat == cat,
                            onClick = { selectedCat = if (selectedCat == cat) null else cat },
                            label = { Text("${cat.labelBn} ($count)") }
                        )
                    }
                }
            }
        }

        items(filtered, key = { it.relativePath }) { file ->
            val icon = when (file.category) {
                FileCategory.CODE -> Icons.Outlined.Code
                FileCategory.MEDIA -> Icons.Outlined.Image
                FileCategory.CONFIG -> Icons.Outlined.Settings
                FileCategory.DOC -> Icons.Outlined.Description
                FileCategory.OTHER -> Icons.Outlined.InsertDriveFile
            }
            Card(
                shape = MaterialTheme.shapes.small,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenFile(file) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = file.relativePath,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = ZipAnalyzerEngine.formatBytes(file.sizeBytes),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigTabContent(
    project: ZipProjectEntity,
    onPickCustomIcon: () -> Unit,
    onSaveConfig: (ZipProjectEntity) -> Unit
) {
    var appName by remember(project.id) { mutableStateOf(project.appName) }
    var packageName by remember(project.id) { mutableStateOf(project.packageName) }
    var versionName by remember(project.id) { mutableStateOf(project.versionName) }
    var versionCode by remember(project.id) { mutableStateOf(project.versionCode.toString()) }
    var colorHex by remember(project.id, project.primaryColorHex) { mutableStateOf(project.primaryColorHex) }
    var orientation by remember(project.id) { mutableStateOf(project.orientation) }
    var fullscreen by remember(project.id) { mutableStateOf(project.fullscreen) }
    var enableJs by remember(project.id) { mutableStateOf(project.enableJs) }
    var enableDomStorage by remember(project.id) { mutableStateOf(project.enableDomStorage) }
    var enableZoom by remember(project.id) { mutableStateOf(project.enableZoom) }
    var allowInternet by remember(project.id) { mutableStateOf(project.allowInternet) }

    val packageValid = remember(packageName) {
        Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$").matches(packageName.trim())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Custom Icon Picker Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    ProjectIconAvatar(
                        appName = appName,
                        colorHex = colorHex,
                        customIconPath = project.customIconPath,
                        size = 64.dp
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("অ্যাপ আইকন", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "গ্যালারি থেকে যেকোনো বর্গাকার ছবি দিন (পারমিশন ছাড়াই Photo Picker)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onPickCustomIcon,
                            modifier = Modifier.testTag("pick_custom_icon_button")
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("আইকন পরিবর্তন করুন")
                        }
                    }
                }
            }
        }

        // Metadata Inputs
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("অ্যাপের পরিচিতি", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = appName,
                        onValueChange = { appName = it.take(30) },
                        label = { Text("অ্যাপের নাম (সর্বোচ্চ ৩০ অক্ষর)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("config_app_name_input")
                    )
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it.lowercase() },
                        label = { Text("প্যাকেজ আইডি (applicationId)") },
                        isError = !packageValid,
                        supportingText = {
                            Text(
                                if (packageValid) "সঠিক ফরম্যাট" else "উদাহরণ: com.yourname.myapp (ছোট হাতের অক্ষর ও ডট)"
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("config_package_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = versionName,
                            onValueChange = { versionName = it },
                            label = { Text("Version Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = versionCode,
                            onValueChange = { versionCode = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Version Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("থিম কালার", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(THEME_COLOR_SWATCHES) { hex ->
                            val swatch = parseHexColor(hex)
                            val selected = hex.equals(colorHex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { colorHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .then(
                                            if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                            else Modifier
                                        )
                                )
                            }
                        }
                    }

                    Text("স্ক্রিন ওরিয়েন্টেশন", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ORIENTATION_OPTIONS.forEach { opt ->
                            FilterChip(
                                selected = orientation == opt.key,
                                onClick = { orientation = opt.key },
                                label = { Text(opt.labelBn.substringBefore(" ")) }
                            )
                        }
                    }
                }
            }
        }

        // WebView & Manifest Switches
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("রানটাইম ফিচারসমূহ", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("ফুলস্ক্রিন মোড", "স্ট্যাটাস বার লুকিয়ে পুরো স্ক্রিনে অ্যাপ দেখান", fullscreen) { fullscreen = it }
                    ToggleRow("JavaScript চালু রাখুন", "ইন্টারেক্টিভ ওয়েব অ্যাপের জন্য আবশ্যক", enableJs) { enableJs = it }
                    ToggleRow("DOM / Local Storage", "অ্যাপের ভেতর ডেটা ও নোট সেভ রাখতে সাহায্য করে", enableDomStorage) { enableDomStorage = it }
                    ToggleRow("পিঞ্চ-জুম সাপোর্ট", "ইউজার স্ক্রিন জুম করতে পারবেন", enableZoom) { enableZoom = it }
                    ToggleRow("ইন্টারনেট পারমিশন", "এক্সপোর্ট করা অ্যাপে INTERNET পারমিশন যুক্ত হবে", allowInternet) { allowInternet = it }
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSaveConfig(
                        project.copy(
                            appName = appName.trim().ifBlank { project.appName },
                            packageName = if (packageValid) packageName.trim() else project.packageName,
                            versionName = versionName.trim().ifBlank { "1.0.0" },
                            versionCode = versionCode.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                            primaryColorHex = colorHex,
                            orientation = orientation,
                            fullscreen = fullscreen,
                            enableJs = enableJs,
                            enableDomStorage = enableDomStorage,
                            enableZoom = enableZoom,
                            allowInternet = allowInternet
                        )
                    )
                },
                enabled = packageValid,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_config_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("কনফিগারেশন সংরক্ষণ করুন", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ExportTabContent(
    project: ZipProjectEntity,
    analysis: ZipAnalysisResult,
    onLaunchPreview: () -> Unit,
    onExportAndroidStudioZip: () -> Unit,
    onExportRepairedWebZip: () -> Unit,
    onShareAndroidZip: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Live Sandbox App Runner
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "১. ফোনেই লাইভ অ্যাপ চালিয়ে দেখুন",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (analysis.projectType.canRunLivePreview)
                            "নিরাপদ Android WebView স্যান্ডবক্সে আপনার অ্যাপটি ঠিক আসল অ্যাপের মতোই চালু হবে — ব্যাক বাটন, কনসোল লগ ও মোবাইল ভিউপোর্টসহ।"
                        else
                            "এই প্রজেক্টটি নেটিভ সোর্স কোড (${analysis.projectType.englishName})। তবে ফাইল ও মিসিং চেক দেখতে পারবেন এবং Android Studio দিয়ে APK বিল্ড করতে পারবেন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (analysis.projectType.canRunLivePreview) {
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onLaunchPreview,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("export_launch_preview_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("লাইভ অ্যাপ চালু করুন")
                        }
                    }
                }
            }
        }

        // Export Android Studio Project ZIP
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("২. Android Studio প্রজেক্ট এক্সপোর্ট (.ZIP)", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "আপনার কাস্টম আইকন, প্যাকেজ আইডি (${project.packageName}), থিম কালার ও সব ফাইলসহ একটি সম্পূর্ণ বিল্ড-রেডি Android প্রজেক্ট ZIP তৈরি হবে। সাথে বিনামূল্যে GitHub Actions দিয়ে APK বানানোর workflow-ও (.github/workflows/build-apk.yml) যুক্ত থাকবে!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onExportAndroidStudioZip,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("export_android_zip_button")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Android প্রজেক্ট ZIP সেভ করুন")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onShareAndroidZip,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_android_zip_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("শেয়ার করুন")
                        }
                        OutlinedButton(
                            onClick = onExportRepairedWebZip,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_web_zip_button")
                        ) {
                            Icon(Icons.Outlined.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ওয়েব ZIP")
                        }
                    }
                }
            }
        }

        // Honest APK Build Steps Guide
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("APK ফাইল তৈরি করার সহজ ২টি ধাপ:", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "• মোবাইল থেকেই (GitHub Actions): এক্সপোর্ট করা ZIP ফাইলটি GitHub রিপোজিটরিতে আপলোড করে 'Actions' ট্যাবে Build Android APK রান করলেই app-debug.apk ডাউনলোড করতে পারবেন!\n\n• কম্পিউটারে (Android Studio): ZIP আনজিপ করে Android Studio-তে খুলুন এবং Build → Build APK(s) ক্লিক করুন।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
