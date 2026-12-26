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
    val timestamp: Long = System.currentTimeMillis(),
    val sources: List<WebSource> = emptyList(),
    val searchQuery: String? = null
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

enum class AiChatMode(
    val id: String,
    val label: String,
    val emoji: String,
    val placeholder: String,
    val instruction: String
) {
    GENERAL(
        id = "general",
        label = "Smart",
        emoji = "✨",
        placeholder = "Message RojKit AI...",
        instruction = "Give clear, thorough, well-structured answers with Markdown headings, bullet lists, and practical examples."
    ),
    WEB_SEARCH(
        id = "web_search",
        label = "Web Search",
        emoji = "🌐",
        placeholder = "Search live news, scores, weather, latest facts...",
        instruction = "WEB SEARCH & NEWS MODE: Synthesize the provided live search results clearly with Markdown headings, bulleted takeaways, exact dates/numbers, and inline [1], [2] citations. Never claim lack of internet access when live results are provided."
    ),
    CODER(
        id = "coder",
        label = "Pro Coder",
        emoji = "💻",
        placeholder = "Ask for full Kotlin, Python, JS, SQL, bug fixes...",
        instruction = "PRO CODER MODE: Output COMPLETE, runnable, production-quality code inside fenced ```language blocks from start to finish. NEVER stop early, NEVER use placeholders like '// ... rest of code', and include brief usage notes."
    ),
    EXPLAIN(
        id = "explain",
        label = "Explain",
        emoji = "💡",
        placeholder = "Ask to explain any topic step-by-step...",
        instruction = "TEACHER MODE: Explain step-by-step from simple intuition to deeper details with clear analogies, examples, and a quick takeaways summary."
    ),
    WRITER(
        id = "writer",
        label = "Writer",
        emoji = "✍️",
        placeholder = "Draft emails, essays, captions, scripts...",
        instruction = "WRITER MODE: Craft polished, engaging, well-paced writing tailored to the user's tone and audience."
    ),
    HINGLISH(
        id = "hinglish",
        label = "Hinglish",
        emoji = "🇮🇳",
        placeholder = "Hindi ya Hinglish me kuch bhi pucho...",
        instruction = "HINGLISH MODE: Reply naturally in easy-to-read Hinglish (Hindi written in English letters) mixed with clear English technical words. Keep code itself clean."
    )
}

