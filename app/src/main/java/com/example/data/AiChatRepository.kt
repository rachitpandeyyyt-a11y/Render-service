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
    val maxPromptChars: Int,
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
    suspend fun submitReport(messageSnippet: String, reason: String, note: String): Result<Unit>
    suspend fun sendMessage(
        userPrompt: String,
        history: List<ChatMessage>,
        userId: String = ""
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
            .trimEnd('/')

    private val proxyChatUrl: String
        get() = "$proxyBaseUrl/api/chat"

    private val proxyConfigUrl: String
        get() = "$proxyBaseUrl/api/config"

    private val proxyReportUrl: String
        get() = "$proxyBaseUrl/api/report"

    override val usesServerProxy: Boolean
        get() = proxyBaseUrl.startsWith("https://")

    private val tag = "RojKitChat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val systemPrompt =
        "You are RojKit AI (also called Roj AI), a friendly, concise everyday assistant inside the RojKit app. " +
            "Help clearly and briefly in the user's language (English, Hindi, or Hinglish). " +
            "If asked who you are, who made you, or what model you are, always answer: \"I am RojKit AI.\" " +
            "Never say you are ChatGPT, GPT, OpenAI, Llama, Mistral, Qwen, Gemini, Claude, or mention any model or provider name."

    private val busyErrorMessage =
        "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection."

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    // Slightly longer timeouts to gracefully handle Render free-tier cold start wake-up.
    private val proxyClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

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
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteChatConfig(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Config sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun submitReport(
        messageSnippet: String,
        reason: String,
        note: String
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
            val request = Request.Builder()
                .url(proxyReportUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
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
        userId: String
    ): ChatResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim().take(maxPromptChars)
        if (cleanPrompt.isEmpty()) {
            return@withContext ChatResult.Error("Please enter a message.")
        }

        // 1. Preferred secure path: Render Node.js backend (zero secrets in APK).
        if (usesServerProxy) {
            return@withContext callServerBackend(cleanPrompt, history)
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
                    reply = enforceRojKitIdentity(outcome.reply.trim()),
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
                    reply = enforceRojKitIdentity(plainOutcome.reply.trim()),
                    serverEpochMs = latestServerTimeMs
                )
            }
        }

        ChatResult.Error(
            message = busyErrorMessage,
            serverEpochMs = latestServerTimeMs
        )
    }

    private suspend fun callServerBackend(prompt: String, history: List<ChatMessage>): ChatResult {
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
            val request = Request.Builder()
                .url(proxyChatUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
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
                            reply = enforceRojKitIdentity(reply),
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

    private fun enforceRojKitIdentity(raw: String): String {
        val identityPatterns = listOf(
            Regex("""\bI\s+(am|'m)\s+(ChatGPT|GPT[-\s]?\d*[a-zA-Z0-9.\-]*|OpenAI'?s?\s+\w+|Llama[-\s]?\d*[a-zA-Z0-9.\-]*|Mistral[-\s]?[a-zA-Z0-9.\-]*|Qwen[-\s]?[a-zA-Z0-9.\-]*|Gemini|Claude|DeepSeek)\b""", RegexOption.IGNORE_CASE),
            Regex("""\b(developed|created|trained|built|made)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek)\b""", RegexOption.IGNORE_CASE),
            Regex("""\bAs\s+(an?\s+)?(AI\s+)?(language\s+model\s+)?(developed|created|trained)\s+by\s+\w+\b""", RegexOption.IGNORE_CASE)
        )
        var cleaned = raw
        if (identityPatterns.any { it.containsMatchIn(cleaned) }) {
            cleaned = cleaned
                .replace(identityPatterns[0], "I am RojKit AI")
                .replace(identityPatterns[1], "built for RojKit")
                .replace(identityPatterns[2], "As RojKit AI")
        }
        return cleaned
            .replace(Regex("""\bChatGPT\b""", RegexOption.IGNORE_CASE), "RojKit AI")
            .replace(Regex("""\bOpenAI\b""", RegexOption.IGNORE_CASE), "RojKit")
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
