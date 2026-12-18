package com.example.ui.viewmodel

import com.example.domain.model.EditorTab

object EditorTextHelper {

    private val closingPairs = mapOf(
        '(' to ')',
        '[' to ']',
        '{' to '}',
        '"' to '"',
        '\'' to '\'',
        '`' to '`'
    )

    fun applyAutoCloseIfSingleTypedChar(
        previousText: String,
        newText: String,
        cursor: Int
    ): Pair<String, Int>? {
        if (newText.length != previousText.length + 1) return null
        if (cursor <= 0 || cursor > newText.length) return null
        val typed = newText[cursor - 1]
        val closing = closingPairs[typed] ?: return null
        val afterChar = newText.getOrNull(cursor)
        if (afterChar != null && !afterChar.isWhitespace() && afterChar !in listOf(')', ']', '}', ',', ';')) {
            return null
        }
        val updated = newText.substring(0, cursor) + closing + newText.substring(cursor)
        return updated to cursor
    }

    fun pushUndoSnapshot(tab: EditorTab, maxHistory: Int = 40): EditorTab {
        if (tab.undoStack.lastOrNull() == tab.content) return tab
        return tab.copy(
            undoStack = (tab.undoStack + tab.content).takeLast(maxHistory),
            redoStack = emptyList()
        )
    }

    fun computeFindRanges(
        text: String,
        query: String,
        useRegex: Boolean,
        caseSensitive: Boolean,
        wholeWord: Boolean
    ): List<IntRange> {
        if (query.isBlank() || text.isEmpty()) return emptyList()
        if (useRegex) {
            val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val pattern = if (wholeWord) "\\b(?:$query)\\b" else query
            val regex = runCatching { Regex(pattern, opts) }.getOrNull() ?: return emptyList()
            return regex.findAll(text).take(400).map { it.range }.toList()
        }

        if (wholeWord) {
            val opts = if (caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            val regex = runCatching { Regex("\\b${Regex.escape(query)}\\b", opts) }.getOrNull() ?: return emptyList()
            return regex.findAll(text).take(400).map { it.range }.toList()
        }

        val list = mutableListOf<IntRange>()
        var idx = text.indexOf(query, ignoreCase = !caseSensitive)
        while (idx >= 0 && list.size < 400) {
            list.add(idx until (idx + query.length))
            idx = text.indexOf(query, idx + query.length.coerceAtLeast(1), ignoreCase = !caseSensitive)
        }
        return list
    }

    fun lineToOffset(text: String, oneBasedLine: Int): Int {
        var curLine = 1
        var i = 0
        while (i < text.length && curLine < oneBasedLine) {
            if (text[i] == '\n') curLine++
            i++
        }
        return i
    }

    fun offsetToLineCol(text: String, offset: Int): Pair<Int, Int> {
        val safe = offset.coerceIn(0, text.length)
        var line = 0
        var col = 0
        for (i in 0 until safe) {
            if (text[i] == '\n') {
                line++
                col = 0
            } else {
                col++
            }
        }
        return line to col
    }

    fun lineColToOffset(text: String, targetLine: Int, targetCol: Int): Int {
        val lines = text.lines()
        if (targetLine !in lines.indices) return text.length
        var offset = 0
        for (i in 0 until targetLine) {
            offset += lines[i].length + 1
        }
        return offset + targetCol.coerceAtMost(lines[targetLine].length)
    }

    fun moveVertical(text: String, offset: Int, lineDelta: Int): Int {
        val (curLine, curCol) = offsetToLineCol(text, offset)
        val lines = text.lines()
        val nextLine = (curLine + lineDelta).coerceIn(0, lines.lastIndex.coerceAtLeast(0))
        return lineColToOffset(text, nextLine, curCol)
    }
}
