package com.example.domain.terminal

import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalLineType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TerminalEngine @Inject constructor() {

    private val runningProcesses = ConcurrentHashMap<String, Process>()

    private val destructivePatterns = listOf(
        Regex("""\brm\s+-[a-zA-Z]*r[a-zA-Z]*f?\b"""),
        Regex("""\brm\s+-f\b"""),
        Regex("""\bgit\s+reset\s+--hard\b"""),
        Regex("""\bgit\s+push\s+(-f|--force)\b"""),
        Regex("""\bgit\s+clean\s+-[a-zA-Z]*f"""),
        Regex("""\bmkfs\b"""),
        Regex("""\bdd\s+if="""),
        Regex("""\bchmod\s+-R\s+777\b"""),
        Regex("""\bmv\s+.*\s+/dev/null""")
    )

    fun isPotentiallyDestructive(command: String): Boolean {
        val normalized = command.trim()
        return destructivePatterns.any { it.containsMatchIn(normalized) }
    }

    fun cancelSessionProcess(sessionId: String) {
        runningProcesses.remove(sessionId)?.let { proc ->
            runCatching { proc.destroyForcibly() }
        }
    }

    suspend fun executeCommand(
        sessionId: String,
        command: String,
        workingDir: File,
        envVars: Map<String, String>,
        onLine: (TerminalLine) -> Unit,
        onWorkingDirChanged: (File) -> Unit,
        onEnvVarUpdated: (String, String) -> Unit
    ): Int = withContext(Dispatchers.IO) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return@withContext 0

        // Built-in shell directory / env state tracking
        if (trimmed == "pwd") {
            onLine(TerminalLine(UUID.randomUUID().toString(), workingDir.absolutePath, TerminalLineType.STDOUT))
            return@withContext 0
        }

        if (trimmed.startsWith("cd ")) {
            val targetArg = trimmed.removePrefix("cd ").trim().trim('"').trim('\'')
            val nextDir = if (targetArg.startsWith("/")) File(targetArg) else File(workingDir, targetArg)
            val resolved = runCatching { nextDir.canonicalFile }.getOrNull()
            if (resolved != null && resolved.exists() && resolved.isDirectory) {
                onWorkingDirChanged(resolved)
                onLine(TerminalLine(UUID.randomUUID().toString(), "cwd -> ${resolved.absolutePath}", TerminalLineType.SYSTEM))
                return@withContext 0
            } else {
                onLine(TerminalLine(UUID.randomUUID().toString(), "cd: $targetArg: No such directory", TerminalLineType.STDERR))
                return@withContext 1
            }
        }

        if (trimmed.startsWith("export ")) {
            val assignment = trimmed.removePrefix("export ").trim()
            val eqIdx = assignment.indexOf('=')
            if (eqIdx > 0) {
                val key = assignment.substring(0, eqIdx).trim()
                val value = assignment.substring(eqIdx + 1).trim().trim('"').trim('\'')
                onEnvVarUpdated(key, value)
                onLine(TerminalLine(UUID.randomUUID().toString(), "Exported $key", TerminalLineType.SYSTEM))
                return@withContext 0
            }
        }

        if (trimmed == "env") {
            envVars.forEach { (k, v) ->
                onLine(TerminalLine(UUID.randomUUID().toString(), "$k=$v", TerminalLineType.STDOUT))
            }
            return@withContext 0
        }

        if (trimmed == "help") {
            listOf(
                "Nova Antigravity Shell (Android /system/bin/sh)",
                "  Built-ins: cd <dir>, pwd, export K=V, env, clear, help",
                "  System tools: ls, cat, grep, find, mkdir, touch, echo, stat, uname",
                "  Destructive commands prompt for explicit permission before execution."
            ).forEach { msg ->
                onLine(TerminalLine(UUID.randomUUID().toString(), msg, TerminalLineType.SYSTEM))
            }
            return@withContext 0
        }

        return@withContext try {
            val shell = if (File("/system/bin/sh").exists()) "/system/bin/sh" else "/bin/sh"
            val pb = ProcessBuilder(shell, "-c", trimmed)
            pb.directory(workingDir)
            pb.environment().putAll(envVars)
            pb.redirectErrorStream(false)

            val process = pb.start()
            runningProcesses[sessionId] = process

            val stdoutReader = BufferedReader(InputStreamReader(process.inputStream))
            val stderrReader = BufferedReader(InputStreamReader(process.errorStream))

            // Read stdout
            while (isActive) {
                val line = stdoutReader.readLine() ?: break
                onLine(TerminalLine(UUID.randomUUID().toString(), line, TerminalLineType.STDOUT))
            }
            // Read stderr
            while (isActive) {
                val errLine = stderrReader.readLine() ?: break
                onLine(TerminalLine(UUID.randomUUID().toString(), errLine, TerminalLineType.STDERR))
            }

            val exitCode = process.waitFor()
            runningProcesses.remove(sessionId)
            exitCode
        } catch (e: Exception) {
            runningProcesses.remove(sessionId)
            onLine(
                TerminalLine(
                    UUID.randomUUID().toString(),
                    "Execution error: ${e.localizedMessage ?: e::class.java.simpleName}",
                    TerminalLineType.STDERR
                )
            )
            -1
        }
    }

    suspend fun runQuickCapture(workingDir: File, command: String): String {
        val out = StringBuilder()
        val code = executeCommand(
            sessionId = "agent_${UUID.randomUUID()}",
            command = command,
            workingDir = workingDir,
            envVars = emptyMap(),
            onLine = { out.appendLine(it.text) },
            onWorkingDirChanged = {},
            onEnvVarUpdated = { _, _ -> }
        )
        return "Exit code: $code\n$out".trim()
    }
}
