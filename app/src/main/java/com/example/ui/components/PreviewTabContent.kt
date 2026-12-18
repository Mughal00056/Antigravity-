package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.domain.model.EditorTab
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdePalette
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLConnection

private data class WebConsoleEntry(
    val level: String,
    val message: String,
    val sourceLine: Int
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewTabContent(
    projectRootPath: String?,
    activeEditorTab: EditorTab?,
    openTabs: List<EditorTab>,
    refreshToken: Int,
    liveReloadEnabled: Boolean
) {
    val palette = LocalIdePalette.current
    val rootDir = projectRootPath?.let { File(it) }
    val htmlFile = rootDir?.let { File(it, "index.html").takeIf { f -> f.exists() } }
    var isMobileViewport by remember { mutableStateOf(true) }
    var showConsole by remember { mutableStateOf(false) }
    var manualReloadNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val consoleLogs = remember { mutableStateListOf<WebConsoleEntry>() }

    when {
        htmlFile != null && rootDir != null -> {
            val liveTabsSignature = if (liveReloadEnabled) {
                openTabs.joinToString("|") { "${it.relativePath}:${it.content.hashCode()}" }
            } else {
                ""
            }
            val effectiveToken = "$refreshToken-$manualReloadNonce-${htmlFile.lastModified()}-${liveTabsSignature.hashCode()}"

            Column(modifier = Modifier.fillMaxSize().background(palette.editorBackground)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .border(0.5.dp, palette.border)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { webViewRef?.takeIf { it.canGoBack() }?.goBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Preview Back", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { webViewRef?.takeIf { it.canGoForward() }?.goForward() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Preview Forward", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { manualReloadNonce++ }, modifier = Modifier.testTag("preview_refresh_btn")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Preview", tint = palette.primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { isMobileViewport = !isMobileViewport }, modifier = Modifier.testTag("preview_viewport_btn")) {
                        Icon(
                            imageVector = if (isMobileViewport) Icons.Default.PhoneAndroid else Icons.Default.Computer,
                            contentDescription = "Toggle Mobile/Desktop Viewport",
                            tint = palette.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = if (isMobileViewport) "Mobile (375px)" else "Desktop",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showConsole = !showConsole }, modifier = Modifier.testTag("preview_console_btn")) {
                        Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Console (${consoleLogs.size})", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(palette.background),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val frameModifier = if (isMobileViewport) {
                        Modifier
                            .width(375.dp)
                            .fillMaxHeight()
                            .border(1.dp, palette.border)
                    } else {
                        Modifier.fillMaxSize()
                    }

                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                @Suppress("DEPRECATION")
                                settings.allowFileAccessFromFileURLs = false
                                @Suppress("DEPRECATION")
                                settings.allowUniversalAccessFromFileURLs = false

                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                        if (msg != null) {
                                            consoleLogs.add(
                                                WebConsoleEntry(
                                                    level = msg.messageLevel().name,
                                                    message = msg.message(),
                                                    sourceLine = msg.lineNumber()
                                                )
                                            )
                                            if (consoleLogs.size > 100) consoleLogs.removeAt(0)
                                        }
                                        return true
                                    }
                                }
                                webViewClient = createSafePreviewClient(rootDir, openTabs)
                                loadUrl("https://novacode.local/index.html")
                                webViewRef = this
                            }
                        },
                        update = { wv ->
                            wv.webViewClient = createSafePreviewClient(rootDir, openTabs)
                            wv.tag = effectiveToken
                            wv.loadUrl("https://novacode.local/index.html")
                        },
                        modifier = frameModifier
                    )
                }

                if (showConsole) {
                    Surface(
                        color = palette.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .border(0.5.dp, palette.border)
                    ) {
                        LazyColumn(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (consoleLogs.isEmpty()) {
                                item {
                                    Text("No browser console output yet.", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                }
                            }
                            items(consoleLogs) { entry ->
                                val isErr = entry.level.contains("ERROR", ignoreCase = true)
                                Text(
                                    text = "[${entry.level} L${entry.sourceLine}] ${entry.message}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                                    color = if (isErr) palette.error else palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        activeEditorTab != null && activeEditorTab.language == SupportedLanguage.MARKDOWN -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                activeEditorTab.content.lines().forEach { line ->
                    when {
                        line.startsWith("# ") -> Text(line.removePrefix("# "), style = MaterialTheme.typography.titleLarge, color = palette.primary)
                        line.startsWith("## ") -> Text(line.removePrefix("## "), style = MaterialTheme.typography.titleMedium, color = palette.secondary)
                        line.startsWith("- ") -> Text("• ${line.removePrefix("- ")}", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                        else -> Text(line, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) {
                    Icon(Icons.Default.BugReport, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Open a Markdown file or create an index.html web workspace to see live Preview.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}

private fun createSafePreviewClient(
    rootDir: File,
    openTabs: List<EditorTab>
): WebViewClient {
    val rootCanonical = rootDir.canonicalFile
    return object : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val uri = request?.url ?: return null
            if (uri.host != "novacode.local") return null

            val relPath = uri.path?.trimStart('/')?.ifBlank { "index.html" } ?: "index.html"
            val openMatch = openTabs.firstOrNull { it.relativePath == relPath }
            val mime = guessMime(relPath)

            if (openMatch != null) {
                return WebResourceResponse(mime, "UTF-8", ByteArrayInputStream(openMatch.content.toByteArray()))
            }

            val resolved = runCatching {
                val f = File(rootCanonical, relPath).canonicalFile
                if (!f.path.startsWith(rootCanonical.path)) null else f
            }.getOrNull()

            if (resolved != null && resolved.exists() && resolved.isFile) {
                return WebResourceResponse(mime, "UTF-8", resolved.inputStream())
            }
            return WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream("404 Not Found".toByteArray()))
        }
    }
}

private fun guessMime(path: String): String {
    val lower = path.lowercase()
    return when {
        lower.endsWith(".html") || lower.endsWith(".htm") -> "text/html"
        lower.endsWith(".css") -> "text/css"
        lower.endsWith(".js") || lower.endsWith(".mjs") -> "application/javascript"
        lower.endsWith(".json") -> "application/json"
        lower.endsWith(".svg") -> "image/svg+xml"
        lower.endsWith(".png") -> "image/png"
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
        lower.endsWith(".webp") -> "image/webp"
        else -> URLConnection.guessContentTypeFromName(path) ?: "text/plain"
    }
}
