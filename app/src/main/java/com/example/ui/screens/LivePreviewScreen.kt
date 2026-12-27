package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.MimeTypeMap
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ZipProjectEntity
import com.example.engine.ZipAnalyzerEngine
import com.example.model.ZipAnalysisResult
import com.example.ui.components.parseHexColor
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusMissingRed
import com.example.ui.theme.StatusWarnAmber
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.util.Locale

private data class ConsoleLogEntry(
    val level: ConsoleMessage.MessageLevel,
    val message: String,
    val source: String
)

private enum class PreviewViewport(val labelBn: String) {
    FULL("ফুল"),
    MOBILE("ফোন"),
    DESKTOP("বড়")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LivePreviewScreen(
    project: ZipProjectEntity,
    analysis: ZipAnalysisResult,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val projectRoot = remember(project.extractedDirPath, analysis.rootSubPath) {
        ZipAnalyzerEngine.resolveProjectRoot(File(project.extractedDirPath), analysis.rootSubPath)
    }
    val entryPath = remember(analysis.entryPointPath, projectRoot) {
        val candidate = analysis.entryPointPath
        when {
            File(projectRoot, "index.html").exists() -> "index.html"
            !candidate.isNullOrBlank() && File(projectRoot, candidate).exists() -> candidate
            else -> "index.html"
        }
    }
    val virtualHost = "https://appassets.androidplatform.net"
    val startUrl = "$virtualHost/$entryPath"

    val consoleLogs = remember { mutableStateListOf<ConsoleLogEntry>() }
    var showConsole by remember { mutableStateOf(false) }
    var viewport by remember { mutableStateOf(PreviewViewport.FULL) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val errorCount = consoleLogs.count { it.level == ConsoleMessage.MessageLevel.ERROR }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onExit()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0E1614))
    ) {
        // Branded App Top Bar
        Surface(
            color = parseHexColor(project.primaryColorHex),
            contentColor = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                IconButton(onClick = onExit, modifier = Modifier.testTag("preview_exit_button")) {
                    Icon(Icons.Rounded.Close, contentDescription = "প্রিভিউ বন্ধ করুন", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.appName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "লাইভ স্যান্ডবক্স • $entryPath",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = { showConsole = !showConsole },
                    modifier = Modifier.testTag("preview_console_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (errorCount > 0) {
                                Badge(containerColor = StatusMissingRed) {
                                    Text("$errorCount", color = Color.White)
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = "কনসোল লগ", tint = Color.White)
                    }
                }
            }
        }

        // Sandboxed WebView container
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val widthModifier = when (viewport) {
                PreviewViewport.FULL -> Modifier.fillMaxSize()
                PreviewViewport.MOBILE -> Modifier
                    .widthIn(max = 390.dp)
                    .fillMaxSize()
                PreviewViewport.DESKTOP -> Modifier
                    .fillMaxSize()
            }

            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewRef = this
                        settings.apply {
                            javaScriptEnabled = project.enableJs
                            domStorageEnabled = project.enableDomStorage
                            builtInZoomControls = project.enableZoom
                            displayZoomControls = false
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(cm: ConsoleMessage): Boolean {
                                consoleLogs.add(
                                    0,
                                    ConsoleLogEntry(
                                        level = cm.messageLevel(),
                                        message = cm.message(),
                                        source = "${cm.sourceId().substringAfterLast('/')}:${cm.lineNumber()}"
                                    )
                                )
                                if (consoleLogs.size > 120) consoleLogs.removeAt(consoleLogs.lastIndex)
                                return true
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                val url = request.url
                                return if (url.host == "appassets.androidplatform.net") {
                                    serveLocalSandboxedFile(projectRoot, url)
                                } else null
                            }
                        }
                        loadUrl(startUrl)
                    }
                },
                modifier = widthModifier
            )
        }

        // Collapsible JS Console Log Drawer
        AnimatedVisibility(visible = showConsole) {
            Surface(
                color = Color(0xFF0A100E),
                contentColor = Color(0xFFD6ECE3),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF13201C))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "কনসোল লগ (${consoleLogs.size})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = { consoleLogs.clear() }) {
                            Text("ক্লিয়ার", color = Color(0xFF34C78D))
                        }
                    }
                    if (consoleLogs.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "কোনো কনসোল লগ বা ত্রুটি নেই।",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8AA399)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(consoleLogs) { log ->
                                val color = when (log.level) {
                                    ConsoleMessage.MessageLevel.ERROR -> StatusMissingRed
                                    ConsoleMessage.MessageLevel.WARNING -> StatusWarnAmber
                                    else -> Color(0xFFB7DDD0)
                                }
                                Text(
                                    text = "[${log.source}] ${log.message}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = color
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Studio Control Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                IconButton(onClick = { webViewRef?.goBack() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পেছনে")
                }
                IconButton(onClick = { webViewRef?.goForward() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "সামনে")
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "রিলোড")
                }
                IconButton(
                    onClick = {
                        viewport = when (viewport) {
                            PreviewViewport.FULL -> PreviewViewport.MOBILE
                            PreviewViewport.MOBILE -> PreviewViewport.DESKTOP
                            PreviewViewport.DESKTOP -> PreviewViewport.FULL
                        }
                    }
                ) {
                    Icon(
                        if (viewport == PreviewViewport.MOBILE) Icons.Rounded.PhoneAndroid else Icons.Rounded.Laptop,
                        contentDescription = "ভিউপোর্ট পরিবর্তন"
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = viewport.labelBn,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun serveLocalSandboxedFile(projectRoot: File, uri: Uri): WebResourceResponse {
    val relPath = uri.path?.removePrefix("/")?.ifBlank { "index.html" } ?: "index.html"
    val target = File(projectRoot, relPath)
    val canonicalRoot = runCatching { projectRoot.canonicalPath }.getOrDefault("")
    val canonicalTarget = runCatching { target.canonicalPath }.getOrDefault("")

    if (!canonicalTarget.startsWith(canonicalRoot + File.separator) || !target.exists() || !target.isFile) {
        val msg = "404 Not Found: $relPath"
        return WebResourceResponse(
            "text/plain",
            "UTF-8",
            404,
            "Not Found",
            emptyMap(),
            ByteArrayInputStream(msg.toByteArray(Charsets.UTF_8))
        )
    }

    val mimeType = guessMimeType(target.extension)
    return WebResourceResponse(
        mimeType,
        if (mimeType.startsWith("text/") || mimeType.contains("javascript") || mimeType.contains("json") || mimeType.contains("svg")) "UTF-8" else null,
        200,
        "OK",
        mapOf("Cache-Control" to "no-store"),
        FileInputStream(target)
    )
}

private fun guessMimeType(ext: String): String {
    return when (ext.lowercase(Locale.ROOT)) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs" -> "application/javascript"
        "json", "webmanifest" -> "application/json"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "ico" -> "image/x-icon"
        "woff2" -> "font/woff2"
        "woff" -> "font/woff"
        "ttf" -> "font/ttf"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        "txt", "md" -> "text/plain"
        else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase(Locale.ROOT))
            ?: "application/octet-stream"
    }
}
