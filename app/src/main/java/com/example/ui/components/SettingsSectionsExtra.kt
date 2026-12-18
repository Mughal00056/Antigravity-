package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.unit.dp
import com.example.data.fs.StorageBreakdown
import com.example.ui.theme.CustomPaletteConfig
import com.example.ui.theme.LocalIdePalette
import com.example.ui.theme.parseHexColor

@Composable
fun SettingSectionCard(title: String, content: @Composable () -> Unit) {
    val palette = LocalIdePalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surfaceElevated,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = palette.primary)
            content()
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalIdePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun StorageManagementSection(
    breakdown: StorageBreakdown?,
    onRefreshStorage: () -> Unit,
    onClearCache: () -> Unit
) {
    val palette = LocalIdePalette.current
    SettingSectionCard("Storage Management") {
        val wsKb = (breakdown?.workspacesBytes ?: 0L) / 1024L
        val cacheKb = (breakdown?.cacheBytes ?: 0L) / 1024L
        Text("Workspaces total: ${wsKb} KB", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
        Text("App cache: ${cacheKb} KB", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        breakdown?.projectSizes?.entries?.take(6)?.forEach { (projId, bytes) ->
            Text("• $projId: ${bytes / 1024L} KB", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onRefreshStorage, modifier = Modifier.weight(1f).height(44.dp)) {
                Text("Refresh")
            }
            OutlinedButton(onClick = onClearCache, modifier = Modifier.weight(1f).height(44.dp)) {
                Text("Clear Cache")
            }
        }
    }
}

@Composable
fun BackupAndAboutSection(
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val palette = LocalIdePalette.current
    var showLicenses by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingSectionCard("Backup & Restore") {
            Text(
                "Export or import IDE themes, editor settings, AI provider models, and terminal options (excluding encrypted secret keys).",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Export JSON")
                }
                OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f).height(44.dp)) {
                    Text("Restore JSON")
                }
            }
        }

        SettingSectionCard("About & Open-Source Licenses") {
            Text("NovaCode IDE v1.0", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
            Text(
                "Native Android Code Editor & Mobile IDE built with Kotlin, Jetpack Compose, Material 3, Room, DataStore, OkHttp, and Android Keystore AES-256-GCM encryption.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            OutlinedButton(onClick = { showLicenses = true }, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                Text("View Open-Source Licenses")
            }
        }
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Jetpack Compose, Hilt, Room, DataStore — Apache 2.0", style = MaterialTheme.typography.bodySmall)
                    Text("• Kotlin Coroutines & Serialization — Apache 2.0", style = MaterialTheme.typography.bodySmall)
                    Text("• OkHttp & Coil — Apache 2.0", style = MaterialTheme.typography.bodySmall)
                    Text("• Open VSX Registry API — Eclipse Public License 2.0", style = MaterialTheme.typography.bodySmall)
                    Text("• JetBrains Mono & Inter / Space Grotesk — SIL OFL 1.1", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { showLicenses = false }) { Text("Close") } }
        )
    }
}

@Composable
fun CustomThemeEditorDialog(
    initial: CustomPaletteConfig?,
    onSave: (CustomPaletteConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val start = initial ?: CustomPaletteConfig()
    var name by remember { mutableStateOf(start.name) }
    var isDark by remember { mutableStateOf(start.isDark) }
    var bgHex by remember { mutableStateOf(start.backgroundHex) }
    var surfHex by remember { mutableStateOf(start.surfaceHex) }
    var edHex by remember { mutableStateOf(start.editorBackgroundHex) }
    var primHex by remember { mutableStateOf(start.primaryHex) }
    var secHex by remember { mutableStateOf(start.secondaryHex) }
    var kwHex by remember { mutableStateOf(start.syntaxKeywordHex) }
    var strHex by remember { mutableStateOf(start.syntaxStringHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Theme Editor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Theme Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ToggleRow("Dark Mode Palette", isDark) { isDark = it }
                HexFieldRow("Background", bgHex) { bgHex = it }
                HexFieldRow("Surface", surfHex) { surfHex = it }
                HexFieldRow("Editor", edHex) { edHex = it }
                HexFieldRow("Primary", primHex) { primHex = it }
                HexFieldRow("Secondary", secHex) { secHex = it }
                HexFieldRow("Keyword", kwHex) { kwHex = it }
                HexFieldRow("String", strHex) { strHex = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    start.copy(
                        name = name.ifBlank { "Custom Theme" },
                        isDark = isDark,
                        backgroundHex = bgHex,
                        surfaceHex = surfHex,
                        editorBackgroundHex = edHex,
                        primaryHex = primHex,
                        secondaryHex = secHex,
                        syntaxKeywordHex = kwHex,
                        syntaxStringHex = strHex
                    )
                )
                onDismiss()
            }) { Text("Apply Theme") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun HexFieldRow(label: String, hex: String, onChange: (String) -> Unit) {
    val palette = LocalIdePalette.current
    val preview = parseHexColor(hex, palette.primary)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(preview)
                .border(1.dp, palette.border, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = hex,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
    }
}
