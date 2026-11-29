package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "spaces")
data class SpaceEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val description: String,
    val customInstructions: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "cached_threads")
data class CachedThreadEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val mode: String,
    val modelName: String,
    val preview: String,
    val messageCount: Int,
    val updatedAtMillis: Long,
    val syncedToCloud: Boolean,
    val spaceId: String? = null
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    val userId: String,
    val role: String,
    val content: String,
    val metricsJson: String?,
    val attachmentNamesCsv: String,
    val modelUsed: String?,
    val createdAtMillis: Long
)

@Entity(tableName = "cached_projects")
data class CachedProjectEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val language: String,
    val code: String,
    val currentVersion: Int,
    val githubRepo: String?,
    val vercelProjectName: String?,
    val vercelDeployUrl: String?,
    val updatedAtMillis: Long,
    val syncedToCloud: Boolean
)

@Entity(tableName = "cached_revisions")
data class CachedRevisionEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val userId: String,
    val versionNumber: Int,
    val versionTag: String,
    val commitMessage: String,
    val code: String,
    val createdAtMillis: Long
)

@Entity(tableName = "essential_knowledge")
data class EssentialKnowledgeEntity(
    @PrimaryKey val id: String,
    val category: String,
    val title: String,
    val summary: String,
    val codeSnippet: String,
    val tags: String
)
