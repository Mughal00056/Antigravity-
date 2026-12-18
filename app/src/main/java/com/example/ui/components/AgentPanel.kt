package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AgentLogEntity
import com.example.data.local.AgentSessionEntity
import com.example.data.local.IdePreferencesState
import com.example.domain.model.AgentMessageUi
import com.example.domain.model.AgentRole
import com.example.domain.model.AgentStepStatus
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.DiffLine
import com.example.domain.model.DiffLineType
import com.example.domain.model.PendingToolAction
import com.example.ui.theme.CodeFontFamily
import com.example.ui.theme.LocalIdePalette
import com.example.ui.viewmodel.QuickAiAction

@Composable
fun AgentPanel(
    sessions: List<AgentSessionEntity>,
    activeSessionId: String,
    messages: List<AgentMessageUi>,
    logs: List<AgentLogEntity>,
    isRunning: Boolean,
    preferences: IdePreferencesState,
    onSendPrompt: (String) -> Unit,
    onQuickAction: (QuickAiAction) -> Unit,
    onCreateSession: (String) -> Unit,
    onSwitchSession: (String) -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onClearSession: () -> Unit,
    onResolveTool: (messageId: String, actionId: String, approve: Boolean) -> Unit,
    onOpenApiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalIdePalette.current
    var input by remember { mutableStateOf("") }
    var showLogs by remember { mutableStateOf(false) }
    val hasKey = preferences.resolveApiKey().isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surface)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.secondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("NOVACODE AI AGENT", style = MaterialTheme.typography.labelMedium, color = palette.textPrimary)
                    Text(
                        "${preferences.aiProvider.displayName} • ${preferences.aiModel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row {
                IconButton(onClick = { onCreateSession("Chat ${sessions.size + 1}") }, modifier = Modifier.testTag("new_agent_session")) {
                    Icon(Icons.Default.AddComment, contentDescription = "New Chat Session", tint = palette.secondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { showLogs = !showLogs }, modifier = Modifier.testTag("toggle_agent_logs")) {
                    Icon(Icons.Default.Terminal, contentDescription = "Toggle Agent Logs", tint = if (showLogs) palette.primary else palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClearSession, modifier = Modifier.testTag("clear_agent_session")) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Session", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Multi-session selector
        if (sessions.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(sessions, key = { it.id }) { sess ->
                    FilterChip(
                        selected = sess.id == activeSessionId,
                        onClick = { onSwitchSession(sess.id) },
                        label = { Text(sess.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        }

        // Quick AI Action Bar
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(0.5.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(QuickAiAction.entries) { qa ->
                QuickPromptChip(label = qa.label) {
                    if (!isRunning) onQuickAction(qa)
                }
            }
        }

        if (!hasKey) {
            Surface(
                color = palette.warning.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenApiSettings)
                    .padding(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Configure ${preferences.aiProvider.displayName} API key in Settings to run live agent tasks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.warning,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenApiSettings) { Text("Set Key") }
                }
            }
        }

        AnimatedVisibility(visible = showLogs) {
            Surface(
                color = palette.editorBackground,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .border(0.5.dp, palette.border)
            ) {
                LazyColumn(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(logs, key = { it.id }) { log ->
                        Text(
                            text = "[${log.level}] ${log.message}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                            color = when (log.level) {
                                "ERROR" -> palette.error
                                "WARN" -> palette.warning
                                else -> palette.textSecondary
                            }
                        )
                    }
                }
            }
        }

        // Conversation list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("NovaCode AI Agent Ready", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                            Text(
                                "Use a quick action chip above or ask to explain code, diagnose errors, generate docs/tests, or refactor files with diff approval.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                AgentMessageCard(
                    msg = msg,
                    onApprove = { aid -> onResolveTool(msg.id, aid, true) },
                    onReject = { aid -> onResolveTool(msg.id, aid, false) },
                    onRetry = onRetry
                )
            }

            if (isRunning) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surfaceElevated)
                            .padding(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.primary)
                            Spacer(Modifier.width(10.dp))
                            Text("Agent analyzing & planning...", style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        }
                        TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_agent_btn")) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.error)
                            Spacer(Modifier.width(4.dp))
                            Text("Stop", color = palette.error)
                        }
                    }
                }
            }
        }

        // Input Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surfaceElevated)
                .border(0.5.dp, palette.border)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask NovaCode AI to plan, edit, or debug...") },
                maxLines = 4,
                modifier = Modifier.weight(1f).testTag("agent_prompt_input")
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        onSendPrompt(input)
                        input = ""
                    }
                },
                enabled = !isRunning && input.isNotBlank(),
                modifier = Modifier.testTag("agent_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send to Agent",
                    tint = if (!isRunning && input.isNotBlank()) palette.primary else palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun QuickPromptChip(label: String, onClick: () -> Unit) {
    val palette = LocalIdePalette.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.surfaceOverlay,
        modifier = Modifier
            .border(0.5.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.primary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun AgentMessageCard(
    msg: AgentMessageUi,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
    onRetry: () -> Unit
) {
    val palette = LocalIdePalette.current
    val isUser = msg.role == AgentRole.USER
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            msg.isError -> palette.error.copy(alpha = 0.14f)
            isUser -> palette.primary.copy(alpha = 0.14f)
            else -> palette.surfaceElevated
        },
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (msg.isError) palette.error.copy(alpha = 0.5f) else palette.border, RoundedCornerShape(12.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (isUser) "YOU" else if (msg.isError) "AGENT ERROR" else "NOVACODE AGENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (msg.isError) palette.error else if (isUser) palette.primary else palette.secondary,
                    fontWeight = FontWeight.Bold
                )
                if (msg.isError) {
                    TextButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry")
                    }
                }
            }
            Text(text = msg.content, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)

            if (msg.planSteps.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("EXECUTION PLAN", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    msg.planSteps.forEach { step ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = when (step.status) {
                                    AgentStepStatus.COMPLETED -> palette.success
                                    AgentStepStatus.FAILED, AgentStepStatus.REJECTED -> palette.error
                                    else -> palette.primary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(text = step.title, style = MaterialTheme.typography.bodySmall, color = palette.textPrimary)
                        }
                    }
                }
            }

            msg.toolActions.forEach { action ->
                ToolActionApprovalCard(
                    action = action,
                    onApprove = { onApprove(action.id) },
                    onReject = { onReject(action.id) }
                )
            }
        }
    }
}

