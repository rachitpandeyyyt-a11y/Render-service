package com.example.data

import android.content.Context
import android.os.SystemClock
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.rojKitDataStore: DataStore<Preferences> by preferencesDataStore(name = "rojkit_prefs")

data class UserPreferences(
    val darkTheme: Boolean = false,
    val displayName: String = "Explorer",
    val waterGoalMl: Int = 2500,
    val stepGoal: Int = 8000,
    val calorieGoal: Int = 2200,
    val manualStepsToday: Int = 0,
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val isProUnlocked: Boolean = false,
    val chatDateKey: String = "",
    val chatCountToday: Int = 0,
    val chatUserId: String = "",
    val chatServerEpochMs: Long = 0L,
    val chatServerElapsedMs: Long = 0L,
    val readNotificationIds: Set<String> = emptySet(),
    val fallbackDeviceId: String = "",
    val boundUid: String = "",
    val boundEmailMasked: String = "",
    val proxyChatDateKey: String = "",
    val proxyChatUsedToday: Int = 0
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val WATER_GOAL_ML = intPreferencesKey("water_goal_ml")
        val STEP_GOAL = intPreferencesKey("step_goal")
        val CALORIE_GOAL = intPreferencesKey("calorie_goal")
        val MANUAL_STEPS = intPreferencesKey("manual_steps")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val PRO_UNLOCKED = booleanPreferencesKey("pro_unlocked")
        val CHAT_DATE_KEY = stringPreferencesKey("chat_date_key")
        val CHAT_COUNT_TODAY = intPreferencesKey("chat_count_today")
        val CHAT_USER_ID = stringPreferencesKey("chat_user_id")
        val CHAT_SERVER_EPOCH_MS = longPreferencesKey("chat_server_epoch_ms")
        val CHAT_SERVER_ELAPSED_MS = longPreferencesKey("chat_server_elapsed_ms")
        val READ_NOTIFICATION_IDS = stringPreferencesKey("read_notification_ids")
        val FALLBACK_DEVICE_ID = stringPreferencesKey("fallback_device_id")
        val BOUND_UID = stringPreferencesKey("bound_uid")
        val BOUND_EMAIL_MASKED = stringPreferencesKey("bound_email_masked")
        val PROXY_CHAT_DATE_KEY = stringPreferencesKey("proxy_chat_date_key")
        val PROXY_CHAT_USED_TODAY = intPreferencesKey("proxy_chat_used_today")
    }

    val preferences: Flow<UserPreferences> = context.rojKitDataStore.data.map { prefs ->
        UserPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "Explorer",
            waterGoalMl = prefs[Keys.WATER_GOAL_ML] ?: 2500,
            stepGoal = prefs[Keys.STEP_GOAL] ?: 8000,
            calorieGoal = prefs[Keys.CALORIE_GOAL] ?: 2200,
            manualStepsToday = prefs[Keys.MANUAL_STEPS] ?: 0,
            vaultPinHash = prefs[Keys.VAULT_PIN_HASH] ?: "",
            vaultPinSalt = prefs[Keys.VAULT_PIN_SALT] ?: "",
            isProUnlocked = prefs[Keys.PRO_UNLOCKED] ?: false,
            chatDateKey = prefs[Keys.CHAT_DATE_KEY] ?: "",
            chatCountToday = prefs[Keys.CHAT_COUNT_TODAY] ?: 0,
            chatUserId = prefs[Keys.CHAT_USER_ID] ?: "",
            chatServerEpochMs = prefs[Keys.CHAT_SERVER_EPOCH_MS] ?: 0L,
            chatServerElapsedMs = prefs[Keys.CHAT_SERVER_ELAPSED_MS] ?: 0L,
            readNotificationIds = prefs[Keys.READ_NOTIFICATION_IDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toSet()
                ?: emptySet(),
            fallbackDeviceId = prefs[Keys.FALLBACK_DEVICE_ID] ?: "",
            boundUid = prefs[Keys.BOUND_UID] ?: "",
            boundEmailMasked = prefs[Keys.BOUND_EMAIL_MASKED] ?: "",
            proxyChatDateKey = prefs[Keys.PROXY_CHAT_DATE_KEY] ?: "",
            proxyChatUsedToday = prefs[Keys.PROXY_CHAT_USED_TODAY] ?: 0
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.rojKitDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setDisplayName(name: String) {
        context.rojKitDataStore.edit { it[Keys.DISPLAY_NAME] = name.trim().ifEmpty { "Explorer" } }
    }

    suspend fun setWaterGoal(goalMl: Int) {
        context.rojKitDataStore.edit { it[Keys.WATER_GOAL_ML] = goalMl.coerceIn(500, 6000) }
    }

    suspend fun setStepGoal(goal: Int) {
        context.rojKitDataStore.edit { it[Keys.STEP_GOAL] = goal.coerceIn(1000, 30000) }
    }

    suspend fun setCalorieGoal(goal: Int) {
        context.rojKitDataStore.edit { it[Keys.CALORIE_GOAL] = goal.coerceIn(1000, 6000) }
    }

    suspend fun addManualSteps(delta: Int) {
        context.rojKitDataStore.edit {
            val next = (it[Keys.MANUAL_STEPS] ?: 0) + delta
            it[Keys.MANUAL_STEPS] = next.coerceAtLeast(0)
        }
    }

    suspend fun resetManualSteps() {
        context.rojKitDataStore.edit { it[Keys.MANUAL_STEPS] = 0 }
    }

    suspend fun setVaultPin(pin: String): String {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = android.util.Base64.encodeToString(saltBytes, android.util.Base64.NO_WRAP)
        val hash = hashPin(pin, salt)
        context.rojKitDataStore.edit {
            it[Keys.VAULT_PIN_SALT] = salt
            it[Keys.VAULT_PIN_HASH] = hash
        }
        return salt
    }

    fun verifyVaultPin(pin: String, storedHash: String, storedSalt: String): Boolean {
        if (storedHash.isBlank() || storedSalt.isBlank()) return false
        return MessageDigest.isEqual(
            hashPin(pin, storedSalt).toByteArray(Charsets.UTF_8),
            storedHash.toByteArray(Charsets.UTF_8)
        )
    }

    suspend fun setProUnlocked(unlocked: Boolean) {
        context.rojKitDataStore.edit { it[Keys.PRO_UNLOCKED] = unlocked }
    }

    suspend fun setChatUserId(userId: String) {
        context.rojKitDataStore.edit { prefs ->
            if ((prefs[Keys.CHAT_USER_ID] ?: "").isBlank() && userId.isNotBlank()) {
                prefs[Keys.CHAT_USER_ID] = userId
            }
        }
    }

    suspend fun markNotificationIdsRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.rojKitDataStore.edit { prefs ->
            val current = prefs[Keys.READ_NOTIFICATION_IDS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableList()
                ?: mutableListOf()
            ids.forEach { id ->
                val clean = id.trim()
                if (clean.isNotEmpty() && clean !in current) current.add(clean)
            }
            prefs[Keys.READ_NOTIFICATION_IDS] = current.takeLast(120).joinToString(",")
        }
    }

    suspend fun setFallbackDeviceId(deviceId: String) {
        if (deviceId.isBlank()) return
        context.rojKitDataStore.edit { prefs ->
            if ((prefs[Keys.FALLBACK_DEVICE_ID] ?: "").isBlank()) {
                prefs[Keys.FALLBACK_DEVICE_ID] = deviceId
            }
        }
    }

    /**
     * Permanently binds this local app installation to the first verified Google UID.
     * Kept intact across sign-out so a second account cannot sign up or sign in offline.
     */
    suspend fun bindDeviceAccount(uid: String, emailMasked: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val cleanEmail = emailMasked.trim().ifBlank { "Google Account" }.take(160)
        context.rojKitDataStore.edit { prefs ->
            if ((prefs[Keys.BOUND_UID] ?: "").isBlank()) {
                prefs[Keys.BOUND_UID] = cleanUid
                prefs[Keys.BOUND_EMAIL_MASKED] = cleanEmail
            }
        }
    }

    suspend fun syncServerTime(serverEpochMs: Long) {
        if (serverEpochMs <= 0L) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val serverDateKey = utcDateKeyFor(serverEpochMs)
        context.rojKitDataStore.edit { prefs ->
            val storedDate = prefs[Keys.CHAT_DATE_KEY] ?: ""
            val dateRolled = storedDate.isNotBlank() && serverDateKey > storedDate
            val prevServerMs = prefs[Keys.CHAT_SERVER_EPOCH_MS] ?: 0L
            val prevElapsedMs = prefs[Keys.CHAT_SERVER_ELAPSED_MS] ?: 0L
            val estimatedNow = if (prevServerMs > 0L && nowElapsed >= prevElapsedMs) {
                prevServerMs + (nowElapsed - prevElapsedMs)
            } else {
                0L
            }
            val driftTooSmall = estimatedNow > 0L && kotlin.math.abs(estimatedNow - serverEpochMs) < 60_000L
            if (!dateRolled && driftTooSmall) {
                return@edit
            }
            // Only roll forward to a newer verified UTC date; never reduce count via clock rollback.
            if (dateRolled) {
                prefs[Keys.CHAT_DATE_KEY] = serverDateKey
                prefs[Keys.CHAT_COUNT_TODAY] = 0
            }
            prefs[Keys.CHAT_SERVER_EPOCH_MS] = serverEpochMs
            prefs[Keys.CHAT_SERVER_ELAPSED_MS] = nowElapsed
        }
    }

    suspend fun recordChatMessageForDate(dateKey: String, dailyLimit: Int = 100, tokenCost: Int = 1): Boolean {
        var allowed = false
        val charge = tokenCost.coerceIn(1, 25)
        val nowElapsed = SystemClock.elapsedRealtime()
        context.rojKitDataStore.edit { prefs ->
            val storedDate = prefs[Keys.CHAT_DATE_KEY] ?: ""
            val savedServerMs = prefs[Keys.CHAT_SERVER_EPOCH_MS] ?: 0L
            val savedElapsedMs = prefs[Keys.CHAT_SERVER_ELAPSED_MS] ?: 0L
            val effectiveDate = if (savedServerMs > 0L && nowElapsed >= savedElapsedMs) {
                utcDateKeyFor(savedServerMs + (nowElapsed - savedElapsedMs))
            } else {
                dateKey
            }
            val currentCount = when {
                storedDate.isBlank() -> 0
                effectiveDate > storedDate -> 0
                else -> prefs[Keys.CHAT_COUNT_TODAY] ?: 0
            }
            val nextDate = if (storedDate.isNotBlank() && effectiveDate < storedDate) storedDate else effectiveDate
            if (currentCount < dailyLimit) {
                val applied = charge.coerceAtMost((dailyLimit - currentCount).coerceAtLeast(1))
                prefs[Keys.CHAT_DATE_KEY] = nextDate
                prefs[Keys.CHAT_COUNT_TODAY] = currentCount + applied
                allowed = true
            }
        }
        return allowed
    }

    suspend fun refundChatMessageForDate(dateKey: String, tokenCost: Int = 1) {
        val refund = tokenCost.coerceIn(1, 25)
        val nowElapsed = SystemClock.elapsedRealtime()
        context.rojKitDataStore.edit { prefs ->
            val storedDate = prefs[Keys.CHAT_DATE_KEY] ?: ""
            val savedServerMs = prefs[Keys.CHAT_SERVER_EPOCH_MS] ?: 0L
            val savedElapsedMs = prefs[Keys.CHAT_SERVER_ELAPSED_MS] ?: 0L
            val effectiveDate = if (savedServerMs > 0L && nowElapsed >= savedElapsedMs) {
                utcDateKeyFor(savedServerMs + (nowElapsed - savedElapsedMs))
            } else {
                dateKey
            }
            if (storedDate == effectiveDate || (storedDate.isNotBlank() && effectiveDate < storedDate)) {
                val currentCount = prefs[Keys.CHAT_COUNT_TODAY] ?: 0
                if (currentCount > 0) {
                    prefs[Keys.CHAT_COUNT_TODAY] = (currentCount - refund).coerceAtLeast(0)
                }
            }
        }
    }

    suspend fun syncProxyChatUsage(dateKey: String, usedToday: Int) {
        if (dateKey.isBlank() || usedToday < 0) return
        context.rojKitDataStore.edit { prefs ->
            val prevDate = prefs[Keys.PROXY_CHAT_DATE_KEY] ?: ""
            val prevUsed = prefs[Keys.PROXY_CHAT_USED_TODAY] ?: 0
            if (dateKey > prevDate || dateKey == prevDate) {
                prefs[Keys.PROXY_CHAT_DATE_KEY] = dateKey
                prefs[Keys.PROXY_CHAT_USED_TODAY] = usedToday
            }
        }
    }

    suspend fun clearProxyChatUsage() {
        context.rojKitDataStore.edit { prefs ->
            prefs.remove(Keys.PROXY_CHAT_DATE_KEY)
            prefs.remove(Keys.PROXY_CHAT_USED_TODAY)
        }
    }

    companion object {
        fun utcDateKeyFor(epochMs: Long): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date(epochMs))
        }
    }

    private fun hashPin(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$pin".toByteArray(Charsets.UTF_8)
        val hashed = digest.digest(input)
        return hashed.joinToString("") { "%02x".format(Locale.US, it) }
    }
}
