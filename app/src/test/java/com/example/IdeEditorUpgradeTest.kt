package com.example

import androidx.compose.ui.graphics.Color
import com.example.domain.editor.SyntaxHighlighter
import com.example.domain.model.EditorTab
import com.example.domain.model.ProjectTemplate
import com.example.domain.model.SupportedLanguage
import com.example.domain.terminal.AnsiTextParser
import com.example.ui.theme.CustomPaletteConfig
import com.example.ui.theme.IdeThemes
import com.example.ui.viewmodel.EditorTextHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdeEditorUpgradeTest {

    @Test
    fun `supported languages cover 50 plus languages and map extensions accurately`() {
        assertTrue(SupportedLanguage.entries.size >= 50)
        assertEquals(SupportedLanguage.JSX, SupportedLanguage.fromFileName("App.jsx"))
        assertEquals(SupportedLanguage.TSX, SupportedLanguage.fromFileName("App.tsx"))
        assertEquals(SupportedLanguage.RUST, SupportedLanguage.fromFileName("main.rs"))
        assertEquals(SupportedLanguage.GO, SupportedLanguage.fromFileName("server.go"))
        assertEquals(SupportedLanguage.PHP, SupportedLanguage.fromFileName("index.php"))
        assertEquals(SupportedLanguage.SWIFT, SupportedLanguage.fromFileName("View.swift"))
        assertEquals(SupportedLanguage.SHELL, SupportedLanguage.fromFileName("build.sh"))
        assertEquals(SupportedLanguage.YAML, SupportedLanguage.fromFileName("docker-compose.yml"))
        assertEquals(SupportedLanguage.TOML, SupportedLanguage.fromFileName("Cargo.toml"))
        assertEquals(SupportedLanguage.SQL, SupportedLanguage.fromFileName("schema.sql"))
        assertEquals(SupportedLanguage.DOCKERFILE, SupportedLanguage.fromFileName("Dockerfile"))
        assertEquals(SupportedLanguage.MAKEFILE, SupportedLanguage.fromFileName("Makefile"))
    }

    @Test
    fun `project templates include all 11 required stacks`() {
        assertEquals(11, ProjectTemplate.entries.size)
        val ids = ProjectTemplate.entries.map { it.id }.toSet()
        assertTrue("html" in ids)
        assertTrue("react" in ids)
        assertTrue("vite" in ids)
        assertTrue("nodejs" in ids)
        assertTrue("python" in ids)
        assertTrue("php" in ids)
        assertTrue("kotlin" in ids)
    }

    @Test
    fun `auto close brackets and quotes inserts closing pair`() {
        val result = EditorTextHelper.applyAutoCloseIfSingleTypedChar("fun test", "fun test(", 9)
        assertNotNull(result)
        assertEquals("fun test()", result?.first)
        assertEquals(9, result?.second)

        val quoteResult = EditorTextHelper.applyAutoCloseIfSingleTypedChar("val s = ", "val s = \"", 9)
        assertNotNull(quoteResult)
        assertEquals("val s = \"\"", quoteResult?.first)
    }

    @Test
    fun `find ranges supports regex, case sensitivity, and whole word`() {
        val sample = "val count = 1\nval counter = 2\nval COUNT = 3"
        val wholeWord = EditorTextHelper.computeFindRanges(sample, "count", useRegex = false, caseSensitive = true, wholeWord = true)
        assertEquals(1, wholeWord.size)

        val regexMatches = EditorTextHelper.computeFindRanges(sample, "count(?:er)?", useRegex = true, caseSensitive = false, wholeWord = false)
        assertEquals(3, regexMatches.size)
    }

    @Test
    fun `undo snapshot pushes unique history and clears redo`() {
        val tab = EditorTab("a.kt", "a.kt", "v1", "v1", SupportedLanguage.KOTLIN, redoStack = listOf("oldRedo"))
        val pushed = EditorTextHelper.pushUndoSnapshot(tab)
        assertEquals(listOf("v1"), pushed.undoStack)
        assertTrue(pushed.redoStack.isEmpty())
    }

    @Test
    fun `ansi parser strips escape codes and preserves text`() {
        val raw = "\u001B[32mPASS\u001B[0m all tests"
        val parsed = AnsiTextParser.parse(raw, Color.White)
        assertEquals("PASS all tests", parsed.text)
        assertTrue(parsed.spanStyles.isNotEmpty())
    }

    @Test
    fun `themes include 7 built-in themes and custom theme conversion`() {
        assertEquals(7, IdeThemes.builtInThemes.size)
        val custom = CustomPaletteConfig(name = "Ocean", primaryHex = "#00FFAA").toIdePalette()
        assertEquals("Ocean", custom.name)
        val highlighted = SyntaxHighlighter.highlight("fn main() { println!(\"hi\"); }", SupportedLanguage.RUST, custom)
        assertTrue(highlighted.spanStyles.isNotEmpty())
    }
}
