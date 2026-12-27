package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.example.model.ZipAnalysisResult
import com.example.model.ZipProjectType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportProjectConfig(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Int,
    val primaryColorHex: String,
    val orientation: String,
    val fullscreen: Boolean,
    val enableJs: Boolean,
    val enableDomStorage: Boolean,
    val enableZoom: Boolean,
    val allowInternet: Boolean,
    val customIconPath: String?
)

object ZipRepairAndExportEngine {

    /**
     * Repairs missing files & HTML meta tags right inside the project directory.
     * Returns a Bengali summary of every action performed.
     */
    fun autoRepairProject(
        projectRoot: File,
        analysis: ZipAnalysisResult,
        appName: String,
        themeColorHex: String
    ): List<String> {
        val actions = mutableListOf<String>()
        projectRoot.mkdirs()

        val indexFile = File(projectRoot, "index.html")
        val existingHtmlFile = if (indexFile.exists()) indexFile
        else analysis.entryPointPath
            ?.takeIf { it.endsWith(".html", true) || it.endsWith(".htm", true) }
            ?.let { File(projectRoot, it) }

        when {
            !indexFile.exists() && existingHtmlFile != null && existingHtmlFile.exists() -> {
                // Copy nested HTML to root or create redirect
                val rel = existingHtmlFile.relativeTo(projectRoot).path.replace('\\', '/')
                indexFile.writeText(
                    """
                    <!DOCTYPE html>
                    <html lang="bn">
                    <head>
                      <meta charset="UTF-8">
                      <meta name="viewport" content="width=device-width, initial-scale=1.0">
                      <meta http-equiv="refresh" content="0; url=./$rel">
                      <title>${escapeHtml(appName)}</title>
                    </head>
                    <body style="font-family:sans-serif;text-align:center;padding:40px;">
                      <p>অ্যাপ লোড হচ্ছে... <a href="./$rel">এখানে ট্যাপ করুন</a></p>
                    </body>
                    </html>
                    """.trimIndent()
                )
                actions.add("রুট index.html তৈরি করে $rel এর সাথে সংযুক্ত করা হয়েছে")
            }

            !indexFile.exists() && (analysis.projectType == ZipProjectType.ASSET_BUNDLE || analysis.projectType == ZipProjectType.UNKNOWN || analysis.projectType == ZipProjectType.SCRIPT_ARCHIVE) -> {
                // Generate a genuinely awesome interactive Gallery / File Browser HTML app from the ZIP's files!
                indexFile.writeText(buildSmartGalleryHtml(appName, themeColorHex, analysis))
                actions.add("সব ফাইল নিয়ে সুন্দর ইন্টারেক্টিভ অ্যাপ UI (index.html) তৈরি হয়েছে")
            }

            !indexFile.exists() -> {
                indexFile.writeText(buildStarterIndexHtml(appName, themeColorHex))
                actions.add("স্টার্টার index.html তৈরি করা হয়েছে")
            }
        }

        // Patch index.html for missing charset, viewport, title
        if (indexFile.exists()) {
            var html = indexFile.readText(Charsets.UTF_8)
            var patched = false
            if (!html.contains("<!doctype", true)) {
                html = "<!DOCTYPE html>\n$html"
                patched = true
            }
            if (!html.contains("charset=", true)) {
                html = injectIntoHead(html, """<meta charset="UTF-8">""")
                actions.add("UTF-8 বাংলা ক্যারেক্টার মেটা ট্যাগ যোগ হয়েছে")
                patched = true
            }
            if (!html.contains("name=\"viewport\"", true) && !html.contains("name='viewport'", true)) {
                html = injectIntoHead(html, """<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0">""")
                actions.add("মোবাইল Viewport মেটা ট্যাগ যোগ হয়েছে")
                patched = true
            }
            if (!Regex("""<title[^>]*>.*?</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).containsMatchIn(html)) {
                html = injectIntoHead(html, "<title>${escapeHtml(appName)}</title>")
                actions.add("HTML <title> ট্যাগ যোগ হয়েছে")
                patched = true
            }
            if (patched) {
                indexFile.writeText(html, Charsets.UTF_8)
            }
        }

        // Create missing local CSS/JS files referenced in HTML
        for (ref in analysis.brokenReferences) {
            val cleanRef = ref.removePrefix("./").removePrefix("/")
            val target = File(projectRoot, cleanRef)
            if (!target.exists() && isSafeChild(projectRoot, target)) {
                when {
                    cleanRef.endsWith(".css", true) -> {
                        target.parentFile?.mkdirs()
                        target.writeText(buildDefaultCss(themeColorHex))
                        actions.add("মিসিং স্টাইলশিট তৈরি হয়েছে: $cleanRef")
                    }
                    cleanRef.endsWith(".js", true) -> {
                        target.parentFile?.mkdirs()
                        target.writeText("// Auto-generated placeholder by ZipForge\nconsole.log('Loaded $cleanRef');\n")
                        actions.add("মিসিং স্ক্রিপ্ট তৈরি হয়েছে: $cleanRef")
                    }
                }
            }
        }

        // Add starter style.css if no CSS exists at all
        val styleFile = File(projectRoot, "style.css")
        if (analysis.files.none { it.extension == "css" } && !styleFile.exists()) {
            styleFile.writeText(buildDefaultCss(themeColorHex))
            actions.add("রেসপন্সিভ style.css তৈরি করা হয়েছে")
        }

        // Add manifest.json if missing
        val manifestFile = File(projectRoot, "manifest.json")
        if (!manifestFile.exists()) {
            manifestFile.writeText(
                """
                {
                  "name": "${escapeJson(appName)}",
                  "short_name": "${escapeJson(appName.take(12))}",
                  "start_url": "./index.html",
                  "display": "standalone",
                  "background_color": "$themeColorHex",
                  "theme_color": "$themeColorHex",
                  "icons": [
                    {
                      "src": "icon.png",
                      "sizes": "512x512",
                      "type": "image/png"
                    }
                  ]
                }
                """.trimIndent()
            )
            actions.add("manifest.json তৈরি করা হয়েছে")
        }

        // Add generated icon.png if missing
        val iconFile = File(projectRoot, "icon.png")
        val hasAnyIcon = analysis.files.any {
            val l = it.name.lowercase(Locale.ROOT)
            (l.contains("icon") || l.contains("favicon") || l.contains("logo")) &&
                it.extension in listOf("png", "jpg", "jpeg", "svg", "ico", "webp")
        }
        if (!hasAnyIcon && !iconFile.exists()) {
            val bitmap = renderGeneratedIconBitmap(appName, themeColorHex, 512, false)
            FileOutputStream(iconFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()
            actions.add("ডিফল্ট 512×512 অ্যাপ আইকন (icon.png) তৈরি করা হয়েছে")
        }

        if (actions.isEmpty()) {
            actions.add("প্রজেক্টে সব প্রয়োজনীয় ম্যাটেরিয়াল ইতোমধ্যেই উপস্থিত আছে!")
        }
        return actions
    }

    /**
     * Copies a user-picked icon image (via zero-permission Photo Picker) into internal app storage.
     */
    fun copyIconFromUri(context: Context, uri: Uri, destFile: File): Boolean {
        return runCatching {
            destFile.parentFile?.mkdirs()
            val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: return false
            val square = cropCenterSquare(decoded, 512)
            FileOutputStream(destFile).use { fos ->
                square.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            if (square !== decoded) decoded.recycle()
            square.recycle()
            true
        }.getOrDefault(false)
    }

    /**
     * Exports a complete, ready-to-build Android Studio WebView Wrapper project ZIP
     * including a GitHub Actions workflow (.github/workflows/build-apk.yml)!
     */
    fun exportAndroidStudioProjectZip(
        projectRoot: File,
        config: ExportProjectConfig,
        outputStream: OutputStream
    ) {
        val safePackage = config.packageName
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9.]"), "")
            .trim('.')
            .ifBlank { "com.zipforge.webapp" }
        val packagePath = safePackage.replace('.', '/')
        val rootFolder = slugify(config.appName).ifBlank { "ZipForgeApp" }

        val baseIcon = loadProjectIconBitmap(config)

        ZipOutputStream(outputStream.buffered()).use { zos ->
            fun addText(path: String, content: String) {
                zos.putNextEntry(ZipEntry("$rootFolder/$path"))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            fun addBytes(path: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry("$rootFolder/$path"))
                zos.write(bytes)
                zos.closeEntry()
            }

            // Root Gradle files
            addText(
                "settings.gradle.kts",
                """
                pluginManagement {
                    repositories {
                        google()
                        mavenCentral()
                        gradlePluginPortal()
                    }
                }
                dependencyResolutionManagement {
                    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
                    repositories {
                        google()
                        mavenCentral()
                    }
                }
                rootProject.name = "${escapeKotlin(config.appName)}"
                include(":app")
                """.trimIndent()
            )

            addText(
                "build.gradle.kts",
                """
                plugins {
                    id("com.android.application") version "8.7.2" apply false
                    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
                }
                """.trimIndent()
            )

            addText(
                "gradle.properties",
                """
                org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
                android.useAndroidX=true
                kotlin.code.style=official
                android.nonTransitiveRClass=true
                """.trimIndent()
            )

            addText(
                "app/build.gradle.kts",
                """
                plugins {
                    id("com.android.application")
                    id("org.jetbrains.kotlin.android")
                }

                android {
                    namespace = "$safePackage"
                    compileSdk = 35

                    defaultConfig {
                        applicationId = "$safePackage"
                        minSdk = 24
                        targetSdk = 35
                        versionCode = ${config.versionCode.coerceAtLeast(1)}
                        versionName = "${escapeKotlin(config.versionName.ifBlank { "1.0" })}"
                    }

                    buildTypes {
                        release {
                            isMinifyEnabled = false
                            proguardFiles(
                                getDefaultProguardFile("proguard-android-optimize.txt"),
                                "proguard-rules.pro"
                            )
                        }
                    }

                    compileOptions {
                        sourceCompatibility = JavaVersion.VERSION_17
                        targetCompatibility = JavaVersion.VERSION_17
                    }
                    kotlinOptions {
                        jvmTarget = "17"
                    }
                }

                dependencies {
                    implementation("androidx.core:core-ktx:1.15.0")
                    implementation("androidx.appcompat:appcompat:1.7.0")
                    implementation("androidx.activity:activity-ktx:1.9.3")
                    implementation("androidx.webkit:webkit:1.12.1")
                    implementation("com.google.android.material:material:1.12.0")
                }
                """.trimIndent()
            )

            addText("app/proguard-rules.pro", "# Add project-specific ProGuard rules here.\n")

            val internetPerm = if (config.allowInternet) """    <uses-permission android:name="android.permission.INTERNET" />""" else ""
            val themeParent = if (config.fullscreen) "Theme.Material3.DayNight.NoActionBar" else "Theme.Material3.DayNight.NoActionBar"
            val fullscreenFlag = if (config.fullscreen) """        <item name="android:windowFullscreen">true</item>""" else ""

            addText(
                "app/src/main/AndroidManifest.xml",
                """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                $internetPerm

                    <application
                        android:allowBackup="true"
                        android:icon="@mipmap/ic_launcher"
                        android:roundIcon="@mipmap/ic_launcher_round"
                        android:label="@string/app_name"
                        android:supportsRtl="true"
                        android:theme="@style/Theme.App"
                        android:usesCleartextTraffic="false">
                        <activity
                            android:name=".MainActivity"
                            android:configChanges="orientation|screenSize|keyboardHidden"
                            android:exported="true"
                            android:screenOrientation="${config.orientation}">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
                """.trimIndent()
            )

            addText(
                "app/src/main/res/values/strings.xml",
                """
                <resources>
                    <string name="app_name">${escapeXml(config.appName)}</string>
                </resources>
                """.trimIndent()
            )

            addText(
                "app/src/main/res/values/colors.xml",
                """
                <resources>
                    <color name="brand_primary">${config.primaryColorHex}</color>
                </resources>
                """.trimIndent()
            )

            addText(
                "app/src/main/res/values/themes.xml",
                """
                <resources>
                    <style name="Theme.App" parent="$themeParent">
                        <item name="colorPrimary">@color/brand_primary</item>
                        <item name="android:statusBarColor">@color/brand_primary</item>
                $fullscreenFlag
                    </style>
                </resources>
                """.trimIndent()
            )

            // MainActivity.kt (secure WebViewAssetLoader wrapper)
            addText(
                "app/src/main/java/$packagePath/MainActivity.kt",
                """
                package $safePackage

                import android.annotation.SuppressLint
                import android.os.Bundle
                import android.webkit.WebResourceRequest
                import android.webkit.WebResourceResponse
                import android.webkit.WebSettings
                import android.webkit.WebView
                import android.webkit.WebViewClient
                import androidx.activity.OnBackPressedCallback
                import androidx.activity.enableEdgeToEdge
                import androidx.appcompat.app.AppCompatActivity
                import androidx.core.view.ViewCompat
                import androidx.core.view.WindowInsetsCompat
                import androidx.webkit.WebViewAssetLoader

                class MainActivity : AppCompatActivity() {

                    private lateinit var webView: WebView

                    @SuppressLint("SetJavaScriptEnabled")
                    override fun onCreate(savedInstanceState: Bundle?) {
                        super.onCreate(savedInstanceState)
                        enableEdgeToEdge()

                        webView = WebView(this)
                        setContentView(webView)

                        ViewCompat.setOnApplyWindowInsetsListener(webView) { v, insets ->
                            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                            insets
                        }

                        val assetLoader = WebViewAssetLoader.Builder()
                            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
                            .build()

                        webView.settings.apply {
                            javaScriptEnabled = ${config.enableJs}
                            domStorageEnabled = ${config.enableDomStorage}
                            builtInZoomControls = ${config.enableZoom}
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }

                        webView.webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                return assetLoader.shouldInterceptRequest(request.url)
                            }
                        }

                        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
                            override fun handleOnBackPressed() {
                                if (webView.canGoBack()) {
                                    webView.goBack()
                                } else {
                                    isEnabled = false
                                    onBackPressedDispatcher.onBackPressed()
                                }
                            }
                        })

                        webView.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
                    }

                    override fun onDestroy() {
                        webView.destroy()
                        super.onDestroy()
                    }
                }
                """.trimIndent()
            )

            // Density PNG launcher icons
            val densities = listOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
            for ((density, size) in densities) {
                val squareBmp = Bitmap.createScaledBitmap(baseIcon, size, size, true)
                val roundBmp = maskCircle(squareBmp)
                addBytes("app/src/main/res/mipmap-$density/ic_launcher.png", bitmapToPng(squareBmp))
                addBytes("app/src/main/res/mipmap-$density/ic_launcher_round.png", bitmapToPng(roundBmp))
                if (squareBmp !== baseIcon) squareBmp.recycle()
                roundBmp.recycle()
            }

            // GitHub Actions APK auto-build workflow!
            addText(
                ".github/workflows/build-apk.yml",
                """
                name: Build Android APK
                on:
                  push:
                    branches: [ main, master ]
                  workflow_dispatch:

