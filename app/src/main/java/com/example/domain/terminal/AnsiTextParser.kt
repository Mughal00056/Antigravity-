package com.example.domain.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

object AnsiTextParser {

    private val ansiRegex = Regex("\u001B\\[([0-9;]*)m")

    fun parse(input: String, defaultColor: Color): AnnotatedString {
        if (!input.contains('\u001B')) {
            return AnnotatedString(input)
        }
        return buildAnnotatedString {
            var currentColor = defaultColor
            var isBold = false
            var lastIdx = 0

            for (match in ansiRegex.findAll(input)) {
                if (match.range.first > lastIdx) {
                    val segment = input.substring(lastIdx, match.range.first)
                    val start = length
                    append(segment)
                    addStyle(
                        SpanStyle(
                            color = currentColor,
                            fontWeight = if (isBold) FontWeight.Bold else null
                        ),
                        start,
                        length
                    )
                }

                val codes = match.groupValues[1].split(";").mapNotNull { it.toIntOrNull() }
                if (codes.isEmpty() || 0 in codes) {
                    currentColor = defaultColor
                    isBold = false
                }
                for (code in codes) {
                    when (code) {
                        1 -> isBold = true
                        22 -> isBold = false
                        30 -> currentColor = Color(0xFF475569)
                        31, 91 -> currentColor = Color(0xFFF87171)
                        32, 92 -> currentColor = Color(0xFF34D399)
                        33, 93 -> currentColor = Color(0xFFFBBF24)
                        34, 94 -> currentColor = Color(0xFF60A5FA)
                        35, 95 -> currentColor = Color(0xFFC084FC)
                        36, 96 -> currentColor = Color(0xFF22D3EE)
                        37, 97 -> currentColor = Color(0xFFF1F5F9)
                        39 -> currentColor = defaultColor
                    }
                }
                lastIdx = match.range.last + 1
            }

            if (lastIdx < input.length) {
                val start = length
                append(input.substring(lastIdx))
                addStyle(
                    SpanStyle(
                        color = currentColor,
                        fontWeight = if (isBold) FontWeight.Bold else null
                    ),
                    start,
                    length
                )
            }
        }
    }
}
