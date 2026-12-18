package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Splitscreen
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.IdePreferencesState
import com.example.domain.editor.SyntaxHighlighter
import com.example.domain.model.BreakpointItem
import com.example.domain.model.CompletionItem
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.EditorTab
import com.example.domain.model.FoldRegion
import com.example.extensions.JsStatusContribution
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalIdePalette
import com.example.ui.viewmodel.EditorTextHelper

@Composable
fun CodeEditorPane(
    openTabs: List<EditorTab>,
    activeTabIndex: Int,
    splitTab: EditorTab?,
    recentlyClosedCount: Int,
    preferences: IdePreferencesState,
    foldRegions: List<FoldRegion>,
    bracketMatch: Pair<Int, Int>?,
    completions: List<CompletionItem>,
    diagnostics: List<DiagnosticItem>,
    breakpoints: List<BreakpointItem>,
    jsStatuses: List<JsStatusContribution>,
    showFindReplace: Boolean,
    findQuery: String,
    replaceQuery: String,
    findUseRegex: Boolean,
    findCaseSensitive: Boolean,
    findWholeWord: Boolean,
    findMatches: List<IntRange>,
    activeFindIndex: Int,
    onSelectTab: (Int) -> Unit,
    onCloseTab: (Int) -> Unit,
    onCloseOthers: (Int) -> Unit,
    onCloseAll: () -> Unit,
    onTogglePinTab: (Int) -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    onReopenClosed: () -> Unit,
    onToggleSplit: () -> Unit,
    onToggleReadOnly: () -> Unit,
    onGoToLine: (Int) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCodingKey: (CodingKeyAction, String, Boolean, Boolean, Boolean) -> Unit,
    onTextChange: (String, Int, Int) -> Unit,
    onSave: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onUpdateFindQuery: (String) -> Unit,
    onUpdateFindOptions: (Boolean?, Boolean?, Boolean?) -> Unit,
    onUpdateReplaceQuery: (String) -> Unit,
    onStepFind: (Int) -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onApplyCompletion: (CompletionItem) -> Unit,
    onToggleFold: (Int) -> Unit,
    onToggleBreakpoint: (String, Int) -> Unit,
    onAddCursorBelow: () -> Unit,
    onClearCursors: () -> Unit,
    onInsertAtAllCursors: (String) -> Unit,
    onGoToDefinition: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    val activeTab = openTabs.getOrNull(activeTabIndex)
    var showGoToLine by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBackground)
    ) {
        if (openTabs.isNotEmpty() || recentlyClosedCount > 0) {
            EditorTabStrip(
                openTabs = openTabs,
                activeTabIndex = activeTabIndex,
                recentlyClosedCount = recentlyClosedCount,
                onSelectTab = onSelectTab,
                onCloseTab = onCloseTab,
                onCloseOthers = onCloseOthers,
                onCloseAll = onCloseAll,
                onTogglePinTab = onTogglePinTab,
                onMoveTab = onMoveTab,
                onReopenClosed = onReopenClosed,
                onToggleSplit = onToggleSplit
            )
        }

        if (activeTab == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Icon(Icons.Default.Code, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No File Open", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text(
                        "Pick a file from Explorer or ask the AI Agent to create one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
            }
            return
        }

        // Editor Action Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = activeTab.language.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = palette.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            IconButton(onClick = onSave, modifier = Modifier.testTag("editor_save_button")) {
                Icon(Icons.Default.Save, contentDescription = "Save File", tint = if (activeTab.isDirty) palette.primary else palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onUndo, enabled = activeTab.undoStack.isNotEmpty(), modifier = Modifier.testTag("editor_undo_btn")) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", tint = if (activeTab.undoStack.isNotEmpty()) palette.textPrimary else palette.textMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onRedo, enabled = activeTab.redoStack.isNotEmpty(), modifier = Modifier.testTag("editor_redo_btn")) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo", tint = if (activeTab.redoStack.isNotEmpty()) palette.textPrimary else palette.textMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onToggleFindReplace, modifier = Modifier.testTag("editor_find_button")) {
                Icon(Icons.Default.FindReplace, contentDescription = "Find & Replace", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }
            TextButton(onClick = { showGoToLine = true }, modifier = Modifier.testTag("goto_line_button")) {
                Text("Ln", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onGoToDefinition, modifier = Modifier.testTag("goto_def_button")) {
                Text("Def", style = MaterialTheme.typography.labelMedium)
            }
            TextButton(onClick = onAddCursorBelow, modifier = Modifier.testTag("add_cursor_button")) {
                Text("+Cursor(${1 + activeTab.extraCursors.size})", style = MaterialTheme.typography.labelMedium)
            }
            if (activeTab.extraCursors.isNotEmpty()) {
                TextButton(onClick = { onInsertAtAllCursors("    ") }) { Text("Indent All", style = MaterialTheme.typography.labelMedium) }
                TextButton(onClick = onClearCursors) { Text("1 Cursor", style = MaterialTheme.typography.labelMedium) }
            }
            foldRegions.firstOrNull()?.let { firstFold ->
                IconButton(onClick = { onToggleFold(firstFold.startLine) }) {
                    Icon(Icons.Default.UnfoldLess, contentDescription = "Toggle Code Fold", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onToggleReadOnly, modifier = Modifier.testTag("readonly_toggle_btn")) {
                Icon(
                    imageVector = if (activeTab.isReadOnly) Icons.Default.Lock else Icons.Default.LockOpen,
                    contentDescription = "Toggle Read-Only",
                    tint = if (activeTab.isReadOnly) palette.warning else palette.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (openTabs.size >= 2 || splitTab != null) {
                IconButton(onClick = onToggleSplit, modifier = Modifier.testTag("split_editor_btn")) {
                    Icon(
                        imageVector = Icons.Default.Splitscreen,
                        contentDescription = "Toggle Split View",
                        tint = if (splitTab != null) palette.primary else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Find & Replace Bar with Regex / Case / Whole-word
        if (showFindReplace) {
            Surface(
                color = palette.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(0.5.dp, palette.border)
                    .padding(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = onUpdateFindQuery,
                            label = { Text("Find (${findMatches.size})") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("find_input")
                        )
                        IconButton(onClick = { onStepFind(-1) }) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous Match", tint = palette.textPrimary)
                        }
                        IconButton(onClick = { onStepFind(1) }) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next Match", tint = palette.textPrimary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = findCaseSensitive,
                            onClick = { onUpdateFindOptions(null, !findCaseSensitive, null) },
                            label = { Text("Aa") }
                        )
                        FilterChip(
                            selected = findWholeWord,
                            onClick = { onUpdateFindOptions(null, null, !findWholeWord) },
                            label = { Text("Word") }
                        )
                        FilterChip(
                            selected = findUseRegex,
                            onClick = { onUpdateFindOptions(!findUseRegex, null, null) },
                            label = { Text(".* Regex") }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = replaceQuery,
                            onValueChange = onUpdateReplaceQuery,
                            label = { Text("Replace") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("replace_input")
                        )
                        TextButton(onClick = onReplaceOne) { Text("Replace") }
                        TextButton(onClick = onReplaceAll) { Text("All") }
                    }
                }
            }
        }

        // Code Completion Strip
        if (completions.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceOverlay)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(completions) { item ->
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = palette.surfaceElevated,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .border(0.5.dp, palette.border, RoundedCornerShape(6.dp))
                            .clickable { onApplyCompletion(item) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.kind.take(1), style = MaterialTheme.typography.labelSmall, color = palette.secondary, fontWeight = FontWeight.Bold)
                            Text(item.label, style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        val fontFamily = remember(preferences.editorFontFamily) {
            when (preferences.editorFontFamily) {
                "Space Grotesk" -> DisplayFontFamily
                "Monospace" -> FontFamily.Monospace
                else -> CodeFontFamily
            }
        }

        // Main Editor Surface (+ optional Split View)
        val currentSplitTab = splitTab
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val sideBySide = currentSplitTab != null && maxWidth >= 600.dp
            if (currentSplitTab != null) {
                if (sideBySide) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        PrimaryEditorSurface(
                            tab = activeTab,
                            preferences = preferences,
                            fontFamily = fontFamily,
                            foldRegions = foldRegions,
                            bracketMatch = bracketMatch,
                            diagnostics = diagnostics,
                            breakpoints = breakpoints,
                            findMatches = findMatches,
                            activeFindIndex = activeFindIndex,
                            onTextChange = onTextChange,
                            onToggleFold = onToggleFold,
                            onToggleBreakpoint = onToggleBreakpoint,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                        ReadOnlySplitViewer(
                            tab = currentSplitTab,
                            fontFamily = fontFamily,
                            fontSizeSp = preferences.editorFontSize,
                            onClose = onToggleSplit,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        PrimaryEditorSurface(
                            tab = activeTab,
                            preferences = preferences,
                            fontFamily = fontFamily,
                            foldRegions = foldRegions,
                            bracketMatch = bracketMatch,
                            diagnostics = diagnostics,
                            breakpoints = breakpoints,
                            findMatches = findMatches,
                            activeFindIndex = activeFindIndex,
                            onTextChange = onTextChange,
                            onToggleFold = onToggleFold,
                            onToggleBreakpoint = onToggleBreakpoint,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                        Box(modifier = Modifier.height(1.dp).fillMaxWidth().background(palette.border))
                        ReadOnlySplitViewer(
                            tab = currentSplitTab,
                            fontFamily = fontFamily,
                            fontSizeSp = preferences.editorFontSize,
                            onClose = onToggleSplit,
                            modifier = Modifier.weight(0.75f).fillMaxWidth()
                        )
                    }
                }
            } else {
                PrimaryEditorSurface(
                    tab = activeTab,
                    preferences = preferences,
                    fontFamily = fontFamily,
                    foldRegions = foldRegions,
                    bracketMatch = bracketMatch,
                    diagnostics = diagnostics,
                    breakpoints = breakpoints,
                    findMatches = findMatches,
                    activeFindIndex = activeFindIndex,
                    onTextChange = onTextChange,
                    onToggleFold = onToggleFold,
                    onToggleBreakpoint = onToggleBreakpoint,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        val (curLineZero, curColZero) = remember(activeTab.content, activeTab.cursorOffset) {
            EditorTextHelper.offsetToLineCol(activeTab.content, activeTab.cursorOffset)
        }
        EditorStatusBar(
            activeTab = activeTab,
            line = curLineZero + 1,
            column = curColZero + 1,
            preferences = preferences,
            jsStatuses = jsStatuses
        )

        if (preferences.showCodingToolbar && !activeTab.isReadOnly) {
            CodingKeyboardToolbar(
                tabSize = preferences.tabSize,
                canUndo = activeTab.undoStack.isNotEmpty(),
                canRedo = activeTab.redoStack.isNotEmpty(),
                onAction = onCodingKey
            )
        }
    }

    if (showGoToLine && activeTab != null) {
        GoToLineDialog(
            maxLine = activeTab.content.lines().size.coerceAtLeast(1),
            onGoToLine = onGoToLine,
            onDismiss = { showGoToLine = false }
        )
    }
}

@Composable
private fun PrimaryEditorSurface(
    tab: EditorTab,
    preferences: IdePreferencesState,
    fontFamily: FontFamily,
    foldRegions: List<FoldRegion>,
    bracketMatch: Pair<Int, Int>?,
    diagnostics: List<DiagnosticItem>,
    breakpoints: List<BreakpointItem>,
    findMatches: List<IntRange>,
    activeFindIndex: Int,
    onTextChange: (String, Int, Int) -> Unit,
    onToggleFold: (Int) -> Unit,
    onToggleBreakpoint: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    val activeFindRange = findMatches.getOrNull(activeFindIndex)
    val highlighted = remember(tab.content, tab.language, palette, bracketMatch, findMatches, activeFindRange) {
        SyntaxHighlighter.highlight(
            text = tab.content,
            language = tab.language,
            palette = palette,
            bracketMatchPair = bracketMatch,
            searchHighlightRanges = findMatches,
            activeSearchRange = activeFindRange
        )
    }
    val visualTransform = remember(highlighted) {
        VisualTransformation { TransformedText(highlighted, OffsetMapping.Identity) }
    }
    val lines = remember(tab.content) { tab.content.lines() }
    val (activeLineIdx, _) = remember(tab.content, tab.cursorOffset) {
        EditorTextHelper.offsetToLineCol(tab.content, tab.cursorOffset)
    }
    val fileDiagnostics = remember(diagnostics, tab.relativePath) {
        diagnostics.filter { it.filePath == tab.relativePath }.groupBy { it.line }
    }
    val fileBreakpoints = remember(breakpoints, tab.relativePath) {
        breakpoints.filter { it.filePath == tab.relativePath }.map { it.line }.toSet()
    }
    val foldStarts = remember(foldRegions) { foldRegions.associateBy { it.startLine } }

    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val fontSizeSp = preferences.editorFontSize.sp
    val lineHeightSp = (preferences.editorFontSize * preferences.editorLineHeightScale).sp
    val rowHeightDp = (preferences.editorFontSize * preferences.editorLineHeightScale + 1f).dp

    Row(modifier = modifier) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(verticalScroll)
                .padding(bottom = 16.dp)
        ) {
            if (preferences.showLineNumbers) {
                Column(
                    modifier = Modifier
                        .background(palette.gutterBackground)
                        .padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    lines.forEachIndexed { idx, _ ->
                        val lineNum = idx + 1
                        val hasBp = lineNum in fileBreakpoints
                        val diags = fileDiagnostics[lineNum].orEmpty()
                        val hasErr = diags.any { it.severity == DiagnosticSeverity.ERROR }
                        val fold = foldStarts[idx]
                        val isFolded = idx in tab.foldedStartLines
                        val isCurrentLine = preferences.highlightActiveLine && idx == activeLineIdx

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .height(rowHeightDp)
                                .background(if (isCurrentLine) palette.surfaceOverlay else palette.gutterBackground)
                                .clickable { onToggleBreakpoint(tab.relativePath, lineNum) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            hasBp -> palette.error
                                            hasErr -> palette.warning
                                            else -> palette.gutterBackground
                                        }
                                    )
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = lineNum.toString(),
                                style = TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = (preferences.editorFontSize - 1.5f).sp,
                                    color = when {
                                        hasErr -> palette.error
                                        isCurrentLine -> palette.primary
                                        else -> palette.textMuted
                                    }
                                )
                            )
                            if (fold != null) {
                                Icon(
                                    imageVector = if (isFolded) Icons.Default.KeyboardArrowRight else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Fold Line $lineNum",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(14.dp).clickable { onToggleFold(idx) }
                                )
                            } else {
                                Spacer(Modifier.width(14.dp))
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (!preferences.wordWrap) Modifier.horizontalScroll(horizontalScroll) else Modifier)
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = TextFieldValue(
                        text = tab.content,
                        selection = TextRange(
                            tab.cursorOffset.coerceIn(0, tab.content.length),
                            tab.selectionEnd.coerceIn(0, tab.content.length)
                        )
                    ),
                    onValueChange = { tfv ->
                        onTextChange(tfv.text, tfv.selection.start, tfv.selection.end)
                    },
                    readOnly = tab.isReadOnly,
                    textStyle = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = fontSizeSp,
                        lineHeight = lineHeightSp,
                        color = palette.textPrimary
                    ),
                    cursorBrush = SolidColor(palette.primary),
                    visualTransformation = visualTransform,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("code_editor_input")
                )
            }
        }

        if (preferences.showMinimap) {
            MinimapStrip(lines = lines, activeLineIndex = activeLineIdx)
        }
    }
}

@Composable
private fun ReadOnlySplitViewer(
    tab: EditorTab,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    val highlighted = remember(tab.content, tab.language, palette) {
        SyntaxHighlighter.highlight(tab.content, tab.language, palette)
    }
    Column(modifier = modifier.background(palette.editorBackground)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("SPLIT: ${tab.relativePath}", style = MaterialTheme.typography.labelSmall, color = palette.secondary)
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Split Pane", tint = palette.textMuted, modifier = Modifier.size(16.dp))
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Text(
                text = highlighted,
                style = TextStyle(fontFamily = fontFamily, fontSize = fontSizeSp.sp, color = palette.textPrimary)
            )
        }
    }
}
