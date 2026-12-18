package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DebugSessionState
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.EditorTab
import com.example.domain.model.TerminalLineType
import com.example.domain.model.TerminalSessionState
import com.example.domain.terminal.AnsiTextParser
import com.example.domain.terminal.ToolchainReport
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdePalette
import com.example.ui.viewmodel.BottomTab
import com.example.ui.viewmodel.DestructiveCommandPrompt

@Composable
fun BottomPanel(
    activeTab: BottomTab,
    terminalSessions: List<TerminalSessionState>,
    activeTerminalId: String,
    terminalFontSize: Float,
    toolchainReport: ToolchainReport?,
    pendingDestructive: DestructiveCommandPrompt?,
    diagnostics: List<DiagnosticItem>,
    outputLogs: List<String>,
    projectRootPath: String?,
    activeEditorTab: EditorTab?,
    openTabs: List<EditorTab>,
    previewRefreshToken: Int,
    previewLiveReload: Boolean,
    debugState: DebugSessionState,
    onSelectBottomTab: (BottomTab) -> Unit,
    onClosePanel: () -> Unit,
    onAddTerminal: () -> Unit,
    onSelectTerminal: (String) -> Unit,
    onCloseTerminal: (String) -> Unit,
    onSubmitCommand: (String) -> Unit,
    onStopTerminalProcess: () -> Unit,
    onRefreshToolchain: () -> Unit,
    onConfirmDestructive: (Boolean) -> Unit,
    onOpenDiagnostic: (DiagnosticItem) -> Unit,
    onStartDebug: () -> Unit,
    onStepDebug: () -> Unit,
    onStopDebug: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
            .border(0.5.dp, palette.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val label = when (tab) {
                    BottomTab.TERMINAL -> "TERMINAL"
                    BottomTab.PROBLEMS -> "PROBLEMS (${diagnostics.size})"
                    BottomTab.OUTPUT -> "OUTPUT"
                    BottomTab.PREVIEW -> "PREVIEW"
                    BottomTab.DEBUG -> "DEBUG"
                }
                TextButton(
                    onClick = { onSelectBottomTab(tab) },
                    modifier = Modifier.testTag("bottom_tab_${tab.name.lowercase()}")
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) palette.primary else palette.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClosePanel) {
                Icon(Icons.Default.Close, contentDescription = "Hide Bottom Panel", tint = palette.textMuted, modifier = Modifier.size(18.dp))
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeTab) {
                BottomTab.TERMINAL -> TerminalTabContent(
                    sessions = terminalSessions,
                    activeId = activeTerminalId,
                    fontSizeSp = terminalFontSize,
                    toolchainReport = toolchainReport,
                    onAdd = onAddTerminal,
                    onSelect = onSelectTerminal,
                    onClose = onCloseTerminal,
                    onSubmit = onSubmitCommand,
                    onStop = onStopTerminalProcess,
                    onRefreshToolchain = onRefreshToolchain
                )

                BottomTab.PROBLEMS -> ProblemsTabContent(diagnostics, onOpenDiagnostic)

                BottomTab.OUTPUT -> OutputTabContent(outputLogs)

                BottomTab.PREVIEW -> PreviewTabContent(
                    projectRootPath = projectRootPath,
                    activeEditorTab = activeEditorTab,
                    openTabs = openTabs,
                    refreshToken = previewRefreshToken,
                    liveReloadEnabled = previewLiveReload
                )

                BottomTab.DEBUG -> DebugTabContent(
                    debugState = debugState,
                    onStart = onStartDebug,
                    onStep = onStepDebug,
                    onStop = onStopDebug
                )
            }
        }
    }

    if (pendingDestructive != null) {
        AlertDialog(
            onDismissRequest = { onConfirmDestructive(false) },
            title = { Text("Confirm Potentially Destructive Command") },
            text = {
                Text(
                    "Nova Terminal detected a potentially destructive shell command:\n\n${pendingDestructive.command}\n\nDo you want to allow execution?"
                )
            },
            confirmButton = {
                Button(
                    onClick = { onConfirmDestructive(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.error)
                ) { Text("Allow & Run") }
            },
            dismissButton = {
                TextButton(onClick = { onConfirmDestructive(false) }) { Text("Block") }
            }
        )
    }
}

