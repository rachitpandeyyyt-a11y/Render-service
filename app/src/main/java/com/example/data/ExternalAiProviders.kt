package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class AiProviderType {
    AI_API_HUB,
    GEMINI,
    OPENAI_COMPATIBLE
}

data class ExternalAiProvider(
    val id: String,
    val name: String,
    val type: AiProviderType,
    val baseUrl: String,
    val apiKey: String = "",
    val model: String,
    val isBuiltIn: Boolean = false,
    val freeKeyUrl: String = ""
) {
    val isReady: Boolean
        get() = when (type) {
            AiProviderType.AI_API_HUB -> true
            AiProviderType.GEMINI, AiProviderType.OPENAI_COMPATIBLE -> apiKey.isNotBlank()
        }
}

data class ExternalProvidersState(
    val providers: List<ExternalAiProvider> = ExternalAiProvidersStore.defaultProviders(),
    val activeProviderId: String = ExternalAiProvidersStore.ID_AI_API_HUB
) {
    val activeProvider: ExternalAiProvider
        get() = providers.firstOrNull { it.id == activeProviderId }
            ?: providers.firstOrNull()
            ?: ExternalAiProvidersStore.defaultAiApiHub()
}

class ExternalAiProvidersStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 20, readSec = 55, writeSec = 20)
    }

    fun load(): ExternalProvidersState {
        val raw = prefs.getString(KEY_PROVIDERS_JSON, null)
        val savedActive = prefs.getString(KEY_ACTIVE_ID, ID_AI_API_HUB) ?: ID_AI_API_HUB

        val parsed = if (raw.isNullOrBlank()) {
            mutableListOf()
        } else {
            runCatching {
                val arr = JSONArray(raw)
                val list = mutableListOf<ExternalAiProvider>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val typeName = obj.optString("type", AiProviderType.OPENAI_COMPATIBLE.name)
                    val type = runCatching { AiProviderType.valueOf(typeName) }
                        .getOrDefault(AiProviderType.OPENAI_COMPATIBLE)
                    val id = obj.optString("id").trim()
                    if (id.isEmpty()) continue
                    list.add(
                        ExternalAiProvider(
                            id = id,
                            name = obj.optString("name", "Custom AI").ifBlank { "Custom AI" },
                            type = type,
                            baseUrl = obj.optString("baseUrl"),
                            apiKey = obj.optString("apiKey"),
                            model = obj.optString("model"),
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                            freeKeyUrl = obj.optString("freeKeyUrl")
                        )
                    )
                }
                list
            }.getOrDefault(mutableListOf())
        }

        // Always keep built-in Anaya AI Cloud (pre-configured) and Google Gemini at the top
        val merged = mutableListOf<ExternalAiProvider>()
        merged.add(defaultAiApiHub())

        val existingGemini = parsed.firstOrNull { it.id == ID_GEMINI }
        val normalizedGeminiModel = normalizeGeminiModel(existingGemini?.model)
        val migratedGemini = normalizedGeminiModel != existingGemini?.model?.trim().orEmpty()
        merged.add(
            defaultGemini().copy(
                apiKey = existingGemini?.apiKey.orEmpty(),
                model = normalizedGeminiModel
            )
        )

        parsed.filter { it.id != ID_AI_API_HUB && it.id != ID_GEMINI }
            .forEach { merged.add(it) }

        val validActive = if (merged.any { it.id == savedActive }) savedActive else ID_AI_API_HUB
        val state = ExternalProvidersState(providers = merged, activeProviderId = validActive)
        if (migratedGemini && !raw.isNullOrBlank()) {
            save(state)
        }
        return state
    }

    fun save(state: ExternalProvidersState) {
        val arr = JSONArray()
        state.providers.forEach { p ->
            val safeModel = if (p.id == ID_GEMINI) normalizeGeminiModel(p.model) else p.model
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("type", p.type.name)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", p.apiKey)
                    .put("model", safeModel)
                    .put("isBuiltIn", p.isBuiltIn)
                    .put("freeKeyUrl", p.freeKeyUrl)
            )
        }
        prefs.edit()
            .putString(KEY_PROVIDERS_JSON, arr.toString())
            .putString(KEY_ACTIVE_ID, state.activeProviderId)
            .apply()
    }

    private fun updateSavedGeminiModel(workingModel: String) {
        val current = load()
        val existing = current.providers.firstOrNull { it.id == ID_GEMINI } ?: return
        if (existing.model == workingModel) return
        val updated = current.copy(
            providers = current.providers.map { p ->
                if (p.id == ID_GEMINI) p.copy(model = workingModel) else p
            }
        )
        save(updated)
    }

    suspend fun fetchLiveGeminiModels(apiKey: String): Result<List<String>> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Enter your Google Gemini API key first."))
        }
        runCatching {
            val url = "https://generativelanguage.googleapis.com/v1beta/models?key=${java.net.URLEncoder.encode(key, "UTF-8")}&pageSize=100"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        errMsg.ifBlank { "Could not fetch Gemini models (HTTP ${res.code})" }
                    )
                }
                val modelsArr = JSONObject(raw).optJSONArray("models") ?: JSONArray()
                val discovered = parseLiveGeminiModels(modelsArr)
                if (discovered.isEmpty()) GEMINI_MODELS else discovered
            }
        }
    }

    suspend fun sendMessage(
        provider: ExternalAiProvider,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> = withContext(Dispatchers.IO) {
        when (provider.type) {
            AiProviderType.AI_API_HUB -> Result.failure(IllegalStateException("Use built-in Anaya AI Cloud handler"))
            AiProviderType.GEMINI -> sendGeminiDirect(provider, userText, history)
            AiProviderType.OPENAI_COMPATIBLE -> sendOpenAiCompatibleDirect(provider, userText, history)
        }
    }

    private suspend fun sendGeminiDirect(
        provider: ExternalAiProvider,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val key = provider.apiKey.trim()
        if (key.isEmpty()) {
            return Result.failure(IllegalStateException("Add your free Google Gemini API key first in AI Providers."))
        }

        val primaryModel = normalizeGeminiModel(provider.model)
        val initialResult = callGeminiSingleModel(key, primaryModel, userText, history)
        if (initialResult.isSuccess) return initialResult

        val initialErr = initialResult.exceptionOrNull()?.message.orEmpty()
        if (!isModelUnavailableError(initialErr)) {
            return initialResult
        }

        // Auto-discover working active models for this API key and fall back seamlessly
        val liveModels = fetchLiveGeminiModels(key).getOrDefault(emptyList())
        val fallbackCandidates = (liveModels + GEMINI_MODELS)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !isRetiredGeminiModel(it) && it != primaryModel }
            .distinct()
            .take(5)

        var lastFailure = initialResult
        for (candidate in fallbackCandidates) {
            val attempt = callGeminiSingleModel(key, candidate, userText, history)
            if (attempt.isSuccess) {
                updateSavedGeminiModel(candidate)
                return attempt
            }
            val msg = attempt.exceptionOrNull()?.message.orEmpty()
            lastFailure = attempt
            if (!isModelUnavailableError(msg)) {
                return attempt
            }
        }
        return lastFailure
    }

    private fun callGeminiSingleModel(
        key: String,
        model: String,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val encodedKey = java.net.URLEncoder.encode(key, "UTF-8")
        val encodedModel = model.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=$encodedKey"

        return runCatching {
            val contents = buildGeminiContentsJson(history, userText)
            val payload = JSONObject()
                .put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", ANAYA_SYSTEM_PROMPT))
                    )
                )
                .put("contents", contents)
                .put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.7)
                        .put("maxOutputTokens", 2048)
                )

            val req = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        errMsg.ifBlank { "Gemini ($encodedModel) request failed (HTTP ${res.code})" }
                    )
                }
                val json = JSONObject(raw)
                val reply = extractGeminiReplyText(json)
                if (reply.isEmpty()) {
                    val blockReason = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
                    val finishReason = json.optJSONArray("candidates")?.optJSONObject(0)?.optString("finishReason").orEmpty()
                    val reason = blockReason.ifBlank { finishReason }
                    if (reason.isNotBlank() && !reason.equals("STOP", ignoreCase = true)) {
                        throw IllegalStateException("Gemini could not complete this request ($reason).")
                    }
                    throw IllegalStateException("Gemini returned an empty response.")
                }
                reply
            }
        }
    }

    private fun sendOpenAiCompatibleDirect(
        provider: ExternalAiProvider,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val key = provider.apiKey.trim()
        val rawBase = provider.baseUrl.trim().trimEnd('/')
        if (rawBase.isEmpty()) {
            return Result.failure(IllegalStateException("Provider Base URL is missing."))
        }
        val endpoint = when {
            rawBase.endsWith("/chat/completions") -> rawBase
            rawBase.endsWith("/v1") -> "$rawBase/chat/completions"
            else -> "$rawBase/v1/chat/completions"
        }
        val model = provider.model.trim().ifBlank { "gpt-4o-mini" }

        return runCatching {
            val messages = JSONArray()
            messages.put(JSONObject().put("role", "system").put("content", ANAYA_SYSTEM_PROMPT))
            history.takeLast(12).forEach { (role, text) ->
                if (text.isBlank()) return@forEach
                messages.put(
                    JSONObject()
                        .put("role", if (role == "assistant") "assistant" else "user")
                        .put("content", text)
                )
            }
            messages.put(JSONObject().put("role", "user").put("content", userText))

            val payload = JSONObject()
                .put("model", model)
                .put("messages", messages)
                .put("temperature", 0.75)

            val builder = Request.Builder()
                .url(endpoint)
                .header("Content-Type", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
            if (key.isNotEmpty()) {
                builder.header("Authorization", "Bearer $key")
            }

            client.newCall(builder.build()).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull().orEmpty()
                    throw IllegalStateException(
                        errMsg.ifBlank { "${provider.name} failed (HTTP ${res.code})" }
                    )
                }
                val json = JSONObject(raw)
                val reply = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.trim()
                    .orEmpty()
                if (reply.isEmpty()) throw IllegalStateException("${provider.name} returned an empty response.")
                reply
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "anaya_external_providers"
        private const val KEY_PROVIDERS_JSON = "providers_json"
        private const val KEY_ACTIVE_ID = "active_provider_id"

        const val ID_AI_API_HUB = "ai_api_hub"
        const val ID_GEMINI = "google_gemini"
        const val GEMINI_FREE_KEY_URL = "https://aistudio.google.com/apikey"
        const val DEFAULT_GEMINI_MODEL = "gemini-3.6-flash"

        val GEMINI_MODELS = listOf(
            "gemini-3.6-flash",
            "gemini-3.8-flash",
            "gemini-4-carbon",
            "gemini-4-neon",
            "gemini-flash-latest",
            "gemini-pro-latest"
        )

        private val RETIRED_GEMINI_PREFIXES = listOf(
            "gemini-1.",
            "gemini-2.0",
            "gemini-2.5",
            "gemini-3.0",
            "gemini-pro-vision",
            "gemini-ultra"
        )

        private val EXCLUDED_NON_CHAT_TOKENS = listOf(
            "embedding",
            "aqa",
            "imagen",
            "veo",
            "lyria",
            "-tts",
            "-live",
            "robotics",
            "computer-use",
            "bisect",
            "nano-banana"
        )

        fun isRetiredGeminiModel(model: String?): Boolean {
            val clean = model.orEmpty().trim().removePrefix("models/").lowercase()
            if (clean.isEmpty()) return true
            if (clean == "gemini-pro" || clean == "gemini-flash") return true
            if (RETIRED_GEMINI_PREFIXES.any { clean.startsWith(it) }) return true
            if (clean.endsWith("-001") || clean.endsWith("-002") || clean.contains("-exp")) return true
            return false
        }

        fun normalizeGeminiModel(model: String?): String {
            val clean = model.orEmpty().trim().removePrefix("models/")
            return if (clean.isEmpty() || isRetiredGeminiModel(clean)) DEFAULT_GEMINI_MODEL else clean
        }

        fun isModelUnavailableError(message: String): Boolean {
            val lower = message.lowercase()
            return lower.contains("not found") ||
                lower.contains("not supported for generatecontent") ||
                lower.contains("deprecated") ||
                lower.contains("retired") ||
                lower.contains("no longer available") ||
                lower.contains("shut down") ||
                lower.contains("http 404")
        }

        fun parseLiveGeminiModels(modelsArr: JSONArray): List<String> {
            val results = mutableListOf<String>()
            for (i in 0 until modelsArr.length()) {
                val obj = modelsArr.optJSONObject(i) ?: continue
                val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
                var supportsGenerateContent = false
                for (m in 0 until methods.length()) {
                    if (methods.optString(m) == "generateContent") {
                        supportsGenerateContent = true
                        break
                    }
                }
                if (!supportsGenerateContent) continue
                val rawName = obj.optString("name", "").trim().removePrefix("models/")
                val lower = rawName.lowercase()
                if (!lower.startsWith("gemini-")) continue
                if (isRetiredGeminiModel(rawName)) continue
                if (EXCLUDED_NON_CHAT_TOKENS.any { lower.contains(it) }) continue
                results.add(rawName)
            }
            return results.distinct().sortedBy { modelSortRank(it) }
        }

        private fun modelSortRank(model: String): Int {
            val m = model.lowercase()
            return when {
                m == DEFAULT_GEMINI_MODEL -> 0
                m == "gemini-3.8-flash" -> 1
                m.startsWith("gemini-4-") -> 2
                m.startsWith("gemini-3.8-") -> 3
                m.startsWith("gemini-3.6-") -> 4
                m.startsWith("gemini-3.5-") -> 5
                m.startsWith("gemini-3") -> 6
                m == "gemini-flash-latest" -> 7
                m == "gemini-pro-latest" -> 8
                else -> 20
            }
        }

        fun buildGeminiContentsJson(
            history: List<Pair<String, String>>,
            userText: String
        ): JSONArray {
            val mergedTurns = mutableListOf<Pair<String, String>>()
            val allItems = history.takeLast(12) + ("user" to userText)
            for ((rawRole, rawContent) in allItems) {
                val trimmed = rawContent.trim()
                if (trimmed.isEmpty()) continue
                val role = if (rawRole == "assistant" || rawRole == "model") "model" else "user"
                if (mergedTurns.isEmpty() && role == "model") continue
                val last = mergedTurns.lastOrNull()
                if (last != null && last.first == role) {
                    mergedTurns[mergedTurns.lastIndex] = role to "${last.second}\n$trimmed"
                } else {
                    mergedTurns.add(role to trimmed)
                }
            }
            val contents = JSONArray()
            for ((role, text) in mergedTurns) {
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", text)))
                )
            }
            return contents
        }

        fun extractGeminiReplyText(json: JSONObject): String {
            val parts = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: return ""
            val answerBuf = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val t = part.optString("text", "")
                if (t.isNotEmpty()) answerBuf.append(t)
            }
            return answerBuf.toString().trim()
        }

        const val ANAYA_SYSTEM_PROMPT =
            "You are Anaya AI, an intelligent, fast, polite, and capable smart Android voice assistant (like Google Assistant) powered by EKOAHAM Cloud. " +
                "Always reply clearly and respectfully in the user's language (Hindi, Hinglish, or English) — never act romantic or flirtatious. " +
                "If asked who you are, always say 'Main Anaya AI hoon, aapki smart voice aur phone assistant (Powered by EKOAHAM Cloud)' (or 'I am Anaya AI, your smart assistant'). " +
                "Never mention underlying model or company names. " +
                "When the user explicitly asks to control the phone, append ONE action tag at the very end from: " +
                "[[ACTION:HOME]], [[ACTION:BACK]], [[ACTION:RECENTS]], [[ACTION:NOTIFICATIONS]], [[ACTION:QUICK_SETTINGS]], " +
                "[[ACTION:SCREENSHOT]], [[ACTION:LOCK]], [[ACTION:SCROLL_DOWN]], [[ACTION:SCROLL_UP]], " +
                "[[ACTION:FLASHLIGHT_ON]], [[ACTION:FLASHLIGHT_OFF]], [[ACTION:VOLUME_UP]], [[ACTION:VOLUME_DOWN]], " +
                "[[OPEN_APP:<name>]], [[SEARCH_YOUTUBE:<query>]], [[PLAY_YOUTUBE:<query>]], [[SEARCH_GOOGLE:<query>]], [[SEARCH_APP:<app>|<query>]], [[TYPE:<text>]], [[TAP:<visible_text>]], [[SWIPE:left|right]]."

        fun defaultAiApiHub(): ExternalAiProvider = ExternalAiProvider(
            id = ID_AI_API_HUB,
            name = "Anaya AI Cloud (Built-in)",
            type = AiProviderType.AI_API_HUB,
            baseUrl = BuildConfig.CHAT_PROXY_URL.trimEnd('/'),
            apiKey = "preconfigured",
            model = "anaya-hub-auto",
            isBuiltIn = true
        )

        fun defaultGemini(): ExternalAiProvider = ExternalAiProvider(
            id = ID_GEMINI,
            name = "Google Gemini",
            type = AiProviderType.GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            apiKey = "",
            model = DEFAULT_GEMINI_MODEL,
            isBuiltIn = true,
            freeKeyUrl = GEMINI_FREE_KEY_URL
        )

        fun defaultProviders(): List<ExternalAiProvider> = listOf(
            defaultAiApiHub(),
            defaultGemini()
        )
    }
}