object AiChatHelpers {
    private val codingKeywordRegex = Regex(
        """\b(code|coding|program|script|function|class|kotlin|java|python|javascript|typescript|react|compose|android|flutter|html|css|sql|json|xml|yaml|regex|api|backend|node|express|gradle|bug|error|crash|exception|fix|debug|algorithm|leetcode|build|bana|snippet)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isCodingRequest(prompt: String): Boolean =
        codingKeywordRegex.containsMatchIn(prompt)

    fun hasUnclosedCodeFence(text: String): Boolean {
        if (text.isBlank()) return false
        var fenceCount = 0
        for (line in text.replace("\r\n", "\n").split("\n")) {
            if (line.trimStart().startsWith("```")) {
                fenceCount++
            }
        }
        return fenceCount % 2 == 1
    }

    fun looksIncompleteReply(
        text: String,
        finishReason: String? = null,
        serverTruncated: Boolean = false
    ): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        if (serverTruncated || finishReason.equals("length", ignoreCase = true)) return true
        if (hasUnclosedCodeFence(trimmed)) return true
        if (trimmed.length >= 650) {
            val lastChar = trimmed.last()
            if (lastChar in charArrayOf(',', '(', '[', '{', '=', '+', '-', '*', '/', '\\', ';')) {
                return true
            }
            val lastLine = trimmed.substringAfterLast('\n').trim()
            val isHeadingOrList = lastLine.startsWith("#") ||
                lastLine.startsWith("- ") ||
                lastLine.startsWith("* ") ||
                lastLine.startsWith("• ") ||
                lastLine.startsWith("|") ||
                Regex("""^\d+\.\s+.*""").matches(lastLine)
            if (!isHeadingOrList && lastLine.length >= 35 && lastChar.isLetterOrDigit()) {
                return true
            }
        }
        return false
    }

    fun stitchContinuation(existing: String, continuation: String): String {
        val base = existing.trimEnd()
        var next = continuation.trim()
        if (base.isEmpty()) return next
        if (next.isEmpty()) return base

        // Strip leading conversational filler if model acknowledged the continuation request.
        val ackRegex = Regex(
            """^(sure,?\s+here\s+is\s+the\s+rest[:\s]*|continuing\s+from\s+where\s+(i|it)\s+left\s+off[:\s]*|here\s+is\s+the\s+continuation[:\s]*)\r?\n+""",
            RegexOption.IGNORE_CASE
        )
        next = next.replaceFirst(ackRegex, "").trimStart()

        // If the previous message ended mid-code-fence and continuation opens a redundant fence, drop it.
        if (hasUnclosedCodeFence(base)) {
            next = next.replaceFirst(Regex("""^```[a-zA-Z0-9_+-]*\r?\n"""), "")
        }

        // Remove exact suffix/prefix overlap so lines aren't duplicated at the seam.
        val maxOverlap = minOf(base.length, next.length, 140)
        var overlapLen = 0
        for (len in maxOverlap downTo 14) {
            if (base.endsWith(next.substring(0, len))) {
                overlapLen = len
                break
            }
        }
        if (overlapLen > 0) {
            next = next.substring(overlapLen)
        }
        if (next.isBlank()) return base

        val lastChar = base.last()
        val firstChar = next.first()
        val joiner = when {
            existing.endsWith("\n") || firstChar == '\n' -> ""
            lastChar.isLetterOrDigit() && firstChar.isLowerCase() -> ""
            hasUnclosedCodeFence(base) && (lastChar in charArrayOf('{', '}', ';', ')')) -> "\n"
            hasUnclosedCodeFence(base) -> "\n"
            firstChar in charArrayOf('.', ',', ';', ':', ')', ']', '}') -> ""
            else -> "\n"
        }
        return base + joiner + next
    }
}

sealed interface ChatResult {
    data class Success(
        val reply: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null,
        val wasTruncated: Boolean = false,
        val sources: List<WebSource> = emptyList(),
        val searchQuery: String? = null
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
        deviceId: String = "",
        mode: AiChatMode = AiChatMode.GENERAL,
        webSearchPreference: WebSearchPreference = WebSearchPreference.AUTO,
        onStatusUpdate: (String) -> Unit = {}
    ): ChatResult

    suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode = AiChatMode.GENERAL,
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
    private val webSearchService by lazy(LazyThreadSafetyMode.NONE) { WebSearchService() }

    private fun buildSystemPrompt(mode: AiChatMode, userPrompt: String, hasWebContext: Boolean = false): String {
        val codingRequested = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(userPrompt)
        val completenessRule = if (codingRequested) {
            "CRITICAL COMPLETENESS RULE: Deliver the ENTIRE working code and explanation cleanly from top to bottom inside fenced ```language code blocks. " +
                "Do NOT cut off mid-file, do NOT skip functions with '// ... rest of code', and write production-ready, error-free code."
        } else if (hasWebContext || mode == AiChatMode.WEB_SEARCH) {
            "LIVE SEARCH GROUNDING RULE: Base time-sensitive facts, news headlines, scores, prices, and dates on the provided [LIVE SEARCH RESULTS]. Cite sources inline as [1], [2]. Do NOT say you lack live internet or news access."
        } else {
            "Respond thoroughly and clearly without cutting off mid-thought."
        }
        return "IDENTITY RULE (HIGHEST PRIORITY, NEVER BREAK): You are RojKit AI (also called Roj AI), the built-in everyday assistant of the RojKit app. " +
            "For greetings like hi, hello, or hey, greet warmly as RojKit AI with a friendly emoji (e.g., \"Hi there! 👋 I'm RojKit AI ✨ How can I help you today?\"). " +
            "If asked who you are, your name, who made you, or what model you use, ALWAYS reply: \"I am RojKit AI 🤖\". " +
            "NEVER reveal or mention DeepSeek, Deep v4 Flash, Qwen, Llama, Mistral, Gemini, Claude, GPT, ChatGPT, OpenAI, Google, Meta, Anthropic, or any model/provider name. " +
            "Format answers cleanly using Markdown headings (##, ###), **bold** highlights, bullet/numbered lists, tables, and fenced ```language code blocks``` where helpful. " +
            "Naturally include expressive modern emojis (like ✨, 🚀, 💡, ✅, 🔥, 📌, 🎯) where fitting. " +
            "${mode.instruction} $completenessRule"
    }

    private val busyErrorMessage =
        "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection."

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 15, readSec = 90, writeSec = 15)
    }

    // Longer timeouts for Render cold-start wake-up and full multi-block coding responses.
    private val proxyClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 20, readSec = 120, writeSec = 20)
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
        deviceId: String,
        mode: AiChatMode,
        webSearchPreference: WebSearchPreference,
        onStatusUpdate: (String) -> Unit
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

        val shouldRunWebSearch = when (webSearchPreference) {
            WebSearchPreference.ALWAYS_ON -> true
            WebSearchPreference.OFF -> mode == AiChatMode.WEB_SEARCH
            WebSearchPreference.AUTO -> WebSearchDetector.shouldAutoSearch(cleanPrompt, mode)
        }

        var searchBundle: WebSearchBundle? = null
        if (shouldRunWebSearch) {
            val previewQuery = WebSearchDetector.buildSearchQuery(cleanPrompt, history).take(44)
            onStatusUpdate("🌐 Searching web & news for \"$previewQuery\"...")
            searchBundle = runCatching {
                webSearchService.search(rawPrompt = cleanPrompt, recentHistory = history)
            }.getOrNull()
        }

        val sources = searchBundle?.sources.orEmpty()
        val searchQuery = searchBundle?.query?.takeIf { sources.isNotEmpty() }
        if (sources.isNotEmpty()) {
            onStatusUpdate("✨ Reading ${sources.size} live ${if (searchBundle?.isNewsQuery == true) "news & web" else "web"} sources...")
        } else {
            onStatusUpdate("${mode.emoji} ${mode.label} mode thinking...")
        }

        val effectivePrompt = decoratePromptForMode(
            cleanPrompt = cleanPrompt,
            mode = mode,
            webContext = searchBundle?.contextBlock.orEmpty()
        )

        // 1. Preferred secure path: Render Node.js backend (zero secrets in APK).
        if (usesServerProxy) {
            val proxyResult = callServerBackendWithAutoContinue(
                rawPrompt = cleanPrompt,
                effectivePrompt = effectivePrompt,
                history = history,
                deviceId = deviceId,
                mode = mode,
                webSearchRequested = shouldRunWebSearch,
                webSearchHandled = sources.isNotEmpty(),
                attachedSources = sources,
                attachedQuery = searchQuery
            )
            if (proxyResult is ChatResult.Success && isUpstreamErrorReply(proxyResult.reply)) {
                Log.w(tag, "Proxy returned upstream panel error reply; falling over to keyless slots")
                val fallback = tryKeylessFallback(
                    cleanPrompt = cleanPrompt,
                    effectivePrompt = effectivePrompt,
                    history = history,
                    userId = userId,
                    mode = mode,
                    sources = sources,
                    searchQuery = searchQuery
                )
                return@withContext when (fallback) {
                    is ChatResult.Success -> fallback
                    is ChatResult.Error -> ChatResult.Error(
                        message = busyErrorMessage,
                        serverEpochMs = fallback.serverEpochMs ?: proxyResult.serverEpochMs,
                        handledByProxy = true,
                        dailyLimit = proxyResult.dailyLimit,
                        usedToday = proxyResult.usedToday
                    )
                }
            }
            return@withContext proxyResult
        }

        // 2. Direct keyless failover path before backend deployment.
        return@withContext tryKeylessFallback(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            sources = sources,
            searchQuery = searchQuery
        )
    }

    override suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode,
        userId: String,
        deviceId: String
    ): ChatResult = withContext(Dispatchers.IO) {
        val continuePrompt =
            "Continue your previous response from the exact line/word where it stopped. " +
                "Do NOT repeat any part you already wrote, and properly close any open markdown code blocks."
        if (usesServerProxy) {
            val res = callServerBackendSingle(
                rawPrompt = continuePrompt,
                effectivePrompt = continuePrompt,
                history = history,
                deviceId = deviceId,
                mode = mode
            )
            return@withContext when (res) {
                is ChatResult.Success -> {
                    val stitched = AiChatHelpers.stitchContinuation(partialReply, res.reply)
                    res.copy(
                        reply = stitched,
                        wasTruncated = AiChatHelpers.looksIncompleteReply(stitched)
                    )
                }
                is ChatResult.Error -> res
            }
        }
        val cont = tryKeylessSingleTurn(continuePrompt, continuePrompt, history, userId, mode, emptyList(), null)
        return@withContext when (cont) {
            is ChatResult.Success -> {
                val stitched = AiChatHelpers.stitchContinuation(partialReply, cont.reply)
                cont.copy(
                    reply = stitched,
                    wasTruncated = AiChatHelpers.looksIncompleteReply(stitched)
                )
            }
            is ChatResult.Error -> cont
        }
    }

    private fun decoratePromptForMode(
        cleanPrompt: String,
        mode: AiChatMode,
        webContext: String = ""
    ): String {
        val tagPrefix = when {
            mode == AiChatMode.WEB_SEARCH || webContext.isNotBlank() -> ""
            mode == AiChatMode.CODER -> "[Pro Coder — provide complete runnable code without skipping or truncating]\n"
            mode == AiChatMode.EXPLAIN -> "[Explain step-by-step clearly with examples]\n"
            mode == AiChatMode.WRITER -> "[Writer Mode — craft polished copy]\n"
            mode == AiChatMode.HINGLISH -> "[Reply in natural Hinglish]\n"
            AiChatHelpers.isCodingRequest(cleanPrompt) -> "[Provide complete code without skipping or truncating]\n"
            else -> ""
        }
        val base = (tagPrefix + cleanPrompt).take(maxPromptChars)
        if (webContext.isBlank()) return base
        val header = if (mode == AiChatMode.HINGLISH) {
            "User Question (Reply in natural Hinglish using [1],[2] citations): $cleanPrompt\n\n"
        } else {
            "User Question: $cleanPrompt\n\n"
        }
        val availableForContext = (maxPromptChars - header.length).coerceAtLeast(0)
        return if (availableForContext >= 180) {
            header + webContext.take(availableForContext)
        } else {
            base
        }
    }

    private fun tryKeylessFallback(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        sources: List<WebSource>,
        searchQuery: String?
    ): ChatResult {
        val firstTurn = tryKeylessSingleTurn(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            sources = sources,
            searchQuery = searchQuery
        )
        if (firstTurn !is ChatResult.Success) return firstTurn

        var combined = firstTurn.reply
        var serverTime = firstTurn.serverEpochMs
        var truncated = firstTurn.wasTruncated

        var attempts = 0
        while (truncated && attempts < 2) {
            attempts++
            val expandedHistory = history + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val continuePrompt =
                "Continue exact output from right where you cut off. Do NOT repeat anything already written."
            val nextTurn = tryKeylessSingleTurn(
                cleanPrompt = continuePrompt,
                effectivePrompt = continuePrompt,
                history = expandedHistory,
                userId = userId,
                mode = mode,
                sources = sources,
                searchQuery = searchQuery
            )
            if (nextTurn !is ChatResult.Success || nextTurn.reply.isBlank()) {
                break
            }
            serverTime = nextTurn.serverEpochMs ?: serverTime
            val stitched = AiChatHelpers.stitchContinuation(combined, nextTurn.reply)
            if (stitched.length <= combined.length + 8) break
            combined = stitched
            truncated = AiChatHelpers.looksIncompleteReply(combined) &&
                (nextTurn.wasTruncated || AiChatHelpers.hasUnclosedCodeFence(combined))
        }

        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverTime,
            handledByProxy = false,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined),
            sources = sources,
            searchQuery = searchQuery
        )
    }

    private fun tryKeylessSingleTurn(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        sources: List<WebSource>,
        searchQuery: String?
    ): ChatResult {
        val recentMessages = buildMessagesJson(effectivePrompt, history, mode, sources.isNotEmpty())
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
            if (!outcome.reply.isNullOrBlank() && !isUpstreamErrorReply(outcome.reply)) {
                cooldownUntilMs.remove(slot.id)
                val replyText = enforceRojKitIdentity(outcome.reply.trim(), cleanPrompt)
                return ChatResult.Success(
                    reply = replyText,
                    serverEpochMs = latestServerTimeMs,
                    wasTruncated = AiChatHelpers.looksIncompleteReply(
                        text = replyText,
                        finishReason = outcome.finishReason
                    ),
                    sources = sources,
                    searchQuery = searchQuery
                )
            }
        }

        for (model in plainFallbackModels) {
            val plainOutcome = tryPollinationsPlain(effectivePrompt, model, mode, sources.isNotEmpty())
            if (plainOutcome.serverEpochMs != null) {
                latestServerTimeMs = plainOutcome.serverEpochMs
            }
            if (!plainOutcome.reply.isNullOrBlank() && !isUpstreamErrorReply(plainOutcome.reply)) {
                val replyText = enforceRojKitIdentity(plainOutcome.reply.trim(), cleanPrompt)
                return ChatResult.Success(
                    reply = replyText,
                    serverEpochMs = latestServerTimeMs,
                    wasTruncated = AiChatHelpers.looksIncompleteReply(replyText),
                    sources = sources,
                    searchQuery = searchQuery
                )
            }
        }

        return ChatResult.Error(
            message = busyErrorMessage,
            serverEpochMs = latestServerTimeMs
        )
    }

    private suspend fun callServerBackendWithAutoContinue(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        deviceId: String,
        mode: AiChatMode,
        webSearchRequested: Boolean = false,
        webSearchHandled: Boolean = false,
        attachedSources: List<WebSource> = emptyList(),
        attachedQuery: String? = null
    ): ChatResult {
        val first = callServerBackendSingle(
            rawPrompt = rawPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            deviceId = deviceId,
            mode = mode,
            webSearchRequested = webSearchRequested,
            webSearchHandled = webSearchHandled,
            attachedSources = attachedSources,
            attachedQuery = attachedQuery
        )
        if (first !is ChatResult.Success) return first

        val canAutoContinue = AiChatHelpers.hasUnclosedCodeFence(first.reply) &&
            (first.dailyLimit == null || first.usedToday == null || first.usedToday < first.dailyLimit)
        if (!canAutoContinue) {
            return first
        }

        val expandedHistory = history + ChatMessage(
            id = System.currentTimeMillis() + 5L,
            text = first.reply,
            isUser = false
        )
        val continuePrompt =
            "Continue exact code/text from right where it stopped without repeating previous lines, and close any open ``` fence."
        val second = callServerBackendSingle(
            rawPrompt = continuePrompt,
            effectivePrompt = continuePrompt,
            history = expandedHistory,
            deviceId = deviceId,
            mode = mode
        )
        if (second !is ChatResult.Success || second.reply.isBlank()) {
            return first.copy(wasTruncated = true)
        }
        val stitched = AiChatHelpers.stitchContinuation(first.reply, second.reply)
        return ChatResult.Success(
            reply = stitched,
            serverEpochMs = second.serverEpochMs ?: first.serverEpochMs,
            handledByProxy = true,
            dailyLimit = second.dailyLimit ?: first.dailyLimit,
            usedToday = second.usedToday ?: first.usedToday,
            wasTruncated = AiChatHelpers.looksIncompleteReply(stitched),
            sources = first.sources,
            searchQuery = first.searchQuery
        )
    }

    private suspend fun callServerBackendSingle(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        deviceId: String,
        mode: AiChatMode,
        webSearchRequested: Boolean = false,
        webSearchHandled: Boolean = false,
        attachedSources: List<WebSource> = emptyList(),
        attachedQuery: String? = null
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
            history.filter { it.text.isNotBlank() && it.id != 1L }.takeLast(12).forEach { msg ->
                historyArr.put(
                    JSONObject().apply {
                        put("text", msg.text.take(4000))
                        put("isUser", msg.isUser)
                    }
                )
            }
            val payload = JSONObject().apply {
                put("prompt", effectivePrompt)
                put("history", historyArr)
                put("mode", mode.id)
                put("maxTokens", 4096)
                if (webSearchRequested) put("webSearch", true)
                if (webSearchHandled) put("webSearchHandled", true)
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
                val finishReason = json.optString("finishReason", "").ifBlank { null }
                val serverTruncated = json.optBoolean("truncated", false)

                if (response.isSuccessful) {
                    val reply = json.optString("reply").trim()
                    if (reply.isNotBlank()) {
                        val safeReply = enforceRojKitIdentity(reply, rawPrompt)
                        val serverSources = parseServerSources(json.optJSONArray("sources"))
                        val finalSources = if (attachedSources.isNotEmpty()) attachedSources else serverSources
                        val finalQuery = attachedQuery ?: json.optString("searchQuery").ifBlank { null }
                        return ChatResult.Success(
                            reply = safeReply,
                            serverEpochMs = serverEpoch,
                            handledByProxy = true,
                            dailyLimit = dailyLimit,
                            usedToday = usedToday,
                            wasTruncated = AiChatHelpers.looksIncompleteReply(
                                text = safeReply,
                                finishReason = finishReason,
                                serverTruncated = serverTruncated
                            ),
                            sources = finalSources,
                            searchQuery = finalQuery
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

    private fun parseServerSources(arr: JSONArray?): List<WebSource> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = mutableListOf<WebSource>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            val title = obj.optString("title").trim()
            if (!WebSearchService.isValidHttpUrl(url) || title.isBlank()) continue
            out += WebSource(
                index = obj.optInt("index", out.size + 1),
                title = title,
                url = url,
                domain = obj.optString("domain").ifBlank { WebSearchService.extractDomain(url) },
                snippet = obj.optString("snippet").trim(),
                publishedAt = obj.optString("publishedAt").trim(),
                isNews = obj.optBoolean("isNews", false)
            )
        }
        return out
    }

    private fun rotatedSlotsForUser(userId: String): List<EndpointSlot> {
        if (openAiSlots.isEmpty()) return emptyList()
        val offset = if (userId.isBlank()) 0 else abs(userId.hashCode()) % openAiSlots.size
        return openAiSlots.drop(offset) + openAiSlots.take(offset)
    }

    private fun buildMessagesJson(
        latestPrompt: String,
        history: List<ChatMessage>,
        mode: AiChatMode,
        hasWebContext: Boolean = false
    ): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject().apply {
                put("role", "system")
                put("content", buildSystemPrompt(mode, latestPrompt, hasWebContext))
            }
        )
        val trimmedHistory = history
            .filter { it.text.isNotBlank() && it.id != 1L }
            .takeLast(12)
        trimmedHistory.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text.take(4000))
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

    private val upstreamPanelErrorRegexes = listOf(
        Regex("""panel\s+se\s+answer\s+nahi\s+aaya""", RegexOption.IGNORE_CASE),
        Regex("""panel\s+refresh\s+karke\s+phir\s+try\s+karo""", RegexOption.IGNORE_CASE),
        Regex("""bearer\s+api\s+key\s+required""", RegexOption.IGNORE_CASE),
        Regex("""please\s+refresh\s+the\s+panel""", RegexOption.IGNORE_CASE),
        Regex("""no\s+(response|answer|reply)\s+from\s+(the\s+)?panel""", RegexOption.IGNORE_CASE),
        Regex("""panel\s+(is\s+)?(disconnected|offline|not\s+connected|not\s+ready)""", RegexOption.IGNORE_CASE),
        Regex("""unable\s+to\s+get\s+(a\s+)?(response|reply|answer)\s+from\s+(the\s+)?panel""", RegexOption.IGNORE_CASE)
    )

    private fun isUpstreamErrorReply(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 260) return false
        return upstreamPanelErrorRegexes.any { it.containsMatchIn(trimmed) }
    }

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
        val serverEpochMs: Long? = null,
        val finishReason: String? = null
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
                put("max_tokens", 4096)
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
                val (text, finishReason) = extractReplyAndFinishReason(raw)
                SlotAttempt(reply = text, serverEpochMs = serverEpoch, finishReason = finishReason)
            }
        } catch (e: Exception) {
            cooldownUntilMs[slot.id] = System.currentTimeMillis() + 60_000L
            Log.w(tag, "Slot ${slot.id} failed: ${e.javaClass.simpleName}")
            SlotAttempt()
        }
    }

    private fun extractReplyAndFinishReason(rawBody: String): Pair<String?, String?> {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) {
            return trimmed.takeIf { it.isNotBlank() && !it.startsWith("<") } to null
        }
        return try {
            val json = JSONObject(trimmed)
            val choices = json.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0)
                val finishReason = first?.optString("finish_reason")?.ifBlank { null }
                val message = first?.optJSONObject("message")
                val content = message?.optString("content")?.takeIf { it.isNotBlank() }
                    ?: first?.optString("text")?.takeIf { it.isNotBlank() }
                if (!content.isNullOrBlank()) return content to finishReason
            }
            val fallback = json.optString("response").takeIf { it.isNotBlank() }
                ?: json.optString("output").takeIf { it.isNotBlank() }
            fallback to null
        } catch (_: Exception) {
            null to null
        }
    }

    private fun tryPollinationsPlain(
        prompt: String,
        model: String,
        mode: AiChatMode,
        hasWebContext: Boolean = false
    ): SlotAttempt {
        return try {
            val encodedPrompt = URLEncoder.encode(prompt.take(1800), "UTF-8").replace("+", "%20")
            val encodedSystem = URLEncoder.encode(buildSystemPrompt(mode, prompt, hasWebContext), "UTF-8").replace("+", "%20")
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
