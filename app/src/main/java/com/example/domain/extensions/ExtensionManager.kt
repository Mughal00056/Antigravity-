package com.example.domain.extensions

import android.content.Context
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.example.data.local.ExtensionDao
import com.example.data.local.InstalledExtensionEntity
import com.example.domain.model.ExtensionCommand
import com.example.domain.model.ExtensionCompatibility
import com.example.domain.model.ExtensionLog
import com.example.domain.model.ExtensionSnippet
import com.example.domain.model.OpenVsxExtension
import com.example.ui.theme.IdePalette
import com.example.ui.theme.IdeThemes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ExtensionThemeContribution(
    val extensionId: String,
    val themeId: String,
    val label: String,
    val palette: IdePalette
)

@Singleton
class ExtensionManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val extensionDao: ExtensionDao
) {
    private val extensionsRoot: File by lazy {
        File(context.filesDir, "vscode_extensions").apply { mkdirs() }
    }

    private val _logs = MutableStateFlow<List<ExtensionLog>>(emptyList())
    val logs: StateFlow<List<ExtensionLog>> = _logs.asStateFlow()

    private val _commands = MutableStateFlow<List<ExtensionCommand>>(emptyList())
    val commands: StateFlow<List<ExtensionCommand>> = _commands.asStateFlow()

    private val _snippets = MutableStateFlow<List<ExtensionSnippet>>(emptyList())
    val snippets: StateFlow<List<ExtensionSnippet>> = _snippets.asStateFlow()

    private val _themes = MutableStateFlow<List<ExtensionThemeContribution>>(emptyList())
    val themes: StateFlow<List<ExtensionThemeContribution>> = _themes.asStateFlow()

    private fun appendLog(extensionId: String, level: String, message: String) {
        val entry = ExtensionLog(System.currentTimeMillis(), extensionId, level, message)
        _logs.value = (listOf(entry) + _logs.value).take(200)
    }

    suspend fun searchOpenVsx(query: String): Result<List<OpenVsxExtension>> = withContext(Dispatchers.IO) {
        return@withContext try {
            val encoded = URLEncoder.encode(query.trim().ifBlank { "theme" }, "UTF-8")
            val url = "https://open-vsx.org/api/-/search?query=$encoded&size=25"
            val req = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "NovaAntigravityIDE/1.0")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Open VSX returned HTTP ${resp.code}"))
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("extensions") ?: JSONArray()
                val items = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val filesObj = o.optJSONObject("files")
                    OpenVsxExtension(
                        namespace = o.optString("namespace"),
                        name = o.optString("name"),
                        displayName = o.optString("displayName").ifBlank { o.optString("name") },
                        version = o.optString("version", "1.0.0"),
                        description = o.optString("description", ""),
                        iconUrl = filesObj?.optString("icon")?.takeIf { it.isNotBlank() },
                        downloadUrl = filesObj?.optString("download")?.takeIf { it.isNotBlank() },
                        downloadCount = o.optLong("downloadCount", 0L),
                        averageRating = o.optDouble("averageRating", 0.0),
                        publishedBy = o.optJSONObject("publishedBy")?.optString("loginName").orEmpty()
                    )
                }
                Result.success(items)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun installFromOpenVsx(ext: OpenVsxExtension): Result<InstalledExtensionEntity> = withContext(Dispatchers.IO) {
        val downloadUrl = ext.downloadUrl
            ?: "https://open-vsx.org/api/${ext.namespace}/${ext.name}/${ext.version}/file/${ext.namespace}.${ext.name}-${ext.version}.vsix"

        appendLog(ext.fullId, "INFO", "Downloading VSIX from $downloadUrl")
        return@withContext try {
            val req = Request.Builder().url(downloadUrl).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("VSIX download failed: HTTP ${resp.code}"))
                }
                val bytes = resp.body?.bytes() ?: return@withContext Result.failure(IllegalStateException("Empty VSIX package"))
                val tempVsix = File(context.cacheDir, "${ext.fullId}.vsix")
                tempVsix.writeBytes(bytes)
                installVsixFile(tempVsix, ext.iconUrl)
            }
        } catch (e: Exception) {
            appendLog(ext.fullId, "ERROR", "Install failed: ${e.localizedMessage}")
            Result.failure(e)
        }
    }

    suspend fun installFromUri(uri: Uri): Result<InstalledExtensionEntity> = withContext(Dispatchers.IO) {
        return@withContext try {
            val tempVsix = File(context.cacheDir, "import_${System.currentTimeMillis()}.vsix")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempVsix.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalStateException("Could not open selected VSIX file"))
            installVsixFile(tempVsix, iconUrl = null)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun installVsixFile(vsixFile: File, iconUrl: String?): Result<InstalledExtensionEntity> {
        val stagingDir = File(context.cacheDir, "vsix_unpack_${System.currentTimeMillis()}").apply { mkdirs() }
        return try {
            ZipInputStream(vsixFile.inputStream()).use { zis ->
                var entry = zis.nextEntry
                val stagingCanonical = stagingDir.canonicalPath + File.separator
                while (entry != null) {
                    val outFile = File(stagingDir, entry.name).canonicalFile
                    if (!outFile.path.startsWith(stagingCanonical)) {
                        throw SecurityException("Blocked unsafe VSIX path entry: ${entry.name}")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { zis.copyTo(it) }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val extDir = File(stagingDir, "extension").takeIf { it.exists() } ?: stagingDir
            val pkgFile = File(extDir, "package.json")
            if (!pkgFile.exists()) {
                return Result.failure(IllegalArgumentException("Invalid VSIX: extension/package.json missing"))
            }

            val pkg = JSONObject(pkgFile.readText())
            val publisher = pkg.optString("publisher", "local")
            val name = pkg.optString("name", "extension")
            val fullId = "$publisher.$name"
            val displayName = pkg.optString("displayName", name)
            val version = pkg.optString("version", "0.0.1")
            val description = pkg.optString("description", "")

            val targetDir = File(extensionsRoot, fullId)
            if (targetDir.exists()) targetDir.deleteRecursively()
            extDir.copyRecursively(targetDir, overwrite = true)

            val compat = analyzeCompatibility(pkg)
            val deps = jsonArrayToList(pkg.optJSONArray("extensionDependencies"))
            val activation = jsonArrayToList(pkg.optJSONArray("activationEvents"))
            val contributes = pkg.optJSONObject("contributes")
            val summaryParts = buildList {
                contributes?.optJSONArray("themes")?.let { add("${it.length()} theme(s)") }
                contributes?.optJSONArray("iconThemes")?.let { add("${it.length()} icon theme(s)") }
                contributes?.optJSONArray("snippets")?.let { add("${it.length()} snippet pack(s)") }
                contributes?.optJSONArray("commands")?.let { add("${it.length()} command(s)") }
                contributes?.optJSONArray("languages")?.let { add("${it.length()} language(s)") }
            }

            val entity = InstalledExtensionEntity(
                id = fullId,
                namespace = publisher,
                name = name,
                displayName = displayName,
                version = version,
                description = description,
                iconUrl = iconUrl,
                installPath = targetDir.absolutePath,
                isEnabled = true,
                compatibility = compat.first.name,
                compatibilityNotes = compat.second,
                dependenciesJson = JSONArray(deps).toString(),
                activationEventsJson = JSONArray(activation).toString(),
                contributesSummary = summaryParts.joinToString(", ").ifBlank { "No declarative contributions" },
                permissionsJson = JSONArray(
                    listOfNotNull(
                        "workspace:read",
                        if (compat.first != ExtensionCompatibility.FULLY_SUPPORTED) "host:sandboxed-declarative-only" else null
                    )
                ).toString()
            )
            extensionDao.upsert(entity)
            appendLog(fullId, "INFO", "Installed v$version (${compat.first.name})")
            activateAllEnabledExtensions()
            Result.success(entity)
        } finally {
            stagingDir.deleteRecursively()
            vsixFile.delete()
        }
    }

    private fun analyzeCompatibility(pkg: JSONObject): Pair<ExtensionCompatibility, String> {
        val hasMain = pkg.optString("main").isNotBlank()
        val hasBrowser = pkg.optString("browser").isNotBlank()
        val contributes = pkg.optJSONObject("contributes")
        val hasDeclarative = contributes != null && (
            (contributes.optJSONArray("themes")?.length() ?: 0) > 0 ||
                (contributes.optJSONArray("iconThemes")?.length() ?: 0) > 0 ||
                (contributes.optJSONArray("snippets")?.length() ?: 0) > 0 ||
                (contributes.optJSONArray("languages")?.length() ?: 0) > 0
            )
        val engine = pkg.optJSONObject("engines")?.optString("vscode").orEmpty()

        return when {
            !hasMain && !hasBrowser && hasDeclarative -> {
                ExtensionCompatibility.FULLY_SUPPORTED to
                    "Declarative extension (VS Code engine $engine). Themes, snippets, and commands run natively."
            }
            (hasMain || hasBrowser) && hasDeclarative -> {
                ExtensionCompatibility.PARTIAL_DECLARATIVE to
                    "Hybrid extension: declarative themes/snippets/commands active; Node.js entry (${pkg.optString("main").ifBlank { pkg.optString("browser") }}) is sandbox-disabled on Android."
            }
            else -> {
                ExtensionCompatibility.UNSUPPORTED_NODE_RUNTIME to
                    "Warning: Requires Node.js VS Code Extension Host (${pkg.optString("main").ifBlank { "runtime APIs" }}), which is not supported on Android."
            }
        }
    }

    suspend fun activateAllEnabledExtensions() = withContext(Dispatchers.IO) {
        val enabled = extensionDao.getEnabledExtensions()
        val loadedCommands = mutableListOf<ExtensionCommand>()
        val loadedSnippets = mutableListOf<ExtensionSnippet>()
        val loadedThemes = mutableListOf<ExtensionThemeContribution>()

        for (ext in enabled) {
            val dir = File(ext.installPath)
            val pkgFile = File(dir, "package.json")
            if (!pkgFile.exists()) continue
            val pkg = runCatching { JSONObject(pkgFile.readText()) }.getOrNull() ?: continue
            val contributes = pkg.optJSONObject("contributes") ?: continue

            // Commands
            val cmds = contributes.optJSONArray("commands") ?: JSONArray()
            for (i in 0 until cmds.length()) {
                val c = cmds.optJSONObject(i) ?: continue
                loadedCommands.add(
                    ExtensionCommand(
                        extensionId = ext.id,
                        commandId = c.optString("command"),
                        title = c.optString("title"),
                        category = c.optString("category", ext.displayName)
                    )
                )
            }

            // Snippets
            val snips = contributes.optJSONArray("snippets") ?: JSONArray()
            for (i in 0 until snips.length()) {
                val s = snips.optJSONObject(i) ?: continue
                val lang = s.optString("language")
                val relPath = s.optString("path").removePrefix("./")
                val snipFile = File(dir, relPath)
                if (snipFile.exists()) {
                    parseSnippetsFile(ext.id, lang, snipFile, loadedSnippets)
                }
            }

            // Color Themes
            val themesArr = contributes.optJSONArray("themes") ?: JSONArray()
            for (i in 0 until themesArr.length()) {
                val t = themesArr.optJSONObject(i) ?: continue
                val label = t.optString("label", ext.displayName)
                val uiTheme = t.optString("uiTheme", "vs-dark")
                val relPath = t.optString("path").removePrefix("./")
                val themeFile = File(dir, relPath)
                if (themeFile.exists()) {
                    parseVsCodeTheme(ext.id, "${ext.id}:$i", label, uiTheme != "vs", themeFile)
                        ?.let { loadedThemes.add(it) }
                }
            }
        }

        _commands.value = loadedCommands
        _snippets.value = loadedSnippets
        _themes.value = loadedThemes
    }

    suspend fun toggleExtension(id: String, enabled: Boolean) {
        extensionDao.setEnabled(id, enabled)
        appendLog(id, "INFO", if (enabled) "Extension enabled" else "Extension disabled")
        activateAllEnabledExtensions()
    }

    suspend fun uninstallExtension(ext: InstalledExtensionEntity) = withContext(Dispatchers.IO) {
        File(ext.installPath).deleteRecursively()
        extensionDao.deleteById(ext.id)
        appendLog(ext.id, "INFO", "Uninstalled extension")
        activateAllEnabledExtensions()
    }

    suspend fun updateExtensionSettings(id: String, settingsJson: String) {
        val existing = extensionDao.getById(id) ?: return
        extensionDao.update(existing.copy(settingsJson = settingsJson))
        appendLog(id, "INFO", "Updated extension settings")
    }

    private fun parseSnippetsFile(
        extId: String,
        language: String,
        file: File,
        out: MutableList<ExtensionSnippet>
    ) {
        val obj = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val entry = obj.optJSONObject(key) ?: continue
            val prefix = entry.optString("prefix").takeIf { it.isNotBlank() } ?: continue
            val bodyVal = entry.opt("body")
            val body = when (bodyVal) {
                is JSONArray -> (0 until bodyVal.length()).joinToString("\n") { bodyVal.getString(it) }
                is String -> bodyVal
                else -> ""
            }
            out.add(
                ExtensionSnippet(
                    extensionId = extId,
                    language = language,
                    prefix = prefix,
                    body = body,
                    description = entry.optString("description", key)
                )
            )
        }
    }

    private fun parseVsCodeTheme(
        extId: String,
        themeId: String,
        label: String,
        isDark: Boolean,
        file: File
    ): ExtensionThemeContribution? {
        val obj = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return null
        val colors = obj.optJSONObject("colors")
        val base = if (isDark) IdeThemes.NovaObsidian else IdeThemes.LightFrost

        fun parseHex(key: String, fallback: Color): Color {
            val hex = colors?.optString(key)?.takeIf { it.startsWith("#") } ?: return fallback
            val clean = hex.removePrefix("#")
            return runCatching {
                when (clean.length) {
                    6 -> Color(("FF$clean").toLong(16))
                    8 -> {
                        val rgb = clean.substring(0, 6)
                        val alpha = clean.substring(6, 8)
                        Color(("$alpha$rgb").toLong(16))
                    }
                    else -> fallback
                }
            }.getOrDefault(fallback)
        }

        val bg = parseHex("editor.background", base.editorBackground)
        val sidebarBg = parseHex("sideBar.background", base.surface)
        val fg = parseHex("editor.foreground", base.textPrimary)
        val accent = parseHex("activityBarBadge.background", base.primary)

        val palette = base.copy(
            id = themeId,
            name = label,
            isDark = isDark,
            background = sidebarBg,
            surface = sidebarBg,
            editorBackground = bg,
            gutterBackground = bg,
            textPrimary = fg,
            primary = accent
        )
        return ExtensionThemeContribution(extId, themeId, label, palette)
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }
}
