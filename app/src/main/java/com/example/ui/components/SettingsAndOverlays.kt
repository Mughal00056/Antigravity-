package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.fs.StorageBreakdown
import com.example.data.local.IdePreferencesState
import com.example.data.local.SshKeyEntity
import com.example.domain.extensions.ExtensionThemeContribution
import com.example.domain.model.AiProviderType
import com.example.domain.model.IdeNotification
import com.example.domain.model.ToolPermissionPolicy
import com.example.ui.theme.CustomPaletteConfig
import com.example.ui.theme.IdeThemes
import com.example.ui.theme.LocalIdePalette
import com.example.ui.viewmodel.CommandPaletteEntry
import com.example.ui.viewmodel.DefaultShortcuts

@Composable
fun SettingsPanel(
    preferences: IdePreferencesState,
    extensionThemes: List<ExtensionThemeContribution>,
    sshKeys: List<SshKeyEntity>,
    storageBreakdown: StorageBreakdown?,
    onSelectTheme: (String) -> Unit,
    onSelectExtTheme: (String) -> Unit,
    onSaveCustomTheme: (CustomPaletteConfig) -> Unit,
    onUpdateEditor: (
        fontSize: Float?,
        fontFamily: String?,
        lineHeightScale: Float?,
        tabSize: Int?,
        showLineNumbers: Boolean?,
        wordWrap: Boolean?,
        autoIndent: Boolean?,
        autoCloseBrackets: Boolean?,
        bracketMatching: Boolean?,
        codeFolding: Boolean?,
        autoComplete: Boolean?,
        showMinimap: Boolean?,
        showCodingToolbar: Boolean?,
        highlightActiveLine: Boolean?
    ) -> Unit,
    onUpdateTerminalPreview: (Float?, Int?, Boolean?, Boolean?) -> Unit,
    onUpdateAiProvider: (AiProviderType, String, String) -> Unit,
    onSaveApiKey: (AiProviderType, String) -> Unit,
    onUpdateToolPolicy: (ToolPermissionPolicy) -> Unit,
    onUpdateGitIdentity: (String, String, String) -> Unit,
    onGenerateSshKey: (String) -> Unit,
    onDeleteSshKey: (String) -> Unit,
    onUpdateLspUrl: (String) -> Unit,
    onRefreshStorage: () -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    var modelName by remember(preferences.aiModel) { mutableStateOf(preferences.aiModel) }
    var customBaseUrl by remember(preferences.customBaseUrl) { mutableStateOf(preferences.customBaseUrl) }
    var apiKeyDraft by remember(preferences.aiProvider) { mutableStateOf(preferences.resolveApiKey()) }
    var gitName by remember(preferences.gitUserName) { mutableStateOf(preferences.gitUserName) }
    var gitEmail by remember(preferences.gitUserEmail) { mutableStateOf(preferences.gitUserEmail) }
    var ghToken by remember(preferences.githubToken) { mutableStateOf(preferences.githubToken) }
    var lspUrl by remember(preferences.externalLspUrl) { mutableStateOf(preferences.externalLspUrl) }
    var sshLabel by remember { mutableStateOf("nova-android") }
    var showCustomThemeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("NOVACODE IDE SETTINGS", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        }

        // 1. Themes & Custom Theme Editor
        item {
            SettingSectionCard("Themes & Appearance") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(IdeThemes.builtInThemes) { t ->
                        FilterChip(
                            selected = preferences.activeExtensionThemeId.isBlank() && preferences.themeId == t.id,
                            onClick = { onSelectTheme(t.id) },
                            label = { Text(t.name) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = preferences.themeId == "custom_user_theme" && preferences.activeExtensionThemeId.isBlank(),
                            onClick = { showCustomThemeDialog = true },
                            label = { Text("Custom Theme") }
                        )
                    }
                    items(extensionThemes) { extTheme ->
                        FilterChip(
                            selected = preferences.activeExtensionThemeId == extTheme.themeId,
                            onClick = { onSelectExtTheme(extTheme.themeId) },
                            label = { Text("${extTheme.label} (Ext)") }
                        )
                    }
                }
            }
        }

        // 2. Code Editor
        item {
            SettingSectionCard("Code Editor") {
                Text("Font Family", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("JetBrains Mono", "Space Grotesk", "Monospace")) { fam ->
                        FilterChip(
                            selected = preferences.editorFontFamily == fam,
                            onClick = { onUpdateEditor(null, fam, null, null, null, null, null, null, null, null, null, null, null, null) },
                            label = { Text(fam) }
                        )
                    }
                }
                Text("Font Size: ${preferences.editorFontSize.toInt()} sp", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(
                    value = preferences.editorFontSize,
                    onValueChange = { onUpdateEditor(it, null, null, null, null, null, null, null, null, null, null, null, null, null) },
                    valueRange = 10f..22f
                )
                Text("Line Height: ${String.format("%.2f", preferences.editorLineHeightScale)}x", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(
                    value = preferences.editorLineHeightScale,
                    onValueChange = { onUpdateEditor(null, null, it, null, null, null, null, null, null, null, null, null, null, null) },
                    valueRange = 1.2f..1.9f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Tab Size:", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    listOf(2, 4, 8).forEach { sz ->
                        FilterChip(
                            selected = preferences.tabSize == sz,
                            onClick = { onUpdateEditor(null, null, null, sz, null, null, null, null, null, null, null, null, null, null) },
                            label = { Text("$sz") }
                        )
                    }
                }
                ToggleRow("Line numbers", preferences.showLineNumbers) {
                    onUpdateEditor(null, null, null, null, it, null, null, null, null, null, null, null, null, null)
                }
                ToggleRow("Highlight active line", preferences.highlightActiveLine) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, null, null, null, null, null, it)
                }
                ToggleRow("Word wrap", preferences.wordWrap) {
                    onUpdateEditor(null, null, null, null, null, it, null, null, null, null, null, null, null, null)
                }
                ToggleRow("Auto indentation", preferences.autoIndent) {
                    onUpdateEditor(null, null, null, null, null, null, it, null, null, null, null, null, null, null)
                }
                ToggleRow("Auto-close brackets & quotes", preferences.autoCloseBrackets) {
                    onUpdateEditor(null, null, null, null, null, null, null, it, null, null, null, null, null, null)
                }
                ToggleRow("Bracket pair matching", preferences.bracketMatching) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, it, null, null, null, null, null)
                }
                ToggleRow("Code folding", preferences.codeFolding) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, null, it, null, null, null, null)
                }
                ToggleRow("Code completion popup", preferences.autoComplete) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, null, null, it, null, null, null)
                }
                ToggleRow("Show minimap strip", preferences.showMinimap) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, null, null, null, it, null, null)
                }
                ToggleRow("Mobile coding keyboard toolbar", preferences.showCodingToolbar) {
                    onUpdateEditor(null, null, null, null, null, null, null, null, null, null, null, null, it, null)
                }
            }
        }

        // 3. Terminal, Preview & Explorer
        item {
            SettingSectionCard("Terminal, Preview & Explorer") {
                Text("Terminal Font Size: ${preferences.terminalFontSize.toInt()} sp", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                Slider(
                    value = preferences.terminalFontSize,
                    onValueChange = { onUpdateTerminalPreview(it, null, null, null) },
                    valueRange = 9f..18f
                )
                Text("Terminal Scrollback Lines", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(300, 600, 1500, 3000)) { lines ->
                        FilterChip(
                            selected = preferences.terminalScrollbackLines == lines,
                            onClick = { onUpdateTerminalPreview(null, lines, null, null) },
                            label = { Text("$lines") }
                        )
                    }
                }
                ToggleRow("HTML preview live reload", preferences.previewLiveReload) {
                    onUpdateTerminalPreview(null, null, it, null)
                }
                ToggleRow("Show hidden files (.gitignore, .env)", preferences.showHiddenFiles) {
                    onUpdateTerminalPreview(null, null, null, it)
                }
            }
        }

        // 4. AI Provider & API Keys
        item {
            SettingSectionCard("AI Provider & Keystore Encryption") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AiProviderType.entries) { p ->
                        FilterChip(
                            selected = preferences.aiProvider == p,
                            onClick = {
                                modelName = p.defaultModel
                                onUpdateAiProvider(p, p.defaultModel, customBaseUrl)
                            },
                            label = { Text(p.displayName) }
                        )
                    }
                }
                OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Model ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (preferences.aiProvider == AiProviderType.CUSTOM_OPENAI) {
                    OutlinedTextField(value = customBaseUrl, onValueChange = { customBaseUrl = it }, label = { Text("Base URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    label = { Text("${preferences.aiProvider.displayName} API Key (AES-256 Encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("api_key_input")
                )
                Button(
                    onClick = {
                        onUpdateAiProvider(preferences.aiProvider, modelName, customBaseUrl)
                        onSaveApiKey(preferences.aiProvider, apiKeyDraft)
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("save_ai_settings_button")
                ) { Text("Save AI Provider & Key") }
            }
        }

        // 5. Agent Permissions
        item {
            SettingSectionCard("Agent Execution Permissions") {
                ToggleRow("Auto-approve read/search tools", preferences.toolPolicy.autoApproveReads) {
                    onUpdateToolPolicy(preferences.toolPolicy.copy(autoApproveReads = it))
                }
                ToggleRow("Require approval before file edits/writes", preferences.toolPolicy.requireApprovalForWrites) {
                    onUpdateToolPolicy(preferences.toolPolicy.copy(requireApprovalForWrites = it))
                }
                ToggleRow("Require approval before shell commands", preferences.toolPolicy.requireApprovalForTerminal) {
                    onUpdateToolPolicy(preferences.toolPolicy.copy(requireApprovalForTerminal = it))
                }
            }
        }

        // 6. GitHub Auth & SSH Keys
        item {
            SettingSectionCard("GitHub Auth & SSH Keys") {
                OutlinedTextField(value = gitName, onValueChange = { gitName = it }, label = { Text("Git Author Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gitEmail, onValueChange = { gitEmail = it }, label = { Text("Git Author Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = ghToken,
                    onValueChange = { ghToken = it },
                    label = { Text("GitHub Personal Access Token (Encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = { onUpdateGitIdentity(gitName, gitEmail, ghToken) }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    Text("Save Git Credentials")
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = sshLabel, onValueChange = { sshLabel = it }, label = { Text("SSH Key Label") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { onGenerateSshKey(sshLabel) }, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gen RSA")
                    }
                }
                sshKeys.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${k.label} (${k.algorithm})", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                            Text(k.fingerprint, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                        }
                        IconButton(onClick = { onDeleteSshKey(k.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete SSH Key", tint = palette.error)
                        }
                    }
                }
            }
        }

        // 7. LSP
        item {
            SettingSectionCard("Language Server Protocol (LSP)") {
                OutlinedTextField(value = lspUrl, onValueChange = { lspUrl = it }, label = { Text("External WebSocket LSP URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(onClick = { onUpdateLspUrl(lspUrl) }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                    Text("Save LSP Endpoint")
                }
            }
        }

        // 8. Storage Management
        item {
            StorageManagementSection(
                breakdown = storageBreakdown,
                onRefreshStorage = onRefreshStorage,
                onClearCache = onClearCache
            )
        }

        // 9. Backup & About
        item {
            BackupAndAboutSection(
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup
            )
        }

        // 10. Shortcuts
        item {
            SettingSectionCard("Keyboard Shortcuts") {
                DefaultShortcuts.all.forEach { sc ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(sc.actionTitle, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        Text(sc.shortcut, style = MaterialTheme.typography.labelSmall, color = palette.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showCustomThemeDialog) {
        CustomThemeEditorDialog(
            initial = preferences.customTheme,
            onSave = onSaveCustomTheme,
            onDismiss = { showCustomThemeDialog = false }
        )
    }
}

@Composable
fun CommandPaletteDialog(
    commands: List<CommandPaletteEntry>,
    onExecute: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalIdePalette.current
    var filter by remember { mutableStateOf("") }
    val filtered = remember(commands, filter) {
        if (filter.isBlank()) commands
        else commands.filter { it.title.contains(filter, ignoreCase = true) || it.category.contains(filter, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Command Palette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Type a command...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("command_palette_input")
                )
                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(filtered, key = { it.id }) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onExecute(cmd.id) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cmd.title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                                Text(cmd.category, style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                            }
                            if (cmd.shortcut.isNotBlank()) {
                                Text(cmd.shortcut, style = MaterialTheme.typography.labelSmall, color = palette.primary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun NotificationsDialog(
    notifications: List<IdeNotification>,
    onDismiss: () -> Unit
) {
    val palette = LocalIdePalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Notifications, contentDescription = null, tint = palette.primary)
                Spacer(Modifier.width(8.dp))
                Text("Notifications (${notifications.size})")
            }
        },
        text = {
            if (notifications.isEmpty()) {
                Text("No notifications yet.")
            } else {
                LazyColumn(modifier = Modifier.height(240.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(notifications, key = { it.id }) { n ->
                        Surface(shape = RoundedCornerShape(8.dp), color = palette.surfaceElevated, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(n.title, style = MaterialTheme.typography.titleSmall, color = palette.primary)
                                Text(n.message, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Close")
            }
        }
    )
}
