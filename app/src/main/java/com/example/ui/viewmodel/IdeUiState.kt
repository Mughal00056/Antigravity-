package com.example.ui.viewmodel

import com.example.data.fs.StorageBreakdown
import com.example.data.local.AgentLogEntity
import com.example.data.local.AgentSessionEntity
import com.example.data.local.SshKeyEntity
import com.example.domain.model.AgentMessageUi
import com.example.domain.model.CompletionItem
import com.example.domain.model.DebugSessionState
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.DiffLine
import com.example.domain.model.EditorTab
import com.example.domain.model.FileNode
import com.example.domain.model.FilePropertiesInfo
import com.example.domain.model.FoldRegion
import com.example.domain.model.GitBranchInfo
import com.example.domain.model.GitCommitInfo
import com.example.domain.model.GitConflictSection
import com.example.domain.model.GitHubIssueOrPr
import com.example.domain.model.GitHubReleaseSummary
import com.example.domain.model.GitHubRepoSummary
import com.example.domain.model.GitStatusEntry
import com.example.domain.model.IdeNotification
import com.example.domain.model.KeyboardShortcut
import com.example.domain.model.OpenVsxExtension
import com.example.domain.model.SearchMatch
import com.example.domain.model.SymbolLocation
import com.example.domain.model.TerminalSessionState
import com.example.domain.terminal.ToolchainReport

enum class WorkspaceRoute { DASHBOARD, IDE }
enum class SidebarSection { EXPLORER, SEARCH, GIT, EXTENSIONS, SETTINGS }
enum class BottomTab { TERMINAL, PROBLEMS, OUTPUT, PREVIEW, DEBUG }

enum class QuickAiAction(val label: String) {
    EXPLAIN_SELECTION("Explain Selected"),
    FIX_ERRORS("Fix Errors"),
    REFACTOR("Refactor Code"),
    GENERATE_DOCS("Generate Docs"),
    GENERATE_TESTS("Generate Tests"),
    GENERATE_README("Generate README")
}

data class CommandPaletteEntry(
    val id: String,
    val title: String,
    val category: String,
    val shortcut: String = ""
)

data class DestructiveCommandPrompt(
    val sessionId: String,
    val command: String
)

