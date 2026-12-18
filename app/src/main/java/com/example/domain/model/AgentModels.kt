package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiProviderType(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "https://api.openai.com/v1"
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        defaultModel = "claude-3-5-sonnet-latest",
        defaultBaseUrl = "https://api.anthropic.com/v1"
    ),
    CUSTOM_OPENAI(
        displayName = "Custom OpenAI-Compatible",
        defaultModel = "llama-3.3-70b-versatile",
        defaultBaseUrl = "https://api.groq.com/openai/v1"
    )
}

@Serializable
data class ToolPermissionPolicy(
    val autoApproveReads: Boolean = true,
    val requireApprovalForWrites: Boolean = true,
    val requireApprovalForTerminal: Boolean = true,
    val maxAgentSteps: Int = 8
)

@Serializable
enum class AgentStepStatus { PENDING, RUNNING, COMPLETED, FAILED, WAITING_APPROVAL, REJECTED }

@Serializable
data class AgentPlanStep(
    val id: String,
    val title: String,
    val status: AgentStepStatus = AgentStepStatus.PENDING,
    val detail: String = ""
)

@Serializable
enum class ToolActionType {
    READ_FILE,
    WRITE_FILE,
    EDIT_FILE,
    DELETE_FILE,
    LIST_FILES,
    SEARCH_CODEBASE,
    RUN_TERMINAL,
    GIT_STATUS,
    GIT_DIFF
}

@Serializable
enum class ApprovalStatus { PENDING, APPROVED, REJECTED, AUTO_EXECUTED, FAILED }

@Serializable
data class PendingToolAction(
    val id: String,
    val type: ToolActionType,
    val title: String,
    val targetPath: String = "",
    val command: String = "",
    val oldContent: String = "",
    val newContent: String = "",
    val diffPreview: List<DiffLine> = emptyList(),
    val status: ApprovalStatus = ApprovalStatus.PENDING,
    val output: String = ""
)

@Serializable
enum class DiffLineType { CONTEXT, ADDED, REMOVED }

@Serializable
data class DiffLine(
    val type: DiffLineType,
    val oldLineNum: Int?,
    val newLineNum: Int?,
    val text: String
)

enum class AgentRole { USER, ASSISTANT, TOOL, SYSTEM }

data class AgentMessageUi(
    val id: String,
    val role: AgentRole,
    val content: String,
    val timestamp: Long,
    val planSteps: List<AgentPlanStep> = emptyList(),
    val toolActions: List<PendingToolAction> = emptyList(),
    val isStreaming: Boolean = false,
    val isError: Boolean = false
)

data class AgentLogItem(
    val id: Long = 0,
    val sessionId: String,
    val level: String,
    val message: String,
    val timestamp: Long
)
