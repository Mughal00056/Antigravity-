package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.security.SecureKeyStorage
import com.example.domain.model.AiProviderType
import com.example.domain.model.ToolPermissionPolicy
import com.example.ui.theme.CustomPaletteConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.ideDataStore: DataStore<Preferences> by preferencesDataStore(name = "nova_ide_prefs")

@Serializable
data class IdeSettingsBackup(
    val themeId: String = "nova_obsidian",
    val editorFontSize: Float = 13.5f,
    val editorFontFamily: String = "JetBrains Mono",
    val editorLineHeightScale: Float = 1.45f,
    val tabSize: Int = 4,
    val showLineNumbers: Boolean = true,
    val wordWrap: Boolean = false,
    val autoIndent: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val bracketMatching: Boolean = true,
    val codeFolding: Boolean = true,
    val autoComplete: Boolean = true,
    val showMinimap: Boolean = false,
    val showCodingToolbar: Boolean = true,
    val highlightActiveLine: Boolean = true,
    val terminalFontSize: Float = 12f,
    val terminalScrollbackLines: Int = 600,
    val previewLiveReload: Boolean = true,
    val showHiddenFiles: Boolean = true,
    val aiProvider: String = AiProviderType.GEMINI.name,
    val aiModel: String = AiProviderType.GEMINI.defaultModel,
    val customBaseUrl: String = AiProviderType.CUSTOM_OPENAI.defaultBaseUrl,
    val gitUserName: String = "NovaCode Developer",
    val gitUserEmail: String = "dev@novacode.local",
    val externalLspUrl: String = "",
    val customTheme: CustomPaletteConfig? = null
)

data class IdePreferencesState(
    val themeId: String = "nova_obsidian",
    val activeExtensionThemeId: String = "",
    val customTheme: CustomPaletteConfig? = null,
    val editorFontSize: Float = 13.5f,
    val editorFontFamily: String = "JetBrains Mono",
    val editorLineHeightScale: Float = 1.45f,
    val tabSize: Int = 4,
    val showLineNumbers: Boolean = true,
    val wordWrap: Boolean = false,
    val autoIndent: Boolean = true,
    val autoCloseBrackets: Boolean = true,
    val bracketMatching: Boolean = true,
    val codeFolding: Boolean = true,
    val autoComplete: Boolean = true,
    val showMinimap: Boolean = false,
    val showCodingToolbar: Boolean = true,
    val highlightActiveLine: Boolean = true,
    val terminalFontSize: Float = 12f,
    val terminalScrollbackLines: Int = 600,
    val previewLiveReload: Boolean = true,
    val showHiddenFiles: Boolean = true,
    val aiProvider: AiProviderType = AiProviderType.GEMINI,
    val aiModel: String = AiProviderType.GEMINI.defaultModel,
    val customBaseUrl: String = AiProviderType.CUSTOM_OPENAI.defaultBaseUrl,
    val geminiApiKey: String = "",
    val openAiApiKey: String = "",
    val anthropicApiKey: String = "",
    val customApiKey: String = "",
    val toolPolicy: ToolPermissionPolicy = ToolPermissionPolicy(),
    val gitUserName: String = "NovaCode Developer",
    val gitUserEmail: String = "dev@novacode.local",
    val githubToken: String = "",
    val externalLspUrl: String = "",
    val lastOpenedProjectId: String = "",
    val recentFilesByProjectJson: String = "{}",
    val favoriteFilesByProjectJson: String = "{}",
    val openSessionByProjectJson: String = "{}"
) {
    fun resolveApiKey(provider: AiProviderType = aiProvider): String {
        return when (provider) {
            AiProviderType.GEMINI -> {
                geminiApiKey.ifBlank {
                    BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() && it != "MY_GEMINI_API_KEY" }.orEmpty()
                }
            }
            AiProviderType.OPENAI -> openAiApiKey
            AiProviderType.ANTHROPIC -> anthropicApiKey
            AiProviderType.CUSTOM_OPENAI -> customApiKey
        }
    }
}

