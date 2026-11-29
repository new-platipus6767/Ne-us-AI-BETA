package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AiThread
import com.example.data.model.CodeProject
import com.example.data.model.CodeRevision
import com.example.data.model.SystemAlert
import com.example.data.model.ThreadMessage
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class NexusFirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ).apply {
            try {
                firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                }
            } catch (_: IllegalStateException) {
                // Settings already configured on active Firestore instance
            }
        }
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debe iniciar sesión con Google para acceder a la nube.")
    }

    private fun <T> wrapSnapshotCatch(
        flow: Flow<T>,
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid)
                    .snapshots()
                    .map { snapshot ->
                        if (snapshot.exists()) {
                            snapshot.toObject(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        } else null
                    },
                uid,
                OperationType.GET,
                path
            )
        )
    }

    suspend fun ensureUserProfile(displayName: String, email: String?): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val cleanName = displayName.ifBlank { "Usuario NE><US" }.take(80)
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "email" to email?.take(120),
                    "twoFactorEnabled" to false,
                    "biometricLockEnabled" to false,
                    "e2eeEnabled" to false,
                    "themeMode" to "DARK",
                    "fontScale" to 1.0,
                    "pushAlertsEnabled" to true,
                    "highContrastMode" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfileFields(updates: Map<String, Any>): Result<Unit> {
        var path = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val mutable = updates.toMutableMap()
            mutable["updatedAt"] = FieldValue.serverTimestamp()
            docRef.update(mutable).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeThreads(): Flow<List<AiThread>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/threads"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid).collection("threads")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            AiThread::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun createThread(
        threadId: String,
        title: String,
        mode: String,
        modelName: String,
        preview: String?,
        e2eeProtected: Boolean
    ): Result<String> {
        var path = "users/unauthenticated/threads/$threadId"
        return try {
            val uid = requireUserId()
            require(threadId.isNotBlank() && threadId.length <= 128) { "ID de hilo inválido" }
            val docRef = db.collection("users").document(uid).collection("threads").document(threadId)
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "title" to title.ifBlank { "Nueva consulta" }.take(600),
                "mode" to mode,
                "modelName" to modelName.take(80),
                "encryptedPreview" to preview?.take(4000),
                "e2eeProtected" to e2eeProtected,
                "messageCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(threadId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateThreadMeta(
        threadId: String,
        title: String? = null,
        preview: String? = null,
        incrementMessages: Boolean = true
    ): Result<Unit> {
        var path = "users/unauthenticated/threads/$threadId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("threads").document(threadId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (title != null) updates["title"] = title.take(600)
            if (preview != null) updates["encryptedPreview"] = preview.take(4000)
            if (incrementMessages) updates["messageCount"] = FieldValue.increment(1L)
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteThread(threadId: String): Result<Unit> {
        var path = "users/unauthenticated/threads/$threadId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("threads").document(threadId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(threadId: String): Flow<List<ThreadMessage>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/threads/$threadId/messages"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid)
                    .collection("threads").document(threadId)
                    .collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            ThreadMessage::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun addMessage(
        threadId: String,
        messageId: String,
        role: String,
        encryptedContent: String,
        encryptedMetricsJson: String?,
        attachmentNames: List<String>?,
        modelUsed: String?,
        e2eeProtected: Boolean
    ): Result<Unit> {
        var path = "users/unauthenticated/threads/$threadId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("threads").document(threadId)
                .collection("messages").document(messageId)
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "threadId" to threadId,
                "role" to role,
                "encryptedContent" to encryptedContent.ifBlank { " " }.take(250000),
                "encryptedMetricsJson" to encryptedMetricsJson?.take(60000),
                "attachmentNames" to attachmentNames?.take(20),
                "modelUsed" to modelUsed?.take(80),
                "e2eeProtected" to e2eeProtected,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeCodeProjects(): Flow<List<CodeProject>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid).collection("projects")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CodeProject::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun upsertCodeProject(
        projectId: String,
        name: String,
        language: String,
        encryptedCode: String,
        e2eeProtected: Boolean,
        currentVersion: Long,
        githubRepo: String? = null,
        vercelProjectName: String? = null,
        vercelDeployUrl: String? = null,
        isNew: Boolean
    ): Result<Unit> {
        var path = "users/unauthenticated/projects/$projectId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            path = docRef.path
            if (isNew) {
                val payload = mapOf<String, Any?>(
                    "userId" to uid,
                    "name" to name.ifBlank { "proyecto-nexus" }.take(120),
                    "language" to language.ifBlank { "html" }.take(40),
                    "encryptedCode" to encryptedCode.take(350000),
                    "e2eeProtected" to e2eeProtected,
                    "currentVersion" to currentVersion.coerceAtLeast(1L),
                    "githubRepo" to githubRepo?.take(200),
                    "vercelProjectName" to vercelProjectName?.take(120),
                    "vercelDeployUrl" to vercelDeployUrl?.take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "name" to name.ifBlank { "proyecto-nexus" }.take(120),
                    "language" to language.ifBlank { "html" }.take(40),
                    "encryptedCode" to encryptedCode.take(350000),
                    "e2eeProtected" to e2eeProtected,
                    "currentVersion" to currentVersion.coerceAtLeast(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (githubRepo != null) updates["githubRepo"] = githubRepo.take(200)
                if (vercelProjectName != null) updates["vercelProjectName"] = vercelProjectName.take(120)
                if (vercelDeployUrl != null) updates["vercelDeployUrl"] = vercelDeployUrl.take(500)
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRevisions(projectId: String): Flow<List<CodeRevision>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects/$projectId/revisions"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid)
                    .collection("projects").document(projectId)
                    .collection("revisions")
                    .orderBy("versionNumber", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            CodeRevision::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun createRevision(
        projectId: String,
        revisionId: String,
        versionNumber: Long,
        versionTag: String,
        commitMessage: String,
        encryptedCode: String,
        e2eeProtected: Boolean
    ): Result<Unit> {
        var path = "users/unauthenticated/projects/$projectId/revisions/$revisionId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("revisions").document(revisionId)
            path = docRef.path
            val payload = mapOf<String, Any>(
                "userId" to uid,
                "projectId" to projectId,
                "versionNumber" to versionNumber.coerceAtLeast(1L),
                "versionTag" to versionTag.ifBlank { "v$versionNumber.0.0" }.take(40),
                "commitMessage" to commitMessage.ifBlank { "Instantánea de código" }.take(300),
                "encryptedCode" to encryptedCode.take(350000),
                "e2eeProtected" to e2eeProtected,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeAlerts(): Flow<List<SystemAlert>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/alerts"
        emitAll(
            wrapSnapshotCatch(
                db.collection("users").document(uid).collection("alerts")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(50)
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            SystemAlert::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    },
                uid,
                OperationType.LIST,
                path
            )
        )
    }

    suspend fun addAlert(
        alertId: String,
        category: String,
        severity: String,
        title: String,
        encryptedMessage: String,
        externalUrl: String? = null
    ): Result<Unit> {
        var path = "users/unauthenticated/alerts/$alertId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("alerts").document(alertId)
            path = docRef.path
            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "category" to category,
                "severity" to severity,
                "title" to title.ifBlank { "Alerta del sistema" }.take(200),
                "encryptedMessage" to encryptedMessage.ifBlank { "Evento registrado" }.take(8000),
                "externalUrl" to externalUrl?.take(500),
                "acknowledged" to false,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeAlert(alertId: String): Result<Unit> {
        var path = "users/unauthenticated/alerts/$alertId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("alerts").document(alertId)
            path = docRef.path
            docRef.update(mapOf("acknowledged" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