data class IdeWorkspaceState(
    val route: WorkspaceRoute = WorkspaceRoute.DASHBOARD,
    val activeProject: com.example.data.local.ProjectEntity? = null,
    val fileTree: List<FileNode> = emptyList(),
    val expandedDirs: Set<String> = emptySet(),
    val openTabs: List<EditorTab> = emptyList(),
    val activeTabIndex: Int = -1,
    val splitTabIndex: Int = -1,
    val recentlyClosedPaths: List<String> = emptyList(),
    val diagnostics: List<DiagnosticItem> = emptyList(),
    val workspaceSymbols: List<SymbolLocation> = emptyList(),
    val completions: List<CompletionItem> = emptyList(),
    val foldRegions: List<FoldRegion> = emptyList(),
    val bracketMatch: Pair<Int, Int>? = null,

    // Explorer file operations
    val isMultiSelectMode: Boolean = false,
    val selectedExplorerPaths: Set<String> = emptySet(),
    val clipboardPath: String? = null,
    val clipboardIsCut: Boolean = false,
    val inspectedFileProperties: FilePropertiesInfo? = null,
    val recentFiles: List<String> = emptyList(),
    val favoriteFiles: Set<String> = emptySet(),

    // Search & Find/Replace
    val showFindReplace: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val findUseRegex: Boolean = false,
    val findCaseSensitive: Boolean = false,
    val findWholeWord: Boolean = false,
    val findMatches: List<IntRange> = emptyList(),
    val activeFindIndex: Int = 0,
    val globalSearchQuery: String = "",
    val globalSearchResults: List<SearchMatch> = emptyList(),

    // Panels & Layout
    val sidebarSection: SidebarSection = SidebarSection.EXPLORER,
    val isSidebarOpen: Boolean = false,
    val isAgentPanelOpen: Boolean = false,
    val isBottomPanelOpen: Boolean = true,
    val bottomTab: BottomTab = BottomTab.TERMINAL,
    val showCommandPalette: Boolean = false,
    val showNotifications: Boolean = false,

    // AI Agent
    val activeSessionId: String = "",
    val agentSessions: List<AgentSessionEntity> = emptyList(),
    val agentMessages: List<AgentMessageUi> = emptyList(),
    val agentLogs: List<AgentLogEntity> = emptyList(),
    val isAgentRunning: Boolean = false,
    val lastAgentPrompt: String = "",

    // Terminal & Toolchain
    val terminalSessions: List<TerminalSessionState> = emptyList(),
    val activeTerminalId: String = "",
    val pendingDestructiveCommand: DestructiveCommandPrompt? = null,
    val toolchainReport: ToolchainReport? = null,

    // Git & GitHub
    val isGitInitialized: Boolean = false,
    val currentBranch: String = "main",
    val remoteUrl: String = "",
    val gitStatus: List<GitStatusEntry> = emptyList(),
    val gitHistory: List<GitCommitInfo> = emptyList(),
    val gitBranches: List<GitBranchInfo> = emptyList(),
    val selectedDiffPath: String? = null,
    val selectedDiffLines: List<DiffLine> = emptyList(),
    val conflictFilePath: String? = null,
    val conflictSections: List<GitConflictSection> = emptyList(),
    val isGitBusy: Boolean = false,
    val gitFeedback: String? = null,
    val githubRepos: List<GitHubRepoSummary> = emptyList(),
    val githubIssues: List<GitHubIssueOrPr> = emptyList(),
    val githubReleases: List<GitHubReleaseSummary> = emptyList(),
    val gitIgnoreContent: String? = null,

    // Extensions
    val marketplaceQuery: String = "",
    val marketplaceResults: List<OpenVsxExtension> = emptyList(),
    val isSearchingMarketplace: Boolean = false,
    val marketplaceError: String? = null,
    val installingExtensionId: String? = null,

    // Build / Output / Debug / Preview / Storage
    val outputLogs: List<String> = emptyList(),
    val isBuilding: Boolean = false,
    val previewRefreshToken: Int = 0,
    val debugState: DebugSessionState = DebugSessionState(),
    val notifications: List<IdeNotification> = emptyList(),
    val storageBreakdown: StorageBreakdown? = null
) {
    val activeTab: EditorTab? get() = openTabs.getOrNull(activeTabIndex)
    val splitTab: EditorTab? get() = openTabs.getOrNull(splitTabIndex)
}

object DefaultShortcuts {
    val all = listOf(
        KeyboardShortcut("save", "Save Active File", "Ctrl + S", "File"),
        KeyboardShortcut("undo", "Undo Edit", "Ctrl + Z", "Editor"),
        KeyboardShortcut("redo", "Redo Edit", "Ctrl + Y", "Editor"),
        KeyboardShortcut("gotoline", "Go to Line", "Ctrl + G", "Navigation"),
        KeyboardShortcut("palette", "Open Command Palette", "Ctrl + Shift + P", "Navigation"),
        KeyboardShortcut("find", "Find & Replace in File", "Ctrl + F", "Editor"),
        KeyboardShortcut("search", "Search Across Workspace", "Ctrl + Shift + F", "Search"),
        KeyboardShortcut("agent", "Toggle AI Agent Panel", "Ctrl + L", "AI"),
        KeyboardShortcut("terminal", "Toggle Terminal Panel", "Ctrl + `", "Terminal"),
        KeyboardShortcut("run", "Build & Run Project", "Ctrl + R", "Build"),
        KeyboardShortcut("gotodef", "Go to Definition", "F12", "LSP"),
        KeyboardShortcut("multicursor", "Add Cursor Below", "Ctrl + Alt + Down", "Editor")
    )
}
