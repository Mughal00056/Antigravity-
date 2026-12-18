package com.example.domain.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.example.domain.model.SupportedLanguage
import com.example.ui.theme.IdePalette

object SyntaxHighlighter {

    private const val LARGE_FILE_HIGHLIGHT_CHAR_LIMIT = 140_000

    private val kotlinKeywords = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "in", "is", "as", "private", "public",
        "protected", "internal", "open", "abstract", "override", "sealed", "data",
        "enum", "companion", "suspend", "inline", "lateinit", "by", "true", "false", "null", "this", "super"
    )

    private val javaKeywords = setOf(
        "package", "import", "class", "interface", "enum", "extends", "implements",
        "public", "private", "protected", "static", "final", "abstract", "void",
        "int", "long", "double", "float", "boolean", "char", "byte", "if", "else",
        "switch", "case", "default", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "throws", "new", "true", "false", "null", "this", "super", "var", "record"
    )

    private val pythonKeywords = setOf(
        "def", "class", "import", "from", "as", "if", "elif", "else", "for", "while",
        "break", "continue", "return", "yield", "try", "except", "finally", "raise",
        "with", "pass", "lambda", "async", "await", "in", "is", "not", "and", "or",
        "True", "False", "None", "self", "global", "nonlocal", "match", "case"
    )

    private val jsTsKeywords = setOf(
        "import", "export", "from", "default", "function", "const", "let", "var",
        "class", "interface", "type", "enum", "extends", "implements", "if", "else",
        "switch", "case", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "async", "await", "new", "typeof",
        "instanceof", "true", "false", "null", "undefined", "this", "super", "public", "private", "readonly", "keyof"
    )

    private val dartKeywords = setOf(
        "import", "export", "library", "part", "class", "mixin", "extends", "implements",
        "with", "enum", "abstract", "final", "const", "var", "late", "required",
        "void", "dynamic", "Future", "Stream", "async", "await", "sync", "yield",
        "if", "else", "switch", "case", "for", "while", "do", "return", "break",
        "continue", "try", "catch", "finally", "throw", "true", "false", "null", "this", "super"
    )

    private val phpKeywords = setOf(
        "php", "echo", "print", "function", "class", "interface", "trait", "extends", "implements",
        "public", "private", "protected", "static", "final", "abstract", "namespace", "use",
        "return", "if", "else", "elseif", "switch", "case", "default", "for", "foreach", "while",
        "try", "catch", "finally", "throw", "new", "array", "true", "false", "null", "match", "fn"
    )

    private val cCppKeywords = setOf(
        "include", "define", "ifdef", "ifndef", "endif", "struct", "class", "enum", "union", "typedef",
        "namespace", "using", "template", "typename", "public", "private", "protected", "virtual", "override",
        "const", "constexpr", "static", "extern", "inline", "void", "int", "long", "double", "float", "char", "bool",
        "auto", "if", "else", "switch", "case", "for", "while", "do", "return", "break", "continue", "nullptr", "true", "false", "new", "delete"
    )

    private val csharpKeywords = setOf(
        "using", "namespace", "class", "struct", "interface", "record", "enum", "public", "private", "protected", "internal",
        "static", "readonly", "const", "async", "await", "var", "void", "string", "int", "bool", "double",
        "if", "else", "switch", "case", "for", "foreach", "while", "return", "try", "catch", "finally", "throw", "new", "true", "false", "null"
    )

    private val goKeywords = setOf(
        "package", "import", "func", "type", "struct", "interface", "map", "chan", "var", "const",
        "if", "else", "switch", "case", "default", "for", "range", "return", "break", "continue",
        "go", "defer", "select", "fallthrough", "true", "false", "nil"
    )

    private val rustKeywords = setOf(
        "fn", "let", "mut", "const", "static", "struct", "enum", "trait", "impl", "type", "pub", "mod", "use", "crate",
        "if", "else", "match", "for", "in", "while", "loop", "return", "break", "continue", "async", "await",
        "where", "unsafe", "ref", "move", "self", "Self", "true", "false", "Some", "None", "Ok", "Err"
    )

    private val rubyKeywords = setOf(
        "def", "end", "class", "module", "include", "extend", "require", "require_relative",
        "if", "elsif", "else", "unless", "case", "when", "while", "until", "for", "do", "begin", "rescue", "ensure",
        "return", "yield", "self", "true", "false", "nil", "attr_reader", "attr_accessor"
    )

    private val swiftKeywords = setOf(
        "import", "class", "struct", "enum", "protocol", "extension", "func", "let", "var", "guard", "defer",
        "if", "else", "switch", "case", "default", "for", "in", "while", "repeat", "return", "throw", "throws", "try", "catch",
        "async", "await", "actor", "public", "private", "internal", "fileprivate", "open", "true", "false", "nil", "self"
    )

    private val sqlKeywords = setOf(
        "SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE",
        "ALTER", "DROP", "INDEX", "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP", "BY", "ORDER", "ASC", "DESC",
        "HAVING", "LIMIT", "OFFSET", "AS", "AND", "OR", "NOT", "NULL", "PRIMARY", "KEY", "FOREIGN", "REFERENCES",
        "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table",
        "join", "left", "right", "inner", "on", "group", "by", "order", "limit", "as", "and", "or", "not", "null"
    )

    private val shellKeywords = setOf(
        "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "until", "case", "esac",
        "function", "return", "exit", "export", "local", "readonly", "echo", "printf", "cd", "pwd", "ls", "grep", "awk", "sed", "true", "false"
    )

    private val cssKeywords = setOf(
        "important", "inherit", "initial", "unset", "none", "auto", "block", "flex",
        "grid", "inline", "relative", "absolute", "fixed", "sticky", "solid", "center", "var", "clamp", "calc"
    )

    private val genericKeywords = setOf(
        "import", "export", "from", "class", "struct", "enum", "interface", "fn", "fun", "func", "def", "function",
        "let", "var", "val", "const", "type", "if", "else", "for", "while", "return", "match", "switch", "case",
        "try", "catch", "true", "false", "null", "nil", "none", "module", "package", "resource", "provider"
    )

    fun keywordsFor(language: SupportedLanguage): Set<String> = when (language) {
        SupportedLanguage.KOTLIN, SupportedLanguage.GROOVY, SupportedLanguage.GRADLE, SupportedLanguage.SCALA -> kotlinKeywords
        SupportedLanguage.JAVA -> javaKeywords
        SupportedLanguage.PYTHON -> pythonKeywords
        SupportedLanguage.JAVASCRIPT, SupportedLanguage.TYPESCRIPT, SupportedLanguage.JSX, SupportedLanguage.TSX -> jsTsKeywords
        SupportedLanguage.DART -> dartKeywords
        SupportedLanguage.PHP -> phpKeywords
        SupportedLanguage.C, SupportedLanguage.CPP, SupportedLanguage.OBJECTIVE_C -> cCppKeywords
        SupportedLanguage.CSHARP -> csharpKeywords
        SupportedLanguage.GO -> goKeywords
        SupportedLanguage.RUST -> rustKeywords
        SupportedLanguage.RUBY -> rubyKeywords
        SupportedLanguage.SWIFT -> swiftKeywords
        SupportedLanguage.SQL -> sqlKeywords
        SupportedLanguage.SHELL, SupportedLanguage.POWERSHELL, SupportedLanguage.DOCKERFILE, SupportedLanguage.MAKEFILE -> shellKeywords
        SupportedLanguage.CSS, SupportedLanguage.SCSS, SupportedLanguage.LESS -> cssKeywords
        SupportedLanguage.JSON, SupportedLanguage.FLUTTER_ARB -> setOf("true", "false", "null")
        else -> genericKeywords
    }

    fun highlight(
        text: String,
        language: SupportedLanguage,
        palette: IdePalette,
        bracketMatchPair: Pair<Int, Int>? = null,
        searchHighlightRanges: List<IntRange> = emptyList(),
        activeSearchRange: IntRange? = null
    ): AnnotatedString {
        return buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = palette.textPrimary), 0, text.length)

            if (text.length <= LARGE_FILE_HIGHLIGHT_CHAR_LIMIT) {
                when (language) {
                    SupportedLanguage.MARKDOWN -> highlightMarkdown(text, palette)
                    SupportedLanguage.HTML, SupportedLanguage.XML,
                    SupportedLanguage.SVELTE, SupportedLanguage.VUE, SupportedLanguage.ASTRO -> highlightMarkup(text, palette)
                    SupportedLanguage.JSON, SupportedLanguage.FLUTTER_ARB -> highlightJson(text, palette)
                    SupportedLanguage.CSS, SupportedLanguage.SCSS, SupportedLanguage.LESS -> highlightCss(text, palette)
                    SupportedLanguage.YAML, SupportedLanguage.TOML, SupportedLanguage.INI -> highlightKeyValueConfig(text, palette)
                    SupportedLanguage.PLAIN_TEXT, SupportedLanguage.CSV -> Unit
                    else -> highlightCode(text, language, palette)
                }
            }

            for (range in searchHighlightRanges) {
                val safeStart = range.first.coerceIn(0, text.length)
                val safeEnd = (range.last + 1).coerceIn(safeStart, text.length)
                if (safeEnd > safeStart) {
                    val isCurrent = activeSearchRange == range
                    addStyle(
                        SpanStyle(
                            background = if (isCurrent) palette.warning.copy(alpha = 0.45f)
                            else palette.primary.copy(alpha = 0.22f)
                        ),
                        safeStart,
                        safeEnd
                    )
                }
            }

            if (bracketMatchPair != null) {
                val (a, b) = bracketMatchPair
                if (a in text.indices) {
                    addStyle(
                        SpanStyle(
                            background = palette.bracketMatchBackground,
                            fontWeight = FontWeight.Bold,
                            color = palette.primary
                        ),
                        a,
                        a + 1
                    )
                }
                if (b in text.indices) {
                    addStyle(
                        SpanStyle(
                            background = palette.bracketMatchBackground,
                            fontWeight = FontWeight.Bold,
                            color = palette.primary
                        ),
                        b,
                        b + 1
                    )
                }
            }
        }
    }

    private fun usesHashComments(language: SupportedLanguage): Boolean =
        language in setOf(
            SupportedLanguage.PYTHON,
            SupportedLanguage.RUBY,
            SupportedLanguage.SHELL,
            SupportedLanguage.POWERSHELL,
            SupportedLanguage.DOCKERFILE,
            SupportedLanguage.MAKEFILE,
            SupportedLanguage.PERL,
            SupportedLanguage.R,
            SupportedLanguage.ELIXIR,
            SupportedLanguage.NIM,
            SupportedLanguage.HCL,
            SupportedLanguage.GRAPHQL
        )

    private fun AnnotatedString.Builder.highlightCode(
        text: String,
        language: SupportedLanguage,
        palette: IdePalette
    ) {
        val keywords = keywordsFor(language)
        val hashComments = usesHashComments(language)
        val dashComments = language == SupportedLanguage.SQL || language == SupportedLanguage.LUA || language == SupportedLanguage.HASKELL
        val n = text.length
        var i = 0

        while (i < n) {
            val c = text[i]

            // Line comments
            val isLineComment =
                (hashComments && c == '#') ||
                    (dashComments && c == '-' && i + 1 < n && text[i + 1] == '-') ||
                    (!hashComments && !dashComments && c == '/' && i + 1 < n && text[i + 1] == '/') ||
                    (language == SupportedLanguage.PHP && c == '#')

            if (isLineComment) {
                val end = text.indexOf('\n', i).let { if (it == -1) n else it }
                addStyle(SpanStyle(color = palette.syntaxComment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }

            // Block comments
            if (c == '/' && i + 1 < n && text[i + 1] == '*') {
                val endIdx = text.indexOf("*/", i + 2)
                val end = if (endIdx == -1) n else endIdx + 2
                addStyle(SpanStyle(color = palette.syntaxComment, fontStyle = FontStyle.Italic), i, end)
                i = end
                continue
            }

            // Python triple-quoted strings
            if (language == SupportedLanguage.PYTHON &&
                ((i + 2 < n && text[i] == '"' && text[i + 1] == '"' && text[i + 2] == '"') ||
                    (i + 2 < n && text[i] == '\'' && text[i + 1] == '\'' && text[i + 2] == '\''))
            ) {
                val delim = text.substring(i, i + 3)
                val close = text.indexOf(delim, i + 3)
                val end = if (close == -1) n else close + 3
                addStyle(SpanStyle(color = palette.syntaxString), i, end)
                i = end
                continue
            }

            // Strings
            if (c == '"' || c == '\'' || c == '`') {
                var j = i + 1
                while (j < n) {
                    if (text[j] == '\\' && j + 1 < n) {
                        j += 2
                        continue
                    }
                    if (text[j] == c) {
                        j++
                        break
                    }
                    if (c != '`' && text[j] == '\n') break
                    j++
                }
                addStyle(SpanStyle(color = palette.syntaxString), i, j)
                i = j
                continue
            }

            // PHP / Shell variables ($foo)
            if (c == '$' && i + 1 < n && (text[i + 1].isLetter() || text[i + 1] == '_')) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                addStyle(SpanStyle(color = palette.syntaxAttribute), i, j)
                i = j
                continue
            }

            // Annotations / Decorators / Preprocessor (#include)
            if ((c == '@' || (language in setOf(SupportedLanguage.C, SupportedLanguage.CPP, SupportedLanguage.CSHARP, SupportedLanguage.OBJECTIVE_C) && c == '#')) &&
                i + 1 < n && text[i + 1].isLetter()
            ) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                addStyle(SpanStyle(color = palette.syntaxAnnotation), i, j)
                i = j
                continue
            }

            // Numbers
            if (c.isDigit()) {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '.' || text[j] == '_')) j++
                addStyle(SpanStyle(color = palette.syntaxNumber), i, j)
                i = j
                continue
            }

            // Identifiers & Keywords
            if (c.isLetter() || c == '_') {
                var j = i + 1
                while (j < n && (text[j].isLetterOrDigit() || text[j] == '_')) j++
                val word = text.substring(i, j)
                when {
                    word in keywords -> addStyle(
                        SpanStyle(color = palette.syntaxKeyword, fontWeight = FontWeight.Medium),
                        i,
                        j
                    )
                    word.first().isUpperCase() -> addStyle(
                        SpanStyle(color = palette.syntaxType),
                        i,
                        j
                    )
                    j < n && text[j] == '(' -> addStyle(
                        SpanStyle(color = palette.syntaxFunction),
                        i,
                        j
                    )
                }
                i = j
                continue
            }

            if (c in "{}()[]+-*/=<>!&|?:.,;") {
                addStyle(SpanStyle(color = palette.syntaxOperator), i, i + 1)
            }
            i++
        }
    }

    private fun AnnotatedString.Builder.highlightKeyValueConfig(text: String, palette: IdePalette) {
        val commentRegex = Regex("(?m)^\\s*[#;].*$")
        val sectionRegex = Regex("(?m)^\\s*\\[[^\\]]+\\]")
        val keyRegex = Regex("(?m)^\\s*([A-Za-z0-9_.-]+)\\s*[:=]")
        val stringRegex = Regex("\"[^\"]*\"|'[^']*'")
        val boolNumRegex = Regex("\\b(true|false|null|\\d+(?:\\.\\d+)?)\\b")

        keyRegex.findAll(text).forEach { m ->
            val g = m.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = palette.syntaxType, fontWeight = FontWeight.Medium), g.range.first, g.range.last + 1)
        }
        sectionRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxKeyword, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
        }
        boolNumRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxNumber), it.range.first, it.range.last + 1)
        }
        stringRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxString), it.range.first, it.range.last + 1)
        }
        commentRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.highlightJson(text: String, palette: IdePalette) {
        val keyRegex = Regex("\"([^\"\\\\]|\\\\.)*\"\\s*:")
        val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"")
        val numberRegex = Regex("-?\\b\\d+(\\.\\d+)?([eE][+-]?\\d+)?\\b")
        val boolNullRegex = Regex("\\b(true|false|null)\\b")

        stringRegex.findAll(text).forEach { match ->
            addStyle(SpanStyle(color = palette.syntaxString), match.range.first, match.range.last + 1)
        }
        keyRegex.findAll(text).forEach { match ->
            val colonIdx = match.value.lastIndexOf(':')
            addStyle(
                SpanStyle(color = palette.syntaxType, fontWeight = FontWeight.Medium),
                match.range.first,
                match.range.first + colonIdx
            )
        }
        numberRegex.findAll(text).forEach { match ->
            addStyle(SpanStyle(color = palette.syntaxNumber), match.range.first, match.range.last + 1)
        }
        boolNullRegex.findAll(text).forEach { match ->
            addStyle(SpanStyle(color = palette.syntaxKeyword, fontWeight = FontWeight.Medium), match.range.first, match.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.highlightMarkup(text: String, palette: IdePalette) {
        val commentRegex = Regex("<!--[\\s\\S]*?-->")
        val tagRegex = Regex("</?[a-zA-Z0-9_:-]+|/?\\s*>")
        val attrRegex = Regex("\\s([a-zA-Z0-9_:-]+)=")
        val stringRegex = Regex("\"[^\"]*\"|'[^']*'")

        tagRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxTag, fontWeight = FontWeight.Medium), it.range.first, it.range.last + 1)
        }
        attrRegex.findAll(text).forEach {
            val g = it.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = palette.syntaxAttribute), g.range.first, g.range.last + 1)
        }
        stringRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxString), it.range.first, it.range.last + 1)
        }
        commentRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.highlightCss(text: String, palette: IdePalette) {
        val commentRegex = Regex("/\\*[\\s\\S]*?\\*/")
        val propRegex = Regex("([a-zA-Z-]+)\\s*:")
        val colorHexRegex = Regex("#[0-9a-fA-F]{3,8}\\b")
        val numberUnitRegex = Regex("\\b\\d+(\\.\\d+)?(px|rem|em|vh|vw|%|s|ms)?\\b")
        val selectorRegex = Regex("([.#]?[a-zA-Z_][a-zA-Z0-9_-]*)\\s*\\{")

        selectorRegex.findAll(text).forEach {
            val g = it.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = palette.syntaxFunction, fontWeight = FontWeight.Medium), g.range.first, g.range.last + 1)
        }
        propRegex.findAll(text).forEach {
            val g = it.groups[1] ?: return@forEach
            addStyle(SpanStyle(color = palette.syntaxType), g.range.first, g.range.last + 1)
        }
        numberUnitRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxNumber), it.range.first, it.range.last + 1)
        }
        colorHexRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxString), it.range.first, it.range.last + 1)
        }
        commentRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxComment, fontStyle = FontStyle.Italic), it.range.first, it.range.last + 1)
        }
    }

    private fun AnnotatedString.Builder.highlightMarkdown(text: String, palette: IdePalette) {
        val headingRegex = Regex("(?m)^#{1,6}\\s+.*$")
        val codeBlockRegex = Regex("```[\\s\\S]*?```|`[^`]+`")
        val boldRegex = Regex("\\*\\*[^*]+\\*\\*")
        val linkRegex = Regex("\\[[^\\]]+\\]\\([^)]+\\)")

        headingRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.primary, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
        }
        boldRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxKeyword, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
        }
        linkRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxFunction), it.range.first, it.range.last + 1)
        }
        codeBlockRegex.findAll(text).forEach {
            addStyle(SpanStyle(color = palette.syntaxString, background = palette.surfaceElevated), it.range.first, it.range.last + 1)
        }
    }
}
