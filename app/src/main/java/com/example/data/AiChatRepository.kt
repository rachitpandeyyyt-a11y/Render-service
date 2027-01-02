package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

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
        depth: AiResponseDepth = AiResponseDepth.MEDIUM,
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String) -> Unit = {}
    ): ChatResult

    suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode = AiChatMode.GENERAL,
        depth: AiResponseDepth = AiResponseDepth.MEDIUM,
        userId: String = "",
        deviceId: String = "",
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String) -> Unit = {}
    ): ChatResult
}

/**
 * Talks directly to the existing live Render backend (https://render-service-dzbh.onrender.com)
 * with zero server redeploy required, scrubbing legacy branding client-side to Nova AI.
 */
class KeylessMultiProviderChatRepository(
    @Suppress("unused") private val appContext: Context? = null
) : AiChatRepository {
    override val maxPromptChars: Int = 4000

    private val proxyBaseUrl: String
        get() = BuildConfig.CHAT_PROXY_URL.trim().trimEnd('/')
            .removeSuffix("/api/chat")
            .removeSuffix("/chat")
            .removeSuffix("/admin")
            .trimEnd('/')

    private val proxyChatUrl get() = "$proxyBaseUrl/api/chat"
    private val proxyChatStreamUrl get() = "$proxyBaseUrl/api/chat/stream"
    private val proxyChatStatusUrl get() = "$proxyBaseUrl/api/chat/status"
    private val proxyConfigUrl get() = "$proxyBaseUrl/api/config"
    private val proxyPingUrl get() = "$proxyBaseUrl/ping"
    private val proxyReportUrl get() = "$proxyBaseUrl/api/report"
    private val proxyNotificationsUrl get() = "$proxyBaseUrl/api/notifications"
    private val proxyBindDeviceUrl get() = "$proxyBaseUrl/api/auth/bind-device"

    override val usesServerProxy: Boolean
        get() = proxyBaseUrl.startsWith("https://")

    private val tag = "AiApiHubChat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val busyErrorMessage = "Anaya AI is busy right now. Please try again in a moment."

    @Volatile
    private var serverStreamSupported: Boolean? = null

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 15, readSec = 90, writeSec = 15)
    }

    private val proxyClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 20, readSec = 180, writeSec = 20)
    }

    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()

    private data class EndpointSlot(
        val id: String,
        val url: String,
        val model: String? = null
    )

    private val openAiSlots = listOf(
        EndpointSlot("s1", "https://api.kilo.ai/api/openrouter/chat/completions", "kilo-auto/free"),
        EndpointSlot("s2", "https://api.kilo.ai/api/gateway/chat/completions", "kilo-auto/free"),
        EndpointSlot("s3", "https://api.kilo.ai/api/openrouter/chat/completions", "upstage/solar-mini-4-5-free"),
        EndpointSlot("s4", "https://api.kilo.ai/api/openrouter/chat/completions", "openrouter/free"),
        EndpointSlot("s5", "https://text.pollinations.ai/openai", "openai-fast"),
        EndpointSlot("s6", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "gemma-4-26b-a4b")
    )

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
                val json = JSONObject(response.body?.string().orEmpty())
                val limit = json.optInt("dailyLimit", 500).coerceIn(1, 100000)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val maintenance = json.optBoolean("maintenanceMode", false)
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    AiChatHelpers.enforceNovaIdentity(json.optString("announcementText", "").trim())
                } else ""
                val enforceOne = json.optBoolean("enforceOneAccountPerDevice", true)
                val latestNotifId = json.optString("latestNotificationId", "").trim()
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteChatConfig(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    maintenanceMode = maintenance,
                    announcementText = announcement,
                    enforceOneAccountPerDevice = enforceOne,
                    latestNotificationId = latestNotifId,
                    serverEpochMs = serverEpoch,
                    offerActive = json.optBoolean("offerActive", false),
                    offerLabel = json.optString("offerLabel", "Free Unlimited until Feb 27"),
                    offerEndsAt = json.optString("offerEndsAt", "2027-02-27T23:59:59.000Z"),
                    telegramGroupUrl = json.optString("telegramGroupUrl", "https://t.me/+nD1tEjd_cio1NTI1"),
                    telegramChannelUrl = json.optString("telegramChannelUrl", "https://t.me/AIAPIHUB_Official"),
                    telegramGroupBonus = json.optInt("telegramGroupBonus", 150),
                    telegramChannelBonus = json.optInt("telegramChannelBonus", 150),
                    inviteBonusTokens = json.optInt("inviteBonusTokens", 500)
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
                val json = JSONObject(response.body?.string().orEmpty())
                val arr = json.optJSONArray("notifications")
                val list = mutableListOf<RemoteNotification>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        val title = AiChatHelpers.enforceNovaIdentity(obj.optString("title", "").trim())
                        val message = AiChatHelpers.enforceNovaIdentity(obj.optString("message", "").trim())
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
                    AiChatHelpers.enforceNovaIdentity(json.optString("announcementText", "").trim())
                } else ""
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
            if (deviceId.isNotBlank()) reqBuilder.header("X-Device-Id", deviceId)
            proxyClient.newCall(reqBuilder.get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val json = JSONObject(response.body?.string().orEmpty())
                val limit = json.optInt("dailyLimit", 500).coerceIn(1, 100000)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val used = json.optInt("usedToday", 0).coerceAtLeast(0)
                val tokenBalance = json.optInt("tokenBalance", 0).coerceAtLeast(0)
                val unlimited = json.optBoolean("unlimited", false) || json.optBoolean("offerActive", false)
                val remaining = json.optInt("remainingToday", (limit - used).coerceAtLeast(0) + tokenBalance).coerceAtLeast(0)
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dateKey = PreferencesRepository.utcDateKeyFor(serverEpoch ?: System.currentTimeMillis())
                ChatStatusResult(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    usedToday = used,
                    remainingToday = remaining,
                    dateKey = dateKey,
                    serverEpochMs = serverEpoch,
                    unlimited = unlimited,
                    tokenBalance = tokenBalance,
                    offerActive = json.optBoolean("offerActive", false),
                    offerLabel = json.optString("offerLabel", "Free Unlimited until Feb 27"),
                    offerEndsAt = json.optString("offerEndsAt", "")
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
                val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                if (response.isSuccessful) return@withContext DeviceBindResult.Allowed
                val code = json.optString("code", "")
                if (response.code == 403 && code == "DEVICE_LOCKED") {
                    return@withContext DeviceBindResult.Locked(
                        message = json.optString("error").ifBlank {
                            "This device is already linked to another Google account."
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
            proxyClient.newCall(Request.Builder().url(proxyPingUrl).get().build()).execute().close()
        } catch (_: Exception) {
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
            if (deviceId.isNotBlank()) requestBuilder.header("X-Device-Id", deviceId)
            val request = requestBuilder.post(payload.toString().toRequestBody(jsonMediaType)).build()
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
        depth: AiResponseDepth,
        onStatusUpdate: (String) -> Unit,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (partialText: String) -> Unit
    ): ChatResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim().take(maxPromptChars)
        if (cleanPrompt.isEmpty()) {
            return@withContext ChatResult.Error("Please type or say a message.")
        }

        if (isIdentityQuestion(cleanPrompt)) {
            return@withContext ChatResult.Success(
                reply = "Main Anaya AI hoon — aapki smart voice aur Android assistant (Powered by EKOAHAM Cloud). Kuch bhi poochho, image banao, ya seedha phone command do!",
                handledByProxy = usesServerProxy
            )
        }

        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }
        emitProgress(LiveChatProgress(phase = LivePhase.THINKING, statusText = "Thinking..."))

        val effectivePrompt = decoratePromptForMode(cleanPrompt, mode, depth)
        if (usesServerProxy) {
            val proxyResult = callServerBackendWithAutoContinue(
                rawPrompt = cleanPrompt,
                effectivePrompt = effectivePrompt,
                history = history,
                userId = userId,
                deviceId = deviceId,
                mode = mode,
                depth = depth,
                onProgress = emitProgress,
                onPartialReply = onPartialReply
            )
            if (proxyResult is ChatResult.Success && isUpstreamErrorReply(proxyResult.reply)) {
                val fallback = tryKeylessFallback(
                    cleanPrompt = cleanPrompt,
                    effectivePrompt = effectivePrompt,
                    history = history,
                    userId = userId,
                    mode = mode,
                    depth = depth,
                    onProgress = emitProgress,
                    onPartialReply = onPartialReply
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

        tryKeylessFallback(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            depth = depth,
            onProgress = emitProgress,
            onPartialReply = onPartialReply
        )
    }

    override suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        userId: String,
        deviceId: String,
        onStatusUpdate: (String) -> Unit,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (partialText: String) -> Unit
    ): ChatResult = withContext(Dispatchers.IO) {
        val effectiveMode = if (mode == AiChatMode.CODER || AiChatHelpers.hasUnclosedCodeFence(partialReply)) {
            AiChatMode.CODER
        } else mode
        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }
        var combined = partialReply
        var latestEpoch: Long? = null
        var dailyLimit: Int? = null
        var usedToday: Int? = null
        var handledByProxy = usesServerProxy
        var stillTruncated = true
        var attempts = 0
        var lastError: ChatResult.Error? = null

        while (stillTruncated && attempts < 3) {
            attempts++
            emitProgress(LiveChatProgress(LivePhase.WRITING, "Continuing response (part ${attempts + 1})..."))
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val expandedHistory = history.dropLastWhile { !it.isUser && it.text == partialReply } + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val hasQuota = dailyLimit == null || usedToday == null || usedToday < dailyLimit
            val turn = if (usesServerProxy && hasQuota) {
                callServerBackendSingle(
                    rawPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    deviceId = deviceId,
                    mode = effectiveMode,
                    depth = AiResponseDepth.MEDIUM,
                    isContinuation = true,
                    onProgress = emitProgress,
                    onPartialReply = { deltaSoFar ->
                        onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar))
                    }
                )
            } else {
                tryKeylessSingleTurn(
                    cleanPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    userId = userId,
                    mode = effectiveMode,
                    depth = AiResponseDepth.MEDIUM,
                    isContinuation = true,
                    onProgress = emitProgress,
                    onPartialReply = { deltaSoFar ->
                        onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar))
                    }
                )
            }
            when (turn) {
                is ChatResult.Success -> {
                    latestEpoch = turn.serverEpochMs ?: latestEpoch
                    dailyLimit = turn.dailyLimit ?: dailyLimit
                    usedToday = turn.usedToday ?: usedToday
                    handledByProxy = handledByProxy || turn.handledByProxy
                    val stitched = AiChatHelpers.stitchContinuation(combined, turn.reply)
                    if (stitched.length <= combined.length + 10) {
                        stillTruncated = false
                        break
                    }
                    combined = stitched
                    onPartialReply(combined)
                    stillTruncated = turn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
                }
                is ChatResult.Error -> {
                    lastError = turn
                    break
                }
            }
        }
        if (combined == partialReply && lastError != null) return@withContext lastError
        ChatResult.Success(
            reply = combined,
            serverEpochMs = latestEpoch,
            handledByProxy = handledByProxy,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined)
        )
    }

    private fun decoratePromptForMode(
        cleanPrompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth
    ): String {
        val base = cleanPrompt.take(maxPromptChars)
        val rule = when {
            mode == AiChatMode.CODER ->
                "\n\n[Persona: You are Anaya AI, an intelligent, helpful assistant (like Google Assistant). Deliver complete, runnable code in fenced blocks with zero placeholders. Never mention external providers.]"
            depth == AiResponseDepth.LOW ->
                "\n\n[Persona: You are Anaya AI, a smart, polite, crisp Android voice assistant (like Google Assistant). Reply concisely and clearly in the user's language (Hinglish/Hindi/English), never romantic. For phone/app control, append tag(s): [[OPEN_APP:name]], [[SEARCH_YOUTUBE:query]], [[PLAY_YOUTUBE:query]], [[SEARCH_GOOGLE:query]], [[SEARCH_APP:app|query]], [[TYPE:text]], [[TAP:text]], [[SWIPE:left|right]], [[TORCH:on|off]], or [[ACTION:home|back|screenshot|notifications|recents|quick_settings|lock|scroll_down|scroll_up]].]"
            else ->
                "\n\n[Persona: You are Anaya AI, a smart, respectful Google Assistant-style Android assistant powered by EKOAHAM Cloud. Match the user's language (Hinglish/Hindi/English) clearly and helpfully without romantic tone, with accurate Markdown for facts/coding. Never mention external AI providers. For phone/app control, append tag(s): [[OPEN_APP:name]], [[SEARCH_YOUTUBE:query]], [[PLAY_YOUTUBE:query]], [[SEARCH_GOOGLE:query]], [[SEARCH_APP:app|query]], [[TYPE:text]], [[TAP:text]], [[SWIPE:left|right]], [[TORCH:on|off]], or [[ACTION:home|back|screenshot|notifications|recents|quick_settings|lock|scroll_down|scroll_up]].]"
        }
        return if (base.length + rule.length <= maxPromptChars && base.length >= 2) base + rule else base
    }

    private suspend fun callServerBackendWithAutoContinue(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (String) -> Unit
    ): ChatResult {
        val first = callServerBackendSingle(
            rawPrompt = rawPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            deviceId = deviceId,
            mode = mode,
            depth = depth,
            onProgress = onProgress,
            onPartialReply = onPartialReply
        )
        if (first !is ChatResult.Success) return first

        var combined = first.reply
        var serverEpoch = first.serverEpochMs
        var dailyLimit = first.dailyLimit
        var usedToday = first.usedToday
        val tokensCharged = first.tokensCharged
        var needsContinue = first.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val continueMode = if (mode == AiChatMode.CODER || AiChatHelpers.hasUnclosedCodeFence(combined)) AiChatMode.CODER else mode
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(continueMode, depth, combined)

        var attempts = 0
        while (needsContinue && attempts < maxContinues) {
            attempts++
            onProgress(LiveChatProgress(LivePhase.WRITING, "Continuing response (part ${attempts + 1})..."))
            val expandedHistory = history + ChatMessage(System.currentTimeMillis() + attempts, combined, isUser = false)
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val hasQuota = dailyLimit == null || usedToday == null || usedToday <= dailyLimit + 20
            val next = if (hasQuota) {
                callServerBackendSingle(
                    rawPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    deviceId = deviceId,
                    mode = continueMode,
                    depth = depth,
                    isContinuation = true,
                    isAutoContinue = true,
                    onProgress = onProgress,
                    onPartialReply = { deltaSoFar ->
                        onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar))
                    }
                )
            } else {
                tryKeylessSingleTurn(
                    cleanPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    userId = userId,
                    mode = continueMode,
                    depth = depth,
                    isContinuation = true,
                    onProgress = onProgress,
                    onPartialReply = { deltaSoFar ->
                        onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar))
                    }
                )
            }
            if (next !is ChatResult.Success || next.reply.isBlank()) {
                return first.copy(
                    reply = combined,
                    serverEpochMs = serverEpoch,
                    dailyLimit = dailyLimit,
                    usedToday = usedToday,
                    wasTruncated = true
                )
            }
            serverEpoch = next.serverEpochMs ?: serverEpoch
            dailyLimit = next.dailyLimit ?: dailyLimit
            usedToday = next.usedToday ?: usedToday
            val stitched = AiChatHelpers.stitchContinuation(combined, next.reply)
            if (stitched.length <= combined.length + 6) break
            combined = stitched
            onPartialReply(combined)
            needsContinue = next.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        }

        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverEpoch,
            handledByProxy = true,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            tokensCharged = tokensCharged,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined)
        )
    }

    private suspend fun callServerBackendSingle(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean = false,
        isAutoContinue: Boolean = false,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String) -> Unit = {}
    ): ChatResult {
        return try {
            val user = Firebase.auth.currentUser
                ?: return ChatResult.Error("Please sign in with Google to continue.", handledByProxy = true)
            val idToken = user.getIdToken(false).await().token
                ?: return ChatResult.Error(busyErrorMessage, handledByProxy = true)

            val (trimmedHistory, historyCharCap) = resolveHistorySliceAndCap(rawPrompt, history, mode, depth, isContinuation)
            val historyArr = JSONArray()
            trimmedHistory.forEach { msg ->
                val clipped = if (msg.text.length > historyCharCap) msg.text.takeLast(historyCharCap) else msg.text
                historyArr.put(
                    JSONObject().apply {
                        put("text", clipped)
                        put("isUser", msg.isUser)
                    }
                )
            }
            val tokenBudget = AiChatHelpers.resolveTokenBudgetFor(rawPrompt, mode, depth, isContinuation)
            val payload = JSONObject().apply {
                put("prompt", effectivePrompt)
                put("history", historyArr)
                put("mode", mode.id)
                put("depth", depth.id)
                put("maxTokens", tokenBudget)
                put(
                    "simpleShort",
                    !isContinuation &&
                        mode == AiChatMode.GENERAL &&
                        (depth == AiResponseDepth.LOW || AiChatHelpers.isSimpleShortPrompt(rawPrompt, mode)) &&
                        !AiChatHelpers.isCodingRequest(rawPrompt)
                )
                if (isContinuation) put("isContinuation", true)
                if (isAutoContinue) put("isAutoContinue", true)
            }
            val bodyStr = payload.toString()

            if (serverStreamSupported != false) {
                val streamOutcome = tryServerStreamEndpoint(
                    idToken = idToken,
                    deviceId = deviceId,
                    bodyStr = bodyStr,
                    rawPrompt = rawPrompt,
                    onProgress = onProgress,
                    onPartialReply = onPartialReply
                )
                if (streamOutcome != null) return streamOutcome
            }

            val requestBuilder = Request.Builder()
                .url(proxyChatUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) requestBuilder.header("X-Device-Id", deviceId)

            proxyClient.newCall(requestBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build()).execute().use { response ->
                val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 }
                val usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }
                val finishReason = json.optString("finishReason", "").ifBlank { null }
                val serverTruncated = json.optBoolean("truncated", false)

                if (response.isSuccessful) {
                    val reply = json.optString("reply").trim()
                    if (reply.isNotBlank()) {
                        val safeReply = AiChatHelpers.enforceNovaIdentity(reply, rawPrompt)
                        val tokensChargedVal = json.optInt("tokensCharged", -1).takeIf { it >= 0 }
                        return ChatResult.Success(
                            reply = safeReply,
                            serverEpochMs = serverEpoch,
                            handledByProxy = true,
                            dailyLimit = dailyLimit,
                            usedToday = usedToday,
                            tokensCharged = tokensChargedVal,
                            wasTruncated = AiChatHelpers.looksIncompleteReply(safeReply, finishReason, serverTruncated)
                        )
                    }
                }
                mapProxyErrorResponse(response.code, json, serverEpoch, dailyLimit, usedToday)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "Backend request failed: ${e.javaClass.simpleName}")
            ChatResult.Error(message = busyErrorMessage, handledByProxy = true)
        }
    }

    private suspend fun tryServerStreamEndpoint(
        idToken: String,
        deviceId: String,
        bodyStr: String,
        rawPrompt: String,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (String) -> Unit
    ): ChatResult? {
        val requestBuilder = Request.Builder()
            .url(proxyChatStreamUrl)
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $idToken")
        if (deviceId.isNotBlank()) requestBuilder.header("X-Device-Id", deviceId)

        val call = proxyClient.newCall(requestBuilder.post(bodyStr.toRequestBody(jsonMediaType)).build())
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        return try {
            call.execute().use { response ->
                val serverEpochHeader = response.headers.getDate("Date")?.time
                if (response.code == 404 || response.code == 405 || response.code == 501) {
                    serverStreamSupported = false
                    return null
                }
                serverStreamSupported = true
                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                if (!response.isSuccessful) {
                    val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrDefault(JSONObject())
                    return mapProxyErrorResponse(
                        code = response.code,
                        json = json,
                        serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader,
                        dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 },
                        usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }
                    )
                }

                if (!contentType.contains("text/event-stream")) {
                    val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull() ?: return null
                    val reply = json.optString("reply").trim()
                    if (reply.isBlank()) return null
                    val safeReply = AiChatHelpers.enforceNovaIdentity(reply, rawPrompt)
                    return ChatResult.Success(
                        reply = safeReply,
                        serverEpochMs = json.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader,
                        handledByProxy = true,
                        dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 },
                        usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 },
                        tokensCharged = json.optInt("tokensCharged", -1).takeIf { it >= 0 },
                        wasTruncated = AiChatHelpers.looksIncompleteReply(
                            safeReply,
                            json.optString("finishReason").ifBlank { null },
                            json.optBoolean("truncated", false)
                        )
                    )
                }

                val bodySource = response.body?.source() ?: return null
                val rawBuffer = StringBuilder()
                val thinkingBuffer = StringBuilder()
                var doneResult: ChatResult? = null
                var lastPartialDispatchMs = 0L
                var currentEvent = "message"
                val dataLines = StringBuilder()

                fun processEvent(evtName: String, dataText: String) {
                    if (dataText.isBlank()) return
                    val obj = runCatching { JSONObject(dataText) }.getOrNull() ?: return
                    when (evtName) {
                        "status" -> {
                            val phase = if (obj.optString("phase") == "writing") LivePhase.WRITING else LivePhase.THINKING
                            val rawStatus = AiChatHelpers.enforceNovaIdentity(obj.optString("text", ""))
                            val cleanStatus = if (rawStatus.contains("template", ignoreCase = true)) "Thinking..." else rawStatus.ifBlank { "Thinking..." }
                            onProgress(LiveChatProgress(phase = phase, statusText = cleanStatus, thinkingPreview = thinkingBuffer.toString().takeLast(120)))
                        }
                        "thinking" -> {
                            val delta = obj.optString("text", "")
                            if (delta.isNotEmpty() && thinkingBuffer.length < 300) thinkingBuffer.append(delta)
                            onProgress(LiveChatProgress(LivePhase.THINKING, "Thinking...", thinkingBuffer.toString().trim().takeLast(120)))
                        }
                        "delta" -> {
                            val delta = obj.optString("text", "")
                            if (delta.isNotEmpty()) {
                                rawBuffer.append(delta)
                                val (visible, thought) = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString())
                                if (thought.isNotEmpty()) {
                                    onProgress(LiveChatProgress(LivePhase.THINKING, "Thinking...", thought.takeLast(120)))
                                }
                                if (visible.isNotBlank()) {
                                    onProgress(LiveChatProgress(LivePhase.WRITING, "Writing..."))
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastPartialDispatchMs >= 32L || delta.contains('\n')) {
                                        lastPartialDispatchMs = nowMs
                                        onPartialReply(AiChatHelpers.enforceNovaIdentity(visible, rawPrompt))
                                    }
                                }
                            }
                        }
                        "done" -> {
                            val finalRaw = obj.optString("reply").trim().ifBlank {
                                AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                            }
                            if (finalRaw.isNotBlank()) {
                                val safeReply = AiChatHelpers.enforceNovaIdentity(finalRaw, rawPrompt)
                                onPartialReply(safeReply)
                                doneResult = ChatResult.Success(
                                    reply = safeReply,
                                    serverEpochMs = obj.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader,
                                    handledByProxy = true,
                                    dailyLimit = obj.optInt("dailyLimit", -1).takeIf { it > 0 },
                                    usedToday = obj.optInt("usedToday", -1).takeIf { it >= 0 },
                                    tokensCharged = obj.optInt("tokensCharged", -1).takeIf { it >= 0 },
                                    wasTruncated = AiChatHelpers.looksIncompleteReply(
                                        safeReply,
                                        obj.optString("finishReason").ifBlank { null },
                                        obj.optBoolean("truncated", false)
                                    )
                                )
                            }
                        }
                        "error" -> {
                            val codeStr = obj.optString("code", "")
                            doneResult = ChatResult.Error(
                                message = AiChatHelpers.enforceNovaIdentity(obj.optString("error")).ifBlank { busyErrorMessage },
                                serverEpochMs = obj.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader,
                                handledByProxy = true,
                                dailyLimitReached = codeStr == "DAILY_LIMIT",
                                deviceLocked = codeStr == "DEVICE_LOCKED",
                                dailyLimit = obj.optInt("dailyLimit", -1).takeIf { it > 0 },
                                usedToday = obj.optInt("usedToday", -1).takeIf { it >= 0 }
                            )
                        }
                    }
                }

                try {
                    while (!bodySource.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = bodySource.readUtf8Line() ?: break
                        if (line.isEmpty()) {
                            if (dataLines.isNotEmpty()) {
                                processEvent(currentEvent, dataLines.toString())
                                dataLines.clear()
                            }
                            currentEvent = "message"
                            if (doneResult != null) break
                        } else if (line.startsWith("event:")) {
                            currentEvent = line.removePrefix("event:").trim()
                        } else if (line.startsWith("data:")) {
                            if (dataLines.isNotEmpty()) dataLines.append('\n')
                            dataLines.append(line.removePrefix("data:").trimStart())
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (readErr: Exception) {
                    Log.w(tag, "Stream interrupted: ${readErr.javaClass.simpleName}")
                }
                if (doneResult == null && dataLines.isNotEmpty()) processEvent(currentEvent, dataLines.toString())
                if (doneResult != null) return doneResult

                val recovered = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                if (recovered.isNotBlank()) {
                    val safeReply = AiChatHelpers.enforceNovaIdentity(recovered, rawPrompt)
                    onPartialReply(safeReply)
                    return ChatResult.Success(reply = safeReply, serverEpochMs = serverEpochHeader, handledByProxy = true, wasTruncated = true)
                }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(tag, "Stream fallback: ${e.javaClass.simpleName}")
            null
        } finally {
            cancelHandle?.dispose()
        }
    }

    private suspend fun tryKeylessFallback(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (String) -> Unit
    ): ChatResult {
        val firstTurn = tryKeylessSingleTurn(cleanPrompt, effectivePrompt, history, userId, mode, depth, false, onProgress, onPartialReply)
        if (firstTurn !is ChatResult.Success) return firstTurn
        var combined = firstTurn.reply
        var serverTime = firstTurn.serverEpochMs
        var truncated = firstTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(mode, depth, combined)
        var attempts = 0
        while (truncated && attempts < maxContinues) {
            attempts++
            onProgress(LiveChatProgress(LivePhase.WRITING, "Continuing response (part ${attempts + 1})..."))
            val expandedHistory = history + ChatMessage(System.currentTimeMillis() + attempts, combined, isUser = false)
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val nextTurn = tryKeylessSingleTurn(
                cleanPrompt = continuePrompt,
                effectivePrompt = continuePrompt,
                history = expandedHistory,
                userId = userId,
                mode = mode,
                depth = depth,
                isContinuation = true,
                onProgress = onProgress,
                onPartialReply = { deltaSoFar -> onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar)) }
            )
            if (nextTurn !is ChatResult.Success || nextTurn.reply.isBlank()) break
            serverTime = nextTurn.serverEpochMs ?: serverTime
            val stitched = AiChatHelpers.stitchContinuation(combined, nextTurn.reply)
            if (stitched.length <= combined.length + 6) break
            combined = stitched
            onPartialReply(combined)
            truncated = nextTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        }
        return ChatResult.Success(reply = combined, serverEpochMs = serverTime, wasTruncated = AiChatHelpers.looksIncompleteReply(combined))
    }

    private suspend fun tryKeylessSingleTurn(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean = false,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String) -> Unit = {}
    ): ChatResult {
        val messages = buildMessagesJson(effectivePrompt, history, mode, depth, isContinuation)
        val offset = if (userId.isBlank()) 0 else abs(userId.hashCode()) % openAiSlots.size
        val candidates = openAiSlots.drop(offset) + openAiSlots.take(offset)
        val maxOutputTokens = AiChatHelpers.resolveTokenBudgetFor(cleanPrompt, mode, depth, isContinuation)
        var latestEpoch: Long? = null

        for (slot in candidates) {
            val bodyJson = JSONObject().apply {
                if (slot.model != null) put("model", slot.model)
                put("messages", messages)
                put("temperature", if (mode == AiChatMode.CODER) 0.25 else 0.65)
                put("max_tokens", maxOutputTokens)
                put("stream", false)
            }
            val request = Request.Builder()
                .url(slot.url)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()
            val call = client.newCall(request)
            val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
            try {
                call.execute().use { response ->
                    latestEpoch = response.headers.getDate("Date")?.time ?: latestEpoch
                    if (!response.isSuccessful) {
                        cooldownUntilMs[slot.id] = System.currentTimeMillis() + 90_000L
                        return@use
                    }
                    val json = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull() ?: return@use
                    val choice = json.optJSONArray("choices")?.optJSONObject(0)
                    val fr = choice?.optString("finish_reason")?.ifBlank { null }
                    val content = choice?.optJSONObject("message")?.optString("content")?.trim()
                        ?: json.optString("response").trim()
                    if (content.isNotBlank() && !isUpstreamErrorReply(content)) {
                        val safe = AiChatHelpers.enforceNovaIdentity(AiChatHelpers.stripThinkBlocksStreaming(content).first, cleanPrompt)
                        onProgress(LiveChatProgress(LivePhase.WRITING, "Done"))
                        onPartialReply(safe)
                        return ChatResult.Success(reply = safe, serverEpochMs = latestEpoch, wasTruncated = AiChatHelpers.looksIncompleteReply(safe, fr))
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                cooldownUntilMs[slot.id] = System.currentTimeMillis() + 60_000L
            } finally {
                cancelHandle?.dispose()
            }
        }
        return ChatResult.Error(busyErrorMessage, serverEpochMs = latestEpoch)
    }

    private fun resolveHistorySliceAndCap(
        rawPrompt: String,
        history: List<ChatMessage>,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean
    ): Pair<List<ChatMessage>, Int> {
        val isCoding = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(rawPrompt)
        val maxMessages = when {
            isContinuation -> 4
            depth == AiResponseDepth.LOW -> 6
            else -> 8
        }
        val charCap = when {
            isContinuation -> 4000
            isCoding && depth == AiResponseDepth.MEDIUM -> 4000
            isCoding -> 2600
            else -> 1600
        }
        return history.filter { it.text.isNotBlank() && it.id != 1L }.takeLast(maxMessages) to charCap
    }

    private fun buildMessagesJson(
        latestPrompt: String,
        history: List<ChatMessage>,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean
    ): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject().apply {
                put("role", "system")
                put(
                    "content",
                    "You are Anaya AI, an intelligent, polite, helpful Google Assistant-style Android assistant powered by EKOAHAM Cloud. " +
                        "Always reply clearly and respectfully in the user's language (Hindi, Hinglish, or English) — never romantic or flirtatious. " +
                        "Respond concisely using clean Markdown and never mention underlying model names, companies, Buildx, or APK builders. " +
                        mode.instruction
                )
            }
        )
        val (trimmedHistory, charCap) = resolveHistorySliceAndCap(latestPrompt, history, mode, depth, isContinuation)
        trimmedHistory.forEach { msg ->
            arr.put(JSONObject().apply {
                put("role", if (msg.isUser) "user" else "assistant")
                put("content", msg.text.takeLast(charCap))
            })
        }
        val last = trimmedHistory.lastOrNull()
        if (last == null || !last.isUser || last.text != latestPrompt) {
            arr.put(JSONObject().apply {
                put("role", "user")
                put("content", latestPrompt)
            })
        }
        return arr
    }

    private fun mapProxyErrorResponse(
        code: Int,
        json: JSONObject,
        serverEpoch: Long?,
        dailyLimit: Int?,
        usedToday: Int?
    ): ChatResult.Error {
        val errCode = json.optString("code")
        val rawErr = AiChatHelpers.enforceNovaIdentity(json.optString("error"))
        if (code == 429 && errCode == "DAILY_LIMIT") {
            return ChatResult.Error(
                message = rawErr.ifBlank { "Daily token limit reached." },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                dailyLimitReached = true,
                dailyLimit = dailyLimit,
                usedToday = usedToday
            )
        }
        if (code == 403 && errCode == "BANNED") {
            return ChatResult.Error(rawErr.ifBlank { "Your account has been restricted." }, serverEpoch, true)
        }
        if (code == 403 && errCode == "DEVICE_LOCKED") {
            return ChatResult.Error(
                message = rawErr.ifBlank { "This device is already linked to another Google account." },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                deviceLocked = true
            )
        }
        return ChatResult.Error(rawErr.ifBlank { busyErrorMessage }, serverEpoch, true, dailyLimit = dailyLimit, usedToday = usedToday)
    }

    private fun isUpstreamErrorReply(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 260) return false
        return trimmed.contains("bearer api key required", ignoreCase = true) ||
            trimmed.contains("panel refresh", ignoreCase = true)
    }

    private fun isIdentityQuestion(userPrompt: String): Boolean {
        val q = userPrompt.trim().lowercase(Locale.US)
        if (q.isEmpty()) return false
        return Regex(
            """^(who\s+are\s+you|what\s+is\s+your\s+name|which\s+model(\s+are\s+you)?|what\s+model|who\s+made\s+you|who\s+created\s+you|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam(\s+kya\s+hai)?|tumhara\s+naam(\s+kya\s+hai)?|kaun\s+sa\s+model|kon\s+ho)[?.!\s]*$""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(q)
    }
}
