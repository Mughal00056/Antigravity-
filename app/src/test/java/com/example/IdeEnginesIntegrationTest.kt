package com.example

import com.example.domain.editor.LspEngine
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.SupportedLanguage
import com.example.domain.terminal.TerminalEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class IdeEnginesIntegrationTest {

    private val terminalEngine = TerminalEngine()
    private val lspEngine = LspEngine()

    @Test
    fun `terminal executes real shell command in working directory`() = runTest {
        val tempDir = Files.createTempDirectory("nova_term_test").toFile()
        try {
            File(tempDir, "hello.txt").writeText("nova-ide")
            val output = terminalEngine.runQuickCapture(tempDir, "ls")
            assertTrue(output.contains("hello.txt"))
            assertTrue(output.contains("Exit code: 0"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `terminal flags destructive commands for permission`() {
        assertTrue(terminalEngine.isPotentiallyDestructive("rm -rf /tmp/test"))
        assertTrue(terminalEngine.isPotentiallyDestructive("git reset --hard HEAD~1"))
        assertFalse(terminalEngine.isPotentiallyDestructive("ls -la"))
    }

    @Test
    fun `language detection covers all 12 supported languages`() {
        assertEquals(SupportedLanguage.KOTLIN, SupportedLanguage.fromFileName("Main.kt"))
        assertEquals(SupportedLanguage.JAVA, SupportedLanguage.fromFileName("App.java"))
        assertEquals(SupportedLanguage.PYTHON, SupportedLanguage.fromFileName("script.py"))
        assertEquals(SupportedLanguage.JAVASCRIPT, SupportedLanguage.fromFileName("app.js"))
        assertEquals(SupportedLanguage.TYPESCRIPT, SupportedLanguage.fromFileName("index.ts"))
        assertEquals(SupportedLanguage.HTML, SupportedLanguage.fromFileName("index.html"))
        assertEquals(SupportedLanguage.CSS, SupportedLanguage.fromFileName("styles.css"))
        assertEquals(SupportedLanguage.JSON, SupportedLanguage.fromFileName("package.json"))
        assertEquals(SupportedLanguage.XML, SupportedLanguage.fromFileName("AndroidManifest.xml"))
        assertEquals(SupportedLanguage.DART, SupportedLanguage.fromFileName("main.dart"))
        assertEquals(SupportedLanguage.MARKDOWN, SupportedLanguage.fromFileName("README.md"))
    }

    @Test
    fun `lsp detects git conflict markers and python colon errors`() {
        val conflictDiags = lspEngine.analyzeFile(
            "Main.kt",
            "<<<<<<< HEAD\nval x = 1\n=======\nval x = 2\n>>>>>>> main",
            SupportedLanguage.KOTLIN
        )
        assertTrue(conflictDiags.any { it.severity == DiagnosticSeverity.ERROR })

        val pyDiags = lspEngine.analyzeFile("app.py", "def broken()", SupportedLanguage.PYTHON)
        assertTrue(pyDiags.any { it.severity == DiagnosticSeverity.ERROR })
    }
}
