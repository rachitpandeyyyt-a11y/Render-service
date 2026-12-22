package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class ChatMessage(
    val id: Long,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class RemoteChatConfig(
    val dailyLimit: Int,
    val imgGenLimitPerAccount: Int = 5,
    val maxPromptChars: Int,
    val maintenanceMode: Boolean = false,
    val announcementText: String = "",
    val enforceOneAccountPerDevice: Boolean = true,
    val latestNotificationId: String = "",
    val serverEpochMs: Long? = null
)

data class RemoteNotification(
    val id: String,
    val title: String,
    val message: String,
    val type: String,
    val createdAt: String
)

data class RemoteNotificationsPayload(
    val notifications: List<RemoteNotification>,
    val announcementText: String,
    val serverEpochMs: Long? = null
)

sealed interface DeviceBindResult {
    data object Allowed : DeviceBindResult
    data class Locked(val message: String, val boundEmailMasked: String = "") : DeviceBindResult
    data class Banned(val message: String) : DeviceBindResult
    data object Unavailable : DeviceBindResult
}

data class ChatStatusResult(
    val dailyLimit: Int,
    val maxPromptChars: Int,
    val usedToday: Int,
    val remainingToday: Int,
    val dateKey: String,
    val serverEpochMs: Long? = null
)

sealed interface ChatResult {
    data class Success(
        val reply: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null
    ) : ChatResult

    data class Error(
        val message: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimitReached: Boolean = false,
        val deviceLocked: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null
    ) : ChatResult
}

/**
 * Single repository interface for RojKit AI chat.
 * Routes through the Render Node.js backend (when BuildConfig.CHAT_PROXY_URL is configured)
 * so API keys and provider controls live server-side. Falls back directly to keyless slots otherwise.
 */
interface AiChatRepository {
    val maxPromptChars: Int
    val usesServerProxy: Boolean
    suspend fun fetchRemoteConfig(): RemoteChatConfig?
    suspend fun fetchNotifications(): RemoteNotificationsPayload?
    suspend fun fetchChatStatus(deviceId: String): ChatStatusResult?
    suspend fun verifyDeviceBinding(deviceId: String): DeviceBindResult
    suspend fun warmUpServer()
    suspend fun submitReport(
        messageSnippet: String,
        reason: String,
        note: String,
        deviceId: String = ""
    ): Result<Unit>
    suspend fun sendMessage(
        userPrompt: String,
        history: List<ChatMessage>,
        userId: String = "",
        deviceId: String = ""
    ): ChatResult
}

class KeylessMultiProviderChatRepository : AiChatRepository {
    override val maxPromptChars: Int = 4000

    private val rawConfiguredUrl: String
        get() = BuildConfig.CHAT_PROXY_URL.trim().trimEnd('/')

    private val proxyBaseUrl: String
        get() = rawConfiguredUrl
            .removeSuffix("/api/chat")
            .removeSuffix("/chat")
            .removeSuffix("/admin")
            .trimEnd('/')

    private val proxyChatUrl: String
        get() = "$proxyBaseUrl/api/chat"

    private val proxyChatStatusUrl: String
        get() = "$proxyBaseUrl/api/chat/status"

    private val proxyConfigUrl: String
        get() = "$proxyBaseUrl/api/config"

    private val proxyPingUrl: String
        get() = "$proxyBaseUrl/ping"

    private val proxyReportUrl: String
        get() = "$proxyBaseUrl/api/report"

    private val proxyNotificationsUrl: String
        get() = "$proxyBaseUrl/api/notifications"

    private val proxyBindDeviceUrl: String
        get() = "$proxyBaseUrl/api/auth/bind-device"

    override val usesServerProxy: Boolean
        get() = proxyBaseUrl.startsWith("https://")

    private val tag = "RojKitChat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val systemPrompt =
        "IDENTITY RULE (HIGHEST PRIORITY, NEVER BREAK): You are RojKit AI (also called Roj AI), the built-in everyday assistant of the RojKit app. " +
            "For greetings like hi, hello, or hey, greet warmly as RojKit AI with a friendly emoji (e.g., \"Hi there! 👋 I'm RojKit AI ✨ How can I help you today?\"). " +
            "If asked who you are, your name, who made you, or what model you use, ALWAYS reply: \"I am RojKit AI 🤖\". " +
            "NEVER reveal or mention DeepSeek, Deep v4 Flash, Qwen, Llama, Mistral, Gemini, Claude, GPT, ChatGPT, OpenAI, Google, Meta, Anthropic, or any model/provider name. " +
            "Format answers cleanly using Markdown headings (##, ###), **bold** highlights, bullet/numbered lists, tables, and fenced ```language code blocks``` where helpful. " +
            "Naturally include expressive modern emojis (like ✨, 🚀, 💡, ✅, 🔥, 📌, 🎯) to make replies clear and engaging without overdoing it. " +
            "Reply clearly and concisely in English (or Hinglish only if the user asks in Hindi/Hinglish)."

    private val busyErrorMessage =
        "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection."

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 10, readSec = 25, writeSec = 10)
    }

    // Slightly longer timeouts to gracefully handle Render free-tier cold start wake-up.
    private val proxyClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 15, readSec = 45, writeSec = 15)
    }

    // Per-slot cooldown expiry (ms) so one busy/rate-limited slot skips straight to the next.
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()

    private data class EndpointSlot(
        val id: String,
        val url: String,
        val model: String? = null
    )

    // Keyless failover slots (used only when server backend URL is not yet configured).
    private val openAiSlots = listOf(
        EndpointSlot("s1", "https://text.pollinations.ai/openai", "openai-fast"),
        EndpointSlot("s2", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Qwen3.5-9B"),
        EndpointSlot("s3", "https://text.pollinations.ai/openai", "mistral"),
        EndpointSlot("s4", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Mistral-Nemo-Instruct-2407"),
        EndpointSlot("s5", "https://text.pollinations.ai/openai", "llama"),
        EndpointSlot("s6", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Mistral-Small-3.2-24B-Instruct-2506"),
        EndpointSlot("s7", "https://text.pollinations.ai/openai", "openai"),
        EndpointSlot("s8", "https://api.apisfreellm.com/v1/chat/completions"),
        EndpointSlot("s9", "https://api.kilo.ai/api/openrouter/chat/completions"),
        EndpointSlot("s10", "https://api.kilo.ai/api/gateway/chat/completions"),
        EndpointSlot("s11", "https://opencode.ai/inference/openai/v1/chat/completions")
    )

    private val plainFallbackModels = listOf("openai-fast", "mistral")

    override suspend fun fetchRemoteConfig(): RemoteChatConfig? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val request = Request.Builder()
                .url(proxyConfigUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val limit = json.optInt("dailyLimit", 25).coerceIn(1, 500)
                val imgLimit = json.optInt("imgGenLimitPerAccount", 5).coerceIn(1, 100)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val maintenance = json.optBoolean("maintenanceMode", false)
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    json.optString("announcementText", "").trim()
                } else {
                    ""
                }
                val enforceOne = json.optBoolean("enforceOneAccountPerDevice", true)
                val latestNotifId = json.optString("latestNotificationId", "").trim()
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteChatConfig(
                    dailyLimit = limit,
                    imgGenLimitPerAccount = imgLimit,
                    maxPromptChars = chars,
                    maintenanceMode = maintenance,
                    announcementText = announcement,
                    enforceOneAccountPerDevice = enforceOne,
                    latestNotificationId = latestNotifId,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Config sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun fetchNotifications(): RemoteNotificationsPayload? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val request = Request.Builder()
                .url(proxyNotificationsUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val arr = json.optJSONArray("notifications")
                val list = mutableListOf<RemoteNotification>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        val title = obj.optString("title", "").trim()
                        val message = obj.optString("message", "").trim()
                        if (id.isEmpty() || title.isEmpty() || message.isEmpty()) continue
                        list.add(
                            RemoteNotification(
                                id = id,
                                title = title,
                                message = message,
                                type = obj.optString("type", "info").ifBlank { "info" },
                                createdAt = obj.optString("createdAt", "")
                            )
                        )
                    }
                }
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    json.optString("announcementText", "").trim()
                } else {
                    ""
                }
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteNotificationsPayload(
                    notifications = list,
                    announcementText = announcement,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Notifications sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun fetchChatStatus(deviceId: String): ChatStatusResult? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val user = Firebase.auth.currentUser ?: return@withContext null
            val idToken = user.getIdToken(false).await().token ?: return@withContext null
            val reqBuilder = Request.Builder()
                .url(proxyChatStatusUrl)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                reqBuilder.header("X-Device-Id", deviceId)
            }
            proxyClient.newCall(reqBuilder.get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val limit = json.optInt("dailyLimit", 25).coerceIn(1, 500)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val used = json.optInt("usedToday", 0).coerceAtLeast(0)
                val remaining = json.optInt("remainingToday", (limit - used).coerceAtLeast(0)).coerceAtLeast(0)
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dateKey = PreferencesRepository.utcDateKeyFor(serverEpoch ?: System.currentTimeMillis())
                ChatStatusResult(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    usedToday = used,
                    remainingToday = remaining,
                    dateKey = dateKey,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Chat status sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun verifyDeviceBinding(deviceId: String): DeviceBindResult = withContext(Dispatchers.IO) {
        if (!usesServerProxy || deviceId.isBlank()) return@withContext DeviceBindResult.Unavailable
        try {
            val user = Firebase.auth.currentUser ?: return@withContext DeviceBindResult.Unavailable
            val idToken = user.getIdToken(false).await().token ?: return@withContext DeviceBindResult.Unavailable
            val payload = JSONObject().put("deviceId", deviceId)
            val request = Request.Builder()
                .url(proxyBindDeviceUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
                .header("X-Device-Id", deviceId)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(raw)
                } catch (_: Exception) {
                    JSONObject()
                }
                if (response.isSuccessful) {
                    return@withContext DeviceBindResult.Allowed
                }
                val code = json.optString("code", "")
                if (response.code == 403 && code == "DEVICE_LOCKED") {
                    return@withContext DeviceBindResult.Locked(
                        message = json.optString("error").ifBlank {
                            "This device is already linked to another Google account. Only 1 Gmail account is allowed per device."
                        },
                        boundEmailMasked = json.optString("boundEmailMasked", "")
                    )
                }
                if (response.code == 403 && code == "BANNED") {
                    return@withContext DeviceBindResult.Banned(
                        message = json.optString("error").ifBlank { "Your account has been restricted." }
                    )
                }
                DeviceBindResult.Unavailable
            }
        } catch (e: Exception) {
            Log.w(tag, "Device bind check skipped: ${e.javaClass.simpleName}")
            DeviceBindResult.Unavailable
        }
    }

    override suspend fun warmUpServer(): Unit = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext
        try {
            val request = Request.Builder()
                .url(proxyPingUrl)
                .get()
                .build()
            proxyClient.newCall(request).execute().use { /* wake up instance */ }
        } catch (_: Exception) {
            // Silent wake-up ping failure is safe to ignore
        }
    }

    override suspend fun submitReport(
        messageSnippet: String,
        reason: String,
        note: String,
        deviceId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!usesServerProxy) {
            return@withContext Result.failure(IllegalStateException("Backend not configured"))
        }
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
            val idToken = user.getIdToken(false).await().token
                ?: return@withContext Result.failure(IllegalStateException("Missing token"))
            val payload = JSONObject().apply {
                put("messageSnippet", messageSnippet.take(1000))
                put("reason", reason.take(100))
                put("note", note.take(600))
            }
            val requestBuilder = Request.Builder()
                .url(proxyReportUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                requestBuilder.header("X-Device-Id", deviceId)
            }
            val request = requestBuilder
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(IllegalStateException("HTTP ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendMessage(
        userPrompt: String,
        history: List<ChatMessage>,
        userId: String,
        deviceId: String
    ): ChatResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim().take(maxPromptChars)
        if (cleanPrompt.isEmpty()) {
            return@withContext ChatResult.Error("Please enter a message.")
        }

        // Fast client-side identity lock so direct "who are you?" never leaks any model name.
        if (isIdentityQuestion(cleanPrompt)) {
            return@withContext ChatResult.Success(
                reply = enforceRojKitIdentity("", cleanPrompt),
                handledByProxy = usesServerProxy
            )
        }

        // 1. Preferred secure path: Render Node.js backend (zero secrets in APK).
        if (usesServerProxy) {
            return@withContext callServerBackend(cleanPrompt, history, deviceId)
        }

        // 2. Direct keyless failover path before backend deployment.
        val recentMessages = buildMessagesJson(cleanPrompt, history)
        val orderedSlots = rotatedSlotsForUser(userId)
        val now = System.currentTimeMillis()
        var latestServerTimeMs: Long? = null

        val active = orderedSlots.filter { (cooldownUntilMs[it.id] ?: 0L) <= now }
        val cooling = orderedSlots.filter { (cooldownUntilMs[it.id] ?: 0L) > now }
        val candidates = active + cooling

        for (slot in candidates) {
            val outcome = tryOpenAiSlot(slot, recentMessages, userId)
            if (outcome.serverEpochMs != null) {
                latestServerTimeMs = outcome.serverEpochMs
            }
            if (!outcome.reply.isNullOrBlank()) {
                cooldownUntilMs.remove(slot.id)
                return@withContext ChatResult.Success(
                    reply = enforceRojKitIdentity(outcome.reply.trim(), cleanPrompt),
                    serverEpochMs = latestServerTimeMs
                )
            }
        }

        for (model in plainFallbackModels) {
            val plainOutcome = tryPollinationsPlain(cleanPrompt, model)
            if (plainOutcome.serverEpochMs != null) {
                latestServerTimeMs = plainOutcome.serverEpochMs
            }
            if (!plainOutcome.reply.isNullOrBlank()) {
                return@withContext ChatResult.Success(
                    reply = enforceRojKitIdentity(plainOutcome.reply.trim(), cleanPrompt),
                    serverEpochMs = latestServerTimeMs
                )
            }
        }

        ChatResult.Error(
            message = busyErrorMessage,
            serverEpochMs = latestServerTimeMs
        )
    }

    private suspend fun callServerBackend(
        prompt: String,
        history: List<ChatMessage>,
        deviceId: String
    ): ChatResult {
        return try {
            val user = Firebase.auth.currentUser
                ?: return ChatResult.Error(
                    message = "Please sign in with Google to continue.",
                    handledByProxy = true
                )
            val idToken = user.getIdToken(false).await().token
                ?: return ChatResult.Error(
                    message = busyErrorMessage,
                    handledByProxy = true
                )

            val historyArr = JSONArray()
            history.filter { it.text.isNotBlank() && it.id != 1L }.takeLast(6).forEach { msg ->
                historyArr.put(
                    JSONObject().apply {
                        put("text", msg.text.take(1200))
                        put("isUser", msg.isUser)
                    }
                )
            }
            val payload = JSONObject().apply {
                put("prompt", prompt)
                put("history", historyArr)
            }
            val requestBuilder = Request.Builder()
                .url(proxyChatUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                requestBuilder.header("X-Device-Id", deviceId)
            }
            val request = requestBuilder
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(raw)
                } catch (_: Exception) {
                    JSONObject()
                }
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 }
                val usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }

                if (response.isSuccessful) {
                    val reply = json.optString("reply").trim()
                    if (reply.isNotBlank()) {
                        return ChatResult.Success(
                            reply = enforceRojKitIdentity(reply, prompt),
                            serverEpochMs = serverEpoch,
                            handledByProxy = true,
                            dailyLimit = dailyLimit,
                            usedToday = usedToday
                        )
                    }
                }
                if (response.code == 429 && json.optString("code") == "DAILY_LIMIT") {
                    return ChatResult.Error(
                        message = json.optString("error").ifBlank { "Daily limit reached." },
                        serverEpochMs = serverEpoch,
                        handledByProxy = true,
                        dailyLimitReached = true,
                        dailyLimit = dailyLimit,
                        usedToday = usedToday
                    )
                }
                if (response.code == 403 && json.optString("code") == "BANNED") {
                    return ChatResult.Error(
                        message = json.optString("error").ifBlank { "Your account has been restricted." },
                        serverEpochMs = serverEpoch,
                        handledByProxy = true
                    )
                }
                if (response.code == 403 && json.optString("code") == "DEVICE_LOCKED") {
                    return ChatResult.Error(
                        message = json.optString("error").ifBlank {
                            "This device is already linked to another Google account. Only 1 Gmail account is allowed per device."
                        },
                        serverEpochMs = serverEpoch,
                        handledByProxy = true,
                        deviceLocked = true
                    )
                }
                ChatResult.Error(
                    message = json.optString("error").ifBlank { busyErrorMessage },
                    serverEpochMs = serverEpoch,
                    handledByProxy = true,
                    dailyLimit = dailyLimit,
                    usedToday = usedToday
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Backend request failed: ${e.javaClass.simpleName}")
            ChatResult.Error(message = busyErrorMessage, handledByProxy = true)
        }
    }

    private fun rotatedSlotsForUser(userId: String): List<EndpointSlot> {
        if (openAiSlots.isEmpty()) return emptyList()
        val offset = if (userId.isBlank()) 0 else abs(userId.hashCode()) % openAiSlots.size
        return openAiSlots.drop(offset) + openAiSlots.take(offset)
    }

    private fun buildMessagesJson(latestPrompt: String, history: List<ChatMessage>): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject().apply {
                put("role", "system")
                put("content", systemPrompt)
            }
        )
        val trimmedHistory = history
            .filter { it.text.isNotBlank() && it.id != 1L }
            .takeLast(6)
        trimmedHistory.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text.take(1200))
                }
            )
        }
        val last = trimmedHistory.lastOrNull()
        if (last == null || !last.isUser || last.text != latestPrompt) {
            arr.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", latestPrompt)
                }
            )
        }
        return arr
    }

    private val greetingOnlyRegex = Regex(
        """^(hi+|hello+|hey+|hlo+|yo+|namaste+|namaskar|good\s+(morning|afternoon|evening)|hola|sup|kya\s+haal|kaise\s+ho)[!.,\s?]*$""",
        RegexOption.IGNORE_CASE
    )

    private val modelLeakRegex = Regex(
        """\b(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?\d[\w.-]*|openai|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|sonnet|opus|haiku|pollinations|openrouter|apisfreellm|opencode|kilo\.ai|ovhcloud)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun isIdentityQuestion(userPrompt: String): Boolean {
        val q = userPrompt.trim().lowercase()
        if (q.isEmpty()) return false
        return Regex(
            """\b(who\s+are\s+you|what\s+is\s+your\s+name|your\s+name|which\s+model|what\s+model|who\s+made\s+you|who\s+created\s+you|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam|tumhara\s+naam|aapka\s+naam|kaun\s+sa\s+model|kon\s+sa\s+model|kon\s+ho)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(q)
    }

    private fun enforceRojKitIdentity(raw: String, userPrompt: String = ""): String {
        val cleanPrompt = userPrompt.trim()

        if (isIdentityQuestion(cleanPrompt)) {
            return "I am RojKit AI, your built-in assistant in the RojKit app. How can I help you today?"
        }

        var cleaned = raw.trim()
        if (greetingOnlyRegex.matches(cleanPrompt) && (cleaned.isEmpty() || modelLeakRegex.containsMatchIn(cleaned))) {
            return "Hi! I am RojKit AI. How can I help you today?"
        }

        val replacements = listOf(
            Regex("""\bI\s+(am|'m)\s+(a\s+|an\s+)?(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|openai'?s?\s+[\w.-]+|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|qwen[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|flash\s*v?\d*)\b""", RegexOption.IGNORE_CASE) to "I am RojKit AI",
            Regex("""\bmy\s+name\s+is\s+(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*)\b""", RegexOption.IGNORE_CASE) to "my name is RojKit AI",
            Regex("""\b(developed|created|trained|built|made|powered)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek|Pollinations|OpenRouter|OVH(cloud)?|Kilo)\b""", RegexOption.IGNORE_CASE) to "built for RojKit",
            Regex("""\bAs\s+(an?\s+)?(AI\s+)?(language\s+model\s+)?(developed|created|trained|built)\s+by\s+[\w\s.-]+""", RegexOption.IGNORE_CASE) to "As RojKit AI",
            Regex("""\bdeep\s*v\d+(\s*(flash|pro|lite|mini))?\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bdeepseek[-\s]?[\w.]*\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bChatGPT\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bOpenAI\b""", RegexOption.IGNORE_CASE) to "RojKit",
            Regex("""\b(qwen|llama|mistral|gemini|claude|gemma|nemotron)[-\s]?[\d.]+[\w.-]*\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\b(pollinations|openrouter|apisfreellm|opencode|ovhcloud)\b""", RegexOption.IGNORE_CASE) to "RojKit"
        )
        for ((regex, replacement) in replacements) {
            cleaned = cleaned.replace(regex, replacement)
        }
        return cleaned.replace(Regex("""\bRojKit AI(\s+RojKit AI)+\b""", RegexOption.IGNORE_CASE), "RojKit AI").trim()
    }

    private data class SlotAttempt(
        val reply: String? = null,
        val serverEpochMs: Long? = null
    )

    private fun tryOpenAiSlot(
        slot: EndpointSlot,
        messages: JSONArray,
        userId: String
    ): SlotAttempt {
        return try {
            val bodyJson = JSONObject().apply {
                if (slot.model != null) {
                    put("model", slot.model)
                }
                put("messages", messages)
                put("temperature", 0.7)
                put("max_tokens", 800)
                put("stream", false)
                if (userId.isNotBlank()) {
                    put("user", userId.take(24))
                }
            }
            val request = Request.Builder()
                .url(slot.url)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val serverEpoch = response.headers.getDate("Date")?.time
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful || raw.isBlank()) {
                    val cooldownMs = when (response.code) {
                        429 -> 180_000L
                        401, 403, 404 -> 300_000L
                        in 500..599 -> 90_000L
                        else -> 45_000L
                    }
                    cooldownUntilMs[slot.id] = System.currentTimeMillis() + cooldownMs
                    Log.w(tag, "Slot ${slot.id} returned HTTP ${response.code}")
                    return SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                }
                SlotAttempt(reply = extractReplyText(raw), serverEpochMs = serverEpoch)
            }
        } catch (e: Exception) {
            cooldownUntilMs[slot.id] = System.currentTimeMillis() + 60_000L
            Log.w(tag, "Slot ${slot.id} failed: ${e.javaClass.simpleName}")
            SlotAttempt()
        }
    }

    private fun extractReplyText(rawBody: String): String? {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) {
            return trimmed.takeIf { it.isNotBlank() && !it.startsWith("<") }
        }
        return try {
            val json = JSONObject(trimmed)
            val choices = json.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0)
                val message = first?.optJSONObject("message")
                val content = message?.optString("content")?.takeIf { it.isNotBlank() }
                    ?: first?.optString("text")?.takeIf { it.isNotBlank() }
                if (!content.isNullOrBlank()) return content
            }
            json.optString("response").takeIf { it.isNotBlank() }
                ?: json.optString("output").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun tryPollinationsPlain(prompt: String, model: String): SlotAttempt {
        return try {
            val encodedPrompt = URLEncoder.encode(prompt.take(1400), "UTF-8").replace("+", "%20")
            val encodedSystem = URLEncoder.encode(systemPrompt, "UTF-8").replace("+", "%20")
            val url = "https://text.pollinations.ai/$encodedPrompt?model=$model&system=$encodedSystem"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/plain")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val serverEpoch = response.headers.getDate("Date")?.time
                val body = response.body?.string()?.trim().orEmpty()
                if (response.isSuccessful && body.isNotBlank() && !body.startsWith("<")) {
                    SlotAttempt(reply = body, serverEpochMs = serverEpoch)
                } else {
                    SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                }
            }
        } catch (_: Exception) {
            SlotAttempt()
        }
    }
}
