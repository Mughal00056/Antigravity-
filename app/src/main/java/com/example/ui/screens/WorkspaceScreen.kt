package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.KeyboardCommandKey
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.IdePreferencesState
import com.example.data.local.InstalledExtensionEntity
import com.example.data.local.SshKeyEntity
import com.example.domain.extensions.ExtensionThemeContribution
import com.example.domain.model.ExtensionCommand
import com.example.domain.model.ExtensionLog
import com.example.extensions.JsStatusContribution
import com.example.ui.components.AgentPanel
import com.example.ui.components.BottomPanel
import com.example.ui.components.CodeEditorPane
import com.example.ui.components.CommandPaletteDialog
import com.example.ui.components.ExplorerPane
import com.example.ui.components.ExtensionsPanel
import com.example.ui.components.GitPanel
import com.example.ui.components.GlobalSearchPane
import com.example.ui.components.NotificationsDialog
import com.example.ui.components.SettingsPanel
import com.example.ui.theme.LocalIdePalette
import com.example.ui.viewmodel.BottomTab
import com.example.ui.viewmodel.CommandPaletteEntry
import com.example.ui.viewmodel.IdeViewModel
import com.example.ui.viewmodel.IdeWorkspaceState
import com.example.ui.viewmodel.SidebarSection

@Composable
fun WorkspaceScreen(
    state: IdeWorkspaceState,
    preferences: IdePreferencesState,
    installedExtensions: List<InstalledExtensionEntity>,
    extensionThemes: List<ExtensionThemeContribution>,
    extensionCommands: List<ExtensionCommand>,
    extensionLogs: List<ExtensionLog>,
    jsStatuses: List<JsStatusContribution>,
    sshKeys: List<SshKeyEntity>,
    viewModel: IdeViewModel,
    onImportProjectFiles: () -> Unit,
    onImportZip: () -> Unit,
    onExportZip: () -> Unit,
    onShareFile: (String) -> Unit,
    onImportVsix: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val palette = LocalIdePalette.current

    BackHandler {
        when {
            state.showCommandPalette -> viewModel.toggleCommandPalette(false)
            state.showNotifications -> viewModel.toggleNotifications(false)
            state.isAgentPanelOpen -> viewModel.toggleAgentPanel()
            state.isSidebarOpen -> viewModel.setSidebarOpen(false)
            else -> viewModel.returnToDashboard()
        }
    }

    val unreadCount = state.notifications.count { !it.isRead }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top Professional IDE Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(palette.surface)
                .border(0.5.dp, palette.border)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = viewModel::returnToDashboard, modifier = Modifier.testTag("back_to_dashboard_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Workspaces", tint = palette.textPrimary)
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.activeProject?.name ?: "Workspace",
                    style = MaterialTheme.typography.titleSmall,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${state.currentBranch} • ${state.diagnostics.size} diagnostics",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = { viewModel.buildAndRunProject() }, modifier = Modifier.testTag("toolbar_run_button")) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Build and Run", tint = palette.success)
            }
            IconButton(onClick = { viewModel.startDebugSession() }, modifier = Modifier.testTag("toolbar_debug_button")) {
                Icon(Icons.Default.BugReport, contentDescription = "Debug", tint = palette.warning)
            }
            IconButton(onClick = { viewModel.toggleCommandPalette(true) }, modifier = Modifier.testTag("command_palette_button")) {
                Icon(Icons.Default.KeyboardCommandKey, contentDescription = "Command Palette", tint = palette.textPrimary)
            }
            IconButton(onClick = { viewModel.toggleAgentPanel() }, modifier = Modifier.testTag("toolbar_agent_button")) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Toggle AI Agent",
                    tint = if (state.isAgentPanelOpen) palette.secondary else palette.textSecondary
                )
            }
            IconButton(onClick = { viewModel.selectBottomTab(BottomTab.TERMINAL) }, modifier = Modifier.testTag("toolbar_terminal_button")) {
                Icon(
                    Icons.Default.Terminal,
                    contentDescription = "Toggle Terminal",
                    tint = if (state.isBottomPanelOpen) palette.primary else palette.textSecondary
                )
            }
            IconButton(onClick = { viewModel.toggleNotifications(true) }, modifier = Modifier.testTag("notifications_button")) {
                BadgedBox(badge = { if (unreadCount > 0) Badge { Text("$unreadCount") } }) {
                    Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = palette.textSecondary)
                }
            }
        }

        // Main Adaptive Body
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isExpanded = maxWidth >= 720.dp
            val density = LocalDensity.current

            var sidebarWidthDp by remember { mutableFloatStateOf(270f) }
            var agentWidthDp by remember { mutableFloatStateOf(330f) }
            var bottomHeightDp by remember { mutableFloatStateOf(230f) }

            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = palette.surface,
                    modifier = Modifier
                        .width(56.dp)
                        .fillMaxHeight()
                        .border(0.5.dp, palette.border)
                ) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = palette.primary,
                        unselectedIconColor = palette.textMuted,
                        indicatorColor = palette.surfaceOverlay
                    )
                    NavigationRailItem(
                        selected = state.isSidebarOpen && state.sidebarSection == SidebarSection.EXPLORER,
                        onClick = { viewModel.selectSidebarSection(SidebarSection.EXPLORER) },
                        icon = { Icon(Icons.Default.Folder, contentDescription = "Explorer") },
                        colors = railColors,
                        modifier = Modifier.testTag("rail_explorer")
                    )
                    NavigationRailItem(
                        selected = state.isSidebarOpen && state.sidebarSection == SidebarSection.SEARCH,
                        onClick = { viewModel.selectSidebarSection(SidebarSection.SEARCH) },
                        icon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        colors = railColors,
                        modifier = Modifier.testTag("rail_search")
                    )
                    NavigationRailItem(
                        selected = state.isSidebarOpen && state.sidebarSection == SidebarSection.GIT,
                        onClick = { viewModel.selectSidebarSection(SidebarSection.GIT) },
                        icon = { Icon(Icons.Default.CallSplit, contentDescription = "Source Control") },
                        colors = railColors,
                        modifier = Modifier.testTag("rail_git")
                    )
                    NavigationRailItem(
                        selected = state.isSidebarOpen && state.sidebarSection == SidebarSection.EXTENSIONS,
                        onClick = { viewModel.selectSidebarSection(SidebarSection.EXTENSIONS) },
                        icon = { Icon(Icons.Default.Extension, contentDescription = "Extensions") },
                        colors = railColors,
                        modifier = Modifier.testTag("rail_extensions")
                    )
                    Spacer(Modifier.weight(1f))
                    NavigationRailItem(
                        selected = state.isSidebarOpen && state.sidebarSection == SidebarSection.SETTINGS,
                        onClick = { viewModel.selectSidebarSection(SidebarSection.SETTINGS) },
                        icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                        colors = railColors,
                        modifier = Modifier.testTag("rail_settings")
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (isExpanded && state.isSidebarOpen) {
                            Box(modifier = Modifier.width(sidebarWidthDp.dp).fillMaxHeight()) {
                                SidebarContent(
                                    state = state,
                                    preferences = preferences,
                                    installedExtensions = installedExtensions,
                                    extensionThemes = extensionThemes,
                                    extensionLogs = extensionLogs,
                                    sshKeys = sshKeys,
                                    viewModel = viewModel,
                                    onImportProjectFiles = onImportProjectFiles,
                                    onImportZip = onImportZip,
                                    onExportZip = onExportZip,
                                    onShareFile = onShareFile,
                                    onImportVsix = onImportVsix,
                                    onExportBackup = onExportBackup,
                                    onImportBackup = onImportBackup
                                )
                            }
                            VerticalResizeHandle { deltaPx ->
                                val deltaDp = with(density) { deltaPx.toDp().value }
                                sidebarWidthDp = (sidebarWidthDp + deltaDp).coerceIn(210f, 390f)
                            }
                        }

                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                CodeEditorPane(
                                    openTabs = state.openTabs,
                                    activeTabIndex = state.activeTabIndex,
                                    splitTab = state.splitTab,
                                    recentlyClosedCount = state.recentlyClosedPaths.size,
                                    preferences = preferences,
                                    foldRegions = state.foldRegions,
                                    bracketMatch = state.bracketMatch,
                                    completions = state.completions,
                                    diagnostics = state.diagnostics,
                                    breakpoints = state.debugState.breakpoints,
                                    jsStatuses = jsStatuses,
                                    showFindReplace = state.showFindReplace,
                                    findQuery = state.findQuery,
                                    replaceQuery = state.replaceQuery,
                                    findUseRegex = state.findUseRegex,
                                    findCaseSensitive = state.findCaseSensitive,
                                    findWholeWord = state.findWholeWord,
                                    findMatches = state.findMatches,
                                    activeFindIndex = state.activeFindIndex,
                                    onSelectTab = viewModel::selectTab,
                                    onCloseTab = { idx -> viewModel.closeTab(idx) },
                                    onCloseOthers = viewModel::closeOtherTabs,
                                    onCloseAll = viewModel::closeAllTabs,
                                    onTogglePinTab = viewModel::togglePinTab,
                                    onMoveTab = viewModel::moveTab,
                                    onReopenClosed = viewModel::reopenLastClosedTab,
                                    onToggleSplit = { viewModel.toggleSplitEditor() },
                                    onToggleReadOnly = viewModel::toggleReadOnlyMode,
                                    onGoToLine = viewModel::goToLine,
                                    onUndo = viewModel::undoActiveEditor,
                                    onRedo = viewModel::redoActiveEditor,
                                    onCodingKey = viewModel::handleCodingKeyAction,
                                    onTextChange = viewModel::updateActiveEditorText,
                                    onSave = viewModel::saveActiveFile,
                                    onToggleFindReplace = { viewModel.toggleFindReplace() },
                                    onUpdateFindQuery = viewModel::updateFindQuery,
                                    onUpdateFindOptions = viewModel::updateFindOptions,
                                    onUpdateReplaceQuery = viewModel::updateReplaceQuery,
                                    onStepFind = viewModel::stepFindMatch,
                                    onReplaceOne = viewModel::replaceCurrentMatch,
                                    onReplaceAll = viewModel::replaceAllMatches,
                                    onApplyCompletion = viewModel::applyCompletion,
                                    onToggleFold = viewModel::toggleFoldLine,
                                    onToggleBreakpoint = viewModel::toggleBreakpoint,
                                    onAddCursorBelow = viewModel::addCursorBelow,
                                    onClearCursors = viewModel::clearExtraCursors,
                                    onInsertAtAllCursors = viewModel::insertAtAllCursors,
                                    onGoToDefinition = viewModel::goToDefinition
                                )
                            }

                            if (state.isBottomPanelOpen) {
                                HorizontalResizeHandle { deltaPx ->
                                    val deltaDp = with(density) { deltaPx.toDp().value }
                                    bottomHeightDp = (bottomHeightDp - deltaDp).coerceIn(140f, 440f)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(bottomHeightDp.dp)) {
                                    BottomPanel(
                                        activeTab = state.bottomTab,
                                        terminalSessions = state.terminalSessions,
                                        activeTerminalId = state.activeTerminalId,
                                        terminalFontSize = preferences.terminalFontSize,
                                        toolchainReport = state.toolchainReport,
                                        pendingDestructive = state.pendingDestructiveCommand,
                                        diagnostics = state.diagnostics,
                                        outputLogs = state.outputLogs,
                                        projectRootPath = state.activeProject?.rootPath,
                                        activeEditorTab = state.activeTab,
                                        openTabs = state.openTabs,
                                        previewRefreshToken = state.previewRefreshToken,
                                        previewLiveReload = preferences.previewLiveReload,
                                        debugState = state.debugState,
                                        onSelectBottomTab = viewModel::selectBottomTab,
                                        onClosePanel = { viewModel.selectBottomTab(state.bottomTab) },
                                        onAddTerminal = viewModel::addTerminalSession,
                                        onSelectTerminal = viewModel::selectTerminalSession,
                                        onCloseTerminal = viewModel::closeTerminalSession,
                                        onSubmitCommand = { viewModel.submitTerminalCommand(it) },
                                        onStopTerminalProcess = viewModel::cancelRunningTerminalProcess,
                                        onRefreshToolchain = viewModel::refreshToolchain,
                                        onConfirmDestructive = viewModel::confirmDestructiveCommand,
                                        onOpenDiagnostic = { d -> viewModel.openFile(d.filePath, d.line) },
                                        onStartDebug = viewModel::startDebugSession,
                                        onStepDebug = viewModel::stepDebugLine,
                                        onStopDebug = viewModel::stopDebugSession
                                    )
                                }
                            }
                        }

                        if (isExpanded && state.isAgentPanelOpen) {
                            VerticalResizeHandle { deltaPx ->
                                val deltaDp = with(density) { deltaPx.toDp().value }
                                agentWidthDp = (agentWidthDp - deltaDp).coerceIn(260f, 460f)
                            }
                            Box(modifier = Modifier.width(agentWidthDp.dp).fillMaxHeight()) {
                                AgentPanel(
                                    sessions = state.agentSessions,
                                    activeSessionId = state.activeSessionId,
                                    messages = state.agentMessages,
                                    logs = state.agentLogs,
                                    isRunning = state.isAgentRunning,
                                    preferences = preferences,
                                    onSendPrompt = viewModel::sendAgentPrompt,
                                    onQuickAction = viewModel::runQuickAiAction,
                                    onCreateSession = viewModel::createNewAgentSession,
                                    onSwitchSession = viewModel::switchAgentSession,
                                    onCancel = viewModel::cancelAgent,
                                    onRetry = viewModel::retryLastAgentPrompt,
                                    onClearSession = viewModel::clearAgentSession,
                                    onResolveTool = viewModel::resolveToolAction,
                                    onOpenApiSettings = { viewModel.selectSidebarSection(SidebarSection.SETTINGS) }
                                )
                            }
                        }
                    }

                    if (!isExpanded && state.isSidebarOpen) {
                        Surface(
                            color = palette.surface,
                            shadowElevation = 8.dp,
                            modifier = Modifier.fillMaxSize().border(0.5.dp, palette.border)
                        ) {
                            SidebarContent(
                                state = state,
                                preferences = preferences,
                                installedExtensions = installedExtensions,
                                extensionThemes = extensionThemes,
                                extensionLogs = extensionLogs,
                                sshKeys = sshKeys,
                                viewModel = viewModel,
                                onImportProjectFiles = onImportProjectFiles,
                                onImportZip = onImportZip,
                                onExportZip = onExportZip,
                                onShareFile = onShareFile,
                                onImportVsix = onImportVsix,
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup
                            )
                        }
                    }

                    if (!isExpanded && state.isAgentPanelOpen) {
                        Surface(
                            color = palette.surface,
                            shadowElevation = 10.dp,
                            modifier = Modifier.fillMaxSize().border(0.5.dp, palette.border)
                        ) {
                            AgentPanel(
                                sessions = state.agentSessions,
                                activeSessionId = state.activeSessionId,
                                messages = state.agentMessages,
                                logs = state.agentLogs,
                                isRunning = state.isAgentRunning,
                                preferences = preferences,
                                onSendPrompt = viewModel::sendAgentPrompt,
                                onQuickAction = viewModel::runQuickAiAction,
                                onCreateSession = viewModel::createNewAgentSession,
                                onSwitchSession = viewModel::switchAgentSession,
                                onCancel = viewModel::cancelAgent,
                                onRetry = viewModel::retryLastAgentPrompt,
                                onClearSession = viewModel::clearAgentSession,
                                onResolveTool = viewModel::resolveToolAction,
                                onOpenApiSettings = {
                                    viewModel.toggleAgentPanel()
                                    viewModel.selectSidebarSection(SidebarSection.SETTINGS)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showCommandPalette) {
        val baseCommands = listOf(
            CommandPaletteEntry("save", "Save Active File", "File", "Ctrl+S"),
            CommandPaletteEntry("undo", "Undo Edit", "Editor", "Ctrl+Z"),
            CommandPaletteEntry("redo", "Redo Edit", "Editor", "Ctrl+Y"),
            CommandPaletteEntry("reopen", "Reopen Closed Tab", "Tabs", ""),
            CommandPaletteEntry("split", "Toggle Split Editor", "Tabs", ""),
            CommandPaletteEntry("readonly", "Toggle Read-Only Mode", "Editor", ""),
            CommandPaletteEntry("run", "Build & Run Project", "Build", "Ctrl+R"),
            CommandPaletteEntry("debug", "Start Debugger", "Debug", "F5"),
            CommandPaletteEntry("find", "Find & Replace in File", "Editor", "Ctrl+F"),
            CommandPaletteEntry("search", "Search Across Workspace", "Search", "Ctrl+Shift+F"),
            CommandPaletteEntry("gotodef", "Go to Symbol Definition", "LSP", "F12"),
            CommandPaletteEntry("multicursor", "Add Cursor Below", "Editor", "Ctrl+Alt+Down"),
            CommandPaletteEntry("agent", "Toggle NovaCode AI Agent", "AI", "Ctrl+L"),
            CommandPaletteEntry("terminal", "Toggle Integrated Terminal", "Terminal", "Ctrl+`"),
            CommandPaletteEntry("settings", "Open IDE & API Key Settings", "Preferences", "")
        )
        val extEntries = extensionCommands.map {
            CommandPaletteEntry(it.commandId, it.title, "Ext: ${it.category}", "")
        }
        CommandPaletteDialog(
            commands = baseCommands + extEntries,
            onExecute = viewModel::executeCommand,
            onDismiss = { viewModel.toggleCommandPalette(false) }
        )
    }

    if (state.showNotifications) {
        NotificationsDialog(
            notifications = state.notifications,
            onDismiss = { viewModel.toggleNotifications(false) }
        )
    }
}

@Composable
private fun SidebarContent(
    state: IdeWorkspaceState,
    preferences: IdePreferencesState,
    installedExtensions: List<InstalledExtensionEntity>,
    extensionThemes: List<ExtensionThemeContribution>,
    extensionLogs: List<ExtensionLog>,
    sshKeys: List<SshKeyEntity>,
    viewModel: IdeViewModel,
    onImportProjectFiles: () -> Unit,
    onImportZip: () -> Unit,
    onExportZip: () -> Unit,
    onShareFile: (String) -> Unit,
    onImportVsix: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    when (state.sidebarSection) {
        SidebarSection.EXPLORER -> ExplorerPane(
            projectName = state.activeProject?.name ?: "Project",
            fileTree = state.fileTree,
            expandedDirs = state.expandedDirs,
            activeFilePath = state.activeTab?.relativePath,
            isMultiSelectMode = state.isMultiSelectMode,
            selectedPaths = state.selectedExplorerPaths,
            clipboardPath = state.clipboardPath,
            recentFiles = state.recentFiles,
            favoriteFiles = state.favoriteFiles,
            inspectedProperties = state.inspectedFileProperties,
            onToggleDir = viewModel::toggleDirectoryExpanded,
            onOpenFile = { path ->
                viewModel.openFile(path)
                viewModel.setSidebarOpen(false)
            },
            onCreateFile = viewModel::createNewFile,
            onCreateFolder = viewModel::createNewFolder,
            onRenamePath = viewModel::renameFileOrFolder,
            onCopyPath = viewModel::setExplorerClipboard,
            onPastePath = viewModel::pasteExplorerClipboard,
            onDuplicatePath = viewModel::duplicateFileOrFolder,
            onDeletePath = viewModel::deleteFileOrFolder,
            onToggleMultiSelect = viewModel::toggleMultiSelectMode,
            onToggleSelectPath = viewModel::toggleExplorerSelection,
            onBatchDelete = viewModel::deleteSelectedExplorerPaths,
            onToggleFavorite = viewModel::toggleFavoriteFile,
            onInspectProperties = viewModel::inspectFileProperties,
            onDismissProperties = viewModel::dismissFileProperties,
            onShareFile = onShareFile,
            onImportFiles = onImportProjectFiles,
            onImportZip = onImportZip,
            onExportZip = onExportZip
        )

        SidebarSection.SEARCH -> GlobalSearchPane(
            query = state.globalSearchQuery,
            useRegex = state.findUseRegex,
            caseSensitive = state.findCaseSensitive,
            results = state.globalSearchResults,
            onQueryChange = viewModel::runGlobalSearch,
            onUpdateOptions = { regex, caseSens ->
                viewModel.updateFindOptions(useRegex = regex, caseSensitive = caseSens)
                viewModel.runGlobalSearch(state.globalSearchQuery)
            },
            onSelectMatch = { m ->
                viewModel.openFile(m.filePath, jumpToLine = m.line)
                viewModel.setSidebarOpen(false)
            }
        )

        SidebarSection.GIT -> GitPanel(
            isInitialized = state.isGitInitialized,
            currentBranch = state.currentBranch,
            remoteUrl = state.remoteUrl,
            statusList = state.gitStatus,
            history = state.gitHistory,
            branches = state.gitBranches,
            selectedDiffPath = state.selectedDiffPath,
            selectedDiffLines = state.selectedDiffLines,
            conflictFilePath = state.conflictFilePath,
            conflictSections = state.conflictSections,
            gitIgnoreContent = state.gitIgnoreContent,
            githubRepos = state.githubRepos,
            githubIssues = state.githubIssues,
            githubReleases = state.githubReleases,
            isBusy = state.isGitBusy,
            feedback = state.gitFeedback,
            onInitGit = viewModel::gitInit,
            onStage = viewModel::gitStage,
            onStageAll = viewModel::gitStageAll,
            onCommit = viewModel::gitCommit,
            onFetch = viewModel::gitFetch,
            onPull = viewModel::gitPull,
            onPush = viewModel::gitPush,
            onSetRemote = viewModel::gitSetRemote,
            onCreateBranch = viewModel::gitCreateBranch,
            onCheckoutBranch = viewModel::gitCheckoutBranch,
            onMergeBranch = viewModel::gitMergeBranch,
            onOpenGitIgnore = viewModel::openGitIgnoreEditor,
            onSaveGitIgnore = viewModel::saveGitIgnore,
            onDismissGitIgnore = viewModel::dismissGitIgnoreEditor,
            onOpenDiff = viewModel::openGitDiff,
            onCloseDiff = viewModel::closeGitDiff,
            onResolveConflict = viewModel::resolveConflict,
            onLoadGitHubRepos = viewModel::loadGitHubRepos,
            onCreateGitHubRepo = viewModel::createGitHubRepo,
            onCloneGitHubRepo = viewModel::cloneRepository,
            onLoadGitHubIssuesAndReleases = viewModel::loadGitHubIssuesAndReleases
        )

        SidebarSection.EXTENSIONS -> ExtensionsPanel(
            query = state.marketplaceQuery,
            marketplaceResults = state.marketplaceResults,
            installed = installedExtensions,
            logs = extensionLogs,
            isSearching = state.isSearchingMarketplace,
            marketplaceError = state.marketplaceError,
            installingId = state.installingExtensionId,
            onSearch = viewModel::searchMarketplace,
            onInstallFromMarketplace = viewModel::installMarketplaceExtension,
            onImportVsix = onImportVsix,
            onToggleEnabled = viewModel::toggleExtensionEnabled,
            onUninstall = viewModel::uninstallExtension,
            onUpdateSettings = viewModel::updateExtensionSettings,
            onRunJsSandbox = viewModel::evaluateJsSandboxExtension
        )

        SidebarSection.SETTINGS -> SettingsPanel(
            preferences = preferences,
            extensionThemes = extensionThemes,
            sshKeys = sshKeys,
            storageBreakdown = state.storageBreakdown,
            onSelectTheme = viewModel::setTheme,
            onSelectExtTheme = viewModel::setExtensionTheme,
            onSaveCustomTheme = viewModel::saveCustomTheme,
            onUpdateEditor = viewModel::updateEditorSettings,
            onUpdateTerminalPreview = viewModel::updateTerminalAndPreviewSettings,
            onUpdateAiProvider = viewModel::updateAiProvider,
            onSaveApiKey = viewModel::saveApiKey,
            onUpdateToolPolicy = viewModel::updateToolPolicy,
            onUpdateGitIdentity = viewModel::updateGitIdentity,
            onGenerateSshKey = viewModel::generateSshKey,
            onDeleteSshKey = viewModel::deleteSshKey,
            onUpdateLspUrl = viewModel::updateExternalLspUrl,
            onRefreshStorage = viewModel::refreshStorageBreakdown,
            onClearCache = viewModel::clearAppCache,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup
        )
    }
}

@Composable
private fun VerticalResizeHandle(onDragDelta: (Float) -> Unit) {
    val palette = LocalIdePalette.current
    Box(
        modifier = Modifier
            .width(8.dp)
            .fillMaxHeight()
            .background(palette.border.copy(alpha = 0.5f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.x)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(32.dp)
                .background(palette.textMuted, RoundedCornerShape(1.dp))
        )
    }
}

@Composable
private fun HorizontalResizeHandle(onDragDelta: (Float) -> Unit) {
    val palette = LocalIdePalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(palette.border.copy(alpha = 0.5f))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDragDelta(dragAmount.y)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(2.dp)
                .background(palette.textMuted, RoundedCornerShape(1.dp))
        )
    }
}
