package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineDao {
    @Query("SELECT * FROM spaces WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeSpaces(userId: String): Flow<List<SpaceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpace(space: SpaceEntity)

    @Query("DELETE FROM spaces WHERE id = :spaceId")
    suspend fun deleteSpace(spaceId: String)

    @Query("SELECT * FROM cached_threads WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeThreads(userId: String): Flow<List<CachedThreadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThreads(threads: List<CachedThreadEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertThread(thread: CachedThreadEntity)

    @Query("DELETE FROM cached_threads WHERE id = :threadId")
    suspend fun deleteThread(threadId: String)

    @Query("SELECT * FROM cached_messages WHERE threadId = :threadId ORDER BY createdAtMillis ASC")
    fun observeMessages(threadId: String): Flow<List<CachedMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<CachedMessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: CachedMessageEntity)

    @Query("SELECT * FROM cached_projects WHERE userId = :userId ORDER BY updatedAtMillis DESC")
    fun observeProjects(userId: String): Flow<List<CachedProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProjects(projects: List<CachedProjectEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: CachedProjectEntity)

    @Query("SELECT * FROM cached_revisions WHERE projectId = :projectId ORDER BY versionNumber DESC")
    fun observeRevisions(projectId: String): Flow<List<CachedRevisionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRevisions(revisions: List<CachedRevisionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRevision(revision: CachedRevisionEntity)

    @Query("SELECT * FROM essential_knowledge ORDER BY category ASC, title ASC")
    fun observeEssentialKnowledge(): Flow<List<EssentialKnowledgeEntity>>

    @Query("SELECT COUNT(*) FROM essential_knowledge")
    suspend fun countEssentialKnowledge(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEssentialKnowledge(items: List<EssentialKnowledgeEntity>)
}
