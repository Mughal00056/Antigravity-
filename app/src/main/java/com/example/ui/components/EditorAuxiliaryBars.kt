package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.IdePreferencesState
import com.example.domain.model.EditorTab
import com.example.extensions.JsStatusContribution
import com.example.ui.theme.LocalIdePalette

@Composable
fun EditorTabStrip(
    openTabs: List<EditorTab>,
    activeTabIndex: Int,
    recentlyClosedCount: Int,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onCloseOthers: (Int) -> Unit,
    onCloseAll: () -> Unit,
    onTogglePinTab: (Int) -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    onReopenClosed: () -> Unit,
    onToggleSplit: () -> Unit
) {
    val palette = LocalIdePalette.current
    var menuTabIndex by remember { mutableStateOf<Int?>(null) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(0.5.dp, palette.border)
    ) {
        LazyRow(modifier = Modifier.weight(1f)) {
            itemsIndexed(openTabs, key = { _, t -> t.relativePath }) { idx, tab ->
                val isSelected = idx == activeTabIndex
                Box {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(if (isSelected) palette.editorBackground else palette.surface)
                            .clickable { onSelectTab(idx) }
                            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("editor_tab_${tab.fileName}")
                    ) {
                        if (tab.isPinned) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "Pinned",
                                tint = palette.secondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        if (tab.isReadOnly) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Read-only",
                                tint = palette.warning,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = tab.fileName,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) palette.textPrimary else palette.textSecondary,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        if (tab.isDirty) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(palette.primary)
                            )
                        }
                        IconButton(onClick = { menuTabIndex = idx }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Tab options for ${tab.fileName}",
                                tint = palette.textMuted,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        if (!tab.isPinned) {
                            IconButton(onClick = { onCloseTab(idx) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close ${tab.fileName}",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = menuTabIndex == idx,
                        onDismissRequest = { menuTabIndex = null }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (tab.isPinned) "Unpin Tab" else "Pin Tab") },
                            onClick = {
                                onTogglePinTab(idx)
                                menuTabIndex = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Close") },
                            onClick = {
                                onCloseTab(idx)
                                menuTabIndex = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Close Others") },
                            onClick = {
                                onCloseOthers(idx)
                                menuTabIndex = null
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Close All") },
                            onClick = {
                                onCloseAll()
                                menuTabIndex = null
                            }
                        )
                        if (idx > 0) {
                            DropdownMenuItem(
                                text = { Text("Move Tab Left") },
                                onClick = {
                                    onMoveTab(idx, -1)
                                    menuTabIndex = null
                                }
                            )
                        }
                        if (idx < openTabs.lastIndex) {
                            DropdownMenuItem(
                                text = { Text("Move Tab Right") },
                                onClick = {
                                    onMoveTab(idx, 1)
                                    menuTabIndex = null
                                }
                            )
                        }
                        if (openTabs.size >= 2) {
                            DropdownMenuItem(
                                text = { Text("Toggle Split Editor") },
                                onClick = {
                                    onToggleSplit()
                                    menuTabIndex = null
                                }
                            )
                        }
                    }
                }
            }
        }
        if (recentlyClosedCount > 0) {
            IconButton(onClick = onReopenClosed, modifier = Modifier.testTag("reopen_tab_btn")) {
                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = "Reopen Recently Closed Tab",
                    tint = palette.secondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun MinimapStrip(
    lines: List<String>,
    activeLineIndex: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    Canvas(
        modifier = modifier
            .width(42.dp)
            .fillMaxHeight()
            .background(palette.gutterBackground)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        val visibleLines = lines.take(260)
        if (visibleLines.isEmpty()) return@Canvas
        val step = (size.height / visibleLines.size.coerceAtLeast(1)).coerceIn(2f, 6f)
        visibleLines.forEachIndexed { idx, line ->
            val ratio = (line.trimEnd().length.toFloat() / 80f).coerceIn(0.08f, 1f)
            val y = idx * step
            val isCurrent = idx == activeLineIndex
            if (line.isNotBlank() || isCurrent) {
                drawRect(
                    color = if (isCurrent) palette.primary else palette.textMuted.copy(alpha = 0.45f),
                    topLeft = Offset(0f, y),
                    size = Size(size.width * ratio, (step * 0.72f).coerceAtLeast(1.5f))
                )
            }
        }
    }
}

@Composable
fun EditorStatusBar(
    activeTab: EditorTab,
    line: Int,
    column: Int,
    preferences: IdePreferencesState,
    jsStatuses: List<JsStatusContribution>
) {
    val palette = LocalIdePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .border(0.5.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Ln $line, Col $column",
            style = MaterialTheme.typography.labelSmall,
            color = palette.primary
        )
        Text(
            text = activeTab.language.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textPrimary
        )
        Text(
            text = "UTF-8",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        Text(
            text = "Spaces: ${preferences.tabSize}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary
        )
        if (activeTab.isReadOnly) {
            Text(
                text = if (activeTab.isTruncatedLargeFile) "READ-ONLY (LARGE FILE)" else "READ-ONLY",
                style = MaterialTheme.typography.labelSmall,
                color = palette.warning,
                fontWeight = FontWeight.Bold
            )
        }
        jsStatuses.forEach { js ->
            Text(
                text = "[${js.extensionId}] ${js.text}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.secondary
            )
        }
    }
}

@Composable
fun GoToLineDialog(
    maxLine: Int,
    onGoToLine: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember { mutableStateOf("1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to Line") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Enter a line number (1 – $maxLine):", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("goto_line_input")
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = input.toIntOrNull()?.coerceIn(1, maxLine.coerceAtLeast(1)) ?: 1
                onGoToLine(parsed)
                onDismiss()
            }) { Text("Jump") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
