package com.example.domain.model

enum class GitChangeState(val badge: String) {
    UNTRACKED("U"),
    MODIFIED("M"),
    STAGED("A"),
    DELETED("D"),
    CONFLICT("!")
}

data class GitStatusEntry(
    val relativePath: String,
    val state: GitChangeState,
    val isStaged: Boolean
)

data class GitCommitInfo(
    val hash: String,
    val shortHash: String,
    val message: String,
    val author: String,
    val timestamp: Long,
    val branch: String,
    val changedFiles: List<String>
)

data class GitBranchInfo(
    val name: String,
    val isCurrent: Boolean,
    val headHash: String
)

data class GitConflictSection(
    val index: Int,
    val currentLabel: String,
    val currentLines: List<String>,
    val incomingLabel: String,
    val incomingLines: List<String>,
    val startLine: Int,
    val endLine: Int
)

data class SshKeyInfo(
    val id: String,
    val label: String,
    val algorithm: String,
    val publicKey: String,
    val fingerprint: String,
    val createdAt: Long
)

enum class TerminalLineType { COMMAND, STDOUT, STDERR, SYSTEM }

data class TerminalLine(
    val id: String,
    val text: String,
    val type: TerminalLineType,
    val timestamp: Long = System.currentTimeMillis()
)

data class TerminalSessionState(
    val id: String,
    val title: String,
    val workingDir: String,
    val lines: List<TerminalLine> = emptyList(),
    val isRunning: Boolean = false,
    val commandHistory: List<String> = emptyList(),
    val envVars: Map<String, String> = mapOf("TERM" to "xterm-256color", "NOVA_IDE" to "1.0")
)

enum class ExtensionCompatibility(val label: String) {
    FULLY_SUPPORTED("Compatible (Declarative / Theme / Snippets)"),
    PARTIAL_DECLARATIVE("Partial (Declarative APIs only; JS host disabled)"),
    UNSUPPORTED_NODE_RUNTIME("Unsupported Runtime (Requires Node.js VS Code Host)")
}

data class OpenVsxExtension(
    val namespace: String,
    val name: String,
    val displayName: String,
    val version: String,
    val description: String,
    val iconUrl: String?,
    val downloadUrl: String?,
    val downloadCount: Long,
    val averageRating: Double,
    val publishedBy: String
) {
    val fullId: String get() = "$namespace.$name"
}

data class ExtensionCommand(
    val extensionId: String,
    val commandId: String,
    val title: String,
    val category: String = ""
)

data class ExtensionSnippet(
    val extensionId: String,
    val language: String,
    val prefix: String,
    val body: String,
    val description: String
)

data class ExtensionLog(
    val timestamp: Long,
    val extensionId: String,
    val level: String,
    val message: String
)

data class IdeNotification(
    val id: String,
    val title: String,
    val message: String,
    val severity: DiagnosticSeverity,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

data class BreakpointItem(
    val filePath: String,
    val line: Int,
    val enabled: Boolean = true
)

data class DebugVariable(
    val name: String,
    val value: String,
    val type: String
)

data class DebugSessionState(
    val isDebugging: Boolean = false,
    val isPaused: Boolean = false,
    val activeFile: String? = null,
    val currentLine: Int? = null,
    val callStack: List<String> = emptyList(),
    val variables: List<DebugVariable> = emptyList(),
    val breakpoints: List<BreakpointItem> = emptyList()
)

data class KeyboardShortcut(
    val id: String,
    val actionTitle: String,
    val shortcut: String,
    val category: String
)

data class GitHubRepoSummary(
    val id: Long,
    val fullName: String,
    val name: String,
    val description: String,
    val htmlUrl: String,
    val cloneUrl: String,
    val defaultBranch: String,
    val isPrivate: Boolean,
    val stars: Int
)

data class GitHubIssueOrPr(
    val number: Int,
    val title: String,
    val state: String,
    val author: String,
    val isPullRequest: Boolean,
    val htmlUrl: String
)

data class GitHubReleaseSummary(
    val tagName: String,
    val name: String,
    val htmlUrl: String,
    val publishedAt: String
)

data class GitHubDeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val intervalSeconds: Int
)

