package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemeMode
import com.example.ui.AppScreen
import com.example.ui.MainTab
import com.example.ui.ZipForgeViewModel
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.LivePreviewScreen
import com.example.ui.screens.ProjectDetailScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.ZipForgeTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: ZipForgeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            ZipForgeTheme(darkTheme = darkTheme) {
                ZipForgeRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ZipForgeRoot(viewModel: ZipForgeViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission SAF ZIP Picker
    val zipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importZip(uri)
        }
    }

    // Zero-permission Photo Picker for Custom App Icon
    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.pickCustomIcon(uri)
        }
    }

    // Zero-permission SAF exporters
    val exportAndroidZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportAndroidStudioZip(uri)
    }

    val exportWebZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportRepairedWebZip(uri)
    }

    // Observe Snackbar messages
    LaunchedEffect(uiState.snackMessage) {
        val msg = uiState.snackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackMessage()
        }
    }

    // Observe Share Intents
    LaunchedEffect(uiState.pendingShareIntent) {
        val shareIntent = uiState.pendingShareIntent
        if (shareIntent != null) {
            runCatching {
                context.startActivity(Intent.createChooser(shareIntent, "ZIP প্রজেক্ট শেয়ার করুন"))
            }
            viewModel.consumeShareIntent()
        }
    }

    val launchZipPicker = {
        zipPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
    }

    val showBottomChrome = uiState.currentScreen == AppScreen.Home

    // Handle back navigation on non-Studio tabs
    BackHandler(enabled = uiState.currentScreen == AppScreen.Home && uiState.currentTab != MainTab.STUDIO) {
        viewModel.navigateBack()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp && showBottomChrome

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomChrome && !useNavRail) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.labelBn
                                    )
                                },
                                label = { Text(tab.labelBn, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase(Locale.ROOT)}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        Spacer(Modifier.height(12.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = uiState.currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.labelBn
                                    )
                                },
                                label = { Text(tab.labelBn) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentModifier = if (uiState.currentScreen is AppScreen.LivePreview) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp)
                    }

                    when (uiState.currentScreen) {
                        AppScreen.Home -> {
                            when (uiState.currentTab) {
                                MainTab.STUDIO -> StudioHomeScreen(
                                    projects = projects,
                                    onPickZip = launchZipPicker,
                                    onLoadReadySample = { viewModel.loadSampleZip(incomplete = false) },
                                    onLoadIncompleteSample = { viewModel.loadSampleZip(incomplete = true) },
                                    onOpenGuide = { viewModel.selectTab(MainTab.GUIDE) },
                                    onOpenAllProjects = { viewModel.selectTab(MainTab.PROJECTS) },
                                    onOpenProject = { viewModel.openProject(it) },
                                    onPlayProject = { viewModel.launchLivePreview(it) },
                                    onDeleteProject = { viewModel.deleteProject(it) },
                                    modifier = contentModifier
                                )
                                MainTab.PROJECTS -> ProjectsScreen(
                                    projects = projects,
                                    searchQuery = uiState.searchQuery,
                                    filterKey = uiState.projectFilterKey,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onFilterChange = viewModel::updateProjectFilter,
                                    onPickZip = launchZipPicker,
                                    onOpenProject = { viewModel.openProject(it) },
                                    onPlayProject = { viewModel.launchLivePreview(it) },
                                    onDeleteProject = { viewModel.deleteProject(it) },
                                    modifier = contentModifier
                                )
                                MainTab.GUIDE -> GuideScreen(
                                    onPickZip = launchZipPicker,
                                    modifier = contentModifier
                                )
                                MainTab.SETTINGS -> SettingsScreen(
                                    settings = settings,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetPackagePrefix = viewModel::setDefaultPackagePrefix,
                                    onSetDefaultOrientation = viewModel::setDefaultOrientation,
                                    onClearCache = viewModel::clearCache,
                                    modifier = contentModifier
                                )
                            }
                        }

                        is AppScreen.ProjectDetail -> {
                            val proj = uiState.activeProject
                            val analysis = uiState.activeAnalysis
                            if (proj != null && analysis != null) {
                                ProjectDetailScreen(
                                    project = proj,
                                    analysis = analysis,
                                    lastRepairActions = uiState.lastRepairActions,
                                    previewFileEntry = uiState.previewFileEntry,
                                    previewFileContent = uiState.previewFileContent,
                                    onBack = { viewModel.navigateBack() },
                                    onAutoRepair = { viewModel.runAutoRepair() },
                                    onLaunchPreview = { viewModel.launchLivePreview(proj) },
                                    onPickCustomIcon = {
                                        iconPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onSaveConfig = { viewModel.saveProjectConfig(it) },
                                    onOpenFile = { viewModel.openFilePreview(it) },
                                    onDismissFilePreview = { viewModel.dismissFilePreview() },
                                    onExportAndroidStudioZip = {
                                        val slug = proj.appName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "zipforge_app" }
                                        exportAndroidZipLauncher.launch("${slug}_android_studio.zip")
                                    },
                                    onExportRepairedWebZip = {
                                        val slug = proj.appName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "webapp" }
                                        exportWebZipLauncher.launch("${slug}_repaired_web.zip")
                                    },
                                    onShareAndroidZip = { viewModel.shareAndroidStudioZip() },
                                    onDeleteProject = { viewModel.deleteProject(proj) },
                                    modifier = contentModifier
                                )
                            }
                        }

                        is AppScreen.LivePreview -> {
                            val proj = uiState.activeProject
                            val analysis = uiState.activeAnalysis
                            if (proj != null && analysis != null) {
                                LivePreviewScreen(
                                    project = proj,
                                    analysis = analysis,
                                    onExit = { viewModel.navigateBack() },
                                    modifier = contentModifier
                                )
                            }
                        }
                    }
                }
            }
        }

        // Non-blocking translucent progress overlay during ZIP extraction / export
        if (uiState.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = uiState.busyMessage.ifBlank { "প্রসেস হচ্ছে..." },
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.STUDIO -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MainTab.PROJECTS -> if (selected) Icons.Rounded.FolderZip else Icons.Outlined.FolderZip
    MainTab.GUIDE -> if (selected) Icons.Rounded.MenuBook else Icons.Outlined.MenuBook
    MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
