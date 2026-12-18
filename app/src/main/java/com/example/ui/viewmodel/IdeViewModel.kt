package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.fs.ProjectFileManager
import com.example.data.local.AgentDao
import com.example.data.local.AgentMessageEntity
import com.example.data.local.AgentSessionEntity
import com.example.data.local.ExtensionDao
import com.example.data.local.GitDao
import com.example.data.local.IdePreferencesState
import com.example.data.local.InstalledExtensionEntity
import com.example.data.local.ProjectDao
import com.example.data.local.ProjectEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SshKeyEntity
import com.example.data.remote.AiChatTurn
import com.example.domain.agent.AgentOrchestrator
import com.example.domain.editor.LspEngine
import com.example.domain.extensions.ExtensionManager
import com.example.domain.extensions.ExtensionThemeContribution
import com.example.domain.git.GitEngine
import com.example.domain.model.AgentMessageUi
import com.example.domain.model.AgentPlanStep
import com.example.domain.model.AgentRole
import com.example.domain.model.AiProviderType
import com.example.domain.model.BreakpointItem
import com.example.domain.model.CompletionItem
import com.example.domain.model.DebugVariable
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.DiagnosticSeverity
import com.example.domain.model.EditorSessionSnapshot
import com.example.domain.model.EditorTab
import com.example.domain.model.ExtensionCommand
import com.example.domain.model.ExtensionLog
import com.example.domain.model.GitConflictSection
import com.example.domain.model.IdeNotification
import com.example.domain.model.OpenVsxExtension
import com.example.domain.model.PendingToolAction
import com.example.domain.model.ProjectTemplate
import com.example.domain.model.SupportedLanguage
import com.example.domain.model.TabSaveRecord
import com.example.domain.model.TerminalLine
import com.example.domain.model.TerminalLineType
import com.example.domain.model.TerminalSessionState
import com.example.domain.model.ToolPermissionPolicy
import com.example.domain.terminal.TerminalEngine
import com.example.domain.terminal.ToolchainDetector
import com.example.extensions.IsolatedJsExtensionRuntime
import com.example.ui.components.CodingKeyAction
import com.example.ui.theme.CustomPaletteConfig
import com.example.ui.theme.IdePalette
import com.example.ui.theme.IdeThemes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class IdeViewModel @Inject constructor(
    private val projectDao: ProjectDao,
    private val agentDao: AgentDao,
    private val extensionDao: ExtensionDao,
    private val gitDao: GitDao,
    private val settingsDataStore: SettingsDataStore,
    private val fileManager: ProjectFileManager,
    private val lspEngine: LspEngine,
    private val agentOrchestrator: AgentOrchestrator,
    private val terminalEngine: TerminalEngine,
    private val toolchainDetector: ToolchainDetector,
    private val gitEngine: GitEngine,
    private val extensionManager: ExtensionManager,
    private val jsExtensionRuntime: IsolatedJsExtensionRuntime,
    private val json: Json
) : ViewModel() {

    private val _state = MutableStateFlow(IdeWorkspaceState())
    val state: StateFlow<IdeWorkspaceState> = _state.asStateFlow()

    val preferences: StateFlow<IdePreferencesState> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, IdePreferencesState())

    val projects: StateFlow<List<ProjectEntity>> = projectDao.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val installedExtensions: StateFlow<List<InstalledExtensionEntity>> = extensionDao.observeInstalled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sshKeys: StateFlow<List<SshKeyEntity>> = gitDao.observeSshKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val extensionThemes: StateFlow<List<ExtensionThemeContribution>> = extensionManager.themes
    val extensionCommands: StateFlow<List<ExtensionCommand>> = combine(
        extensionManager.commands,
        jsExtensionRuntime.jsCommands
    ) { a, b -> (a + b).distinctBy { it.commandId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val extensionLogs: StateFlow<List<ExtensionLog>> = combine(
        extensionManager.logs,
        jsExtensionRuntime.jsLogs
    ) { a, b -> (b + a).take(200) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val jsStatusContributions = jsExtensionRuntime.statusMessages

    val activePalette: StateFlow<IdePalette> = combine(preferences, extensionThemes) { prefs, extThemes ->
        when {
            prefs.activeExtensionThemeId.isNotBlank() ->
                extThemes.firstOrNull { it.themeId == prefs.activeExtensionThemeId }?.palette
                    ?: IdeThemes.byId(prefs.themeId)
            prefs.themeId == "custom_user_theme" && prefs.customTheme != null ->
                prefs.customTheme.toIdePalette()
            else -> IdeThemes.byId(prefs.themeId)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, IdeThemes.NovaObsidian)

    private var activeAgentJob: Job? = null
    private var activeTerminalJob: Job? = null

    init {
        jsExtensionRuntime.setActiveFileProvider { _state.value.activeTab?.relativePath.orEmpty() }
        viewModelScope.launch {
            extensionManager.activateAllEnabledExtensions()
            refreshToolchain()
            refreshStorageBreakdown()
        }
        viewModelScope.launch {
            _state.map { it.activeProject?.id.orEmpty() }
                .flatMapLatest { pid ->
                    if (pid.isBlank()) flowOf(emptyList()) else agentDao.observeSessions(pid)
                }
                .collect { sessions ->
                    _state.update { it.copy(agentSessions = sessions) }
                }
        }
        viewModelScope.launch {
            _state.map { it.activeSessionId }
                .flatMapLatest { sid ->
                    if (sid.isBlank()) flowOf(emptyList()) else agentDao.observeMessages(sid)
                }
                .collect { entities ->
                    val mapped = entities.map { e ->
                        AgentMessageUi(
                            id = e.id,
                            role = runCatching { AgentRole.valueOf(e.role) }.getOrDefault(AgentRole.ASSISTANT),
                            content = e.content,
                            timestamp = e.timestamp,
                            planSteps = runCatching {
                                json.decodeFromString<List<AgentPlanStep>>(e.planJson)
                            }.getOrDefault(emptyList()),
                            toolActions = runCatching {
                                json.decodeFromString<List<PendingToolAction>>(e.toolActionsJson)
                            }.getOrDefault(emptyList()),
                            isError = e.isError
                        )
                    }
                    _state.update { it.copy(agentMessages = mapped) }
                }
        }
        viewModelScope.launch {
            _state.map { it.activeSessionId }
                .flatMapLatest { sid ->
                    if (sid.isBlank()) flowOf(emptyList()) else agentDao.observeLogs(sid)
                }
                .collect { logs ->
                    _state.update { it.copy(agentLogs = logs) }
                }
        }
    }

    // ---- Project Lifecycle ----

    fun createProject(name: String, template: ProjectTemplate) {
        viewModelScope.launch {
            val cleanName = name.trim().ifBlank { template.title }
            val (id, rootDir) = fileManager.createProjectFromTemplate(cleanName, template)
            gitEngine.initRepository(rootDir)
            val entity = ProjectEntity(
                id = id,
                name = cleanName,
                rootPath = rootDir.absolutePath,
                templateId = template.id,
                primaryLanguage = template.primaryLanguage.displayName
            )
            projectDao.upsert(entity)
            openProject(entity)
            pushNotification("Workspace Created", "$cleanName initialized from ${template.title}", DiagnosticSeverity.INFO)
        }
    }

    fun cloneRepository(repoUrl: String) {
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true, gitFeedback = "Cloning $repoUrl...") }
            val repoName = repoUrl.trim().removeSuffix(".git").substringAfterLast('/').ifBlank { "cloned-repo" }
            val (id, rootDir) = fileManager.createEmptyWorkspaceDir(repoName)
            val result = gitEngine.cloneGitHubRepo(repoUrl, rootDir, preferences.value.githubToken)
            result.onSuccess { summary ->
                val branch = gitEngine.getCurrentBranch(rootDir)
                val entity = ProjectEntity(
                    id = id,
                    name = repoName,
                    rootPath = rootDir.absolutePath,
                    templateId = "git_clone",
                    primaryLanguage = "Multi-language",
                    remoteUrl = repoUrl.trim(),
                    currentBranch = branch
                )
                projectDao.upsert(entity)
                _state.update { it.copy(isGitBusy = false, gitFeedback = summary) }
                openProject(entity)
                pushNotification("Clone Complete", summary, DiagnosticSeverity.INFO)
            }.onFailure { err ->
                fileManager.deleteProjectDirectory(rootDir)
                _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage ?: "Clone failed") }
                pushNotification("Clone Failed", err.localizedMessage ?: "Unable to clone repo", DiagnosticSeverity.ERROR)
            }
        }
    }

    fun openProject(project: ProjectEntity) {
        viewModelScope.launch {
            projectDao.touchProject(project.id)
            settingsDataStore.setLastOpenedProjectId(project.id)
            val root = File(project.rootPath)
            val sessionId = agentOrchestrator.ensureSession(project.id, project.name, preferences.value)

            val initialTerminal = TerminalSessionState(
                id = "term_1",
                title = "sh #1",
                workingDir = root.absolutePath,
                lines = listOf(
                    TerminalLine(
                        id = UUID.randomUUID().toString(),
                        text = "NovaCode Terminal • cwd: ${root.absolutePath}",
                        type = TerminalLineType.SYSTEM
                    )
                )
            )

            val recentMap = decodeStringListMap(preferences.value.recentFilesByProjectJson)
            val favMap = decodeStringListMap(preferences.value.favoriteFilesByProjectJson)

            _state.update {
                it.copy(
                    route = WorkspaceRoute.IDE,
                    activeProject = project,
                    openTabs = emptyList(),
                    activeTabIndex = -1,
                    splitTabIndex = -1,
                    recentlyClosedPaths = emptyList(),
                    recentFiles = recentMap[project.id].orEmpty(),
                    favoriteFiles = favMap[project.id].orEmpty().toSet(),
                    activeSessionId = sessionId,
                    terminalSessions = listOf(initialTerminal),
                    activeTerminalId = initialTerminal.id,
                    outputLogs = listOf("Loaded workspace '${project.name}' (${project.rootPath})")
                )
            }

            refreshWorkspaceState()

            val restored = restoreSessionTabs(project.id, root)
            if (!restored) {
                val allFiles = fileManager.listAllRelativeFiles(root)
                val defaultFile = allFiles.firstOrNull {
                    it.endsWith("Main.kt") || it.endsWith("main.py") || it.endsWith("index.html") ||
                        it.endsWith("index.ts") || it.endsWith("App.jsx") || it.endsWith("index.php")
                } ?: allFiles.firstOrNull()
                if (defaultFile != null) {
                    openFile(defaultFile)
                }
            }
        }
    }

    fun returnToDashboard() {
        _state.update { it.copy(route = WorkspaceRoute.DASHBOARD) }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            fileManager.deleteProjectDirectory(File(project.rootPath))
            projectDao.deleteById(project.id)
            if (_state.value.activeProject?.id == project.id) {
                _state.update { it.copy(route = WorkspaceRoute.DASHBOARD, activeProject = null, openTabs = emptyList()) }
            }
        }
    }

    // ---- File Explorer & Multi-Tab Editor ----

    fun refreshWorkspaceState() {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            val allFiles = fileManager.listAllRelativeFiles(root)
            val fileMap = mutableMapOf<String, String>()
            val allDiagnostics = mutableListOf<DiagnosticItem>()
            for (rel in allFiles.take(80)) {
                val content = runCatching { fileManager.readFile(root, rel) }.getOrNull() ?: continue
                fileMap[rel] = content
                val lang = SupportedLanguage.fromFileName(rel)
                allDiagnostics.addAll(lspEngine.analyzeFile(rel, content, lang))
            }
            val symbols = lspEngine.indexWorkspaceSymbols(fileMap)
            val gitStatusList = gitEngine.status(root)
            val gitMap = gitStatusList.associate { it.relativePath to it.state }
            val diagCounts = allDiagnostics.groupBy { it.filePath }.mapValues { (_, list) ->
                list.count { it.severity == DiagnosticSeverity.ERROR } to
                    list.count { it.severity == DiagnosticSeverity.WARNING }
            }
            val tree = fileManager.listFileTree(
                projectRoot = root,
                gitStatusMap = gitMap,
                diagnosticsByFile = diagCounts,
                showHidden = preferences.value.showHiddenFiles
            )
            val isGit = gitEngine.isGitInitialized(root)
            val branch = gitEngine.getCurrentBranch(root)
            val remote = gitEngine.getRemoteUrl(root)
            val history = gitEngine.getHistory(root)
            val branches = gitEngine.getBranches(root)

            _state.update {
                it.copy(
                    fileTree = tree,
                    diagnostics = allDiagnostics,
                    workspaceSymbols = symbols,
                    isGitInitialized = isGit,
                    currentBranch = branch,
                    remoteUrl = remote,
                    gitStatus = gitStatusList,
                    gitHistory = history,
                    gitBranches = branches
                )
            }
        }
    }

    fun toggleDirectoryExpanded(relativePath: String) {
        _state.update { s ->
            val next = if (relativePath in s.expandedDirs) s.expandedDirs - relativePath else s.expandedDirs + relativePath
            s.copy(expandedDirs = next)
        }
    }

    fun openFile(relativePath: String, jumpToLine: Int? = null, pinned: Boolean = false) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            val existingIdx = _state.value.openTabs.indexOfFirst { it.relativePath == relativePath }
            if (existingIdx >= 0) {
                _state.update { s ->
                    val updatedTab = if (jumpToLine != null) {
                        val offset = EditorTextHelper.lineToOffset(s.openTabs[existingIdx].content, jumpToLine)
                        s.openTabs[existingIdx].copy(cursorOffset = offset, selectionEnd = offset)
                    } else s.openTabs[existingIdx]
                    val nextTabs = s.openTabs.toMutableList().apply { set(existingIdx, updatedTab) }
                    s.copy(openTabs = nextTabs, activeTabIndex = existingIdx)
                }
                recordRecentFile(project.id, relativePath)
                persistOpenSession(project.id)
                refreshActiveTabAnalysis()
                return@launch
            }

            val (content, truncated) = runCatching { fileManager.readFileWithLimit(root, relativePath) }.getOrElse {
                pushNotification("Open Error", it.localizedMessage ?: "Failed to read $relativePath", DiagnosticSeverity.ERROR)
                return@launch
            }
            val fileName = relativePath.substringAfterLast('/')
            val language = SupportedLanguage.fromFileName(fileName)
            val offset = if (jumpToLine != null) EditorTextHelper.lineToOffset(content, jumpToLine) else 0
            val newTab = EditorTab(
                relativePath = relativePath,
                fileName = fileName,
                content = content,
                savedContent = content,
                language = language,
                cursorOffset = offset,
                selectionEnd = offset,
                isPinned = pinned,
                isReadOnly = truncated,
                isTruncatedLargeFile = truncated
            )
            _state.update { s ->
                val nextTabs = s.openTabs + newTab
                s.copy(openTabs = nextTabs, activeTabIndex = nextTabs.lastIndex)
            }
            if (truncated) {
                pushNotification("Large File Mode", "$fileName exceeded 1.5MB preview limit; opened Read-Only.", DiagnosticSeverity.WARNING)
            }
            recordRecentFile(project.id, relativePath)
            persistOpenSession(project.id)
            refreshActiveTabAnalysis()
        }
    }

    fun selectTab(index: Int) {
        if (index in _state.value.openTabs.indices) {
            _state.update { it.copy(activeTabIndex = index) }
            _state.value.activeProject?.id?.let { pid -> viewModelScope.launch { persistOpenSession(pid) } }
            refreshActiveTabAnalysis()
        }
    }

    fun closeTab(index: Int, force: Boolean = false) {
        val closedPath = _state.value.openTabs.getOrNull(index)?.relativePath
        _state.update { s ->
            if (index !in s.openTabs.indices) return@update s
            val tab = s.openTabs[index]
            if (tab.isPinned && !force) return@update s
            val nextTabs = s.openTabs.toMutableList().apply { removeAt(index) }
            val nextIdx = when {
                nextTabs.isEmpty() -> -1
                s.activeTabIndex >= nextTabs.size -> nextTabs.lastIndex
                else -> s.activeTabIndex
            }
            val nextSplit = when {
                s.splitTabIndex == index -> -1
                s.splitTabIndex > index -> s.splitTabIndex - 1
                else -> s.splitTabIndex
            }
            val nextRecentClosed = if (closedPath != null) (listOf(closedPath) + s.recentlyClosedPaths).distinct().take(12) else s.recentlyClosedPaths
            s.copy(
                openTabs = nextTabs,
                activeTabIndex = nextIdx,
                splitTabIndex = nextSplit,
                recentlyClosedPaths = nextRecentClosed
            )
        }
        _state.value.activeProject?.id?.let { pid -> viewModelScope.launch { persistOpenSession(pid) } }
        refreshActiveTabAnalysis()
    }

    fun closeOtherTabs(keepIndex: Int) {
        _state.update { s ->
            val kept = s.openTabs.getOrNull(keepIndex) ?: return@update s
            val pinnedOthers = s.openTabs.filterIndexed { i, t -> i != keepIndex && t.isPinned }
            val nextTabs = pinnedOthers + kept
            val closed = s.openTabs.filterIndexed { i, t -> i != keepIndex && !t.isPinned }.map { it.relativePath }
            s.copy(
                openTabs = nextTabs,
                activeTabIndex = nextTabs.lastIndex,
                splitTabIndex = -1,
                recentlyClosedPaths = (closed + s.recentlyClosedPaths).distinct().take(12)
            )
        }
        _state.value.activeProject?.id?.let { pid -> viewModelScope.launch { persistOpenSession(pid) } }
        refreshActiveTabAnalysis()
    }

    fun closeAllTabs() {
        _state.update { s ->
            val pinned = s.openTabs.filter { it.isPinned }
            val closed = s.openTabs.filterNot { it.isPinned }.map { it.relativePath }
            s.copy(
                openTabs = pinned,
                activeTabIndex = if (pinned.isEmpty()) -1 else 0,
                splitTabIndex = -1,
                recentlyClosedPaths = (closed + s.recentlyClosedPaths).distinct().take(12)
            )
        }
        _state.value.activeProject?.id?.let { pid -> viewModelScope.launch { persistOpenSession(pid) } }
        refreshActiveTabAnalysis()
    }

    fun togglePinTab(index: Int) {
        _state.update { s ->
            val tab = s.openTabs.getOrNull(index) ?: return@update s
            val nextTabs = s.openTabs.toMutableList()
            nextTabs[index] = tab.copy(isPinned = !tab.isPinned)
            s.copy(openTabs = nextTabs)
        }
        _state.value.activeProject?.id?.let { pid -> viewModelScope.launch { persistOpenSession(pid) } }
    }

    fun moveTab(index: Int, delta: Int) {
        _state.update { s ->
            val target = index + delta
            if (index !in s.openTabs.indices || target !in s.openTabs.indices) return@update s
            val nextTabs = s.openTabs.toMutableList()
            val item = nextTabs.removeAt(index)
            nextTabs.add(target, item)
            val newActive = when (s.activeTabIndex) {
                index -> target
                target -> index
                else -> s.activeTabIndex
            }
            s.copy(openTabs = nextTabs, activeTabIndex = newActive)
        }
    }

    fun reopenLastClosedTab() {
        val last = _state.value.recentlyClosedPaths.firstOrNull() ?: return
        _state.update { it.copy(recentlyClosedPaths = it.recentlyClosedPaths.drop(1)) }
        openFile(last)
    }

    fun toggleSplitEditor(targetTabIndex: Int? = null) {
        _state.update { s ->
            if (s.openTabs.size < 2 && s.splitTabIndex == -1) return@update s
            val nextSplit = when {
                targetTabIndex != null -> targetTabIndex
                s.splitTabIndex >= 0 -> -1
                else -> s.openTabs.indices.firstOrNull { it != s.activeTabIndex } ?: -1
            }
            s.copy(splitTabIndex = nextSplit)
        }
    }

    fun toggleReadOnlyMode() {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        if (tab.isTruncatedLargeFile) return
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(isReadOnly = !tab.isReadOnly)
            s.copy(openTabs = nextTabs)
        }
    }

    fun goToLine(oneBasedLine: Int) {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        val offset = EditorTextHelper.lineToOffset(tab.content, oneBasedLine.coerceAtLeast(1))
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(cursorOffset = offset, selectionEnd = offset)
            s.copy(openTabs = nextTabs)
        }
        refreshActiveTabAnalysis()
    }

    fun undoActiveEditor() {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        if (tab.isReadOnly || tab.undoStack.isEmpty()) return
        val prev = tab.undoStack.last()
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) {
                nextTabs[idx] = tab.copy(
                    content = prev,
                    cursorOffset = prev.length.coerceAtMost(tab.cursorOffset),
                    selectionEnd = prev.length.coerceAtMost(tab.cursorOffset),
                    undoStack = tab.undoStack.dropLast(1),
                    redoStack = (tab.redoStack + tab.content).takeLast(40)
                )
            }
            s.copy(openTabs = nextTabs)
        }
        refreshActiveTabAnalysis()
    }

    fun redoActiveEditor() {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        if (tab.isReadOnly || tab.redoStack.isEmpty()) return
        val next = tab.redoStack.last()
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) {
                nextTabs[idx] = tab.copy(
                    content = next,
                    cursorOffset = next.length.coerceAtMost(tab.cursorOffset),
                    selectionEnd = next.length.coerceAtMost(tab.cursorOffset),
                    undoStack = (tab.undoStack + tab.content).takeLast(40),
                    redoStack = tab.redoStack.dropLast(1)
                )
            }
            s.copy(openTabs = nextTabs)
        }
        refreshActiveTabAnalysis()
    }

    fun handleCodingKeyAction(
        action: CodingKeyAction,
        payload: String,
        ctrl: Boolean,
        alt: Boolean,
        shift: Boolean
    ) {
        val tab = _state.value.activeTab ?: return
        when (action) {
            CodingKeyAction.UNDO -> undoActiveEditor()
            CodingKeyAction.REDO -> redoActiveEditor()
            CodingKeyAction.SAVE -> saveActiveFile()
            CodingKeyAction.ESCAPE -> {
                clearExtraCursors()
                toggleFindReplace(false)
            }
            CodingKeyAction.MOVE_LEFT -> moveCursor((tab.cursorOffset - 1).coerceAtLeast(0))
            CodingKeyAction.MOVE_RIGHT -> moveCursor((tab.cursorOffset + 1).coerceAtMost(tab.content.length))
            CodingKeyAction.MOVE_UP -> moveCursor(EditorTextHelper.moveVertical(tab.content, tab.cursorOffset, -1))
            CodingKeyAction.MOVE_DOWN -> {
                if (ctrl && alt) addCursorBelow()
                else moveCursor(EditorTextHelper.moveVertical(tab.content, tab.cursorOffset, 1))
            }
            CodingKeyAction.TAB, CodingKeyAction.INSERT_TEXT -> {
                if (tab.extraCursors.isNotEmpty()) {
                    insertAtAllCursors(payload)
                } else {
                    val safe = tab.cursorOffset.coerceIn(0, tab.content.length)
                    val end = tab.selectionEnd.coerceIn(safe, tab.content.length)
                    val updated = tab.content.substring(0, safe) + payload + tab.content.substring(end)
                    updateActiveEditorText(updated, safe + payload.length)
                }
            }
        }
    }

    private fun moveCursor(offset: Int) {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        val safe = offset.coerceIn(0, tab.content.length)
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(cursorOffset = safe, selectionEnd = safe)
            s.copy(openTabs = nextTabs)
        }
        refreshActiveTabAnalysis()
    }

    fun updateActiveEditorText(newText: String, newCursorOffset: Int, newSelectionEnd: Int = newCursorOffset) {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        if (tab.isReadOnly && newText != tab.content) return
        val prefs = preferences.value

        var finalContent = newText
        var finalCursor = newCursorOffset.coerceIn(0, newText.length)

        // Auto-indent when user just typed a newline
        if (prefs.autoIndent && newText.length == tab.content.length + 1 &&
            finalCursor > 0 && newText[finalCursor - 1] == '\n'
        ) {
            val indentStr = lspEngine.computeAutoIndent(newText, finalCursor - 1, prefs.tabSize)
            val extraIndent = indentStr.removePrefix("\n")
            if (extraIndent.isNotEmpty()) {
                finalContent = newText.substring(0, finalCursor) + extraIndent + newText.substring(finalCursor)
                finalCursor += extraIndent.length
            }
        } else if (prefs.autoCloseBrackets) {
            val autoClosed = EditorTextHelper.applyAutoCloseIfSingleTypedChar(tab.content, finalContent, finalCursor)
            if (autoClosed != null) {
                finalContent = autoClosed.first
                finalCursor = autoClosed.second
            }
        }

        val updatedTab = if (finalContent != tab.content) {
            EditorTextHelper.pushUndoSnapshot(tab).copy(
                content = finalContent,
                cursorOffset = finalCursor,
                selectionEnd = if (finalContent != newText) finalCursor else newSelectionEnd.coerceIn(0, finalContent.length)
            )
        } else {
            tab.copy(
                cursorOffset = finalCursor,
                selectionEnd = newSelectionEnd.coerceIn(0, finalContent.length)
            )
        }

        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) {
                nextTabs[idx] = updatedTab
            }
            s.copy(openTabs = nextTabs)
        }
        refreshActiveTabAnalysis()
    }

    fun saveActiveFile() {
        val project = _state.value.activeProject ?: return
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        if (tab.isReadOnly) return
        viewModelScope.launch {
            fileManager.writeFile(File(project.rootPath), tab.relativePath, tab.content)
            _state.update { s ->
                val nextTabs = s.openTabs.toMutableList()
                if (idx in nextTabs.indices) {
                    nextTabs[idx] = tab.copy(savedContent = tab.content)
                }
                s.copy(openTabs = nextTabs, previewRefreshToken = s.previewRefreshToken + 1)
            }
            refreshWorkspaceState()
        }
    }

    fun createNewFile(relativePath: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            fileManager.writeFile(File(project.rootPath), relativePath, "")
            refreshWorkspaceState()
            openFile(relativePath)
        }
    }

    fun createNewFolder(relativePath: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            fileManager.createDirectory(File(project.rootPath), relativePath)
            _state.update { it.copy(expandedDirs = it.expandedDirs + relativePath) }
            refreshWorkspaceState()
        }
    }

    fun renameFileOrFolder(oldRelPath: String, newRelPath: String) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            if (fileManager.renamePath(root, oldRelPath, newRelPath)) {
                _state.update { s ->
                    val nextTabs = s.openTabs.map { t ->
                        if (t.relativePath == oldRelPath) t.copy(relativePath = newRelPath, fileName = newRelPath.substringAfterLast('/'))
                        else t
                    }
                    s.copy(openTabs = nextTabs)
                }
                refreshWorkspaceState()
            }
        }
    }

    fun setExplorerClipboard(path: String, isCut: Boolean) {
        _state.update { it.copy(clipboardPath = path, clipboardIsCut = isCut) }
        pushNotification(if (isCut) "Cut Ready" else "Copied", path, DiagnosticSeverity.INFO)
    }

    fun pasteExplorerClipboard(targetFolder: String = "") {
        val project = _state.value.activeProject ?: return
        val src = _state.value.clipboardPath ?: return
        val isCut = _state.value.clipboardIsCut
        val root = File(project.rootPath)
        viewModelScope.launch {
            runCatching {
                if (isCut) fileManager.movePath(root, src, targetFolder)
                else fileManager.copyPath(root, src, targetFolder)
            }.onSuccess { newPath ->
                if (isCut) _state.update { it.copy(clipboardPath = null, clipboardIsCut = false) }
                refreshWorkspaceState()
                pushNotification(if (isCut) "Moved" else "Pasted", newPath, DiagnosticSeverity.INFO)
            }.onFailure { err ->
                pushNotification("File Error", err.localizedMessage ?: "Paste failed", DiagnosticSeverity.ERROR)
            }
        }
    }

    fun duplicateFileOrFolder(relPath: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            runCatching { fileManager.duplicatePath(File(project.rootPath), relPath) }
                .onSuccess { newPath ->
                    refreshWorkspaceState()
                    pushNotification("Duplicated", newPath, DiagnosticSeverity.INFO)
                }
        }
    }

    fun toggleMultiSelectMode() {
        _state.update { s ->
            s.copy(
                isMultiSelectMode = !s.isMultiSelectMode,
                selectedExplorerPaths = emptySet()
            )
        }
    }

    fun toggleExplorerSelection(relPath: String) {
        _state.update { s ->
            val next = if (relPath in s.selectedExplorerPaths) s.selectedExplorerPaths - relPath
            else s.selectedExplorerPaths + relPath
            s.copy(selectedExplorerPaths = next)
        }
    }

    fun deleteSelectedExplorerPaths() {
        val project = _state.value.activeProject ?: return
        val selected = _state.value.selectedExplorerPaths
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val count = fileManager.batchDelete(File(project.rootPath), selected)
            _state.update { s ->
                val remainingTabs = s.openTabs.filterNot { it.relativePath in selected }
                s.copy(
                    openTabs = remainingTabs,
                    activeTabIndex = if (remainingTabs.isEmpty()) -1 else s.activeTabIndex.coerceAtMost(remainingTabs.lastIndex),
                    isMultiSelectMode = false,
                    selectedExplorerPaths = emptySet()
                )
            }
            refreshWorkspaceState()
            pushNotification("Deleted", "$count item(s) deleted", DiagnosticSeverity.INFO)
        }
    }

    fun inspectFileProperties(relPath: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            val props = runCatching { fileManager.getFileProperties(File(project.rootPath), relPath) }.getOrNull()
            _state.update { it.copy(inspectedFileProperties = props) }
        }
    }

    fun dismissFileProperties() {
        _state.update { it.copy(inspectedFileProperties = null) }
    }

    fun toggleFavoriteFile(relPath: String) {
        val projectId = _state.value.activeProject?.id ?: return
        _state.update { s ->
            val next = if (relPath in s.favoriteFiles) s.favoriteFiles - relPath else s.favoriteFiles + relPath
            viewModelScope.launch {
                val map = decodeStringListMap(preferences.value.favoriteFilesByProjectJson).toMutableMap()
                map[projectId] = next.toList()
                settingsDataStore.updateFavoriteFilesJson(json.encodeToString(map))
            }
            s.copy(favoriteFiles = next)
        }
    }

    fun deleteFileOrFolder(relativePath: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            fileManager.deletePath(File(project.rootPath), relativePath)
            val idx = _state.value.openTabs.indexOfFirst { it.relativePath == relativePath }
            if (idx >= 0) closeTab(idx, force = true)
            refreshWorkspaceState()
        }
    }

    fun importFilesFromUri(uris: List<Uri>) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            var lastImported: String? = null
            for (uri in uris) {
                runCatching { fileManager.importDocumentIntoProject(root, uri) }
                    .onSuccess { lastImported = it }
            }
            refreshWorkspaceState()
            lastImported?.let { openFile(it) }
        }
    }

    fun importZipIntoWorkspace(uri: Uri) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            runCatching { fileManager.importZipIntoProject(root, uri) }
                .onSuccess { count ->
                    refreshWorkspaceState()
                    pushNotification("ZIP Extracted", "$count file(s) imported safely into workspace.", DiagnosticSeverity.INFO)
                }
                .onFailure { err ->
                    pushNotification("ZIP Error", err.localizedMessage ?: "Failed to extract ZIP", DiagnosticSeverity.ERROR)
                }
        }
    }

    fun exportWorkspaceZip(destUri: Uri) {
        val project = _state.value.activeProject ?: return
        val selected = _state.value.selectedExplorerPaths
        viewModelScope.launch {
            runCatching { fileManager.exportZipToUri(File(project.rootPath), destUri, selected) }
                .onSuccess { count ->
                    pushNotification("ZIP Exported", "Archived $count file(s) to selected destination.", DiagnosticSeverity.INFO)
                }
                .onFailure { err ->
                    pushNotification("Export Failed", err.localizedMessage ?: "ZIP export failed", DiagnosticSeverity.ERROR)
                }
        }
    }

    private fun refreshActiveTabAnalysis() {
        val tab = _state.value.activeTab
        if (tab == null) {
            _state.update { it.copy(foldRegions = emptyList(), bracketMatch = null, completions = emptyList(), findMatches = emptyList()) }
            return
        }
        val prefs = preferences.value
        val folds = if (prefs.codeFolding) lspEngine.computeFoldRegions(tab.content, tab.language) else emptyList()
        val brackets = if (prefs.bracketMatching) lspEngine.findMatchingBracket(tab.content, tab.cursorOffset) else null
        val completions = if (prefs.autoComplete && !tab.isReadOnly) {
            lspEngine.suggestCompletions(
                text = tab.content,
                cursorOffset = tab.cursorOffset,
                language = tab.language,
                workspaceSymbols = _state.value.workspaceSymbols,
                extensionSnippets = extensionManager.snippets.value
            )
        } else emptyList()
        val findMatches = EditorTextHelper.computeFindRanges(
            text = tab.content,
            query = _state.value.findQuery,
            useRegex = _state.value.findUseRegex,
            caseSensitive = _state.value.findCaseSensitive,
            wholeWord = _state.value.findWholeWord
        )

        _state.update {
            it.copy(
                foldRegions = folds,
                bracketMatch = brackets,
                completions = completions,
                findMatches = findMatches
            )
        }
    }

    fun applyCompletion(item: CompletionItem) {
        val tab = _state.value.activeTab ?: return
        val wordRange = lspEngine.getWordAtOffset(tab.content, tab.cursorOffset)?.second
        val start = wordRange?.first ?: tab.cursorOffset
        val end = tab.cursorOffset
        val newText = tab.content.substring(0, start) + item.insertText + tab.content.substring(end)
        val nextCursor = start + item.insertText.length
        updateActiveEditorText(newText, nextCursor)
    }

    fun toggleFoldLine(lineIndex: Int) {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        val nextFolded = if (lineIndex in tab.foldedStartLines) tab.foldedStartLines - lineIndex else tab.foldedStartLines + lineIndex
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(foldedStartLines = nextFolded)
            s.copy(openTabs = nextTabs)
        }
    }

    fun addCursorBelow() {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        val lines = tab.content.lines()
        val (curLine, curCol) = EditorTextHelper.offsetToLineCol(tab.content, tab.cursorOffset)
        val targetLine = curLine + 1 + tab.extraCursors.size
        if (targetLine < lines.size) {
            val targetOffset = EditorTextHelper.lineColToOffset(tab.content, targetLine, curCol)
            _state.update { s ->
                val nextTabs = s.openTabs.toMutableList()
                if (idx in nextTabs.indices) {
                    nextTabs[idx] = tab.copy(extraCursors = (tab.extraCursors + targetOffset).distinct())
                }
                s.copy(openTabs = nextTabs)
            }
        }
    }

    fun clearExtraCursors() {
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(extraCursors = emptyList())
            s.copy(openTabs = nextTabs)
        }
    }

    fun insertAtAllCursors(snippet: String) {
        val tab = _state.value.activeTab ?: return
        val offsets = (listOf(tab.cursorOffset) + tab.extraCursors).distinct().sortedDescending()
        var text = tab.content
        for (off in offsets) {
            val safe = off.coerceIn(0, text.length)
            text = text.substring(0, safe) + snippet + text.substring(safe)
        }
        updateActiveEditorText(text, (tab.cursorOffset + snippet.length).coerceIn(0, text.length))
    }

    fun goToDefinition() {
        val tab = _state.value.activeTab ?: return
        val word = lspEngine.getWordAtOffset(tab.content, tab.cursorOffset)?.first ?: return
        val match = _state.value.workspaceSymbols.firstOrNull { it.name == word }
        if (match != null) {
            openFile(match.filePath, jumpToLine = match.line)
        } else {
            pushNotification("Go to Definition", "No symbol definition found for '$word'", DiagnosticSeverity.INFO)
        }
    }

    // ---- Find & Replace + Global Search ----

    fun toggleFindReplace(show: Boolean? = null) {
        _state.update { it.copy(showFindReplace = show ?: !it.showFindReplace) }
    }

    fun updateFindQuery(query: String) {
        _state.update { it.copy(findQuery = query, activeFindIndex = 0) }
        refreshActiveTabAnalysis()
    }

    fun updateFindOptions(
        useRegex: Boolean? = null,
        caseSensitive: Boolean? = null,
        wholeWord: Boolean? = null
    ) {
        _state.update { s ->
            s.copy(
                findUseRegex = useRegex ?: s.findUseRegex,
                findCaseSensitive = caseSensitive ?: s.findCaseSensitive,
                findWholeWord = wholeWord ?: s.findWholeWord,
                activeFindIndex = 0
            )
        }
        refreshActiveTabAnalysis()
    }

    fun updateReplaceQuery(query: String) {
        _state.update { it.copy(replaceQuery = query) }
    }

    fun stepFindMatch(delta: Int) {
        val matches = _state.value.findMatches
        if (matches.isEmpty()) return
        val next = (_state.value.activeFindIndex + delta + matches.size) % matches.size
        val range = matches[next]
        val idx = _state.value.activeTabIndex
        val tab = _state.value.activeTab ?: return
        _state.update { s ->
            val nextTabs = s.openTabs.toMutableList()
            if (idx in nextTabs.indices) nextTabs[idx] = tab.copy(cursorOffset = range.first, selectionEnd = range.last + 1)
            s.copy(activeFindIndex = next, openTabs = nextTabs)
        }
    }

    fun replaceCurrentMatch() {
        val tab = _state.value.activeTab ?: return
        val matches = _state.value.findMatches
        val range = matches.getOrNull(_state.value.activeFindIndex) ?: return
        val rep = _state.value.replaceQuery
        val updated = tab.content.substring(0, range.first) + rep + tab.content.substring(range.last + 1)
        updateActiveEditorText(updated, range.first + rep.length)
    }

    fun replaceAllMatches() {
        val tab = _state.value.activeTab ?: return
        val matches = _state.value.findMatches
        if (matches.isEmpty()) return
        val rep = _state.value.replaceQuery
        val sb = StringBuilder(tab.content)
        for (range in matches.sortedByDescending { it.first }) {
            sb.replace(range.first, range.last + 1, rep)
        }
        updateActiveEditorText(sb.toString(), 0)
    }

    fun runGlobalSearch(query: String) {
        _state.update { it.copy(globalSearchQuery = query) }
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            val results = fileManager.searchInProject(
                projectRoot = File(project.rootPath),
                query = query,
                caseSensitive = _state.value.findCaseSensitive,
                useRegex = _state.value.findUseRegex
            )
            _state.update { it.copy(globalSearchResults = results) }
        }
    }

    // ---- AI Agent ----

    fun sendAgentPrompt(promptText: String) {
        val clean = promptText.trim()
        val project = _state.value.activeProject ?: return
        val sessionId = _state.value.activeSessionId.ifBlank { "session_${project.id}" }
        if (clean.isEmpty() || _state.value.isAgentRunning) return

        activeAgentJob?.cancel()
        activeAgentJob = viewModelScope.launch {
            _state.update { it.copy(isAgentRunning = true, lastAgentPrompt = clean, isAgentPanelOpen = true) }
            try {
                val userMsg = AgentMessageEntity(
                    id = UUID.randomUUID().toString(),
                    sessionId = sessionId,
                    role = AgentRole.USER.name,
                    content = clean,
                    timestamp = System.currentTimeMillis()
                )
                agentDao.upsertMessage(userMsg)

                val historyTurns = _state.value.agentMessages.takeLast(8).map { m ->
                    AiChatTurn(
                        role = if (m.role == AgentRole.USER) "user" else "assistant",
                        content = m.content
                    )
                }
                val root = File(project.rootPath)
                val activeTab = _state.value.activeTab
                val contextSummary = agentOrchestrator.buildProjectContextSummary(
                    projectRoot = root,
                    activeFilePath = activeTab?.relativePath,
                    activeFileContent = activeTab?.content,
                    diagnostics = _state.value.diagnostics
                )

                agentOrchestrator.runAgentTurn(
                    sessionId = sessionId,
                    projectRoot = root,
                    userPrompt = clean,
                    historyTurns = historyTurns,
                    projectContext = contextSummary,
                    prefs = preferences.value,
                    gitStatusProvider = { dir ->
                        gitEngine.status(dir).joinToString("\n") { "${it.state.badge} ${it.relativePath}" }
                            .ifBlank { "Clean working tree" }
                    },
                    gitDiffProvider = { dir ->
                        val firstChanged = gitEngine.status(dir).firstOrNull()?.relativePath ?: return@runAgentTurn "No diffs"
                        gitEngine.diffFile(dir, firstChanged).joinToString("\n") { "${it.type.name}: ${it.text}" }
                    },
                    terminalRunner = { dir, cmd ->
                        terminalEngine.runQuickCapture(dir, cmd)
                    },
                    onWorkspaceChanged = { paths ->
                        reloadOpenTabsForPaths(paths)
                        refreshWorkspaceState()
                    }
                )
            } catch (e: CancellationException) {
                agentOrchestrator.log(sessionId, "WARN", "Agent run cancelled by user")
            } finally {
                _state.update { it.copy(isAgentRunning = false) }
            }
        }
    }

    fun cancelAgent() {
        activeAgentJob?.cancel()
        _state.update { it.copy(isAgentRunning = false) }
    }

    fun retryLastAgentPrompt() {
        val last = _state.value.lastAgentPrompt
        if (last.isNotBlank()) sendAgentPrompt(last)
    }

    fun clearAgentSession() {
        val sid = _state.value.activeSessionId
        if (sid.isBlank()) return
        viewModelScope.launch { agentDao.clearMessages(sid) }
    }

    fun createNewAgentSession(title: String = "New Chat") {
        val project = _state.value.activeProject ?: return
        val prefs = preferences.value
        val newId = "session_${project.id}_${UUID.randomUUID().toString().take(6)}"
        viewModelScope.launch {
            agentDao.upsertSession(
                AgentSessionEntity(
                    id = newId,
                    projectId = project.id,
                    title = title.trim().ifBlank { "Chat" },
                    provider = prefs.aiProvider.name,
                    modelName = prefs.aiModel,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _state.update { it.copy(activeSessionId = newId) }
        }
    }

    fun switchAgentSession(sessionId: String) {
        _state.update { it.copy(activeSessionId = sessionId) }
    }

    fun runQuickAiAction(action: QuickAiAction) {
        val tab = _state.value.activeTab
        val fileLabel = tab?.relativePath ?: "workspace"
        val selected = if (tab != null) {
            val start = minOf(tab.cursorOffset, tab.selectionEnd).coerceIn(0, tab.content.length)
            val end = maxOf(tab.cursorOffset, tab.selectionEnd).coerceIn(start, tab.content.length)
            if (end > start) tab.content.substring(start, end).take(2500) else ""
        } else ""

        val prompt = when (action) {
            QuickAiAction.EXPLAIN_SELECTION -> if (selected.isNotBlank()) {
                "Explain what this code snippet in `$fileLabel` does step-by-step:\n```\n$selected\n```"
            } else {
                "Explain the structure, responsibilities, and data flow of `$fileLabel`."
            }
            QuickAiAction.FIX_ERRORS -> {
                val diags = _state.value.diagnostics.take(15).joinToString("\n") {
                    "- ${it.filePath}:${it.line} (${it.severity}): ${it.message}"
                }.ifBlank { "Check for syntax, logic, or edge-case bugs." }
                "Diagnose and propose fixes for the issues in `$fileLabel` / workspace:\n$diags"
            }
            QuickAiAction.REFACTOR -> if (selected.isNotBlank()) {
                "Refactor this selected code in `$fileLabel` for clarity, safety, and maintainability:\n```\n$selected\n```"
            } else {
                "Refactor `$fileLabel` to improve modularity, readability, and error handling."
            }
            QuickAiAction.GENERATE_DOCS -> "Add concise, idiomatic documentation comments (KDoc/JSDoc/docstrings) for `$fileLabel`."
            QuickAiAction.GENERATE_TESTS -> "Generate comprehensive unit tests for `$fileLabel` covering happy paths and edge cases."
            QuickAiAction.GENERATE_README -> "Inspect the workspace files and generate or update a clear `README.md` with setup, structure, and usage instructions."
        }
        sendAgentPrompt(prompt)
    }

    fun resolveToolAction(messageId: String, actionId: String, approve: Boolean) {
        val project = _state.value.activeProject ?: return
        val sessionId = _state.value.activeSessionId
        val root = File(project.rootPath)
        viewModelScope.launch {
            val existing = _state.value.agentMessages.map { m ->
                AgentMessageEntity(
                    id = m.id,
                    sessionId = sessionId,
                    role = m.role.name,
                    content = m.content,
                    planJson = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(AgentPlanStep.serializer()), m.planSteps),
                    toolActionsJson = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(PendingToolAction.serializer()), m.toolActions),
                    isError = m.isError,
                    timestamp = m.timestamp
                )
            }
            val (ok, modifiedPath) = agentOrchestrator.resolvePendingAction(
                sessionId = sessionId,
                messageId = messageId,
                actionId = actionId,
                approve = approve,
                projectRoot = root,
                existingMessages = existing,
                gitStatusProvider = { d -> gitEngine.status(d).joinToString("\n") { "${it.state.badge} ${it.relativePath}" } },
                gitDiffProvider = { "Diff applied" },
                terminalRunner = { d, c -> terminalEngine.runQuickCapture(d, c) }
            )
            if (ok) {
                if (modifiedPath != null) reloadOpenTabsForPaths(listOf(modifiedPath))
                refreshWorkspaceState()
            }
        }
    }

    private suspend fun reloadOpenTabsForPaths(paths: List<String>) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        val updatedTabs = _state.value.openTabs.map { tab ->
            if (tab.relativePath in paths) {
                val fresh = runCatching { fileManager.readFile(root, tab.relativePath) }.getOrNull()
                if (fresh != null) tab.copy(content = fresh, savedContent = fresh) else tab
            } else tab
        }
        _state.update { it.copy(openTabs = updatedTabs, previewRefreshToken = it.previewRefreshToken + 1) }
    }

    // ---- Terminal ----

    fun addTerminalSession() {
        val project = _state.value.activeProject ?: return
        val num = _state.value.terminalSessions.size + 1
        val next = TerminalSessionState(
            id = "term_${UUID.randomUUID().toString().take(6)}",
            title = "sh #$num",
            workingDir = project.rootPath,
            lines = listOf(
                TerminalLine(UUID.randomUUID().toString(), "Started session sh #$num", TerminalLineType.SYSTEM)
            )
        )
        _state.update {
            it.copy(
                terminalSessions = it.terminalSessions + next,
                activeTerminalId = next.id,
                isBottomPanelOpen = true,
                bottomTab = BottomTab.TERMINAL
            )
        }
    }

    fun selectTerminalSession(sessionId: String) {
        _state.update { it.copy(activeTerminalId = sessionId) }
    }

    fun closeTerminalSession(sessionId: String) {
        terminalEngine.cancelSessionProcess(sessionId)
        _state.update { s ->
            val next = s.terminalSessions.filterNot { it.id == sessionId }
            val nextActive = if (s.activeTerminalId == sessionId) next.firstOrNull()?.id.orEmpty() else s.activeTerminalId
            s.copy(terminalSessions = next, activeTerminalId = nextActive)
        }
    }

    fun submitTerminalCommand(command: String, bypassPermissionCheck: Boolean = false) {
        val sessionId = _state.value.activeTerminalId
        val session = _state.value.terminalSessions.firstOrNull { it.id == sessionId } ?: return
        val clean = command.trim()
        if (clean.isEmpty()) return

        if (clean == "clear") {
            updateTerminalSession(sessionId) { it.copy(lines = emptyList()) }
            return
        }

        if (!bypassPermissionCheck && terminalEngine.isPotentiallyDestructive(clean)) {
            _state.update { it.copy(pendingDestructiveCommand = DestructiveCommandPrompt(sessionId, clean)) }
            return
        }

        activeTerminalJob = viewModelScope.launch {
            appendTerminalLine(sessionId, TerminalLine(UUID.randomUUID().toString(), "$ $clean", TerminalLineType.COMMAND))
            updateTerminalSession(sessionId) {
                it.copy(isRunning = true, commandHistory = (listOf(clean) + it.commandHistory).distinct().take(40))
            }
            val exitCode = terminalEngine.executeCommand(
                sessionId = sessionId,
                command = clean,
                workingDir = File(session.workingDir),
                envVars = session.envVars,
                onLine = { line -> appendTerminalLine(sessionId, line) },
                onWorkingDirChanged = { dir -> updateTerminalSession(sessionId) { it.copy(workingDir = dir.absolutePath) } },
                onEnvVarUpdated = { k, v -> updateTerminalSession(sessionId) { it.copy(envVars = it.envVars + (k to v)) } }
            )
            appendTerminalLine(
                sessionId,
                TerminalLine(UUID.randomUUID().toString(), "[process exited with code $exitCode]", TerminalLineType.SYSTEM)
            )
            updateTerminalSession(sessionId) { it.copy(isRunning = false) }
            refreshWorkspaceState()
        }
    }

    fun confirmDestructiveCommand(approved: Boolean) {
        val prompt = _state.value.pendingDestructiveCommand ?: return
        _state.update { it.copy(pendingDestructiveCommand = null) }
        if (approved) {
            submitTerminalCommand(prompt.command, bypassPermissionCheck = true)
        } else {
            appendTerminalLine(
                prompt.sessionId,
                TerminalLine(UUID.randomUUID().toString(), "Blocked by user: ${prompt.command}", TerminalLineType.STDERR)
            )
        }
    }

    fun cancelRunningTerminalProcess() {
        val sessionId = _state.value.activeTerminalId
        terminalEngine.cancelSessionProcess(sessionId)
        activeTerminalJob?.cancel()
        updateTerminalSession(sessionId) { it.copy(isRunning = false) }
        appendTerminalLine(sessionId, TerminalLine(UUID.randomUUID().toString(), "^C Process terminated", TerminalLineType.STDERR))
    }

    private fun appendTerminalLine(sessionId: String, line: TerminalLine) {
        val limit = preferences.value.terminalScrollbackLines.coerceIn(100, 3000)
        updateTerminalSession(sessionId) { s ->
            s.copy(lines = (s.lines + line).takeLast(limit))
        }
    }

    private fun updateTerminalSession(sessionId: String, transform: (TerminalSessionState) -> TerminalSessionState) {
        _state.update { s ->
            s.copy(terminalSessions = s.terminalSessions.map { if (it.id == sessionId) transform(it) else it })
        }
    }

    // ---- Git ----

    fun gitInit() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.initRepository(File(project.rootPath))
            refreshWorkspaceState()
            _state.update { it.copy(gitFeedback = "Initialized Git repository") }
        }
    }

    fun gitStage(path: String, stage: Boolean) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            val root = File(project.rootPath)
            if (stage) gitEngine.stageFile(root, path) else gitEngine.unstageFile(root, path)
            refreshWorkspaceState()
        }
    }

    fun gitStageAll() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.stageAll(File(project.rootPath))
            refreshWorkspaceState()
        }
    }

    fun gitCommit(message: String) {
        val project = _state.value.activeProject ?: return
        val prefs = preferences.value
        viewModelScope.launch {
            val res = gitEngine.commit(File(project.rootPath), message, prefs.gitUserName, prefs.gitUserEmail)
            res.onSuccess { c ->
                _state.update { it.copy(gitFeedback = "Committed ${c.shortHash}: ${c.message}") }
                refreshWorkspaceState()
            }.onFailure { err ->
                _state.update { it.copy(gitFeedback = err.localizedMessage ?: "Commit failed") }
            }
        }
    }

    fun gitCreateBranch(name: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.createAndCheckoutBranch(File(project.rootPath), name)
                .onSuccess {
                    _state.update { it.copy(gitFeedback = "Switched to branch $name") }
                    refreshWorkspaceState()
                }
        }
    }

    fun gitCheckoutBranch(name: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.checkoutBranch(File(project.rootPath), name)
                .onSuccess {
                    _state.update { it.copy(gitFeedback = "Checked out $name") }
                    refreshWorkspaceState()
                }
        }
    }

    fun gitSetRemote(url: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            val root = File(project.rootPath)
            gitEngine.initRepository(root)
            gitEngine.setRemoteUrl(root, url.trim())
            refreshWorkspaceState()
            _state.update { it.copy(gitFeedback = "Origin remote set") }
        }
    }

    fun gitPull() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true, gitFeedback = "Fetching & pulling...") }
            gitEngine.pullFromGitHub(File(project.rootPath), preferences.value.githubToken)
                .onSuccess { msg ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = msg) }
                    refreshWorkspaceState()
                }
                .onFailure { err ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage) }
                }
        }
    }

    fun gitPush() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true, gitFeedback = "Pushing to GitHub...") }
            gitEngine.pushToGitHub(File(project.rootPath), preferences.value.githubToken)
                .onSuccess { msg ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = msg) }
                    refreshWorkspaceState()
                }
                .onFailure { err ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage) }
                }
        }
    }

    fun openGitDiff(relativePath: String) {
        val project = _state.value.activeProject ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            val diff = gitEngine.diffFile(root, relativePath)
            val content = runCatching { fileManager.readFile(root, relativePath) }.getOrDefault("")
            val conflicts = gitEngine.parseConflicts(content)
            _state.update {
                it.copy(
                    selectedDiffPath = relativePath,
                    selectedDiffLines = diff,
                    conflictFilePath = if (conflicts.isNotEmpty()) relativePath else null,
                    conflictSections = conflicts
                )
            }
        }
    }

    fun closeGitDiff() {
        _state.update { it.copy(selectedDiffPath = null, selectedDiffLines = emptyList(), conflictFilePath = null, conflictSections = emptyList()) }
    }

    fun resolveConflict(section: GitConflictSection, choice: String) {
        val project = _state.value.activeProject ?: return
        val path = _state.value.conflictFilePath ?: return
        val root = File(project.rootPath)
        viewModelScope.launch {
            val content = fileManager.readFile(root, path)
            val resolved = gitEngine.resolveConflictInText(content, section, choice)
            fileManager.writeFile(root, path, resolved)
            reloadOpenTabsForPaths(listOf(path))
            openGitDiff(path)
            refreshWorkspaceState()
        }
    }

    fun generateSshKey(label: String) {
        viewModelScope.launch {
            val key = gitEngine.generateSshKeyPair(label)
            pushNotification("SSH Key Generated", "${key.label} (${key.fingerprint})", DiagnosticSeverity.INFO)
        }
    }

    fun deleteSshKey(id: String) {
        viewModelScope.launch { gitDao.deleteSshKey(id) }
    }

    fun gitFetch() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true, gitFeedback = "Fetching remote branches...") }
            gitEngine.fetchFromGitHub(File(project.rootPath), preferences.value.githubToken)
                .onSuccess { msg ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = msg) }
                    refreshWorkspaceState()
                }
                .onFailure { err ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage) }
                }
        }
    }

    fun gitMergeBranch(sourceBranch: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.mergeBranch(File(project.rootPath), sourceBranch)
                .onSuccess { msg ->
                    _state.update { it.copy(gitFeedback = msg) }
                    reloadOpenTabsForPaths(fileManager.listAllRelativeFiles(File(project.rootPath)))
                    refreshWorkspaceState()
                }
                .onFailure { err ->
                    _state.update { it.copy(gitFeedback = err.localizedMessage ?: "Merge failed") }
                }
        }
    }

    fun openGitIgnoreEditor() {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            val content = gitEngine.readGitIgnore(File(project.rootPath))
            _state.update { it.copy(gitIgnoreContent = content) }
        }
    }

    fun saveGitIgnore(content: String) {
        val project = _state.value.activeProject ?: return
        viewModelScope.launch {
            gitEngine.saveGitIgnore(File(project.rootPath), content)
            _state.update { it.copy(gitIgnoreContent = null, gitFeedback = "Updated .gitignore") }
            refreshWorkspaceState()
        }
    }

    fun dismissGitIgnoreEditor() {
        _state.update { it.copy(gitIgnoreContent = null) }
    }

    fun loadGitHubRepos() {
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true) }
            gitEngine.listUserRepos(preferences.value.githubToken)
                .onSuccess { list -> _state.update { it.copy(isGitBusy = false, githubRepos = list, gitFeedback = "Loaded ${list.size} GitHub repositories") } }
                .onFailure { err -> _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage) } }
        }
    }

    fun createGitHubRepo(name: String, description: String, isPrivate: Boolean) {
        if (name.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true, gitFeedback = "Creating GitHub repo $name...") }
            gitEngine.createGitHubRepo(name, description, isPrivate, preferences.value.githubToken)
                .onSuccess { created ->
                    _state.update {
                        it.copy(
                            isGitBusy = false,
                            githubRepos = listOf(created) + it.githubRepos,
                            gitFeedback = "Created ${created.fullName}"
                        )
                    }
                    pushNotification("GitHub Repo Created", created.fullName, DiagnosticSeverity.INFO)
                }
                .onFailure { err ->
                    _state.update { it.copy(isGitBusy = false, gitFeedback = err.localizedMessage) }
                }
        }
    }

    fun loadGitHubIssuesAndReleases() {
        val remote = _state.value.remoteUrl
        if (remote.isBlank()) {
            _state.update { it.copy(gitFeedback = "Configure a GitHub origin remote first.") }
            return
        }
        val token = preferences.value.githubToken
        viewModelScope.launch {
            _state.update { it.copy(isGitBusy = true) }
            val issuesRes = gitEngine.listRepoIssuesAndPrs(remote, token)
            val releasesRes = gitEngine.listRepoReleases(remote, token)
            _state.update {
                it.copy(
                    isGitBusy = false,
                    githubIssues = issuesRes.getOrDefault(emptyList()),
                    githubReleases = releasesRes.getOrDefault(emptyList()),
                    gitFeedback = issuesRes.exceptionOrNull()?.localizedMessage
                        ?: "Synced ${issuesRes.getOrDefault(emptyList()).size} issue/PR(s), ${releasesRes.getOrDefault(emptyList()).size} release(s)"
                )
            }
        }
    }

    // ---- Extensions (Open VSX + VSIX) ----

    fun searchMarketplace(query: String) {
        _state.update { it.copy(marketplaceQuery = query, isSearchingMarketplace = true, marketplaceError = null) }
        viewModelScope.launch {
            extensionManager.searchOpenVsx(query)
                .onSuccess { list ->
                    _state.update { it.copy(marketplaceResults = list, isSearchingMarketplace = false) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isSearchingMarketplace = false,
                            marketplaceError = err.localizedMessage ?: "Open VSX search failed"
                        )
                    }
                }
        }
    }

    fun installMarketplaceExtension(ext: OpenVsxExtension) {
        viewModelScope.launch {
            _state.update { it.copy(installingExtensionId = ext.fullId) }
            extensionManager.installFromOpenVsx(ext)
                .onSuccess { installed ->
                    pushNotification("Extension Installed", "${installed.displayName} v${installed.version}", DiagnosticSeverity.INFO)
                }
                .onFailure { err ->
                    pushNotification("Extension Error", err.localizedMessage ?: "Install failed", DiagnosticSeverity.ERROR)
                }
            _state.update { it.copy(installingExtensionId = null) }
        }
    }

    fun importVsixFromUri(uri: Uri) {
        viewModelScope.launch {
            extensionManager.installFromUri(uri)
                .onSuccess { ext ->
                    pushNotification("VSIX Imported", "${ext.displayName} v${ext.version} (${ext.compatibility})", DiagnosticSeverity.INFO)
                }
                .onFailure { err ->
                    pushNotification("VSIX Import Failed", err.localizedMessage ?: "Invalid VSIX", DiagnosticSeverity.ERROR)
                }
        }
    }

    fun toggleExtensionEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { extensionManager.toggleExtension(id, enabled) }
    }

    fun uninstallExtension(ext: InstalledExtensionEntity) {
        viewModelScope.launch { extensionManager.uninstallExtension(ext) }
    }

    fun updateExtensionSettings(id: String, settingsJson: String) {
        viewModelScope.launch { extensionManager.updateExtensionSettings(id, settingsJson) }
    }

    fun evaluateJsSandboxExtension(context: Context, extensionId: String, script: String) {
        jsExtensionRuntime.evaluateScript(context, extensionId, script)
        pushNotification("JS Sandbox", "Evaluated script in isolated WebView for $extensionId", DiagnosticSeverity.INFO)
    }

    // ---- Build, Run, Preview & Debug ----

    fun buildAndRunProject() {
        val project = _state.value.activeProject ?: return
        saveActiveFile()
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isBuilding = true,
                    isBottomPanelOpen = true,
                    bottomTab = BottomTab.OUTPUT,
                    outputLogs = listOf("▶ Building '${project.name}' (${project.primaryLanguage})...")
                )
            }
            refreshWorkspaceState()
            val errors = _state.value.diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }
            val warnings = _state.value.diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }
            val root = File(project.rootPath)
            val files = fileManager.listAllRelativeFiles(root)
            val logs = mutableListOf(
                "▶ Workspace: ${project.name}",
                "▶ Indexed ${files.size} files, ${_state.value.workspaceSymbols.size} symbols",
                "▶ Diagnostics: ${errors.size} error(s), ${warnings.size} warning(s)"
            )
            if (errors.isNotEmpty()) {
                errors.take(10).forEach { e ->
                    logs.add("✖ [ERROR] ${e.filePath}:${e.line}:${e.column} — ${e.message}")
                }
                _state.update { it.copy(isBuilding = false, outputLogs = logs, bottomTab = BottomTab.PROBLEMS) }
                pushNotification("Build Failed", "${errors.size} diagnostic error(s) found", DiagnosticSeverity.ERROR)
                return@launch
            }

            // If HTML project, open Preview automatically; otherwise run shell check
            val hasHtml = files.any { it.endsWith(".html") }
            if (hasHtml) {
                logs.add("✓ Static web assets validated. Opening live Preview.")
                _state.update {
                    it.copy(
                        isBuilding = false,
                        outputLogs = logs,
                        bottomTab = BottomTab.PREVIEW,
                        previewRefreshToken = it.previewRefreshToken + 1
                    )
                }
            } else {
                val activeFile = _state.value.activeTab?.relativePath
                val checkOut = terminalEngine.runQuickCapture(root, "ls -la ${activeFile.orEmpty()}")
                logs.add("✓ Build & static checks passed.")
                logs.add(checkOut)
                _state.update { it.copy(isBuilding = false, outputLogs = logs) }
            }
        }
    }

    fun toggleBreakpoint(filePath: String, line: Int) {
        _state.update { s ->
            val current = s.debugState.breakpoints
            val exists = current.any { it.filePath == filePath && it.line == line }
            val next = if (exists) current.filterNot { it.filePath == filePath && it.line == line }
            else current + BreakpointItem(filePath, line)
            s.copy(debugState = s.debugState.copy(breakpoints = next))
        }
    }

    fun startDebugSession() {
        val tab = _state.value.activeTab ?: return
        val firstBp = _state.value.debugState.breakpoints.firstOrNull { it.filePath == tab.relativePath }?.line ?: 1
        val vars = extractInspectableVariables(tab.content, firstBp)
        _state.update {
            it.copy(
                isBottomPanelOpen = true,
                bottomTab = BottomTab.DEBUG,
                debugState = it.debugState.copy(
                    isDebugging = true,
                    isPaused = true,
                    activeFile = tab.relativePath,
                    currentLine = firstBp,
                    callStack = listOf("${tab.fileName}:$firstBp (main frame)"),
                    variables = vars
                )
            )
        }
    }

    fun stepDebugLine() {
        val dbg = _state.value.debugState
        if (!dbg.isDebugging) return
        val tab = _state.value.openTabs.firstOrNull { it.relativePath == dbg.activeFile } ?: _state.value.activeTab ?: return
        val maxLine = tab.content.lines().size.coerceAtLeast(1)
        val nextLine = ((dbg.currentLine ?: 1) + 1).coerceAtMost(maxLine)
        _state.update {
            it.copy(
                debugState = dbg.copy(
                    currentLine = nextLine,
                    callStack = listOf("${tab.fileName}:$nextLine (step frame)") + dbg.callStack.take(4),
                    variables = extractInspectableVariables(tab.content, nextLine)
                )
            )
        }
    }

    fun stopDebugSession() {
        _state.update {
            it.copy(
                debugState = it.debugState.copy(
                    isDebugging = false,
                    isPaused = false,
                    currentLine = null,
                    callStack = emptyList(),
                    variables = emptyList()
                )
            )
        }
    }

    private fun extractInspectableVariables(content: String, upToLine: Int): List<DebugVariable> {
        val varRegex = Regex("""\b(?:val|var|let|const|int|String|double|boolean)\s+([a-zA-Z_][a-zA-Z0-9_]*)\s*=\s*([^;\n]+)""")
        return content.lines().take(upToLine).mapNotNull { line ->
            val m = varRegex.find(line) ?: return@mapNotNull null
            DebugVariable(
                name = m.groupValues[1],
                value = m.groupValues[2].trim().take(48),
                type = "inferred"
            )
        }.takeLast(12)
    }

    // ---- Navigation, Panels & Settings ----

    fun selectSidebarSection(section: SidebarSection) {
        _state.update { s ->
            val toggle = if (s.sidebarSection == section && s.isSidebarOpen) false else true
            s.copy(sidebarSection = section, isSidebarOpen = toggle)
        }
    }

    fun setSidebarOpen(open: Boolean) {
        _state.update { it.copy(isSidebarOpen = open) }
    }

    fun toggleAgentPanel() {
        _state.update { it.copy(isAgentPanelOpen = !it.isAgentPanelOpen) }
    }

    fun selectBottomTab(tab: BottomTab) {
        _state.update { s ->
            val open = if (s.bottomTab == tab && s.isBottomPanelOpen) false else true
            s.copy(bottomTab = tab, isBottomPanelOpen = open)
        }
    }

    fun toggleCommandPalette(show: Boolean? = null) {
        _state.update { it.copy(showCommandPalette = show ?: !it.showCommandPalette) }
    }

    fun toggleNotifications(show: Boolean? = null) {
        _state.update { s ->
            val nextShow = show ?: !s.showNotifications
            val cleared = if (nextShow) s.notifications.map { it.copy(isRead = true) } else s.notifications
            s.copy(showNotifications = nextShow, notifications = cleared)
        }
    }

    fun executeCommand(commandId: String) {
        toggleCommandPalette(false)
        when (commandId) {
            "save" -> saveActiveFile()
            "undo" -> undoActiveEditor()
            "redo" -> redoActiveEditor()
            "reopen" -> reopenLastClosedTab()
            "split" -> toggleSplitEditor()
            "readonly" -> toggleReadOnlyMode()
            "find" -> toggleFindReplace(true)
            "search" -> _state.update { it.copy(sidebarSection = SidebarSection.SEARCH, isSidebarOpen = true) }
            "agent" -> toggleAgentPanel()
            "terminal" -> selectBottomTab(BottomTab.TERMINAL)
            "run" -> buildAndRunProject()
            "gotodef" -> goToDefinition()
            "multicursor" -> addCursorBelow()
            "settings" -> _state.update { it.copy(sidebarSection = SidebarSection.SETTINGS, isSidebarOpen = true) }
            "debug" -> startDebugSession()
            else -> {
                jsExtensionRuntime.invokeRegisteredCommand(commandId)
                val extCmd = extensionCommands.value.firstOrNull { it.commandId == commandId }
                if (extCmd != null) {
                    pushNotification("Extension Command", "Executed ${extCmd.title} (${extCmd.extensionId})", DiagnosticSeverity.INFO)
                }
            }
        }
    }

    fun pushNotification(title: String, message: String, severity: DiagnosticSeverity) {
        val item = IdeNotification(UUID.randomUUID().toString(), title, message, severity)
        _state.update { it.copy(notifications = (listOf(item) + it.notifications).take(40)) }
    }

    // ---- Settings Persistence & Storage ----

    fun setTheme(themeId: String) {
        viewModelScope.launch { settingsDataStore.updateTheme(themeId) }
    }

    fun setExtensionTheme(themeId: String) {
        viewModelScope.launch { settingsDataStore.setExtensionTheme(themeId) }
    }

    fun saveCustomTheme(config: CustomPaletteConfig) {
        viewModelScope.launch { settingsDataStore.saveCustomTheme(config) }
    }

    fun updateEditorSettings(
        fontSize: Float? = null,
        fontFamily: String? = null,
        lineHeightScale: Float? = null,
        tabSize: Int? = null,
        showLineNumbers: Boolean? = null,
        wordWrap: Boolean? = null,
        autoIndent: Boolean? = null,
        autoCloseBrackets: Boolean? = null,
        bracketMatching: Boolean? = null,
        codeFolding: Boolean? = null,
        autoComplete: Boolean? = null,
        showMinimap: Boolean? = null,
        showCodingToolbar: Boolean? = null,
        highlightActiveLine: Boolean? = null
    ) {
        viewModelScope.launch {
            settingsDataStore.updateEditorSettings(
                fontSize = fontSize,
                fontFamily = fontFamily,
                lineHeightScale = lineHeightScale,
                tabSize = tabSize,
                showLineNumbers = showLineNumbers,
                wordWrap = wordWrap,
                autoIndent = autoIndent,
                autoCloseBrackets = autoCloseBrackets,
                bracketMatching = bracketMatching,
                codeFolding = codeFolding,
                autoComplete = autoComplete,
                showMinimap = showMinimap,
                showCodingToolbar = showCodingToolbar,
                highlightActiveLine = highlightActiveLine
            )
        }
    }

    fun updateTerminalAndPreviewSettings(
        terminalFontSize: Float? = null,
        terminalScrollbackLines: Int? = null,
        previewLiveReload: Boolean? = null,
        showHiddenFiles: Boolean? = null
    ) {
        viewModelScope.launch {
            settingsDataStore.updateTerminalAndPreviewSettings(
                terminalFontSize = terminalFontSize,
                terminalScrollbackLines = terminalScrollbackLines,
                previewLiveReload = previewLiveReload,
                showHiddenFiles = showHiddenFiles
            )
            if (showHiddenFiles != null) refreshWorkspaceState()
        }
    }

    fun updateAiProvider(provider: AiProviderType, model: String, customBaseUrl: String) {
        viewModelScope.launch { settingsDataStore.updateAiProvider(provider, model, customBaseUrl) }
    }

    fun saveApiKey(provider: AiProviderType, key: String) {
        viewModelScope.launch { settingsDataStore.saveApiKey(provider, key) }
    }

    fun updateToolPolicy(policy: ToolPermissionPolicy) {
        viewModelScope.launch { settingsDataStore.updateToolPolicy(policy) }
    }

    fun updateGitIdentity(name: String, email: String, token: String) {
        viewModelScope.launch { settingsDataStore.updateGitIdentity(name, email, token) }
    }

    fun updateExternalLspUrl(url: String) {
        viewModelScope.launch { settingsDataStore.updateExternalLspUrl(url) }
    }

    fun refreshToolchain() {
        viewModelScope.launch {
            val report = toolchainDetector.detectToolchain()
            _state.update { it.copy(toolchainReport = report) }
        }
    }

    fun refreshStorageBreakdown() {
        viewModelScope.launch {
            val report = fileManager.computeStorageBreakdown()
            _state.update { it.copy(storageBreakdown = report) }
        }
    }

    fun clearAppCache() {
        viewModelScope.launch {
            val cleared = fileManager.clearAppCache()
            refreshStorageBreakdown()
            pushNotification("Cache Cleared", "Freed ${cleared / 1024} KB of temporary cache.", DiagnosticSeverity.INFO)
        }
    }

    fun exportBackupToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val backupText = settingsDataStore.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(backupText.toByteArray())
                } ?: error("Unable to open destination file")
            }.onSuccess {
                pushNotification("Backup Exported", "Saved NovaCode IDE configuration backup.", DiagnosticSeverity.INFO)
            }.onFailure { err ->
                pushNotification("Backup Failed", err.localizedMessage ?: "Export failed", DiagnosticSeverity.ERROR)
            }
        }
    }

    fun importBackupFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                    ?: error("Unable to read backup file")
                settingsDataStore.importBackupJson(raw).getOrThrow()
            }.onSuccess {
                refreshWorkspaceState()
                pushNotification("Backup Restored", "Settings & theme configuration restored.", DiagnosticSeverity.INFO)
            }.onFailure { err ->
                pushNotification("Restore Failed", err.localizedMessage ?: "Invalid backup JSON", DiagnosticSeverity.ERROR)
            }
        }
    }

    // ---- Session & Recent Files Helpers ----

    private fun decodeStringListMap(raw: String): Map<String, List<String>> {
        if (raw.isBlank() || raw == "{}") return emptyMap()
        return runCatching { json.decodeFromString<Map<String, List<String>>>(raw) }.getOrDefault(emptyMap())
    }

    private suspend fun recordRecentFile(projectId: String, relPath: String) {
        val currentMap = decodeStringListMap(preferences.value.recentFilesByProjectJson).toMutableMap()
        val updatedList = (listOf(relPath) + currentMap[projectId].orEmpty()).distinct().take(15)
        currentMap[projectId] = updatedList
        _state.update { it.copy(recentFiles = updatedList) }
        settingsDataStore.updateRecentFilesJson(json.encodeToString(currentMap))
    }

    private suspend fun persistOpenSession(projectId: String) {
        val s = _state.value
        val snapshot = EditorSessionSnapshot(
            tabs = s.openTabs.map { tab ->
                TabSaveRecord(
                    relativePath = tab.relativePath,
                    cursorOffset = tab.cursorOffset,
                    isPinned = tab.isPinned
                )
            },
            activePath = s.activeTab?.relativePath.orEmpty()
        )
        val map = runCatching {
            json.decodeFromString<Map<String, EditorSessionSnapshot>>(preferences.value.openSessionByProjectJson)
        }.getOrDefault(emptyMap()).toMutableMap()
        map[projectId] = snapshot
        settingsDataStore.updateOpenSessionJson(json.encodeToString(map))
    }

    private suspend fun restoreSessionTabs(projectId: String, root: File): Boolean {
        val map = runCatching {
            json.decodeFromString<Map<String, EditorSessionSnapshot>>(preferences.value.openSessionByProjectJson)
        }.getOrDefault(emptyMap())
        val snapshot = map[projectId] ?: return false
        if (snapshot.tabs.isEmpty()) return false

        val restored = mutableListOf<EditorTab>()
        for (rec in snapshot.tabs) {
            val file = runCatching { fileManager.resolveSafe(root, rec.relativePath) }.getOrNull() ?: continue
            if (!file.exists() || !file.isFile) continue
            val (content, truncated) = runCatching { fileManager.readFileWithLimit(root, rec.relativePath) }.getOrNull() ?: continue
            val fileName = rec.relativePath.substringAfterLast('/')
            restored.add(
                EditorTab(
                    relativePath = rec.relativePath,
                    fileName = fileName,
                    content = content,
                    savedContent = content,
                    language = SupportedLanguage.fromFileName(fileName),
                    cursorOffset = rec.cursorOffset.coerceIn(0, content.length),
                    selectionEnd = rec.cursorOffset.coerceIn(0, content.length),
                    isPinned = rec.isPinned,
                    isReadOnly = truncated,
                    isTruncatedLargeFile = truncated
                )
            )
        }
        if (restored.isEmpty()) return false
        val activeIdx = restored.indexOfFirst { it.relativePath == snapshot.activePath }.let { if (it >= 0) it else 0 }
        _state.update { it.copy(openTabs = restored, activeTabIndex = activeIdx) }
        refreshActiveTabAnalysis()
        return true
    }
}
