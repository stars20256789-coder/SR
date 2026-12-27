package com.example.model

enum class ZipProjectType(
    val titleBn: String,
    val badgeText: String,
    val englishName: String,
    val canRunLivePreview: Boolean
) {
    WEB_APP(
        titleBn = "ওয়েব অ্যাপ (HTML/CSS/JS)",
        badgeText = "WEB",
        englishName = "Web App",
        canRunLivePreview = true
    ),
    ANDROID_PROJECT(
        titleBn = "অ্যান্ড্রয়েড স্টুডিও প্রজেক্ট",
        badgeText = "ANDROID",
        englishName = "Android Studio",
        canRunLivePreview = false
    ),
    FLUTTER_PROJECT(
        titleBn = "ফ্লাটার প্রজেক্ট",
        badgeText = "FLUTTER",
        englishName = "Flutter",
        canRunLivePreview = false
    ),
    REACT_WEB(
        titleBn = "রিঅ্যাক্ট / ভাইট / নোড প্রজেক্ট",
        badgeText = "NODE",
        englishName = "React / Vite",
        canRunLivePreview = true
    ),
    ASSET_BUNDLE(
        titleBn = "অ্যাসেট ও মিডিয়া বান্ডেল",
        badgeText = "ASSETS",
        englishName = "Asset Bundle",
        canRunLivePreview = true
    ),
    SCRIPT_ARCHIVE(
        titleBn = "স্ক্রিপ্ট বা কোড আর্কাইভ",
        badgeText = "CODE",
        englishName = "Script Archive",
        canRunLivePreview = false
    ),
    UNKNOWN(
        titleBn = "অন্যান্য ZIP ফাইল",
        badgeText = "ZIP",
        englishName = "General ZIP",
        canRunLivePreview = false
    )
}

enum class AuditSeverity {
    REQUIRED,
    RECOMMENDED,
    OPTIONAL
}

enum class FileCategory(val labelBn: String) {
    CODE("কোড"),
    MEDIA("মিডিয়া"),
    CONFIG("কনফিগ"),
    DOC("ডকস"),
    OTHER("অন্যান্য")
}

data class AuditItem(
    val id: String,
    val titleBn: String,
    val detailBn: String,
    val targetPath: String,
    val severity: AuditSeverity,
    val isPresent: Boolean,
    val canAutoFix: Boolean = false,
    val foundPath: String? = null,
    val fixHintBn: String? = null
)

data class ProjectFileEntry(
    val relativePath: String,
    val name: String,
    val sizeBytes: Long,
    val extension: String,
    val category: FileCategory
)

data class ZipAnalysisResult(
    val projectType: ZipProjectType,
    val readinessScore: Int,
    val entryPointPath: String?,
    val rootSubPath: String,
    val totalFiles: Int,
    val totalBytes: Long,
    val detectedAppTitle: String?,
    val missingRequiredCount: Int,
    val missingRecommendedCount: Int,
    val brokenReferences: List<String>,
    val auditItems: List<AuditItem>,
    val files: List<ProjectFileEntry>
)

data class AppOrientationOption(
    val key: String,
    val labelBn: String,
    val manifestValue: String
)

val ORIENTATION_OPTIONS = listOf(
    AppOrientationOption("portrait", "পোর্ট্রেট (খাড়া)", "portrait"),
    AppOrientationOption("landscape", "ল্যান্ডস্কেপ (আড়াআড়ি)", "landscape"),
    AppOrientationOption("unspecified", "অটো / সব দিক", "unspecified")
)

val THEME_COLOR_SWATCHES = listOf(
    "#0B875B",
    "#2F54EB",
    "#0F766E",
    "#7C3AED",
    "#D97706",
    "#C92A2A",
    "#1D4ED8",
    "#111827"
)

data class GuideRequirement(
    val path: String,
    val descriptionBn: String,
    val severity: AuditSeverity
)

data class ZipTypeGuide(
    val id: String,
    val type: ZipProjectType,
    val summaryBn: String,
    val treePreview: String,
    val requirements: List<GuideRequirement>,
    val tipsBn: List<String>
)
