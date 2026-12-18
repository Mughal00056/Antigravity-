package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val rootPath: String,
    val templateId: String,
    val primaryLanguage: String,
    val remoteUrl: String = "",
    val currentBranch: String = "main",
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_sessions")
data class AgentSessionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val provider: String,
    val modelName: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_messages")
data class AgentMessageEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val role: String,
    val content: String,
    val planJson: String = "[]",
    val toolActionsJson: String = "[]",
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_logs")
data class AgentLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val level: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "installed_extensions")
data class InstalledExtensionEntity(
    @PrimaryKey val id: String,
    val namespace: String,
    val name: String,
    val displayName: String,
    val version: String,
    val description: String,
    val iconUrl: String? = null,
    val installPath: String,
    val isEnabled: Boolean = true,
    val compatibility: String,
    val compatibilityNotes: String,
    val dependenciesJson: String = "[]",
    val activationEventsJson: String = "[]",
    val contributesSummary: String = "",
    val settingsJson: String = "{}",
    val permissionsJson: String = "[]",
    val installedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ssh_keys")
data class SshKeyEntity(
    @PrimaryKey val id: String,
    val label: String,
    val algorithm: String,
    val publicKey: String,
    val privateKeyPath: String,
    val fingerprint: String,
    val createdAt: Long = System.currentTimeMillis()
)
