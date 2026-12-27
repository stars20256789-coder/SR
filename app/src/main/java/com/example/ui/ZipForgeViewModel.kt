package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ProjectRepository
import com.example.data.SettingsRepository
import com.example.data.ThemeMode
import com.example.data.UserSettings
import com.example.data.ZipForgeDatabase
import com.example.data.ZipProjectEntity
import com.example.engine.ZipAnalyzerEngine
import com.example.model.ProjectFileEntry
import com.example.model.ZipAnalysisResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab(val labelBn: String) {
    STUDIO("স্টুডিও"),
    PROJECTS("প্রজেক্ট"),
    GUIDE("গাইড"),
    SETTINGS("সেটিংস")
}

sealed interface AppScreen {
    data object Home : AppScreen
    data class ProjectDetail(val projectId: String) : AppScreen
    data class LivePreview(val projectId: String) : AppScreen
}

data class ZipForgeUiState(
    val currentTab: MainTab = MainTab.STUDIO,
    val currentScreen: AppScreen = AppScreen.Home,
    val activeProject: ZipProjectEntity? = null,
    val activeAnalysis: ZipAnalysisResult? = null,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val snackMessage: String? = null,
    val lastRepairActions: List<String> = emptyList(),
    val previewFileEntry: ProjectFileEntry? = null,
    val previewFileContent: String? = null,
    val pendingShareIntent: Intent? = null,
    val searchQuery: String = "",
    val projectFilterKey: String = "ALL"
)

class ZipForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ZipForgeDatabase.getInstance(application)
    private val projectRepo = ProjectRepository(application, database.zipProjectDao())
    private val settingsRepo = SettingsRepository(application)

    val projects: StateFlow<List<ZipProjectEntity>> = projectRepo.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    private val _uiState = MutableStateFlow(ZipForgeUiState())
    val uiState: StateFlow<ZipForgeUiState> = _uiState.asStateFlow()

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab, currentScreen = AppScreen.Home) }
    }

    fun navigateBack(): Boolean {
        return when (_uiState.value.currentScreen) {
            is AppScreen.LivePreview -> {
                val id = (_uiState.value.currentScreen as AppScreen.LivePreview).projectId
                _uiState.update { it.copy(currentScreen = AppScreen.ProjectDetail(id)) }
                true
            }
            is AppScreen.ProjectDetail -> {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.Home,
                        previewFileEntry = null,
                        previewFileContent = null,
                        lastRepairActions = emptyList()
                    )
                }
                true
            }
            AppScreen.Home -> {
                if (_uiState.value.currentTab != MainTab.STUDIO) {
                    _uiState.update { it.copy(currentTab = MainTab.STUDIO) }
                    true
                } else false
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateProjectFilter(filterKey: String) {
        _uiState.update { it.copy(projectFilterKey = filterKey) }
    }

    fun importZip(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "ZIP ফাইল বিশ্লেষণ করা হচ্ছে...") }
            val prefs = settings.value
            val result = projectRepo.importZipUri(uri, prefs.defaultPackagePrefix, prefs.defaultOrientation)
            result.onSuccess { (entity, analysis) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeProject = entity,
                        activeAnalysis = analysis,
                        currentScreen = AppScreen.ProjectDetail(entity.id),
                        lastRepairActions = emptyList(),
                        snackMessage = "${entity.sourceFileName} সফলভাবে বিশ্লেষণ সম্পন্ন!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snackMessage = "ZIP খোলা যায়নি: ${err.localizedMessage ?: "অজানা ত্রুটি"}"
                    )
                }
            }
        }
    }

    fun loadSampleZip(incomplete: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    busyMessage = if (incomplete) "মিসিং-চেক নমুনা তৈরি হচ্ছে..." else "রেডি ওয়েব অ্যাপ নমুনা তৈরি হচ্ছে..."
                )
            }
            val prefs = settings.value
            val result = projectRepo.importSampleZip(incomplete, prefs.defaultPackagePrefix, prefs.defaultOrientation)
            result.onSuccess { (entity, analysis) ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        activeProject = entity,
                        activeAnalysis = analysis,
                        currentScreen = AppScreen.ProjectDetail(entity.id),
                        lastRepairActions = emptyList(),
                        snackMessage = if (incomplete) "অসম্পূর্ণ নমুনা লোড হয়েছে — মিসিং ফাইলগুলো দেখুন!" else "নমুনা ওয়েব অ্যাপ প্রস্তুত — লাইভ প্রিভিউ চালান!"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, snackMessage = "নমুনা তৈরি ব্যর্থ: ${err.localizedMessage}")
                }
            }
        }
    }

    fun openProject(entity: ZipProjectEntity) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "প্রজেক্ট চেক করা হচ্ছে...") }
            val analysis = projectRepo.analyzeProject(entity)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeProject = entity,
                    activeAnalysis = analysis,
                    currentScreen = AppScreen.ProjectDetail(entity.id),
                    lastRepairActions = emptyList(),
                    previewFileEntry = null,
                    previewFileContent = null
                )
            }
        }
    }

    fun launchLivePreview(entity: ZipProjectEntity) {
        viewModelScope.launch {
            if (_uiState.value.activeProject?.id != entity.id || _uiState.value.activeAnalysis == null) {
                val analysis = projectRepo.analyzeProject(entity)
                _uiState.update {
                    it.copy(
                        activeProject = entity,
                        activeAnalysis = analysis,
                        currentScreen = AppScreen.LivePreview(entity.id)
                    )
                }
            } else {
                _uiState.update { it.copy(currentScreen = AppScreen.LivePreview(entity.id)) }
            }
        }
    }

    fun runAutoRepair() {
        val project = _uiState.value.activeProject ?: return
        val analysis = _uiState.value.activeAnalysis ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "অনুপস্থিত ফাইল তৈরি ও মেরামত হচ্ছে...") }
            val (updatedEntity, pair) = projectRepo.repairProject(project, analysis)
            val (updatedAnalysis, actions) = pair
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeProject = updatedEntity,
                    activeAnalysis = updatedAnalysis,
                    lastRepairActions = actions,
                    snackMessage = "অটো-ফিক্স সম্পন্ন! রেডিনেস স্কোর: ${updatedAnalysis.readinessScore}%"
                )
            }
        }
    }

    fun saveProjectConfig(updated: ZipProjectEntity) {
        viewModelScope.launch {
            projectRepo.updateProjectConfig(updated)
            _uiState.update {
                it.copy(
                    activeProject = updated,
                    snackMessage = "অ্যাপ কনফিগারেশন সংরক্ষণ করা হয়েছে"
                )
            }
        }
    }

    fun pickCustomIcon(uri: Uri) {
        val project = _uiState.value.activeProject ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "কাস্টম আইকন সেট হচ্ছে...") }
            val updated = projectRepo.setCustomIcon(project, uri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    activeProject = updated ?: project,
                    snackMessage = if (updated != null) "কাস্টম অ্যাপ আইকন যুক্ত হয়েছে!" else "ছবিটি পড়া যায়নি।"
                )
            }
        }
    }

    fun openFilePreview(entry: ProjectFileEntry) {
        val project = _uiState.value.activeProject ?: return
        val analysis = _uiState.value.activeAnalysis ?: return
        viewModelScope.launch {
            val content = if (entry.extension in listOf("png", "jpg", "jpeg", "webp", "gif")) {
                null
            } else {
                projectRepo.readFileContent(project, analysis.rootSubPath, entry.relativePath)
                    ?: "এই ফাইলটি টেক্সট হিসেবে প্রদর্শন করা সম্ভব নয়।"
            }
            _uiState.update { it.copy(previewFileEntry = entry, previewFileContent = content) }
        }
    }

    fun dismissFilePreview() {
        _uiState.update { it.copy(previewFileEntry = null, previewFileContent = null) }
    }

    fun exportAndroidStudioZip(targetUri: Uri) {
        val project = _uiState.value.activeProject ?: return
        val analysis = _uiState.value.activeAnalysis ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Android Studio প্রজেক্ট ZIP তৈরি হচ্ছে...") }
            val res = projectRepo.exportAndroidStudioZipToUri(project, analysis.rootSubPath, targetUri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    snackMessage = res.fold(
                        onSuccess = { "পূর্ণাঙ্গ Android Studio ZIP সফলভাবে এক্সপোর্ট হয়েছে!" },
                        onFailure = { "এক্সপোর্ট ব্যর্থ: ${it.localizedMessage}" }
                    )
                )
            }
        }
    }

    fun exportRepairedWebZip(targetUri: Uri) {
        val project = _uiState.value.activeProject ?: return
        val analysis = _uiState.value.activeAnalysis ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "রিপেয়ার্ড ওয়েব ZIP তৈরি হচ্ছে...") }
            val res = projectRepo.exportRepairedWebZipToUri(project, analysis.rootSubPath, targetUri)
            _uiState.update {
                it.copy(
                    isBusy = false,
                    snackMessage = res.fold(
                        onSuccess = { "ওয়েব ZIP সফলভাবে সংরক্ষিত হয়েছে!" },
                        onFailure = { "এক্সপোর্ট ব্যর্থ: ${it.localizedMessage}" }
                    )
                )
            }
        }
    }

    fun shareAndroidStudioZip() {
        val project = _uiState.value.activeProject ?: return
        val analysis = _uiState.value.activeAnalysis ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "শেয়ার করার জন্য ZIP প্যাক করা হচ্ছে...") }
            val res = projectRepo.createShareIntentForAndroidZip(project, analysis.rootSubPath)
            res.onSuccess { intent ->
                _uiState.update { it.copy(isBusy = false, pendingShareIntent = intent) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, snackMessage = "শেয়ার ব্যর্থ: ${err.localizedMessage}") }
            }
        }
    }

    fun consumeShareIntent() {
        _uiState.update { it.copy(pendingShareIntent = null) }
    }

    fun deleteProject(entity: ZipProjectEntity) {
        viewModelScope.launch {
            projectRepo.deleteProject(entity)
            _uiState.update { state ->
                val isViewingDeleted = state.activeProject?.id == entity.id
                state.copy(
                    activeProject = if (isViewingDeleted) null else state.activeProject,
                    activeAnalysis = if (isViewingDeleted) null else state.activeAnalysis,
                    currentScreen = if (isViewingDeleted) AppScreen.Home else state.currentScreen,
                    snackMessage = "${entity.appName} মুছে ফেলা হয়েছে"
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setDefaultPackagePrefix(prefix: String) {
        viewModelScope.launch { settingsRepo.setDefaultPackagePrefix(prefix) }
    }

    fun setDefaultOrientation(orientation: String) {
        viewModelScope.launch { settingsRepo.setDefaultOrientation(orientation) }
    }

    fun clearCache() {
        viewModelScope.launch {
            val freed = projectRepo.clearExportCache()
            _uiState.update {
                it.copy(snackMessage = "ক্যাশে পরিষ্কার হয়েছে (${ZipAnalyzerEngine.formatBytes(freed)} মুক্ত)")
            }
        }
    }

    fun consumeSnackMessage() {
        _uiState.update { it.copy(snackMessage = null) }
    }
}
