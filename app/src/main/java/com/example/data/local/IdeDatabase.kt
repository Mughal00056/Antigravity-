package com.example.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        AgentSessionEntity::class,
        AgentMessageEntity::class,
        AgentLogEntity::class,
        InstalledExtensionEntity::class,
        SshKeyEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class IdeDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun agentDao(): AgentDao
    abstract fun extensionDao(): ExtensionDao
    abstract fun gitDao(): GitDao
}