                jobs:
                  build:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - uses: actions/setup-java@v4
                        with:
                          distribution: temurin
                          java-version: 17
                      - uses: gradle/actions/setup-gradle@v4
                        with:
                          gradle-version: 8.10.2
                      - name: Build Debug APK
                        run: gradle assembleDebug
                      - name: Upload APK Artifact
                        uses: actions/upload-artifact@v4
                        with:
                          name: ${rootFolder}-debug-apk
                          path: app/build/outputs/apk/debug/app-debug.apk
                """.trimIndent()
            )

            // Build instructions in Bengali + English
            addText(
                "README_BUILD.md",
                """
                # ${config.appName} — Android Studio Project (Generated by ZipForge)

                ## APK তৈরি করার ২টি সহজ উপায়:

                ### উপায় ১: Android Studio (কম্পিউটার)
                1. এই ZIP ফাইলটি আনজিপ (Extract) করুন।
                2. **Android Studio** খুলে `Open` সিলেক্ট করে এই ফোল্ডারটি খুলুন।
                3. Gradle সিঙ্ক শেষ হলে মেনু থেকে **Build → Build Bundle(s) / APK(s) → Build APK(s)** ক্লিক করুন।

                ### উপায় ২: GitHub Actions (মোবাইল থেকেই বিনামূল্যে APK!)
                1. GitHub-এ একটি নতুন রিপোজিটরি তৈরি করে এই ফোল্ডারের সব ফাইল আপলোড করুন।
                2. রিপোজিটরির **Actions** ট্যাবে গিয়ে `Build Android APK` রান করুন।
                3. বিল্ড শেষ হলে **Artifacts** থেকে সরাসরি `app-debug.apk` ডাউনলোড করুন!

