package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdePalette

enum class CodingKeyAction {
    INSERT_TEXT,
    TAB,
    ESCAPE,
    MOVE_LEFT,
    MOVE_RIGHT,
    MOVE_UP,
    MOVE_DOWN,
    UNDO,
    REDO,
    SAVE
}

data class CodingKeySpec(
    val label: String,
    val insertText: String = "",
    val action: CodingKeyAction = CodingKeyAction.INSERT_TEXT
)

@Composable
fun CodingKeyboardToolbar(
    tabSize: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    onAction: (action: CodingKeyAction, payload: String, ctrl: Boolean, alt: Boolean, shift: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var shiftActive by remember { mutableStateOf(false) }

    val symbolKeys = remember(tabSize) {
        listOf(
            CodingKeySpec("Tab", " ".repeat(tabSize), CodingKeyAction.TAB),
            CodingKeySpec("Esc", "", CodingKeyAction.ESCAPE),
            CodingKeySpec("←", "", CodingKeyAction.MOVE_LEFT),
            CodingKeySpec("↓", "", CodingKeyAction.MOVE_DOWN),
            CodingKeySpec("↑", "", CodingKeyAction.MOVE_UP),
            CodingKeySpec("→", "", CodingKeyAction.MOVE_RIGHT),
            CodingKeySpec("Undo", "", CodingKeyAction.UNDO),
            CodingKeySpec("Redo", "", CodingKeyAction.REDO),
            CodingKeySpec("(", "("),
            CodingKeySpec(")", ")"),
            CodingKeySpec("[", "["),
            CodingKeySpec("]", "]"),
            CodingKeySpec("{", "{"),
            CodingKeySpec("}", "}"),
            CodingKeySpec("\"", "\""),
            CodingKeySpec("'", "'"),
            CodingKeySpec(";", ";"),
            CodingKeySpec(":", ":"),
            CodingKeySpec("=", "="),
            CodingKeySpec("/", "/"),
            CodingKeySpec("\\", "\\"),
            CodingKeySpec("<", "<"),
            CodingKeySpec(">", ">"),
            CodingKeySpec("|", "|"),
            CodingKeySpec("_", "_"),
            CodingKeySpec("$", "$"),
            CodingKeySpec("&", "&"),
            CodingKeySpec("#", "#")
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(0.5.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("coding_keyboard_toolbar"),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModifierKeyChip("Ctrl", ctrlActive) { ctrlActive = !ctrlActive }
        ModifierKeyChip("Alt", altActive) { altActive = !altActive }
        ModifierKeyChip("Shift", shiftActive) { shiftActive = !shiftActive }

        symbolKeys.forEach { spec ->
            val enabled = when (spec.action) {
                CodingKeyAction.UNDO -> canUndo
                CodingKeyAction.REDO -> canRedo
                else -> true
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.surfaceElevated)
                    .border(0.5.dp, palette.border, RoundedCornerShape(6.dp))
                    .clickable(enabled = enabled) {
                        val effectiveAction = if (ctrlActive && spec.label.equals("s", true)) {
                            CodingKeyAction.SAVE
                        } else spec.action
                        onAction(effectiveAction, spec.insertText, ctrlActive, altActive, shiftActive)
                        ctrlActive = false
                        altActive = false
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("coding_key_${spec.label}")
            ) {
                Text(
                    text = spec.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = CodeFontFamily),
                    color = if (enabled) palette.textPrimary else palette.textMuted,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ModifierKeyChip(
    label: String,
    active: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalIdePalette.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) palette.primary.copy(alpha = 0.22f) else palette.surfaceOverlay)
            .border(
                width = if (active) 1.dp else 0.5.dp,
                color = if (active) palette.primary else palette.border,
                shape = RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) palette.primary else palette.textSecondary,
            fontWeight = FontWeight.Bold
        )
    }
}