@Composable
private fun TerminalTabContent(
    sessions: List<TerminalSessionState>,
    activeId: String,
    fontSizeSp: Float,
    toolchainReport: ToolchainReport?,
    onAdd: () -> Unit,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onSubmit: (String) -> Unit,
    onStop: () -> Unit,
    onRefreshToolchain: () -> Unit
) {
    val palette = LocalIdePalette.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val active = sessions.firstOrNull { it.id == activeId } ?: sessions.firstOrNull()
    var cmdInput by remember { mutableStateOf("") }
    var showToolchainDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.editorBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(sessions, key = { it.id }) { s ->
                    val sel = s.id == active?.id
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) palette.surfaceOverlay else palette.surfaceElevated)
                            .clickable { onSelect(s.id) }
                            .padding(start = 10.dp)
                    ) {
                        Text(s.title, style = MaterialTheme.typography.labelSmall, color = if (sel) palette.primary else palette.textSecondary)
                        if (sessions.size > 1) {
                            IconButton(onClick = { onClose(s.id) }) {
                                Icon(Icons.Default.Close, contentDescription = "Close Terminal", modifier = Modifier.size(14.dp), tint = palette.textMuted)
                            }
                        } else {
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }
            IconButton(onClick = {
                onRefreshToolchain()
                showToolchainDialog = true
            }, modifier = Modifier.testTag("toolchain_info_btn")) {
                Icon(Icons.Default.Build, contentDescription = "Toolchain & Termux", tint = palette.secondary, modifier = Modifier.size(17.dp))
            }
            if (active != null) {
                IconButton(onClick = {
                    val allText = active.lines.joinToString("\n") { it.text }
                    clipboard.setText(AnnotatedString(allText))
                }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Terminal Output", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    if (clip.isNotBlank()) cmdInput += clip
                }) {
                    Icon(Icons.Default.ContentPaste, contentDescription = "Paste to Terminal", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = { onSubmit("clear") }) {
                    Icon(Icons.Default.ClearAll, contentDescription = "Clear Terminal", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                }
            }
            IconButton(onClick = onAdd, modifier = Modifier.testTag("add_terminal_btn")) {
                Icon(Icons.Default.Add, contentDescription = "New Terminal Session", tint = palette.primary, modifier = Modifier.size(18.dp))
            }
            if (active?.isRunning == true) {
                IconButton(onClick = onStop) {
                    Icon(Icons.Default.Stop, contentDescription = "Stop Process", tint = palette.error, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (active != null) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(active.lines, key = { it.id }) { line ->
                    val defaultColor = when (line.type) {
                        TerminalLineType.COMMAND -> palette.primary
                        TerminalLineType.STDERR -> palette.error
                        TerminalLineType.SYSTEM -> palette.textMuted
                        TerminalLineType.STDOUT -> palette.textPrimary
                    }
                    val rendered = remember(line.text, defaultColor) {
                        AnsiTextParser.parse(line.text, defaultColor)
                    }
                    Text(
                        text = rendered,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = CodeFontFamily,
                            fontSize = fontSizeSp.sp
                        )
                    )
                }
            }

            if (active.commandHistory.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(active.commandHistory.take(6)) { hist ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.surfaceElevated,
                            modifier = Modifier.clickable { cmdInput = hist }
                        ) {
                            Text(
                                text = hist,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                                color = palette.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = cmdInput,
                    onValueChange = { cmdInput = it },
                    placeholder = { Text("Run shell command (pwd, ls, mkdir, help)...") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = CodeFontFamily),
                    modifier = Modifier.weight(1f).testTag("terminal_command_input")
                )
                IconButton(
                    onClick = {
                        if (cmdInput.isNotBlank()) {
                            onSubmit(cmdInput)
                            cmdInput = ""
                        }
                    },
                    modifier = Modifier.testTag("terminal_run_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Execute Command", tint = palette.primary)
                }
            }
        }
    }

    if (showToolchainDialog) {
        AlertDialog(
            onDismissRequest = { showToolchainDialog = false },
            title = { Text("Android Shell & Toolchain") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Shell: ${toolchainReport?.shellPath ?: "/system/bin/sh"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.primary
                    )
                    Text(
                        text = if (toolchainReport?.termuxInstalled == true) {
                            "Termux detected! You can launch Termux for full Linux packages (git, python, node, gcc)."
                        } else {
                            "Built-in Android shell is active. Install Termux if you need external Linux CLI packages."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    LazyColumn(modifier = Modifier.height(180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(toolchainReport?.tools.orEmpty()) { tool ->
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(tool.name, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                                Text(
                                    text = if (tool.isAvailable) tool.pathOrVersion else tool.installHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (tool.isAvailable) palette.success else palette.textMuted
                                )
                            }
                        }
                    }
                    if (toolchainReport?.termuxInstalled == true) {
                        OutlinedButton(
                            onClick = {
                                val intent = context.packageManager.getLaunchIntentForPackage("com.termux")
                                if (intent != null) context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open in Termux")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showToolchainDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ProblemsTabContent(
    diagnostics: List<DiagnosticItem>,
    onOpenDiagnostic: (DiagnosticItem) -> Unit
) {
    val palette = LocalIdePalette.current
    if (diagnostics.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No problems detected in workspace.", style = MaterialTheme.typography.bodySmall, color = palette.success)
        }
        return
    }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(diagnostics) { d ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surfaceElevated)
                    .clickable { onOpenDiagnostic(d) }
                    .padding(10.dp)
            ) {
                Icon(
                    imageVector = if (d.severity == DiagnosticSeverity.ERROR) Icons.Default.ErrorOutline else Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = when (d.severity) {
                        DiagnosticSeverity.ERROR -> palette.error
                        DiagnosticSeverity.WARNING -> palette.warning
                        DiagnosticSeverity.INFO -> palette.info
                    },
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(d.message, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                    Text("${d.filePath}:${d.line}:${d.column} • ${d.source}", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                }
            }
        }
    }
}

@Composable
private fun OutputTabContent(logs: List<String>) {
    val palette = LocalIdePalette.current
    LazyColumn(modifier = Modifier.fillMaxSize().background(palette.editorBackground).padding(10.dp)) {
        items(logs) { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = CodeFontFamily),
                color = if (line.startsWith("✖")) palette.error else if (line.startsWith("✓")) palette.success else palette.textPrimary
            )
        }
    }
}

@Composable
private fun DebugTabContent(
    debugState: DebugSessionState,
    onStart: () -> Unit,
    onStep: () -> Unit,
    onStop: () -> Unit
) {
    val palette = LocalIdePalette.current
    Column(modifier = Modifier.fillMaxSize().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!debugState.isDebugging) {
                Button(onClick = onStart, modifier = Modifier.height(44.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start Debug")
                }
            } else {
                Button(onClick = onStep, modifier = Modifier.height(44.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Step Over (L${debugState.currentLine ?: 1})")
                }
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.error),
                    modifier = Modifier.height(44.dp)
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            }
            Text("Breakpoints: ${debugState.breakpoints.size}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (debugState.isDebugging) {
                item { Text("VARIABLES", style = MaterialTheme.typography.labelSmall, color = palette.primary) }
                items(debugState.variables) { v ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(v.name, style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily), color = palette.secondary)
                        Text("= ${v.value}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily), color = palette.textPrimary)
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    Text("CALL STACK", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                }
                items(debugState.callStack) { frame ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BugReport, contentDescription = null, tint = palette.warning, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(frame, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                }
            } else {
                item {
                    Text(
                        "Tap any line number in the editor gutter to toggle a breakpoint, then tap Start Debug.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
                items(debugState.breakpoints) { bp ->
                    Text("${bp.filePath}:${bp.line}", style = MaterialTheme.typography.labelSmall, color = palette.error)
                }
            }
        }
    }
}
