package com.example.domain.terminal

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class ToolAvailability(
    val name: String,
    val isAvailable: Boolean,
    val pathOrVersion: String,
    val installHint: String
)

data class ToolchainReport(
    val shellPath: String,
    val termuxInstalled: Boolean,
    val tools: List<ToolAvailability>
)

@Singleton
class ToolchainDetector @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val inspectedTools = listOf(
        "sh" to "Built-in Android POSIX shell",
        "git" to "pkg install git (in Termux)",
        "python3" to "pkg install python (in Termux)",
        "node" to "pkg install nodejs (in Termux)",
        "npm" to "pkg install nodejs (in Termux)",
        "php" to "pkg install php (in Termux)",
        "java" to "pkg install openjdk-17 (in Termux)",
        "javac" to "pkg install openjdk-17 (in Termux)",
        "kotlinc" to "pkg install kotlin (in Termux)",
        "gradle" to "pkg install gradle (in Termux)",
        "dart" to "Install Dart SDK in Termux",
        "gcc" to "pkg install clang (in Termux)"
    )

    fun isTermuxInstalled(): Boolean {
        return runCatching {
            context.packageManager.getPackageInfo("com.termux", PackageManager.PackageInfoFlags.of(0))
            true
        }.getOrElse {
            runCatching {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo("com.termux", 0)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun detectToolchain(): ToolchainReport = withContext(Dispatchers.IO) {
        val shellPath = if (File("/system/bin/sh").exists()) "/system/bin/sh" else "/bin/sh"
        val termux = isTermuxInstalled()
        val results = inspectedTools.map { (cmd, hint) ->
            val resolved = resolveCommand(shellPath, cmd)
            ToolAvailability(
                name = cmd,
                isAvailable = resolved != null,
                pathOrVersion = resolved ?: "Not found in Android sandbox PATH",
                installHint = hint
            )
        }
        ToolchainReport(
            shellPath = shellPath,
            termuxInstalled = termux,
            tools = results
        )
    }

    private fun resolveCommand(shellPath: String, cmd: String): String? {
        return runCatching {
            val process = ProcessBuilder(shellPath, "-c", "command -v $cmd")
                .redirectErrorStream(true)
                .start()
            val out = process.inputStream.bufferedReader().readText().trim()
            val code = process.waitFor()
            if (code == 0 && out.isNotBlank()) out.lineSequence().firstOrNull() else null
        }.getOrNull()
    }
}
