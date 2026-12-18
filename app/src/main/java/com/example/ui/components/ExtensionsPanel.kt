package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.InstalledExtensionEntity
import com.example.domain.model.ExtensionCompatibility
import com.example.domain.model.ExtensionLog
import com.example.domain.model.OpenVsxExtension
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdePalette

@Composable
fun ExtensionsPanel(
    query: String,
    marketplaceResults: List<OpenVsxExtension>,
    installed: List<InstalledExtensionEntity>,
    logs: List<ExtensionLog>,
    isSearching: Boolean,
    marketplaceError: String?,
    installingId: String?,
    onSearch: (String) -> Unit,
    onInstallFromMarketplace: (OpenVsxExtension) -> Unit,
    onImportVsix: () -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onUninstall: (InstalledExtensionEntity) -> Unit,
    onUpdateSettings: (String, String) -> Unit,
    onRunJsSandbox: (android.content.Context, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var searchText by remember(query) { mutableStateOf(query) }
    var subTab by remember { mutableStateOf(0) } // 0=Marketplace, 1=Installed, 2=Logs
    var editingExt by remember { mutableStateOf<InstalledExtensionEntity?>(null) }
    var showJsSandboxDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("EXTENSIONS (OPEN VSX)", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            OutlinedButton(
                onClick = onImportVsix,
                modifier = Modifier.height(44.dp).testTag("import_vsix_button")
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(".vsix")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Marketplace", "Installed (${installed.size})", "Logs").forEachIndexed { idx, title ->
                TextButton(onClick = { subTab = idx }) {
                    Text(
                        text = title,
                        color = if (subTab == idx) palette.primary else palette.textSecondary,
                        fontWeight = if (subTab == idx) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        placeholder = { Text("Search Open VSX (themes, snippets)...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("openvsx_search_input")
                    )
                    IconButton(
                        onClick = { onSearch(searchText) },
                        modifier = Modifier.testTag("openvsx_search_button")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search Open VSX", tint = palette.primary)
                    }
                }

                if (isSearching) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Querying open-vsx.org...", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
                if (!marketplaceError.isNullOrBlank()) {
                    Text(marketplaceError, style = MaterialTheme.typography.bodySmall, color = palette.error)
                }

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(marketplaceResults, key = { it.fullId }) { ext ->
                        val isInstalled = installed.any { it.id == ext.fullId }
                        val isInstalling = installingId == ext.fullId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surfaceElevated,
                            modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (ext.iconUrl != null) {
                                    AsyncImage(
                                        model = ext.iconUrl,
                                        contentDescription = ext.displayName,
                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Icon(Icons.Default.Extension, contentDescription = null, tint = palette.primary, modifier = Modifier.size(32.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ext.displayName, style = MaterialTheme.typography.titleSmall, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${ext.fullId} • v${ext.version}", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                                    Text(ext.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isInstalling) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Button(
                                        onClick = { onInstallFromMarketplace(ext) },
                                        enabled = !isInstalled,
                                        modifier = Modifier.height(44.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(if (isInstalled) "Installed" else "Install")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedButton(
                            onClick = { showJsSandboxDialog = true },
                            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("js_sandbox_btn")
                        ) {
                            Text("Test Isolated JS Extension Sandbox")
                        }
                    }
                    if (installed.isEmpty()) {
                        item {
                            Text(
                                "No extensions installed yet. Search Open VSX or import a .vsix package.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                    items(installed, key = { it.id }) { ext ->
                        val compat = runCatching { ExtensionCompatibility.valueOf(ext.compatibility) }
                            .getOrDefault(ExtensionCompatibility.UNSUPPORTED_NODE_RUNTIME)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surfaceElevated,
                            modifier = Modifier.fillMaxWidth().border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${ext.displayName} v${ext.version}", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                                        Text("${ext.id} • ${ext.contributesSummary}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                                    }
                                    Switch(checked = ext.isEnabled, onCheckedChange = { onToggleEnabled(ext.id, it) })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (compat != ExtensionCompatibility.FULLY_SUPPORTED) {
                                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = palette.warning, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = ext.compatibilityNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (compat == ExtensionCompatibility.FULLY_SUPPORTED) palette.success else palette.warning
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    IconButton(onClick = { editingExt = ext }) {
                                        Icon(Icons.Default.Settings, contentDescription = "Extension Settings", tint = palette.textSecondary)
                                    }
                                    IconButton(onClick = { onUninstall(ext) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Uninstall Extension", tint = palette.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(logs) { log ->
                        Text(
                            text = "[${log.level}] ${log.extensionId}: ${log.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                            color = if (log.level == "ERROR") palette.error else palette.textSecondary
                        )
                    }
                }
            }
        }
    }

    if (showJsSandboxDialog) {
        var scriptBody by remember {
            mutableStateOf(
                """
                const active = vscode.workspace.getActiveFile() || "none";
                vscode.window.setStatusBarMessage("Ext Active: " + active);
                vscode.window.showInformationMessage("Sandbox verified on " + active);
                """.trimIndent()
            )
        }
        AlertDialog(
            onDismissRequest = { showJsSandboxDialog = false },
            title = { Text("Isolated JS Extension Sandbox") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Runs simple JS in an isolated WebView (no filesystem/network access) with NovaCode's vscode shim.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = scriptBody,
                        onValueChange = { scriptBody = it },
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRunJsSandbox(context, "novacode.sandbox", scriptBody)
                    showJsSandboxDialog = false
                }) { Text("Run Script") }
            },
            dismissButton = {
                TextButton(onClick = { showJsSandboxDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (editingExt != null) {
        val ext = editingExt!!
        var settingsText by remember(ext.id) { mutableStateOf(ext.settingsJson) }
        AlertDialog(
            onDismissRequest = { editingExt = null },
            title = { Text("${ext.displayName} Settings & Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Activation Events: ${ext.activationEventsJson}", style = MaterialTheme.typography.bodySmall)
                    Text("Dependencies: ${ext.dependenciesJson}", style = MaterialTheme.typography.bodySmall)
                    Text("Sandbox Permissions: ${ext.permissionsJson}", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = settingsText,
                        onValueChange = { settingsText = it },
                        label = { Text("Extension JSON Settings") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateSettings(ext.id, settingsText)
                    editingExt = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingExt = null }) { Text("Close") }
            }
        )
    }
}