@Singleton
class SettingsDataStore @Inject constructor(
    private val context: Context,
    private val secureKeyStorage: SecureKeyStorage
) {
    private val backupJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val EXT_THEME_ID = stringPreferencesKey("ext_theme_id")
        val CUSTOM_THEME_JSON = stringPreferencesKey("custom_theme_json")
        val FONT_SIZE = floatPreferencesKey("editor_font_size")
        val FONT_FAMILY = stringPreferencesKey("editor_font_family")
        val LINE_HEIGHT_SCALE = floatPreferencesKey("editor_line_height_scale")
        val TAB_SIZE = intPreferencesKey("tab_size")
        val LINE_NUMBERS = booleanPreferencesKey("show_line_numbers")
        val WORD_WRAP = booleanPreferencesKey("word_wrap")
        val AUTO_INDENT = booleanPreferencesKey("auto_indent")
        val AUTO_CLOSE_BRACKETS = booleanPreferencesKey("auto_close_brackets")
        val BRACKET_MATCHING = booleanPreferencesKey("bracket_matching")
        val CODE_FOLDING = booleanPreferencesKey("code_folding")
        val AUTO_COMPLETE = booleanPreferencesKey("auto_complete")
        val SHOW_MINIMAP = booleanPreferencesKey("show_minimap")
        val SHOW_CODING_TOOLBAR = booleanPreferencesKey("show_coding_toolbar")
        val HIGHLIGHT_ACTIVE_LINE = booleanPreferencesKey("highlight_active_line")
        val TERMINAL_FONT_SIZE = floatPreferencesKey("terminal_font_size")
        val TERMINAL_SCROLLBACK = intPreferencesKey("terminal_scrollback_lines")
        val PREVIEW_LIVE_RELOAD = booleanPreferencesKey("preview_live_reload")
        val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val GEMINI_KEY = stringPreferencesKey("gemini_api_key")
        val OPENAI_KEY = stringPreferencesKey("openai_api_key")
        val ANTHROPIC_KEY = stringPreferencesKey("anthropic_api_key")
        val CUSTOM_KEY = stringPreferencesKey("custom_api_key")
        val AUTO_APPROVE_READS = booleanPreferencesKey("auto_approve_reads")
        val REQUIRE_APPROVAL_WRITES = booleanPreferencesKey("require_approval_writes")
        val REQUIRE_APPROVAL_TERMINAL = booleanPreferencesKey("require_approval_terminal")
        val MAX_AGENT_STEPS = intPreferencesKey("max_agent_steps")
        val GIT_NAME = stringPreferencesKey("git_user_name")
        val GIT_EMAIL = stringPreferencesKey("git_user_email")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val EXTERNAL_LSP_URL = stringPreferencesKey("external_lsp_url")
        val LAST_PROJECT_ID = stringPreferencesKey("last_project_id")
        val RECENT_FILES_JSON = stringPreferencesKey("recent_files_by_project_json")
        val FAVORITE_FILES_JSON = stringPreferencesKey("favorite_files_by_project_json")
        val OPEN_SESSION_JSON = stringPreferencesKey("open_session_by_project_json")
    }

    val preferencesFlow: Flow<IdePreferencesState> = context.ideDataStore.data.map { prefs ->
        val provider = runCatching {
            AiProviderType.valueOf(prefs[Keys.AI_PROVIDER] ?: AiProviderType.GEMINI.name)
        }.getOrDefault(AiProviderType.GEMINI)

        val customTheme = prefs[Keys.CUSTOM_THEME_JSON]?.let { raw ->
            runCatching { backupJson.decodeFromString<CustomPaletteConfig>(raw) }.getOrNull()
        }

        IdePreferencesState(
            themeId = prefs[Keys.THEME_ID] ?: "nova_obsidian",
            activeExtensionThemeId = prefs[Keys.EXT_THEME_ID] ?: "",
            customTheme = customTheme,
            editorFontSize = prefs[Keys.FONT_SIZE] ?: 13.5f,
            editorFontFamily = prefs[Keys.FONT_FAMILY] ?: "JetBrains Mono",
            editorLineHeightScale = prefs[Keys.LINE_HEIGHT_SCALE] ?: 1.45f,
            tabSize = prefs[Keys.TAB_SIZE] ?: 4,
            showLineNumbers = prefs[Keys.LINE_NUMBERS] ?: true,
            wordWrap = prefs[Keys.WORD_WRAP] ?: false,
            autoIndent = prefs[Keys.AUTO_INDENT] ?: true,
            autoCloseBrackets = prefs[Keys.AUTO_CLOSE_BRACKETS] ?: true,
            bracketMatching = prefs[Keys.BRACKET_MATCHING] ?: true,
            codeFolding = prefs[Keys.CODE_FOLDING] ?: true,
            autoComplete = prefs[Keys.AUTO_COMPLETE] ?: true,
            showMinimap = prefs[Keys.SHOW_MINIMAP] ?: false,
            showCodingToolbar = prefs[Keys.SHOW_CODING_TOOLBAR] ?: true,
            highlightActiveLine = prefs[Keys.HIGHLIGHT_ACTIVE_LINE] ?: true,
            terminalFontSize = prefs[Keys.TERMINAL_FONT_SIZE] ?: 12f,
            terminalScrollbackLines = prefs[Keys.TERMINAL_SCROLLBACK] ?: 600,
            previewLiveReload = prefs[Keys.PREVIEW_LIVE_RELOAD] ?: true,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: true,
            aiProvider = provider,
            aiModel = prefs[Keys.AI_MODEL] ?: provider.defaultModel,
            customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: AiProviderType.CUSTOM_OPENAI.defaultBaseUrl,
            geminiApiKey = secureKeyStorage.decrypt(prefs[Keys.GEMINI_KEY] ?: ""),
            openAiApiKey = secureKeyStorage.decrypt(prefs[Keys.OPENAI_KEY] ?: ""),
            anthropicApiKey = secureKeyStorage.decrypt(prefs[Keys.ANTHROPIC_KEY] ?: ""),
            customApiKey = secureKeyStorage.decrypt(prefs[Keys.CUSTOM_KEY] ?: ""),
            toolPolicy = ToolPermissionPolicy(
                autoApproveReads = prefs[Keys.AUTO_APPROVE_READS] ?: true,
                requireApprovalForWrites = prefs[Keys.REQUIRE_APPROVAL_WRITES] ?: true,
                requireApprovalForTerminal = prefs[Keys.REQUIRE_APPROVAL_TERMINAL] ?: true,
                maxAgentSteps = prefs[Keys.MAX_AGENT_STEPS] ?: 8
            ),
            gitUserName = prefs[Keys.GIT_NAME] ?: "NovaCode Developer",
            gitUserEmail = prefs[Keys.GIT_EMAIL] ?: "dev@novacode.local",
            githubToken = secureKeyStorage.decrypt(prefs[Keys.GITHUB_TOKEN] ?: ""),
            externalLspUrl = prefs[Keys.EXTERNAL_LSP_URL] ?: "",
            lastOpenedProjectId = prefs[Keys.LAST_PROJECT_ID] ?: "",
            recentFilesByProjectJson = prefs[Keys.RECENT_FILES_JSON] ?: "{}",
            favoriteFilesByProjectJson = prefs[Keys.FAVORITE_FILES_JSON] ?: "{}",
            openSessionByProjectJson = prefs[Keys.OPEN_SESSION_JSON] ?: "{}"
        )
    }

    suspend fun updateTheme(themeId: String) = context.ideDataStore.edit {
        it[Keys.THEME_ID] = themeId
        it[Keys.EXT_THEME_ID] = ""
    }

    suspend fun setExtensionTheme(extensionThemeId: String) = context.ideDataStore.edit {
        it[Keys.EXT_THEME_ID] = extensionThemeId
    }

    suspend fun saveCustomTheme(config: CustomPaletteConfig) = context.ideDataStore.edit {
        it[Keys.CUSTOM_THEME_JSON] = backupJson.encodeToString(config)
        it[Keys.THEME_ID] = "custom_user_theme"
        it[Keys.EXT_THEME_ID] = ""
    }

    suspend fun updateEditorSettings(
        fontSize: Float? = null,
        fontFamily: String? = null,
        lineHeightScale: Float? = null,
        tabSize: Int? = null,
        showLineNumbers: Boolean? = null,
        wordWrap: Boolean? = null,
        autoIndent: Boolean? = null,
        autoCloseBrackets: Boolean? = null,
        bracketMatching: Boolean? = null,
        codeFolding: Boolean? = null,
        autoComplete: Boolean? = null,
        showMinimap: Boolean? = null,
        showCodingToolbar: Boolean? = null,
        highlightActiveLine: Boolean? = null
    ) = context.ideDataStore.edit { prefs ->
        fontSize?.let { prefs[Keys.FONT_SIZE] = it.coerceIn(10f, 24f) }
        fontFamily?.let { prefs[Keys.FONT_FAMILY] = it }
        lineHeightScale?.let { prefs[Keys.LINE_HEIGHT_SCALE] = it.coerceIn(1.15f, 2.0f) }
        tabSize?.let { prefs[Keys.TAB_SIZE] = it.coerceIn(2, 8) }
        showLineNumbers?.let { prefs[Keys.LINE_NUMBERS] = it }
        wordWrap?.let { prefs[Keys.WORD_WRAP] = it }
        autoIndent?.let { prefs[Keys.AUTO_INDENT] = it }
        autoCloseBrackets?.let { prefs[Keys.AUTO_CLOSE_BRACKETS] = it }
        bracketMatching?.let { prefs[Keys.BRACKET_MATCHING] = it }
        codeFolding?.let { prefs[Keys.CODE_FOLDING] = it }
        autoComplete?.let { prefs[Keys.AUTO_COMPLETE] = it }
        showMinimap?.let { prefs[Keys.SHOW_MINIMAP] = it }
        showCodingToolbar?.let { prefs[Keys.SHOW_CODING_TOOLBAR] = it }
        highlightActiveLine?.let { prefs[Keys.HIGHLIGHT_ACTIVE_LINE] = it }
    }

    suspend fun updateTerminalAndPreviewSettings(
        terminalFontSize: Float? = null,
        terminalScrollbackLines: Int? = null,
        previewLiveReload: Boolean? = null,
        showHiddenFiles: Boolean? = null
    ) = context.ideDataStore.edit { prefs ->
        terminalFontSize?.let { prefs[Keys.TERMINAL_FONT_SIZE] = it.coerceIn(9f, 20f) }
        terminalScrollbackLines?.let { prefs[Keys.TERMINAL_SCROLLBACK] = it.coerceIn(100, 3000) }
        previewLiveReload?.let { prefs[Keys.PREVIEW_LIVE_RELOAD] = it }
        showHiddenFiles?.let { prefs[Keys.SHOW_HIDDEN_FILES] = it }
    }

    suspend fun updateAiProvider(
        provider: AiProviderType,
        model: String,
        customBaseUrl: String
    ) = context.ideDataStore.edit {
        it[Keys.AI_PROVIDER] = provider.name
        it[Keys.AI_MODEL] = model.ifBlank { provider.defaultModel }
        it[Keys.CUSTOM_BASE_URL] = customBaseUrl
    }

    suspend fun saveApiKey(provider: AiProviderType, apiKey: String) = context.ideDataStore.edit {
        val encrypted = secureKeyStorage.encrypt(apiKey.trim())
        when (provider) {
            AiProviderType.GEMINI -> it[Keys.GEMINI_KEY] = encrypted
            AiProviderType.OPENAI -> it[Keys.OPENAI_KEY] = encrypted
            AiProviderType.ANTHROPIC -> it[Keys.ANTHROPIC_KEY] = encrypted
            AiProviderType.CUSTOM_OPENAI -> it[Keys.CUSTOM_KEY] = encrypted
        }
    }

    suspend fun updateToolPolicy(policy: ToolPermissionPolicy) = context.ideDataStore.edit {
        it[Keys.AUTO_APPROVE_READS] = policy.autoApproveReads
        it[Keys.REQUIRE_APPROVAL_WRITES] = policy.requireApprovalForWrites
        it[Keys.REQUIRE_APPROVAL_TERMINAL] = policy.requireApprovalForTerminal
        it[Keys.MAX_AGENT_STEPS] = policy.maxAgentSteps.coerceIn(1, 20)
    }

    suspend fun updateGitIdentity(name: String, email: String, githubToken: String) =
        context.ideDataStore.edit {
            it[Keys.GIT_NAME] = name.trim().ifBlank { "NovaCode Developer" }
            it[Keys.GIT_EMAIL] = email.trim().ifBlank { "dev@novacode.local" }
            it[Keys.GITHUB_TOKEN] = secureKeyStorage.encrypt(githubToken.trim())
        }

    suspend fun updateExternalLspUrl(url: String) = context.ideDataStore.edit {
        it[Keys.EXTERNAL_LSP_URL] = url.trim()
    }

    suspend fun setLastOpenedProjectId(projectId: String) = context.ideDataStore.edit {
        it[Keys.LAST_PROJECT_ID] = projectId
    }

    suspend fun updateRecentFilesJson(json: String) = context.ideDataStore.edit {
        it[Keys.RECENT_FILES_JSON] = json
    }

    suspend fun updateFavoriteFilesJson(json: String) = context.ideDataStore.edit {
        it[Keys.FAVORITE_FILES_JSON] = json
    }

    suspend fun updateOpenSessionJson(json: String) = context.ideDataStore.edit {
        it[Keys.OPEN_SESSION_JSON] = json
    }

    suspend fun exportBackupJson(): String {
        val current = preferencesFlow.first()
        val backup = IdeSettingsBackup(
            themeId = current.themeId,
            editorFontSize = current.editorFontSize,
            editorFontFamily = current.editorFontFamily,
            editorLineHeightScale = current.editorLineHeightScale,
            tabSize = current.tabSize,
            showLineNumbers = current.showLineNumbers,
            wordWrap = current.wordWrap,
            autoIndent = current.autoIndent,
            autoCloseBrackets = current.autoCloseBrackets,
            bracketMatching = current.bracketMatching,
            codeFolding = current.codeFolding,
            autoComplete = current.autoComplete,
            showMinimap = current.showMinimap,
            showCodingToolbar = current.showCodingToolbar,
            highlightActiveLine = current.highlightActiveLine,
            terminalFontSize = current.terminalFontSize,
            terminalScrollbackLines = current.terminalScrollbackLines,
            previewLiveReload = current.previewLiveReload,
            showHiddenFiles = current.showHiddenFiles,
            aiProvider = current.aiProvider.name,
            aiModel = current.aiModel,
            customBaseUrl = current.customBaseUrl,
            gitUserName = current.gitUserName,
            gitUserEmail = current.gitUserEmail,
            externalLspUrl = current.externalLspUrl,
            customTheme = current.customTheme
        )
        return backupJson.encodeToString(backup)
    }

    suspend fun importBackupJson(raw: String): Result<Unit> = runCatching {
        val b = backupJson.decodeFromString<IdeSettingsBackup>(raw)
        val provider = runCatching { AiProviderType.valueOf(b.aiProvider) }.getOrDefault(AiProviderType.GEMINI)
        context.ideDataStore.edit { prefs ->
            prefs[Keys.THEME_ID] = b.themeId
            prefs[Keys.FONT_SIZE] = b.editorFontSize.coerceIn(10f, 24f)
            prefs[Keys.FONT_FAMILY] = b.editorFontFamily
            prefs[Keys.LINE_HEIGHT_SCALE] = b.editorLineHeightScale.coerceIn(1.15f, 2.0f)
            prefs[Keys.TAB_SIZE] = b.tabSize.coerceIn(2, 8)
            prefs[Keys.LINE_NUMBERS] = b.showLineNumbers
            prefs[Keys.WORD_WRAP] = b.wordWrap
            prefs[Keys.AUTO_INDENT] = b.autoIndent
            prefs[Keys.AUTO_CLOSE_BRACKETS] = b.autoCloseBrackets
            prefs[Keys.BRACKET_MATCHING] = b.bracketMatching
            prefs[Keys.CODE_FOLDING] = b.codeFolding
            prefs[Keys.AUTO_COMPLETE] = b.autoComplete
            prefs[Keys.SHOW_MINIMAP] = b.showMinimap
            prefs[Keys.SHOW_CODING_TOOLBAR] = b.showCodingToolbar
            prefs[Keys.HIGHLIGHT_ACTIVE_LINE] = b.highlightActiveLine
            prefs[Keys.TERMINAL_FONT_SIZE] = b.terminalFontSize.coerceIn(9f, 20f)
            prefs[Keys.TERMINAL_SCROLLBACK] = b.terminalScrollbackLines.coerceIn(100, 3000)
            prefs[Keys.PREVIEW_LIVE_RELOAD] = b.previewLiveReload
            prefs[Keys.SHOW_HIDDEN_FILES] = b.showHiddenFiles
            prefs[Keys.AI_PROVIDER] = provider.name
            prefs[Keys.AI_MODEL] = b.aiModel.ifBlank { provider.defaultModel }
            prefs[Keys.CUSTOM_BASE_URL] = b.customBaseUrl
            prefs[Keys.GIT_NAME] = b.gitUserName
            prefs[Keys.GIT_EMAIL] = b.gitUserEmail
            prefs[Keys.EXTERNAL_LSP_URL] = b.externalLspUrl
            if (b.customTheme != null) {
                prefs[Keys.CUSTOM_THEME_JSON] = backupJson.encodeToString(b.customTheme)
            }
        }
    }
}
