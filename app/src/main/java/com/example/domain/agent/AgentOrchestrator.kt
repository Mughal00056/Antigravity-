package com.example.domain.agent

import com.example.data.fs.ProjectFileManager
import com.example.data.local.AgentDao
import com.example.data.local.AgentLogEntity
import com.example.data.local.AgentMessageEntity
import com.example.data.local.AgentSessionEntity
import com.example.data.local.IdePreferencesState
import com.example.data.remote.AiCallResult
import com.example.data.remote.AiChatTurn
import com.example.data.remote.AiProviderClient
import com.example.domain.model.AgentPlanStep
import com.example.domain.model.AgentRole
import com.example.domain.model.AgentStepStatus
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.DiagnosticItem
import com.example.domain.model.PendingToolAction
import com.example.domain.model.ToolActionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ParsedAgentResponse(
    val summary: String,
    val planSteps: List<AgentPlanStep>,
    val requestedTools: List<RequestedToolCall>,
    val isFinal: Boolean
)

data class RequestedToolCall(
    val type: ToolActionType,
    val path: String = "",
    val content: String = "",
    val searchText: String = "",
    val replaceText: String = "",
    val command: String = "",
    val reason: String = ""
)

@Singleton
class AgentOrchestrator @Inject constructor(
    private val aiClient: AiProviderClient,
    private val fileManager: ProjectFileManager,
    private val agentDao: AgentDao,
    private val json: Json
) {
    suspend fun ensureSession(
        projectId: String,
        projectName: String,
        prefs: IdePreferencesState
    ): String {
        val sessionId = "session_$projectId"
        agentDao.upsertSession(
            AgentSessionEntity(
                id = sessionId,
                projectId = projectId,
                title = "$projectName Agent",
                provider = prefs.aiProvider.name,
                modelName = prefs.aiModel,
                updatedAt = System.currentTimeMillis()
            )
        )
        return sessionId
    }

    suspend fun log(sessionId: String, level: String, message: String) {
        agentDao.insertLog(
            AgentLogEntity(
                sessionId = sessionId,
                level = level,
                message = message,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun buildProjectContextSummary(
        projectRoot: File,
        activeFilePath: String?,
        activeFileContent: String?,
        diagnostics: List<DiagnosticItem>
    ): String = withContext(Dispatchers.IO) {
        val files = fileManager.listAllRelativeFiles(projectRoot).take(60)
        val diagLines = diagnostics.take(25).joinToString("\n") {
            "- [${it.severity}] ${it.filePath}:${it.line}: ${it.message}"
        }
        buildString {
            appendLine("WORKSPACE FILES (${files.size}):")
            files.forEach { appendLine("  - $it") }
            if (!activeFilePath.isNullOrBlank() && activeFileContent != null) {
                appendLine("\nACTIVE FILE ($activeFilePath):")
                appendLine("```")
                appendLine(activeFileContent.take(6000))
                appendLine("```")
            }
            if (diagLines.isNotBlank()) {
                appendLine("\nDIAGNOSTICS:")
                appendLine(diagLines)
            }
        }
    }

    suspend fun runAgentTurn(
        sessionId: String,
        projectRoot: File,
        userPrompt: String,
        historyTurns: List<AiChatTurn>,
        projectContext: String,
        prefs: IdePreferencesState,
        gitStatusProvider: suspend (File) -> String,
        gitDiffProvider: suspend (File) -> String,
        terminalRunner: suspend (File, String) -> String,
        onWorkspaceChanged: suspend (List<String>) -> Unit
    ): AgentMessageEntity {
        log(sessionId, "INFO", "Starting agent turn with ${prefs.aiProvider.displayName} (${prefs.aiModel})")

        val systemPrompt = """
            You are Nova Antigravity, an autonomous senior coding agent inside a native Android IDE.
            Always respond with a single valid JSON object matching this exact schema:
            {
              "summary": "Clear explanation of your analysis, plan, or result",
              "isFinal": true,
              "plan": [
                {"id": "1", "title": "Step title", "status": "COMPLETED|RUNNING|PENDING", "detail": "short detail"}
              ],
              "tools": [
                {
                  "type": "READ_FILE|WRITE_FILE|EDIT_FILE|DELETE_FILE|LIST_FILES|SEARCH_CODEBASE|RUN_TERMINAL|GIT_STATUS|GIT_DIFF",
                  "path": "relative/path/to/file.kt",
                  "content": "full file content for WRITE_FILE",
                  "searchText": "exact snippet to replace for EDIT_FILE or query for SEARCH_CODEBASE",
                  "replaceText": "replacement snippet for EDIT_FILE",
                  "command": "shell command for RUN_TERMINAL",
                  "reason": "why this tool is needed"
                }
              ]
            }
            Rules:
            - Use relative workspace paths only.
            - Prefer EDIT_FILE (with exact searchText) or WRITE_FILE for code edits.
            - Do not invent file contents you have not read or seen in context.
            - Set isFinal=false if you need to inspect READ_FILE / SEARCH_CODEBASE output before finalizing.
        """.trimIndent()

        val workingTurns = historyTurns.toMutableList()
        workingTurns.add(
            AiChatTurn(
                role = "user",
                content = "$projectContext\n\nUSER REQUEST:\n$userPrompt"
            )
        )

        val accumulatedActions = mutableListOf<PendingToolAction>()
        var latestPlan = emptyList<AgentPlanStep>()
        var finalSummary = ""
        val touchedFiles = mutableListOf<String>()

        val maxSteps = prefs.toolPolicy.maxAgentSteps.coerceIn(1, 12)
        for (stepIdx in 1..maxSteps) {
            log(sessionId, "INFO", "Agent iteration $stepIdx/$maxSteps")
            val apiKey = prefs.resolveApiKey()
            val result = aiClient.complete(
                provider = prefs.aiProvider,
                model = prefs.aiModel,
                apiKey = apiKey,
                customBaseUrl = prefs.customBaseUrl,
                systemPrompt = systemPrompt,
                turns = workingTurns
            )

            when (result) {
                is AiCallResult.Failure -> {
                    log(sessionId, "ERROR", result.message)
                    val errEntity = AgentMessageEntity(
                        id = UUID.randomUUID().toString(),
                        sessionId = sessionId,
                        role = AgentRole.ASSISTANT.name,
                        content = result.message,
                        planJson = json.encodeToString(latestPlan),
                        toolActionsJson = json.encodeToString(accumulatedActions),
                        isError = true,
                        timestamp = System.currentTimeMillis()
                    )
                    agentDao.upsertMessage(errEntity)
                    return errEntity
                }

                is AiCallResult.Success -> {
                    val parsed = parseAgentJson(result.rawText)
                    finalSummary = parsed.summary
                    if (parsed.planSteps.isNotEmpty()) {
                        latestPlan = parsed.planSteps
                    }

                    if (parsed.requestedTools.isEmpty()) {
                        log(sessionId, "INFO", "Agent completed without further tool calls")
                        break
                    }

                    val observations = StringBuilder()
                    var pausedForApproval = false

                    for (toolReq in parsed.requestedTools) {
                        val action = buildToolAction(projectRoot, toolReq)
                        val isReadOnly = toolReq.type in setOf(
                            ToolActionType.READ_FILE,
                            ToolActionType.LIST_FILES,
                            ToolActionType.SEARCH_CODEBASE,
                            ToolActionType.GIT_STATUS,
                            ToolActionType.GIT_DIFF
                        )
                        val needsApproval = when {
                            isReadOnly -> !prefs.toolPolicy.autoApproveReads
                            toolReq.type == ToolActionType.RUN_TERMINAL -> prefs.toolPolicy.requireApprovalForTerminal
                            else -> prefs.toolPolicy.requireApprovalForWrites
                        }

                        if (needsApproval) {
                            accumulatedActions.add(action.copy(status = ApprovalStatus.PENDING))
                            pausedForApproval = true
                            log(sessionId, "WARN", "Queued tool for user approval: ${action.title}")
                        } else {
                            val executed = executeToolAction(
                                projectRoot = projectRoot,
                                action = action,
                                searchQuery = toolReq.searchText,
                                gitStatusProvider = gitStatusProvider,
                                gitDiffProvider = gitDiffProvider,
                                terminalRunner = terminalRunner
                            )
                            accumulatedActions.add(executed)
                            observations.appendLine("[TOOL ${executed.type} ${executed.targetPath}]:\n${executed.output.take(3000)}")
                            if (executed.status == ApprovalStatus.AUTO_EXECUTED &&
                                executed.type in setOf(ToolActionType.WRITE_FILE, ToolActionType.EDIT_FILE, ToolActionType.DELETE_FILE) &&
                                executed.targetPath.isNotBlank()
                            ) {
                                touchedFiles.add(executed.targetPath)
                            }
                            log(sessionId, "INFO", "Auto-executed ${executed.type}: ${executed.targetPath.ifBlank { executed.command }}")
                        }
                    }

                    if (touchedFiles.isNotEmpty()) {
                        onWorkspaceChanged(touchedFiles.distinct())
                    }

                    if (pausedForApproval || parsed.isFinal || observations.isEmpty()) {
                        break
                    }

                    workingTurns.add(AiChatTurn("assistant", result.rawText))
                    workingTurns.add(AiChatTurn("user", "TOOL OBSERVATIONS:\n$observations\nProceed to next step or provide final summary."))
                }
            }
        }

        val assistantEntity = AgentMessageEntity(
            id = UUID.randomUUID().toString(),
            sessionId = sessionId,
            role = AgentRole.ASSISTANT.name,
            content = finalSummary.ifBlank { "Completed." },
            planJson = json.encodeToString(latestPlan),
            toolActionsJson = json.encodeToString(accumulatedActions),
            isError = false,
            timestamp = System.currentTimeMillis()
        )
        agentDao.upsertMessage(assistantEntity)
        return assistantEntity
    }

    suspend fun resolvePendingAction(
        sessionId: String,
        messageId: String,
        actionId: String,
        approve: Boolean,
        projectRoot: File,
        existingMessages: List<AgentMessageEntity>,
        gitStatusProvider: suspend (File) -> String,
        gitDiffProvider: suspend (File) -> String,
        terminalRunner: suspend (File, String) -> String
    ): Pair<Boolean, String?> {
        val msg = existingMessages.firstOrNull { it.id == messageId } ?: return false to null
        val actions = runCatching {
            json.decodeFromString<List<PendingToolAction>>(msg.toolActionsJson)
        }.getOrDefault(emptyList())

        val target = actions.firstOrNull { it.id == actionId } ?: return false to null
        val updatedAction = if (!approve) {
            log(sessionId, "WARN", "User rejected: ${target.title}")
            target.copy(status = ApprovalStatus.REJECTED, output = "Rejected by user")
        } else {
            val executed = executeToolAction(
                projectRoot = projectRoot,
                action = target,
                searchQuery = "",
                gitStatusProvider = gitStatusProvider,
                gitDiffProvider = gitDiffProvider,
                terminalRunner = terminalRunner
            )
            log(sessionId, "INFO", "User approved & executed: ${target.title}")
            executed.copy(status = if (executed.status == ApprovalStatus.FAILED) ApprovalStatus.FAILED else ApprovalStatus.APPROVED)
        }

        val updatedList = actions.map { if (it.id == actionId) updatedAction else it }
        agentDao.upsertMessage(msg.copy(toolActionsJson = json.encodeToString(updatedList)))
        val modifiedPath = if (approve && updatedAction.status == ApprovalStatus.APPROVED) target.targetPath.takeIf { it.isNotBlank() } else null
        return (updatedAction.status == ApprovalStatus.APPROVED) to modifiedPath
    }

    private suspend fun buildToolAction(projectRoot: File, req: RequestedToolCall): PendingToolAction {
        val existingContent = if (req.path.isNotBlank()) {
            runCatching { fileManager.readFile(projectRoot, req.path) }.getOrDefault("")
        } else ""

        val proposedContent = when (req.type) {
            ToolActionType.WRITE_FILE -> req.content
            ToolActionType.EDIT_FILE -> {
                if (req.searchText.isNotEmpty() && existingContent.contains(req.searchText)) {
                    existingContent.replaceFirst(req.searchText, req.replaceText)
                } else if (req.content.isNotBlank()) {
                    req.content
                } else {
                    existingContent
                }
            }
            ToolActionType.DELETE_FILE -> ""
            else -> ""
        }

        val diff = if (req.type in setOf(ToolActionType.WRITE_FILE, ToolActionType.EDIT_FILE, ToolActionType.DELETE_FILE)) {
            fileManager.computeLineDiff(existingContent, proposedContent)
        } else emptyList()

        val title = when (req.type) {
            ToolActionType.WRITE_FILE -> "Write ${req.path}"
            ToolActionType.EDIT_FILE -> "Edit ${req.path}"
            ToolActionType.DELETE_FILE -> "Delete ${req.path}"
            ToolActionType.RUN_TERMINAL -> "Run: ${req.command}"
            ToolActionType.READ_FILE -> "Read ${req.path}"
            ToolActionType.LIST_FILES -> "List workspace files"
            ToolActionType.SEARCH_CODEBASE -> "Search: ${req.searchText}"
            ToolActionType.GIT_STATUS -> "Git status"
            ToolActionType.GIT_DIFF -> "Git diff"
        }

        return PendingToolAction(
            id = UUID.randomUUID().toString().take(8),
            type = req.type,
            title = title,
            targetPath = req.path,
            command = req.command,
            oldContent = existingContent,
            newContent = proposedContent,
            diffPreview = diff
        )
    }

    private suspend fun executeToolAction(
        projectRoot: File,
        action: PendingToolAction,
        searchQuery: String,
        gitStatusProvider: suspend (File) -> String,
        gitDiffProvider: suspend (File) -> String,
        terminalRunner: suspend (File, String) -> String
    ): PendingToolAction {
        return try {
            val output = when (action.type) {
                ToolActionType.READ_FILE -> fileManager.readFile(projectRoot, action.targetPath)
                ToolActionType.WRITE_FILE, ToolActionType.EDIT_FILE -> {
                    fileManager.writeFile(projectRoot, action.targetPath, action.newContent)
                    "Saved ${action.targetPath} (${action.newContent.length} chars)"
                }
                ToolActionType.DELETE_FILE -> {
                    val ok = fileManager.deletePath(projectRoot, action.targetPath)
                    if (ok) "Deleted ${action.targetPath}" else "Could not delete ${action.targetPath}"
                }
                ToolActionType.LIST_FILES -> fileManager.listAllRelativeFiles(projectRoot).joinToString("\n")
                ToolActionType.SEARCH_CODEBASE -> {
                    val q = searchQuery.ifBlank { action.targetPath }
                    fileManager.searchInProject(projectRoot, q)
                        .take(40)
                        .joinToString("\n") { "${it.filePath}:${it.line}: ${it.lineText}" }
                        .ifBlank { "No matches found for '$q'" }
                }
                ToolActionType.GIT_STATUS -> gitStatusProvider(projectRoot)
                ToolActionType.GIT_DIFF -> gitDiffProvider(projectRoot)
                ToolActionType.RUN_TERMINAL -> terminalRunner(projectRoot, action.command)
            }
            action.copy(status = ApprovalStatus.AUTO_EXECUTED, output = output)
        } catch (e: Exception) {
            action.copy(status = ApprovalStatus.FAILED, output = "Tool error: ${e.localizedMessage}")
        }
    }

    private fun parseAgentJson(raw: String): ParsedAgentResponse {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        return try {
            val obj = JSONObject(cleaned)
            val summary = obj.optString("summary", cleaned)
            val isFinal = obj.optBoolean("isFinal", true)

            val planList = mutableListOf<AgentPlanStep>()
            val planArr = obj.optJSONArray("plan") ?: JSONArray()
            for (i in 0 until planArr.length()) {
                val p = planArr.optJSONObject(i) ?: continue
                val status = runCatching {
                    AgentStepStatus.valueOf(p.optString("status", "COMPLETED").uppercase())
                }.getOrDefault(AgentStepStatus.COMPLETED)
                planList.add(
                    AgentPlanStep(
                        id = p.optString("id", (i + 1).toString()),
                        title = p.optString("title", "Step ${i + 1}"),
                        status = status,
                        detail = p.optString("detail", "")
                    )
                )
            }

            val toolsList = mutableListOf<RequestedToolCall>()
            val toolsArr = obj.optJSONArray("tools") ?: JSONArray()
            for (i in 0 until toolsArr.length()) {
                val t = toolsArr.optJSONObject(i) ?: continue
                val type = runCatching {
                    ToolActionType.valueOf(t.optString("type").uppercase())
                }.getOrNull() ?: continue
                toolsList.add(
                    RequestedToolCall(
                        type = type,
                        path = t.optString("path", ""),
                        content = t.optString("content", ""),
                        searchText = t.optString("searchText", ""),
                        replaceText = t.optString("replaceText", ""),
                        command = t.optString("command", ""),
                        reason = t.optString("reason", "")
                    )
                )
            }

            ParsedAgentResponse(summary, planList, toolsList, isFinal)
        } catch (_: Exception) {
            ParsedAgentResponse(
                summary = raw,
                planSteps = emptyList(),
                requestedTools = emptyList(),
                isFinal = true
            )
        }
    }
}
