package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SupportedLanguage(
    val displayName: String,
    val extensions: List<String>,
    val lineComment: String,
    val supportsFolding: Boolean = true
) {
    HTML("HTML", listOf("html", "htm", "xhtml"), "<!--"),
    CSS("CSS", listOf("css"), "/*"),
    SCSS("SCSS", listOf("scss", "sass"), "//"),
    LESS("Less", listOf("less"), "//"),
    JAVASCRIPT("JavaScript", listOf("js", "mjs", "cjs"), "//"),
    TYPESCRIPT("TypeScript", listOf("ts", "mts", "cts"), "//"),
    JSX("JSX", listOf("jsx"), "//"),
    TSX("TSX", listOf("tsx"), "//"),
    JSON("JSON", listOf("json", "jsonc", "json5"), "//"),
    XML("XML", listOf("xml", "svg", "plist", "pom"), "<!--"),
    KOTLIN("Kotlin", listOf("kt", "kts"), "//"),
    JAVA("Java", listOf("java"), "//"),
    PYTHON("Python", listOf("py", "pyw", "pyi"), "#"),
    PHP("PHP", listOf("php", "phtml"), "//"),
    C("C", listOf("c", "h"), "//"),
    CPP("C++", listOf("cpp", "cc", "cxx", "hpp", "hh", "hxx"), "//"),
    CSHARP("C#", listOf("cs", "csx"), "//"),
    DART("Dart", listOf("dart"), "//"),
    FLUTTER_ARB("Flutter ARB", listOf("arb"), "//"),
    SQL("SQL", listOf("sql", "sqlite", "ddl", "dml"), "--", supportsFolding = false),
    MARKDOWN("Markdown", listOf("md", "markdown", "mdx"), "<!--", supportsFolding = false),
    YAML("YAML", listOf("yaml", "yml"), "#"),
    TOML("TOML", listOf("toml"), "#"),
    SHELL("Shell / Bash", listOf("sh", "bash", "zsh", "fish", "ksh"), "#"),
    GO("Go", listOf("go", "mod"), "//"),
    RUST("Rust", listOf("rs"), "//"),
    RUBY("Ruby", listOf("rb", "rake", "gemspec"), "#"),
    SWIFT("Swift", listOf("swift"), "//"),
    GRAPHQL("GraphQL", listOf("graphql", "gql"), "#"),
    DOCKERFILE("Dockerfile", listOf("dockerfile"), "#", supportsFolding = false),
    MAKEFILE("Makefile", listOf("mk", "mak", "makefile"), "#"),
    GROOVY("Groovy", listOf("groovy", "gvy"), "//"),
    GRADLE("Gradle", listOf("gradle"), "//"),
    SCALA("Scala", listOf("scala", "sc"), "//"),
    ELIXIR("Elixir", listOf("ex", "exs"), "#"),
    ERLANG("Erlang", listOf("erl", "hrl"), "%"),
    HASKELL("Haskell", listOf("hs", "lhs"), "--"),
    LUA("Lua", listOf("lua"), "--"),
    PERL("Perl", listOf("pl", "pm"), "#"),
    R("R", listOf("r", "rmd"), "#"),
    OBJECTIVE_C("Objective-C", listOf("m", "mm"), "//"),
    POWERSHELL("PowerShell", listOf("ps1", "psm1", "psd1"), "#"),
    BATCH("Batch", listOf("bat", "cmd"), "REM", supportsFolding = false),
    INI("INI / Config", listOf("ini", "cfg", "conf", "properties", "env", "gitignore"), "#", supportsFolding = false),
    CSV("CSV / TSV", listOf("csv", "tsv"), "#", supportsFolding = false),
    PROTOBUF("Protobuf", listOf("proto"), "//"),
    HCL("Terraform / HCL", listOf("tf", "tfvars", "hcl"), "#"),
    SVELTE("Svelte", listOf("svelte"), "//"),
    VUE("Vue", listOf("vue"), "//"),
    ASTRO("Astro", listOf("astro"), "//"),
    PRISMA("Prisma", listOf("prisma"), "//"),
    ZIG("Zig", listOf("zig"), "//"),
    NIM("Nim", listOf("nim"), "#"),
    CLOJURE("Clojure", listOf("clj", "cljs", "cljc", "edn"), ";"),
    ASSEMBLY("Assembly", listOf("asm", "s"), ";"),
    PLAIN_TEXT("Plain Text", listOf("txt", "log"), "#", supportsFolding = false);

    companion object {
        fun fromFileName(fileName: String): SupportedLanguage {
            val lower = fileName.lowercase()
            if (lower == "dockerfile" || lower.startsWith("dockerfile.")) return DOCKERFILE
            if (lower == "makefile" || lower == "gnumakefile") return MAKEFILE
            if (lower == ".gitignore" || lower == ".env" || lower.startsWith(".env.")) return INI
            if (lower == "build.gradle" || lower == "settings.gradle") return GRADLE
            if (lower == "gemfile" || lower == "rakefile") return RUBY
            if (lower == "podfile" || lower == "fastfile") return RUBY
            val ext = lower.substringAfterLast('.', "")
            if (ext.isEmpty()) return PLAIN_TEXT
            return entries.firstOrNull { ext in it.extensions } ?: PLAIN_TEXT
        }
    }
}

