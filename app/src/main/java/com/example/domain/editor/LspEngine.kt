package com.example.domain.editor

import com.example.domain.model.CompletionItem
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.ExtensionSnippet
import com.example.domain.model.FoldRegion
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.SymbolLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LspEngine @Inject constructor() {

    fun findMatchingBracket(text: String, cursorOffset: Int): Pair<Int, Int>? {
        if (text.isEmpty()) return null
        val checkOffsets = listOf(cursorOffset - 1, cursorOffset).filter { it in text.indices }
        for (pos in checkOffsets) {
            val ch = text[pos]
            val match = when (ch) {
                '(' -> scanForward(text, pos, '(', ')')
                '[' -> scanForward(text, pos, '[', ']')
                '{' -> scanForward(text, pos, '{', '}')
                ')' -> scanBackward(text, pos, '(', ')')
                ']' -> scanBackward(text, pos, '[', ']')
                '}' -> scanBackward(text, pos, '{', '}')
                else -> null
            }
            if (match != null) return pos to match
        }
        return null
    }

    private fun scanForward(text: String, start: Int, open: Char, close: Char): Int? {
        var depth = 0
        for (i in start until text.length) {
            if (text[i] == open) depth++
            else if (text[i] == close) {
                depth--
                if (depth == 0) return i
            }
        }
        return null
    }

    private fun scanBackward(text: String, start: Int, open: Char, close: Char): Int? {
        var depth = 0
        for (i in start downTo 0) {
            if (text[i] == close) depth++
            else if (text[i] == open) {
                depth--
                if (depth == 0) return i
            }
        }
        return null
    }

    fun computeAutoIndent(text: String, cursorOffset: Int, tabSize: Int): String {
        val safeCursor = cursorOffset.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', (safeCursor - 1).coerceAtLeast(0)).let { if (it == -1) 0 else it + 1 }
        val currentLineUpToCursor = text.substring(lineStart, safeCursor)
        val baseIndent = currentLineUpToCursor.takeWhile { it == ' ' || it == '\t' }
        val trimmed = currentLineUpToCursor.trimEnd()
        val extra = if (trimmed.endsWith("{") || trimmed.endsWith(":") || trimmed.endsWith("(") || trimmed.endsWith("[")) {
            " ".repeat(tabSize)
        } else ""
        return "\n$baseIndent$extra"
    }

    fun computeFoldRegions(text: String, language: SupportedLanguage): List<FoldRegion> {
        if (!language.supportsFolding) return emptyList()
        val lines = text.lines()
        val regions = mutableListOf<FoldRegion>()

        if (language == SupportedLanguage.PYTHON) {
            var i = 0
            while (i < lines.size) {
                val trimmed = lines[i].trim()
                if ((trimmed.startsWith("def ") || trimmed.startsWith("class ")) && trimmed.endsWith(":")) {
                    val baseIndent = lines[i].takeWhile { it == ' ' }.length
                    var end = i
                    for (j in i + 1 until lines.size) {
                        val l = lines[j]
                        if (l.isBlank()) continue
                        val indent = l.takeWhile { it == ' ' }.length
                        if (indent <= baseIndent) break
                        end = j
                    }
                    if (end > i + 1) {
                        regions.add(FoldRegion(startLine = i, endLine = end, label = trimmed))
                    }
                }
                i++
            }
            return regions
        }

        val stack = ArrayDeque<Pair<Int, String>>()
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.contains("{") && !trimmed.contains("}")) {
                stack.addLast(idx to trimmed.take(40))
            } else if (trimmed.contains("}") && !trimmed.contains("{") && stack.isNotEmpty()) {
                val (startLine, label) = stack.removeLast()
                if (idx - startLine >= 2) {
                    regions.add(FoldRegion(startLine = startLine, endLine = idx, label = label))
                }
            }
        }
        return regions.sortedBy { it.startLine }
    }

    fun analyzeFile(
        filePath: String,
        content: String,
        language: SupportedLanguage
    ): List<DiagnosticItem> {
        val diagnostics = mutableListOf<DiagnosticItem>()
        val lines = content.lines()

        // 1. JSON validation
        if (language == SupportedLanguage.JSON) {
            val trimmed = content.trim()
            if (trimmed.isNotEmpty()) {
                try {
                    kotlinx.serialization.json.Json.parseToJsonElement(trimmed)
                } catch (e: Exception) {
                    val msg = e.message ?: "Invalid JSON syntax"
                    val lineMatch = Regex("offset (\\d+)").find(msg)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    val line = content.take(lineMatch.coerceIn(0, content.length)).count { it == '\n' } + 1
                    diagnostics.add(
                        DiagnosticItem(
                            filePath = filePath,
                            line = line,
                            column = 1,
                            message = msg.take(140),
                            severity = DiagnosticSeverity.ERROR,
                            source = "json-lsp"
                        )
                    )
                }
            }
        }

        // 2. Bracket balance check
        if (language != SupportedLanguage.MARKDOWN && language != SupportedLanguage.PLAIN_TEXT) {
            data class BracketPos(val ch: Char, val line: Int, val col: Int)
            val stack = ArrayDeque<BracketPos>()
            var inSingle = false
            var inDouble = false
            lines.forEachIndexed { lineIdx, lineText ->
                var col = 0
                while (col < lineText.length) {
                    val c = lineText[col]
                    if (c == '\\') {
                        col += 2
                        continue
                    }
                    if (!inDouble && c == '\'') inSingle = !inSingle
                    else if (!inSingle && c == '"') inDouble = !inDouble
                    else if (!inSingle && !inDouble) {
                        if (language != SupportedLanguage.PYTHON && c == '/' && col + 1 < lineText.length && lineText[col + 1] == '/') {
                            break
                        }
                        if (language == SupportedLanguage.PYTHON && c == '#') break
                        when (c) {
                            '(', '[', '{' -> stack.addLast(BracketPos(c, lineIdx + 1, col + 1))
                            ')', ']', '}' -> {
                                val expected = when (c) {
                                    ')' -> '('
                                    ']' -> '['
                                    else -> '{'
                                }
                                if (stack.isEmpty() || stack.last().ch != expected) {
                                    diagnostics.add(
                                        DiagnosticItem(
                                            filePath = filePath,
                                            line = lineIdx + 1,
                                            column = col + 1,
                                            message = "Unmatched closing '$c'",
                                            severity = DiagnosticSeverity.ERROR
                                        )
                                    )
                                } else {
                                    stack.removeLast()
                                }
                            }
                        }
                    }
                    col++
                }
                inSingle = false
                inDouble = false
            }
            for (unclosed in stack) {
                diagnostics.add(
                    DiagnosticItem(
                        filePath = filePath,
                        line = unclosed.line,
                        column = unclosed.col,
                        message = "Unclosed '${unclosed.ch}'",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }

        // 3. Python def/class missing colon + TODO/FIXME markers
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (language == SupportedLanguage.PYTHON &&
                (trimmed.startsWith("def ") || trimmed.startsWith("class ")) &&
                !trimmed.endsWith(":") && !trimmed.contains("#")
            ) {
                diagnostics.add(
                    DiagnosticItem(
                        filePath = filePath,
                        line = idx + 1,
                        column = line.length,
                        message = "Expected ':' at end of Python declaration",
                        severity = DiagnosticSeverity.ERROR,
                        source = "python-lsp"
                    )
                )
            }
            if (trimmed.contains("TODO") || trimmed.contains("FIXME")) {
                diagnostics.add(
                    DiagnosticItem(
                        filePath = filePath,
                        line = idx + 1,
                        column = 1,
                        message = trimmed.take(80),
                        severity = DiagnosticSeverity.INFO,
                        source = "nova-analyzer"
                    )
                )
            }
            if (trimmed.startsWith("<<<<<<<") || trimmed.startsWith(">>>>>>>")) {
                diagnostics.add(
                    DiagnosticItem(
                        filePath = filePath,
                        line = idx + 1,
                        column = 1,
                        message = "Unresolved Git merge conflict marker",
                        severity = DiagnosticSeverity.ERROR,
                        source = "git-diagnostics"
                    )
                )
            }
        }

        return diagnostics
    }

    suspend fun indexWorkspaceSymbols(
        files: Map<String, String>
    ): List<SymbolLocation> = withContext(Dispatchers.Default) {
        val symbolPatterns = listOf(
            Regex("""^\s*(?:public|private|internal|open|abstract|sealed|data|export)?\s*(class|interface|object|enum|struct|mixin)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
            Regex("""^\s*(?:suspend|override|private|public|internal|export|async)?\s*(?:fun|function|def)\s+([A-Za-z_][A-Za-z0-9_]*)"""),
            Regex("""^\s*(?:export\s+)?(?:type|const|val|let)\s+([A-Za-z_][A-Za-z0-9_]*)\s*[=:]""")
        )
        val symbols = mutableListOf<SymbolLocation>()
        for ((path, content) in files) {
            content.lines().forEachIndexed { idx, line ->
                for (regex in symbolPatterns) {
                    val m = regex.find(line)
                    if (m != null) {
                        val groups = m.groupValues
                        val kind = if (groups.size >= 3) groups[1] else "symbol"
                        val name = groups.last()
                        if (name.length >= 2) {
                            symbols.add(
                                SymbolLocation(
                                    name = name,
                                    kind = kind,
                                    filePath = path,
                                    line = idx + 1,
                                    signature = line.trim().take(72)
                                )
                            )
                        }
                        break
                    }
                }
            }
        }
        symbols
    }

    fun getWordAtOffset(text: String, offset: Int): Pair<String, IntRange>? {
        if (text.isEmpty()) return null
        val safe = offset.coerceIn(0, text.length)
        var start = safe
        while (start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] == '_')) start--
        var end = safe
        while (end < text.length && (text[end].isLetterOrDigit() || text[end] == '_')) end++
        if (start >= end) return null
        return text.substring(start, end) to (start until end)
    }

    fun suggestCompletions(
        text: String,
        cursorOffset: Int,
        language: SupportedLanguage,
        workspaceSymbols: List<SymbolLocation>,
        extensionSnippets: List<ExtensionSnippet>
    ): List<CompletionItem> {
        val wordPair = getWordAtOffset(text, cursorOffset)
        val prefix = wordPair?.first.orEmpty()
        if (prefix.isBlank()) return emptyList()

        val results = mutableListOf<CompletionItem>()

        // 1. Snippets from VS Code extensions + built-in snippets
        val builtInSnippets = builtInSnippetsFor(language)
        (extensionSnippets.filter {
            it.language.equals(language.name, ignoreCase = true) ||
                it.language.equals(language.displayName, ignoreCase = true) ||
                it.language in language.extensions
        } + builtInSnippets)
            .filter { it.prefix.startsWith(prefix, ignoreCase = true) }
            .take(6)
            .forEach { snippet ->
                results.add(
                    CompletionItem(
                        label = snippet.prefix,
                        insertText = snippet.body,
                        detail = snippet.description.ifBlank { "Snippet (${snippet.extensionId})" },
                        kind = "Snippet",
                        isSnippet = true
                    )
                )
            }

        // 2. Workspace symbols
        workspaceSymbols
            .filter { it.name.startsWith(prefix, ignoreCase = true) && it.name != prefix }
            .distinctBy { it.name }
            .take(8)
            .forEach { sym ->
                results.add(
                    CompletionItem(
                        label = sym.name,
                        insertText = sym.name,
                        detail = "${sym.kind} in ${sym.filePath}:${sym.line}",
                        kind = "Symbol"
                    )
                )
            }

        // 3. Keywords
        SyntaxHighlighter.keywordsFor(language)
            .filter { it.startsWith(prefix, ignoreCase = true) && it != prefix }
            .take(8)
            .forEach { kw ->
                results.add(
                    CompletionItem(
                        label = kw,
                        insertText = kw,
                        detail = "${language.displayName} keyword",
                        kind = "Keyword"
                    )
                )
            }

        return results.take(14)
    }

    /**
     * Builds a real LSP JSON-RPC 2.0 request payload for external LSP bridges.
     */
    fun buildLspJsonRpcRequest(id: Int, method: String, params: JSONObject): String {
        return JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", id)
            put("method", method)
            put("params", params)
        }.toString()
    }

    private fun builtInSnippetsFor(language: SupportedLanguage): List<ExtensionSnippet> = when (language) {
        SupportedLanguage.KOTLIN -> listOf(
            ExtensionSnippet("nova.builtin", "kotlin", "fun", "fun name(param: String): Unit {\n    \n}", "Kotlin function"),
            ExtensionSnippet("nova.builtin", "kotlin", "data", "data class Model(\n    val id: String\n)", "Kotlin data class"),
            ExtensionSnippet("nova.builtin", "kotlin", "comp", "@Composable\nfun ComponentName(modifier: Modifier = Modifier) {\n    \n}", "Jetpack Compose Composable")
        )
        SupportedLanguage.PYTHON -> listOf(
            ExtensionSnippet("nova.builtin", "python", "def", "def function_name(arg: str) -> None:\n    pass", "Python function"),
            ExtensionSnippet("nova.builtin", "python", "main", "if __name__ == \"__main__\":\n    main()", "Python main guard")
        )
        SupportedLanguage.TYPESCRIPT, SupportedLanguage.JAVASCRIPT -> listOf(
            ExtensionSnippet("nova.builtin", "typescript", "fn", "export async function handler(input: unknown): Promise<void> {\n  \n}", "Async exported function"),
            ExtensionSnippet("nova.builtin", "typescript", "clg", "console.log()", "Console log")
        )
        else -> emptyList()
    }
}
