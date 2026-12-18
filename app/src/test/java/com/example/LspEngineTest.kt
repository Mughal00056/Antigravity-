package com.example

import com.example.domain.editor.LspEngine
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.SupportedLanguage
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LspEngineTest {

    private val lsp = LspEngine()

    @Test
    fun `detects unmatched bracket error in Kotlin`() {
        val code = "fun broken() {\n    println(\"hi\"\n}"
        val diags = lsp.analyzeFile("Main.kt", code, SupportedLanguage.KOTLIN)
        assertTrue(diags.any { it.severity == DiagnosticSeverity.ERROR && it.message.contains("Unclosed") })
    }

    @Test
    fun `validates malformed json with error diagnostic`() {
        val badJson = "{\n  \"name\": \"nova\",\n  \"broken\": \n}"
        val diags = lsp.analyzeFile("config.json", badJson, SupportedLanguage.JSON)
        assertTrue(diags.any { it.severity == DiagnosticSeverity.ERROR })
    }

    @Test
    fun `computes fold regions and matching brackets`() {
        val code = """
            class Engine {
                fun run() {
                    println("ok")
                }
            }
        """.trimIndent()
        val folds = lsp.computeFoldRegions(code, SupportedLanguage.KOTLIN)
        assertEquals(2, folds.size)
        val openBrace = code.indexOf('{')
        val match = lsp.findMatchingBracket(code, openBrace)
        assertNotNull(match)
        assertEquals(code.lastIndexOf('}'), match?.second)
    }

    @Test
    fun `indexes workspace symbols and suggests completions`() = runTest {
        val files = mapOf(
            "TaskEngine.kt" to "class TaskEngine {\n    fun executeAll() {}\n}"
        )
        val symbols = lsp.indexWorkspaceSymbols(files)
        assertTrue(symbols.any { it.name == "TaskEngine" })
        assertTrue(symbols.any { it.name == "executeAll" })

        val code = "val t = Task"
        val completions = lsp.suggestCompletions(code, code.length, SupportedLanguage.KOTLIN, symbols, emptyList())
        assertTrue(completions.any { it.label == "TaskEngine" })
    }
}
