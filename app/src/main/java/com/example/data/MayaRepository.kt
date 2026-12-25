package com.example.data

import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MayaRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before syncing with Maya.")

    fun observeUserConfig(userId: String): Flow<UserConfig?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureDefaultConfig(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = displayName.trim().take(80).ifEmpty { "Maya User" }
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "autoReplyEnabled" to false,
                    "approvalMode" to ApprovalMode.REVIEW_FIRST.name,
                    "preferredLanguage" to ReplyLanguage.HINGLISH.name,
                    "tone" to ReplyTone.FRIENDLY.name,
                    "cooldownSeconds" to 30L,
                    "killSwitchActive" to false,
                    "overlayEnabled" to false,
                    "accessibilityConsentGranted" to false,
                    "screenshotConsentGranted" to false,
                    "allowedContacts" to emptyList<String>(),
                    "allowedKeywords" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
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

    suspend fun updateConfigFields(userId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val allowedKeys = setOf(
                "displayName", "autoReplyEnabled", "approvalMode",
                "preferredLanguage", "tone", "cooldownSeconds",
                "killSwitchActive", "overlayEnabled",
                "accessibilityConsentGranted", "screenshotConsentGranted",
                "allowedContacts", "allowedKeywords"
            )
            val filtered = updates.filterKeys { it in allowedKeys }.toMutableMap()
            filtered["updatedAt"] = FieldValue.serverTimestamp()
            db.collection("users").document(uid).update(filtered).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeRules(userId: String): Flow<List<AllowlistRule>> = flow {
        val path = "users/$userId/rules"
        emitAll(
            db.collection("users").document(userId).collection("rules")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AllowlistRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addRule(
        userId: String,
        ruleType: RuleType,
        value: String,
        customPersona: String,
    ): Result<Unit> {
        val path = "users/$userId/rules"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val cleanValue = value.trim().take(80)
            require(cleanValue.isNotEmpty()) { "Rule value cannot be empty." }
            val cleanPersona = customPersona.trim().take(200)
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "ruleType" to ruleType.name,
                "value" to cleanValue,
                "enabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (cleanPersona.isNotEmpty()) {
                payload["customPersona"] = cleanPersona
            }
            db.collection("users").document(uid).collection("rules").document().set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleRule(userId: String, ruleId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId/rules/$ruleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            require(ruleId.isNotBlank()) { "Rule ID cannot be blank." }
            db.collection("users").document(uid).collection("rules").document(ruleId)
                .update(mapOf("enabled" to enabled, "updatedAt" to FieldValue.serverTimestamp()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRule(userId: String, ruleId: String): Result<Unit> {
        val path = "users/$userId/rules/$ruleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            require(ruleId.isNotBlank()) { "Rule ID cannot be blank." }
            db.collection("users").document(uid).collection("rules").document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeReplyLogs(userId: String): Flow<List<ReplyLog>> = flow {
        val path = "users/$userId/replyLogs"
        emitAll(
            db.collection("users").document(userId).collection("replyLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ReplyLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createReplyLog(
        userId: String,
        sourceApp: String,
        contactName: String,
        incomingMessage: String,
        suggestedReplies: List<String>,
        selectedReply: String,
        language: ReplyLanguage,
        status: LogStatus,
        hasScreenshot: Boolean,
        modelUsed: String,
        confidence: Double,
        reasoning: String,
    ): Result<String> {
        val path = "users/$userId/replyLogs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            val docRef = db.collection("users").document(uid).collection("replyLogs").document()
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "sourceApp" to sourceApp.trim().take(60).ifEmpty { "Manual Studio" },
                "contactName" to contactName.trim().take(80).ifEmpty { "Unknown" },
                "incomingMessage" to incomingMessage.trim().take(2000).ifEmpty { "(Screenshot context)" },
                "suggestedReplies" to suggestedReplies.take(5).map { it.take(1000) },
                "selectedReply" to selectedReply.trim().take(1000),
                "language" to language.name,
                "status" to status.name,
                "hasScreenshot" to hasScreenshot,
                "modelUsed" to modelUsed.trim().take(80).ifEmpty { "gemini-4-hydrogen" },
                "confidence" to confidence.coerceIn(0.0, 1.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val cleanReasoning = reasoning.trim().take(400)
            if (cleanReasoning.isNotEmpty()) {
                payload["reasoning"] = cleanReasoning
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateReplyLog(
        userId: String,
        logId: String,
        selectedReply: String,
        status: LogStatus,
    ): Result<Unit> {
        val path = "users/$userId/replyLogs/$logId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            require(logId.isNotBlank()) { "Log ID cannot be blank." }
            db.collection("users").document(uid).collection("replyLogs").document(logId)
                .update(
                    mapOf(
                        "selectedReply" to selectedReply.trim().take(1000),
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReplyLog(userId: String, logId: String): Result<Unit> {
        val path = "users/$userId/replyLogs/$logId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Authenticated user mismatch." }
            require(logId.isNotBlank()) { "Log ID cannot be blank." }
            db.collection("users").document(uid).collection("replyLogs").document(logId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
