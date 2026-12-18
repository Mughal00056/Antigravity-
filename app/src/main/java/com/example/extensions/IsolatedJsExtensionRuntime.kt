package com.example.extensions

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.domain.model.ExtensionCommand
import com.example.domain.model.ExtensionLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class JsStatusContribution(
    val extensionId: String,
    val text: String
)

/**
 * Isolated WebView JS runtime for simple browser-compatible extension scripts.
 * Strictly blocks file/content access and external network navigation while exposing
 * a minimal VS Code compatibility shim (`vscode.commands`, `vscode.window`).
 */
@Singleton
class IsolatedJsExtensionRuntime @Inject constructor() {

    private val _statusMessages = MutableStateFlow<List<JsStatusContribution>>(emptyList())
    val statusMessages: StateFlow<List<JsStatusContribution>> = _statusMessages.asStateFlow()

    private val _jsLogs = MutableStateFlow<List<ExtensionLog>>(emptyList())
    val jsLogs: StateFlow<List<ExtensionLog>> = _jsLogs.asStateFlow()

    private val _jsCommands = MutableStateFlow<List<ExtensionCommand>>(emptyList())
    val jsCommands: StateFlow<List<ExtensionCommand>> = _jsCommands.asStateFlow()

    private var sandboxWebView: WebView? = null
    private var activeFileProvider: () -> String = { "" }

    fun setActiveFileProvider(provider: () -> String) {
        activeFileProvider = provider
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun ensureInitialized(context: Context) {
        if (sandboxWebView != null) return
        val wv = WebView(context.applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            @Suppress("DEPRECATION")
            settings.allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            settings.allowUniversalAccessFromFileURLs = false

            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val host = request?.url?.host ?: ""
                    if (host != "novacode.sandbox") {
                        return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                    return null
                }
            }
            addJavascriptInterface(Bridge(), "NovaBridge")
            loadDataWithBaseURL(
                "https://novacode.sandbox/index.html",
                """
                <!DOCTYPE html><html><head><script>
                window.vscode = {
                  window: {
                    showInformationMessage: function(msg) { NovaBridge.showInfo("sandbox", String(msg)); },
                    setStatusBarMessage: function(msg) { NovaBridge.setStatus("sandbox", String(msg)); }
                  },
                  commands: {
                    registerCommand: function(id, title) { NovaBridge.registerCommand("sandbox", String(id), String(title || id)); }
                  },
                  workspace: {
                    getActiveFile: function() { return NovaBridge.getActiveFile(); }
                  }
                };
                </script></head><body></body></html>
                """.trimIndent(),
                "text/html",
                "UTF-8",
                null
            )
        }
        sandboxWebView = wv
    }

    fun evaluateScript(context: Context, extensionId: String, scriptBody: String) {
        ensureInitialized(context)
        val safeId = extensionId.replace("\"", "")
        val wrapped = """
            (function() {
              try {
                const vscode = {
                  window: {
                    showInformationMessage: function(m) { NovaBridge.showInfo("$safeId", String(m)); },
                    setStatusBarMessage: function(m) { NovaBridge.setStatus("$safeId", String(m)); }
                  },
                  commands: {
                    registerCommand: function(id, cb) {
                      NovaBridge.registerCommand("$safeId", String(id), String(id));
                      window.__novaCmds = window.__novaCmds || {};
                      if (typeof cb === 'function') window.__novaCmds[id] = cb;
                    }
                  },
                  workspace: {
                    getActiveFile: function() { return NovaBridge.getActiveFile(); }
                  }
                };
                $scriptBody
              } catch (e) {
                NovaBridge.logError("$safeId", String(e));
              }
            })();
        """.trimIndent()
        sandboxWebView?.post {
            sandboxWebView?.evaluateJavascript(wrapped, null)
        }
    }

    fun invokeRegisteredCommand(commandId: String) {
        val safeCmd = commandId.replace("\"", "")
        sandboxWebView?.post {
            sandboxWebView?.evaluateJavascript(
                "if (window.__novaCmds && window.__novaCmds[\"$safeCmd\"]) { window.__novaCmds[\"$safeCmd\"](); }",
                null
            )
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun showInfo(extId: String, message: String) {
            _jsLogs.value = (listOf(ExtensionLog(System.currentTimeMillis(), extId, "INFO", message)) + _jsLogs.value).take(100)
        }

        @JavascriptInterface
        fun logError(extId: String, message: String) {
            _jsLogs.value = (listOf(ExtensionLog(System.currentTimeMillis(), extId, "ERROR", message)) + _jsLogs.value).take(100)
        }

        @JavascriptInterface
        fun setStatus(extId: String, text: String) {
            val filtered = _statusMessages.value.filterNot { it.extensionId == extId }
            _statusMessages.value = filtered + JsStatusContribution(extId, text.take(48))
        }

        @JavascriptInterface
        fun registerCommand(extId: String, commandId: String, title: String) {
            val filtered = _jsCommands.value.filterNot { it.commandId == commandId }
            _jsCommands.value = filtered + ExtensionCommand(extId, commandId, title, "JS Sandbox")
        }

        @JavascriptInterface
        fun getActiveFile(): String = activeFileProvider()
    }
}