data class FileNode(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long = 0L,
    val lastModified: Long = 0L,
    val depth: Int = 0,
    val children: List<FileNode> = emptyList(),
    val gitStatus: GitChangeState? = null,
    val errorCount: Int = 0,
    val warningCount: Int = 0
)

data class FilePropertiesInfo(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lineCount: Int,
    val lastModified: Long,
    val language: SupportedLanguage,
    val canWrite: Boolean,
    val isHidden: Boolean
)

data class EditorTab(
    val relativePath: String,
    val fileName: String,
    val content: String,
    val savedContent: String,
    val language: SupportedLanguage,
    val cursorOffset: Int = 0,
    val selectionEnd: Int = 0,
    val extraCursors: List<Int> = emptyList(),
    val foldedStartLines: Set<Int> = emptySet(),
    val scrollLine: Int = 0,
    val isPinned: Boolean = false,
    val isReadOnly: Boolean = false,
    val isTruncatedLargeFile: Boolean = false,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
) {
    val isDirty: Boolean get() = content != savedContent
}

@Serializable
data class TabSaveRecord(
    val relativePath: String,
    val cursorOffset: Int = 0,
    val isPinned: Boolean = false
)

@Serializable
data class EditorSessionSnapshot(
    val tabs: List<TabSaveRecord> = emptyList(),
    val activePath: String = ""
)

enum class DiagnosticSeverity { ERROR, WARNING, INFO }

data class DiagnosticItem(
    val filePath: String,
    val line: Int,
    val column: Int,
    val message: String,
    val severity: DiagnosticSeverity,
    val source: String = "novacode-lsp"
)

data class FoldRegion(
    val startLine: Int,
    val endLine: Int,
    val label: String
)

data class SymbolLocation(
    val name: String,
    val kind: String,
    val filePath: String,
    val line: Int,
    val signature: String = ""
)

data class CompletionItem(
    val label: String,
    val insertText: String,
    val detail: String,
    val kind: String, // Keyword, Symbol, Snippet, Function
    val isSnippet: Boolean = false
)

data class SearchMatch(
    val filePath: String,
    val line: Int,
    val column: Int,
    val lineText: String,
    val matchStartInLine: Int,
    val matchEndInLine: Int
)

enum class ProjectTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val primaryLanguage: SupportedLanguage,
    val badge: String
) {
    HTML("html", "HTML", "Semantic HTML5 landing page & live preview", SupportedLanguage.HTML, "HTML"),
    CSS("css", "CSS", "Modern CSS Grid & Flexbox styling starter", SupportedLanguage.CSS, "CSS"),
    JAVASCRIPT("javascript", "JavaScript", "Interactive ES6+ browser app & modules", SupportedLanguage.JAVASCRIPT, "JS"),
    REACT("react", "React", "Component-based React JSX app with hooks", SupportedLanguage.JSX, "REACT"),
    VITE("vite", "Vite", "Fast Vite + TypeScript frontend workspace", SupportedLanguage.TYPESCRIPT, "VITE"),
    NODE_JS("nodejs", "Node.js", "Modular Node.js HTTP & CLI server", SupportedLanguage.JAVASCRIPT, "NODE"),
    PYTHON("python", "Python", "Modular Python automation & JSON tools", SupportedLanguage.PYTHON, "PY"),
    PHP("php", "PHP", "Clean PHP 8 router, templates & JSON API", SupportedLanguage.PHP, "PHP"),
    KOTLIN("kotlin", "Kotlin", "Multi-file Kotlin app with coroutines & tests", SupportedLanguage.KOTLIN, "KT"),
    MARKDOWN("markdown", "Markdown", "Technical docs, specs & diagrams workspace", SupportedLanguage.MARKDOWN, "MD"),
    EMPTY("empty", "Empty", "Clean directory with README & .gitignore", SupportedLanguage.PLAIN_TEXT, "EMPTY")
}
