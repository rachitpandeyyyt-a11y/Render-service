package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = Firebase.auth.currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "RojKit User",
    val email: String = "",
    val photoUrl: String = "",
    val chatDateKey: String = "",
    val chatCountToday: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface CloudDeviceLockResult {
    data object Allowed : CloudDeviceLockResult
    data class Locked(val boundEmailMasked: String) : CloudDeviceLockResult
    data class Unavailable(val reason: String) : CloudDeviceLockResult
}

fun maskEmailForDisplay(email: String?): String {
    val clean = email.orEmpty().trim()
    val atIdx = clean.indexOf('@')
    if (atIdx <= 0) return "another Google account"
    val local = clean.substring(0, atIdx)
    val domain = clean.substring(atIdx)
    val prefix = if (local.length >= 2) local.take(2) else local.take(1)
    return "$prefix***$domain"
}

class UserCloudRepository(
    dbProvider: () -> FirebaseFirestore,
    authProvider: () -> FirebaseAuth = { Firebase.auth }
) {
    constructor(context: Context) : this(
        dbProvider = {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        }
    )

    constructor(db: FirebaseFirestore, auth: FirebaseAuth = Firebase.auth) : this(
        dbProvider = { db },
        authProvider = { auth }
    )

    private val db: FirebaseFirestore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { dbProvider() }
    private val auth: FirebaseAuth by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { authProvider() }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    fun observeUserAccount(userId: String): Flow<UserAccount?> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != userId) {
            emit(null)
            return@flow
        }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Atomically verifies or claims /device_locks/{deviceId} for the first authenticated account.
     * Prevents a second Google account from signing up or signing in on the same phone, even after reinstall.
     */
    suspend fun verifyOrClaimDeviceLock(
        user: FirebaseUser,
        deviceId: String
    ): CloudDeviceLockResult {
        val uid = user.uid
        val cleanDevice = deviceId.trim()
        if (cleanDevice.length < 8) {
            return CloudDeviceLockResult.Unavailable("Invalid device identifier.")
        }
        val path = "device_locks/$cleanDevice"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in account changed." }
            val lockRef = db.collection("device_locks").document(cleanDevice)
            val masked = maskEmailForDisplay(user.email).take(160)
            db.runTransaction { tx ->
                val snapshot = tx.get(lockRef)
                if (!snapshot.exists()) {
                    tx.set(
                        lockRef,
                        mapOf(
                            "deviceId" to cleanDevice,
                            "ownerUid" to uid,
                            "ownerEmailMasked" to masked,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    CloudDeviceLockResult.Allowed
                } else {
                    val ownerUid = snapshot.getString("ownerUid").orEmpty()
                    if (ownerUid == uid) {
                        CloudDeviceLockResult.Allowed
                    } else {
                        val hint = snapshot.getString("ownerEmailMasked").orEmpty().ifBlank { "another Google account" }
                        CloudDeviceLockResult.Locked(hint)
                    }
                }
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            CloudDeviceLockResult.Unavailable(e.localizedMessage ?: "Device verification failed.")
        }
    }

    /**
     * Ensures the authenticated user's document exists in Firestore and keeps profile metadata synced.
     */
    suspend fun ensureUserDocument(user: FirebaseUser, todayDateKey: String): Result<Unit> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in account changed." }
            val docRef = db.collection("users").document(uid)
            val safeName = (user.displayName ?: user.email?.substringBefore("@") ?: "RojKit User")
                .trim()
                .ifEmpty { "RojKit User" }
                .take(80)
            val safeEmail = user.email.orEmpty().take(160)
            val safePhoto = user.photoUrl?.toString().orEmpty().take(500)

            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    val payload = mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "photoUrl" to safePhoto,
                        "chatDateKey" to todayDateKey,
                        "chatCountToday" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(docRef, payload)
                } else {
                    tx.update(
                        docRef,
                        mapOf(
                            "displayName" to safeName,
                            "email" to safeEmail,
                            "photoUrl" to safePhoto,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically reserves 1 chat message for the authenticated Google account for todayDateKey.
     * Returns Result.success(true) if reserved, Result.success(false) if dailyLimit reached.
     */
    suspend fun reserveChatMessage(
        user: FirebaseUser,
        todayDateKey: String,
        dailyLimit: Int = 100,
        tokenCost: Int = 1
    ): Result<Boolean> {
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Signed-in account changed." }
            val docRef = db.collection("users").document(uid)
            val safeName = (user.displayName ?: user.email?.substringBefore("@") ?: "RojKit User")
                .trim()
                .ifEmpty { "RojKit User" }
                .take(80)

            val charge = tokenCost.coerceIn(1, 25)
            val allowed = db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (!snapshot.exists()) {
                    val toWrite = charge.coerceAtMost(dailyLimit).toLong()
                    val payload = mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "email" to user.email.orEmpty().take(160),
                        "photoUrl" to user.photoUrl?.toString().orEmpty().take(500),
                        "chatDateKey" to todayDateKey,
                        "chatCountToday" to toWrite,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(docRef, payload)
                    true
                } else {
                    val storedDate = snapshot.getString("chatDateKey").orEmpty()
                    val storedCount = (snapshot.getLong("chatCountToday") ?: 0L).toInt()
                    val effectiveDate = if (storedDate.isNotBlank() && todayDateKey < storedDate) storedDate else todayDateKey
                    val currentCount = if (storedDate.isNotBlank() && effectiveDate > storedDate) 0 else storedCount
                    if (currentCount >= dailyLimit) {
                        false
                    } else {
                        val toWrite = charge.coerceAtMost((dailyLimit - currentCount).coerceAtLeast(1))
                        tx.update(
                            docRef,
                            mapOf(
                                "chatDateKey" to effectiveDate,
                                "chatCountToday" to (currentCount + toWrite).toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }
                }
            }.await()
            Result.success(allowed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Refunds 1 chat message if sending failed, inside an atomic Firestore transaction.
     */
    suspend fun refundChatMessage(userId: String, todayDateKey: String, tokenCost: Int = 1): Result<Unit> {
        val path = "users/$userId"
        val refund = tokenCost.coerceIn(1, 25)
        return try {
            val activeUid = requireUserId()
            check(activeUid == userId) { "Signed-in account changed." }
            val docRef = db.collection("users").document(userId)
            db.runTransaction { tx ->
                val snapshot = tx.get(docRef)
                if (snapshot.exists()) {
                    val storedDate = snapshot.getString("chatDateKey").orEmpty()
                    val storedCount = (snapshot.getLong("chatCountToday") ?: 0L).toInt()
                    if (storedCount > 0 && (storedDate == todayDateKey || todayDateKey < storedDate)) {
                        tx.update(
                            docRef,
                            mapOf(
                                "chatDateKey" to storedDate,
                                "chatCountToday" to (storedCount - refund).coerceAtLeast(0).toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes the authenticated user's profile/quota document as part of in-app account deletion.
     */
    suspend fun deleteAccountData(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val activeUid = requireUserId()
            check(activeUid == userId) { "Signed-in account changed." }
            db.collection("users").document(userId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Submits a user-flagged AI response report (Google Play generative AI policy requirement).
     */
    suspend fun submitAiReport(
        messageSnippet: String,
        reason: String,
        note: String = ""
    ): Result<Unit> {
        var path = "ai_reports"
        return try {
            val uid = requireUserId()
            val allowedReasons = setOf("INACCURATE", "INAPPROPRIATE", "UNSAFE", "OTHER")
            val safeReason = reason.uppercase().takeIf { it in allowedReasons } ?: "OTHER"
            val safeSnippet = messageSnippet.trim().ifEmpty { "Reported message" }.take(500)
            val safeNote = note.trim().take(300)
            val docRef = db.collection("ai_reports").document()
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "reason" to safeReason,
                "messageSnippet" to safeSnippet,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (safeNote.isNotEmpty()) {
                payload["note"] = safeNote
            }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
