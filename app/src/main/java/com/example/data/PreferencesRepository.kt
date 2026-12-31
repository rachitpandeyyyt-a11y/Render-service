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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private val Context.buildxDataStore: DataStore<Preferences> by preferencesDataStore(name = "buildx_prefs")

data class UserPreferences(
    val darkTheme: Boolean = true,
    val autoVoiceEnabled: Boolean = false,
    val selectedVoiceId: String = "offline_priyamvada",
    val speechRate: Float = 1.0f,
    val displayName: String = "User",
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
        val AUTO_VOICE_ENABLED = booleanPreferencesKey("auto_voice_enabled")
        val SELECTED_VOICE_ID = stringPreferencesKey("tts_voice_id")
        val SPEECH_RATE = stringPreferencesKey("tts_speech_rate")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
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

    val preferences: Flow<UserPreferences> = context.buildxDataStore.data.map { prefs ->
        UserPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoVoiceEnabled = prefs[Keys.AUTO_VOICE_ENABLED] ?: false,
            selectedVoiceId = prefs[Keys.SELECTED_VOICE_ID] ?: "offline_priyamvada",
            speechRate = (prefs[Keys.SPEECH_RATE]?.toFloatOrNull() ?: 1.0f).coerceIn(0.75f, 1.5f),
            displayName = prefs[Keys.DISPLAY_NAME] ?: "User",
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
        context.buildxDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoVoiceEnabled(enabled: Boolean) {
        context.buildxDataStore.edit { it[Keys.AUTO_VOICE_ENABLED] = enabled }
    }

    suspend fun setSelectedVoiceId(voiceId: String) {
        context.buildxDataStore.edit { it[Keys.SELECTED_VOICE_ID] = voiceId.trim().ifEmpty { "offline_priyamvada" } }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.buildxDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.5f).toString() }
    }

    suspend fun setDisplayName(name: String) {
        context.buildxDataStore.edit { it[Keys.DISPLAY_NAME] = name.trim().ifEmpty { "User" } }
    }

    suspend fun setChatUserId(userId: String) {
        context.buildxDataStore.edit { prefs ->
            if ((prefs[Keys.CHAT_USER_ID] ?: "").isBlank() && userId.isNotBlank()) {
                prefs[Keys.CHAT_USER_ID] = userId
            }
        }
    }

    suspend fun markNotificationIdsRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.buildxDataStore.edit { prefs ->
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
        context.buildxDataStore.edit { prefs ->
            if ((prefs[Keys.FALLBACK_DEVICE_ID] ?: "").isBlank()) {
                prefs[Keys.FALLBACK_DEVICE_ID] = deviceId
            }
        }
    }

    suspend fun bindDeviceAccount(uid: String, emailMasked: String) {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return
        val cleanEmail = emailMasked.trim().ifBlank { "Google Account" }.take(160)
        context.buildxDataStore.edit { prefs ->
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
        context.buildxDataStore.edit { prefs ->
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
            if (!dateRolled && driftTooSmall) return@edit
            if (dateRolled) {
                prefs[Keys.CHAT_DATE_KEY] = serverDateKey
                prefs[Keys.CHAT_COUNT_TODAY] = 0
            }
            prefs[Keys.CHAT_SERVER_EPOCH_MS] = serverEpochMs
            prefs[Keys.CHAT_SERVER_ELAPSED_MS] = nowElapsed
        }
    }

    suspend fun recordChatMessageForDate(dateKey: String, dailyLimit: Int = 40, tokenCost: Int = 1): Boolean {
        var allowed = false
        val charge = tokenCost.coerceIn(1, 25)
        val nowElapsed = SystemClock.elapsedRealtime()
        context.buildxDataStore.edit { prefs ->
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
        context.buildxDataStore.edit { prefs ->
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
        context.buildxDataStore.edit { prefs ->
            val prevDate = prefs[Keys.PROXY_CHAT_DATE_KEY] ?: ""
            if (dateKey >= prevDate) {
                prefs[Keys.PROXY_CHAT_DATE_KEY] = dateKey
                prefs[Keys.PROXY_CHAT_USED_TODAY] = usedToday
            }
        }
    }

    suspend fun clearProxyChatUsage() {
        context.buildxDataStore.edit { prefs ->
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
}