@Composable
private fun ToolActionApprovalCard(
    action: PendingToolAction,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val palette = LocalIdePalette.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = palette.editorBackground,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(text = action.title, style = MaterialTheme.typography.labelMedium, color = palette.primary, modifier = Modifier.weight(1f))
                Text(
                    text = action.status.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (action.status) {
                        ApprovalStatus.APPROVED, ApprovalStatus.AUTO_EXECUTED -> palette.success
                        ApprovalStatus.REJECTED, ApprovalStatus.FAILED -> palette.error
                        ApprovalStatus.PENDING -> palette.warning
                    }
                )
            }
            if (action.diffPreview.isNotEmpty()) {
                DiffPreviewBox(lines = action.diffPreview.take(40))
            }
            if (action.output.isNotBlank()) {
                Text(text = action.output.take(400), style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily), color = palette.textSecondary)
            }
            if (action.status == ApprovalStatus.PENDING) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.success, contentColor = palette.background),
                        modifier = Modifier.weight(1f).height(44.dp).testTag("approve_tool_${action.id}")
                    ) { Text("Approve") }
                    OutlinedButton(
                        onClick = onReject,
                        modifier = Modifier.weight(1f).height(44.dp).testTag("reject_tool_${action.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reject")
                    }
                }
            }
        }
    }
}

@Composable
fun DiffPreviewBox(lines: List<DiffLine>, modifier: Modifier = Modifier) {
    val palette = LocalIdePalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(palette.background)
            .padding(6.dp)
    ) {
        lines.forEach { d ->
            val bg = when (d.type) {
                DiffLineType.ADDED -> palette.success.copy(alpha = 0.16f)
                DiffLineType.REMOVED -> palette.error.copy(alpha = 0.16f)
                DiffLineType.CONTEXT -> palette.background
            }
            val fg = when (d.type) {
                DiffLineType.ADDED -> palette.success
                DiffLineType.REMOVED -> palette.error
                DiffLineType.CONTEXT -> palette.textSecondary
            }
            val prefix = when (d.type) {
                DiffLineType.ADDED -> "+"
                DiffLineType.REMOVED -> "-"
                DiffLineType.CONTEXT -> " "
            }
            Text(
                text = "$prefix ${d.text}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = CodeFontFamily),
                color = fg,
                modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}