                ## কনফিগারেশন:
                - App Name: ${config.appName}
                - Package ID: $safePackage
                - Version: ${config.versionName} (${config.versionCode})
                - Theme Color: ${config.primaryColorHex}
                """.trimIndent()
            )

            // Copy all project files into app/src/main/assets/www/
            if (projectRoot.exists()) {
                projectRoot.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.forEach { file ->
                    val rel = file.relativeTo(projectRoot).path.replace('\\', '/')
                    zos.putNextEntry(ZipEntry("$rootFolder/app/src/main/assets/www/$rel"))
                    file.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
        }
        baseIcon.recycle()
    }

    /**
     * Packs the cleaned/repaired web project directory directly back into a .zip.
     */
    fun exportRepairedWebZip(projectRoot: File, outputStream: OutputStream) {
        ZipOutputStream(outputStream.buffered()).use { zos ->
            projectRoot.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.forEach { file ->
                val rel = file.relativeTo(projectRoot).path.replace('\\', '/')
                zos.putNextEntry(ZipEntry(rel))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    /**
     * Creates a real, ready-to-import sample Web App ZIP in cacheDir so users can test ZipForge in 1 tap.
     */
    fun createSampleZip(context: Context, incomplete: Boolean): File {
        val dir = File(context.cacheDir, "samples").apply { mkdirs() }
        val zipFile = File(dir, if (incomplete) "incomplete_web_sample.zip" else "bangla_notes_webapp.zip")
        ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
            fun put(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            if (incomplete) {
                // Intentionally missing: viewport meta, style.css (referenced!), app.js (referenced!), manifest.json, icon.png!
                put(
                    "index.html",
                    """
                    <html>
                    <head>
                      <title>অসম্পূর্ণ ওয়েব অ্যাপ</title>
                      <link rel="stylesheet" href="style.css">
                    </head>
                    <body>
                      <div class="hero">
                        <h1>স্বাগতম!</h1>
                        <p>এই ZIP ফাইলে viewport, style.css, script.js, manifest.json এবং icon.png অনুপস্থিত।</p>
                        <button onclick="sayHi()">টেস্ট বাটন</button>
                      </div>
                      <script src="script.js"></script>
                    </body>
                    </html>
                    """.trimIndent()
                )
                put("README.txt", "This sample intentionally omits required files to demonstrate ZipForge missing-material detection.")
            } else {
                // Complete, polished interactive Bengali+English task & calculator mini-app!
                put(
                    "index.html",
                    """
                    <!DOCTYPE html>
                    <html lang="bn">
                    <head>
                      <meta charset="UTF-8">
                      <meta name="viewport" content="width=device-width, initial-scale=1.0">
                      <title>নোটস ও হিসাব অ্যাপ</title>
                      <link rel="manifest" href="manifest.json">
                      <link rel="stylesheet" href="style.css">
                    </head>
                    <body>
                      <header class="topbar">
                        <img src="icon.png" alt="Logo" class="logo">
                        <div>
                          <h1>স্মার্ট নোটস ও হিসাব</h1>
                          <p>ZipForge দিয়ে লাইভ চালু হয়েছে</p>
                        </div>
                      </header>
                      <main class="container">
                        <section class="card">
                          <h2>দ্রুত টাস্ক নোট</h2>
                          <div class="input-row">
                            <input id="noteInput" type="text" placeholder="নতুন নোট লিখুন...">
                            <button onclick="addNote()">যোগ</button>
                          </div>
                          <ul id="noteList" class="notes"></ul>
                        </section>
                        <section class="card">
                          <h2>কুইক কাউন্টার</h2>
                          <div class="counter-box">
                            <button class="ghost" onclick="stepCount(-1)">−</button>
                            <span id="countVal">0</span>
                            <button onclick="stepCount(1)">+</button>
                          </div>
                        </section>
                      </main>
                      <script src="app.js"></script>
                    </body>
                    </html>
                    """.trimIndent()
                )
                put("style.css", buildSampleWebCss())
                put("app.js", buildSampleWebJs())
                put(
                    "manifest.json",
                    """
                    {
                      "name": "স্মার্ট নোটস ও হিসাব",
                      "short_name": "স্মার্ট নোটস",
                      "start_url": "./index.html",
                      "display": "standalone",
                      "theme_color": "#0B875B",
                      "background_color": "#F4F7F6"
                    }
                    """.trimIndent()
                )
                val iconBmp = renderGeneratedIconBitmap("নোট", "#0B875B", 256, false)
                zos.putNextEntry(ZipEntry("icon.png"))
                zos.write(bitmapToPng(iconBmp))
                zos.closeEntry()
                iconBmp.recycle()
            }
        }
        return zipFile
    }

    private fun loadProjectIconBitmap(config: ExportProjectConfig): Bitmap {
        val customPath = config.customIconPath
        if (!customPath.isNullOrBlank()) {
            val file = File(customPath)
            if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.let { decoded ->
                    return cropCenterSquare(decoded, 512).also { if (it !== decoded) decoded.recycle() }
                }
            }
        }
        return renderGeneratedIconBitmap(config.appName, config.primaryColorHex, 512, false)
    }

    private fun renderGeneratedIconBitmap(label: String, colorHex: String, size: Int, round: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgColor = runCatching { Color.parseColor(colorHex) }.getOrDefault(Color.parseColor("#0B875B"))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        if (round) canvas.drawOval(rect, paint) else canvas.drawRoundRect(rect, size * 0.22f, size * 0.22f, paint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = size * 0.42f
        }
        val letter = label.trim().take(1).uppercase(Locale.ROOT).ifBlank { "Z" }
        val y = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(letter, size / 2f, y, textPaint)
        return bmp
    }

    private fun cropCenterSquare(src: Bitmap, targetSize: Int): Bitmap {
        val dim = minOf(src.width, src.height)
        val x = (src.width - dim) / 2
        val y = (src.height - dim) / 2
        val cropped = Bitmap.createBitmap(src, x, y, dim, dim)
        val scaled = Bitmap.createScaledBitmap(cropped, targetSize, targetSize, true)
        if (cropped !== src && cropped !== scaled) cropped.recycle()
        return scaled
    }

    private fun maskCircle(src: Bitmap): Bitmap {
        val size = minOf(src.width, src.height)
        val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(src, 0f, 0f, paint)
        return output
    }

    private fun bitmapToPng(bmp: Bitmap): ByteArray {
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
        return out.toByteArray()
    }

    private fun injectIntoHead(html: String, snippet: String): String {
        val headOpen = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(html)
        return if (headOpen != null) {
            html.substring(0, headOpen.range.last + 1) + "\n  " + snippet + html.substring(headOpen.range.last + 1)
        } else {
            val htmlOpen = Regex("<html[^>]*>", RegexOption.IGNORE_CASE).find(html)
            if (htmlOpen != null) {
                html.substring(0, htmlOpen.range.last + 1) + "\n<head>\n  $snippet\n</head>" + html.substring(htmlOpen.range.last + 1)
            } else {
                "<head>\n  $snippet\n</head>\n$html"
            }
        }
    }

    private fun isSafeChild(root: File, candidate: File): Boolean {
        return runCatching {
            candidate.canonicalPath.startsWith(root.canonicalPath + File.separator)
        }.getOrDefault(false)
    }

    private fun buildStarterIndexHtml(appName: String, themeColor: String) = """
        <!DOCTYPE html>
        <html lang="bn">
        <head>
          <meta charset="UTF-8">
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <title>${escapeHtml(appName)}</title>
          <link rel="stylesheet" href="style.css">
          <link rel="manifest" href="manifest.json">
        </head>
        <body>
          <main class="card">
            <div class="badge" style="background:$themeColor;">ZipForge App</div>
            <h1>${escapeHtml(appName)}</h1>
            <p>আপনার ZIP প্রজেক্টটি সফলভাবে প্রস্তুত হয়েছে। এখন চাইলে আপনার HTML/CSS/JS ফাইল যোগ করে কাস্টমাইজ করতে পারেন।</p>
          </main>
        </body>
        </html>
    """.trimIndent()

    private fun buildSmartGalleryHtml(appName: String, themeColor: String, analysis: ZipAnalysisResult): String {
        val images = analysis.files.filter { it.extension in listOf("png", "jpg", "jpeg", "webp", "gif", "svg") }
        val others = analysis.files.filter { it.extension !in listOf("png", "jpg", "jpeg", "webp", "gif", "svg") && it.name != "index.html" }
        val imageCards = images.joinToString("\n") {
            """<figure class="tile"><img src="${escapeHtml(it.relativePath)}" alt="${escapeHtml(it.name)}"><figcaption>${escapeHtml(it.name)}</figcaption></figure>"""
        }
        val otherItems = others.joinToString("\n") {
            """<li><span>${escapeHtml(it.relativePath)}</span><b>${ZipAnalyzerEngine.formatBytes(it.sizeBytes)}</b></li>"""
        }
        return """
            <!DOCTYPE html>
            <html lang="bn">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <title>${escapeHtml(appName)}</title>
              <style>
                * { box-sizing: border-box; }
                body { margin: 0; font-family: system-ui, sans-serif; background: #F4F7F6; color: #10201B; }
                header { background: $themeColor; color: #fff; padding: 20px 16px; }
                header h1 { margin: 0; font-size: 20px; }
                header p { margin: 4px 0 0; opacity: .88; font-size: 13px; }
                main { padding: 14px; }
                .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(140px, 1fr)); gap: 10px; }
                .tile { margin: 0; background: #fff; border-radius: 14px; overflow: hidden; box-shadow: 0 2px 8px rgba(0,0,0,.06); }
                .tile img { width: 100%; height: 120px; object-fit: cover; display: block; }
                .tile figcaption { padding: 8px; font-size: 12px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
                ul { list-style: none; padding: 0; margin: 14px 0 0; background: #fff; border-radius: 14px; overflow: hidden; }
                li { display: flex; justify-content: space-between; padding: 12px 14px; border-bottom: 1px solid #eef2f0; font-size: 13px; gap: 8px; }
                li span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
              </style>
            </head>
            <body>
              <header>
                <h1>${escapeHtml(appName)}</h1>
                <p>মোট ${analysis.totalFiles} টি ফাইল • ZipForge অটো-অ্যাপ</p>
              </header>
              <main>
                ${if (images.isNotEmpty()) "<div class=\"grid\">$imageCards</div>" else ""}
                ${if (others.isNotEmpty()) "<ul>$otherItems</ul>" else ""}
              </main>
            </body>
            </html>
        """.trimIndent()
    }

    private fun buildDefaultCss(themeColor: String) = """
        * { box-sizing: border-box; }
        body {
          margin: 0;
          padding: 20px;
          font-family: system-ui, -apple-system, sans-serif;
          background: #F4F7F6;
          color: #10201B;
        }
        .card, .hero {
          background: #FFFFFF;
          border-radius: 18px;
          padding: 22px;
          max-width: 520px;
          margin: 24px auto;
          box-shadow: 0 8px 24px rgba(11, 59, 43, 0.08);
        }
        .badge {
          display: inline-block;
          color: #fff;
          font-size: 12px;
          font-weight: 600;
          padding: 4px 10px;
          border-radius: 999px;
          margin-bottom: 10px;
        }
        button {
          background: $themeColor;
          color: #fff;
          border: none;
          border-radius: 12px;
          padding: 12px 18px;
          font-size: 15px;
          font-weight: 600;
        }
    """.trimIndent()

    private fun buildSampleWebCss() = """
        * { box-sizing: border-box; }
        body { margin: 0; font-family: system-ui, sans-serif; background: #F4F7F6; color: #10201B; }
        .topbar { display: flex; align-items: center; gap: 12px; background: #0B875B; color: #fff; padding: 18px 16px; }
        .logo { width: 42px; height: 42px; border-radius: 12px; }
        .topbar h1 { margin: 0; font-size: 19px; }
        .topbar p { margin: 2px 0 0; font-size: 12px; opacity: .88; }
        .container { padding: 16px; max-width: 540px; margin: 0 auto; display: grid; gap: 14px; }
        .card { background: #fff; border-radius: 18px; padding: 16px; box-shadow: 0 4px 16px rgba(0,0,0,.06); }
        h2 { margin: 0 0 12px; font-size: 16px; }
        .input-row { display: flex; gap: 8px; }
        input { flex: 1; padding: 11px 12px; border: 1px solid #CDD8D3; border-radius: 12px; font-size: 15px; }
        button { background: #0B875B; color: #fff; border: none; border-radius: 12px; padding: 11px 16px; font-size: 15px; font-weight: 600; }
        button.ghost { background: #D7F5E7; color: #065F40; }
        .notes { list-style: none; padding: 0; margin: 12px 0 0; display: grid; gap: 8px; }
        .notes li { background: #F4F7F6; padding: 10px 12px; border-radius: 10px; display: flex; justify-content: space-between; align-items: center; }
        .notes li button { padding: 4px 10px; font-size: 12px; background: #FDE8E8; color: #C92A2A; }
        .counter-box { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
        #countVal { font-size: 30px; font-weight: 700; color: #0B875B; }
    """.trimIndent()

    private fun buildSampleWebJs() = """
        const notes = JSON.parse(localStorage.getItem('zf_notes') || '["প্রথম ZIP টেস্ট সম্পন্ন", "লাইভ প্রিভিউ কাজ করছে"]');
        let count = Number(localStorage.getItem('zf_count') || 0);
        function render() {
          const list = document.getElementById('noteList');
          list.innerHTML = notes.map(function(n, i) {
            return '<li><span>' + escapeText(n) + '</span><button onclick="removeNote(' + i + ')">মুছুন</button></li>';
          }).join('');
          document.getElementById('countVal').textContent = count;
        }
        function escapeText(t) {
          return String(t).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
        }
        function addNote() {
          const input = document.getElementById('noteInput');
          const val = input.value.trim();
          if (!val) return;
          notes.unshift(val);
          localStorage.setItem('zf_notes', JSON.stringify(notes));
          input.value = '';
          console.log('Added note:', val);
          render();
        }
        function removeNote(i) {
          notes.splice(i, 1);
          localStorage.setItem('zf_notes', JSON.stringify(notes));
          render();
        }
        function stepCount(delta) {
          count += delta;
          localStorage.setItem('zf_count', String(count));
          render();
        }
        render();
    """.trimIndent()

    private fun slugify(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(28)

    private fun escapeHtml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun escapeXml(s: String) = escapeHtml(s).replace("'", "\\'")
    private fun escapeJson(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
    private fun escapeKotlin(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
