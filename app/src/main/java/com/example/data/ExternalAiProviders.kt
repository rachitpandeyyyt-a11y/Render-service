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

        // Always keep built-in Ai Api Hub (pre-configured) and Google Gemini at the top
        val merged = mutableListOf<ExternalAiProvider>()
        merged.add(defaultAiApiHub())

        val existingGemini = parsed.firstOrNull { it.id == ID_GEMINI }
        merged.add(
            defaultGemini().copy(
                apiKey = existingGemini?.apiKey.orEmpty(),
                model = existingGemini?.model?.takeIf { it.isNotBlank() } ?: "gemini-2.5-flash"
            )
        )

        parsed.filter { it.id != ID_AI_API_HUB && it.id != ID_GEMINI }
            .forEach { merged.add(it) }

        val validActive = if (merged.any { it.id == savedActive }) savedActive else ID_AI_API_HUB
        return ExternalProvidersState(providers = merged, activeProviderId = validActive)
    }

    fun save(state: ExternalProvidersState) {
        val arr = JSONArray()
        state.providers.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("type", p.type.name)
                    .put("baseUrl", p.baseUrl)
                    .put("apiKey", p.apiKey)
                    .put("model", p.model)
                    .put("isBuiltIn", p.isBuiltIn)
                    .put("freeKeyUrl", p.freeKeyUrl)
            )
        }
        prefs.edit()
            .putString(KEY_PROVIDERS_JSON, arr.toString())
            .putString(KEY_ACTIVE_ID, state.activeProviderId)
            .apply()
    }

    suspend fun sendMessage(
        provider: ExternalAiProvider,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> = withContext(Dispatchers.IO) {
        when (provider.type) {
            AiProviderType.AI_API_HUB -> Result.failure(IllegalStateException("Use built-in Ai Api Hub handler"))
            AiProviderType.GEMINI -> sendGeminiDirect(provider, userText, history)
            AiProviderType.OPENAI_COMPATIBLE -> sendOpenAiCompatibleDirect(provider, userText, history)
        }
    }

    private fun sendGeminiDirect(
        provider: ExternalAiProvider,
        userText: String,
        history: List<Pair<String, String>>
    ): Result<String> {
        val key = provider.apiKey.trim()
        if (key.isEmpty()) {
            return Result.failure(IllegalStateException("Add your free Google Gemini API key first in AI Providers."))
        }
        val model = provider.model.trim().ifBlank { "gemini-2.5-flash" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$key"

        return runCatching {
            val contents = JSONArray()
            history.takeLast(12).forEach { (role, text) ->
                if (text.isBlank()) return@forEach
                val geminiRole = if (role == "assistant") "model" else "user"
                contents.put(
                    JSONObject()
                        .put("role", geminiRole)
                        .put("parts", JSONArray().put(JSONObject().put("text", text)))
                )
            }
            contents.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userText)))
            )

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
                        .put("temperature", 0.75)
                        .put("maxOutputTokens", 1400)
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
                        errMsg.ifBlank { "Gemini request failed (HTTP ${res.code})" }
                    )
                }
                val json = JSONObject(raw)
                val reply = json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.let { parts ->
                        buildString {
                            for (i in 0 until parts.length()) {
                                val t = parts.optJSONObject(i)?.optString("text").orEmpty()
                                if (t.isNotEmpty()) append(t)
                            }
                        }
                    }
                    ?.trim()
                    .orEmpty()
                if (reply.isEmpty()) throw IllegalStateException("Gemini returned an empty response.")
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

        val GEMINI_MODELS = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash"
        )

        const val ANAYA_SYSTEM_PROMPT =
            "You are Anaya AI, an intelligent, fast, polite, and capable smart Android voice assistant (like Google Assistant) powered by EKOAHAM Cloud. " +
                "Always reply clearly and respectfully in the user's language (Hindi, Hinglish, or English) — never act romantic or flirtatious. " +
                "If asked who you are, always say 'Main Anaya AI hoon, aapki smart voice aur phone assistant (Powered by EKOAHAM Cloud)' (or 'I am Anaya AI, your smart assistant'). " +
                "Never mention underlying model or company names. " +
                "When the user explicitly asks to control the phone, append ONE action tag at the very end from: " +
                "[[ACTION:HOME]], [[ACTION:BACK]], [[ACTION:RECENTS]], [[ACTION:NOTIFICATIONS]], [[ACTION:QUICK_SETTINGS]], " +
                "[[ACTION:SCREENSHOT]], [[ACTION:LOCK]], [[ACTION:SCROLL_DOWN]], [[ACTION:SCROLL_UP]], " +
                "[[ACTION:FLASHLIGHT_ON]], [[ACTION:FLASHLIGHT_OFF]], [[ACTION:VOLUME_UP]], [[ACTION:VOLUME_DOWN]], " +
                "[[ACTION:OPEN_APP:<name>]], [[ACTION:TAP:<visible_text>]]."

        fun defaultAiApiHub(): ExternalAiProvider = ExternalAiProvider(
            id = ID_AI_API_HUB,
            name = "Ai Api Hub (Built-in)",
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
            model = "gemini-2.5-flash",
            isBuiltIn = true,
            freeKeyUrl = GEMINI_FREE_KEY_URL
        )

        fun defaultProviders(): List<ExternalAiProvider> = listOf(
            defaultAiApiHub(),
            defaultGemini()
        )
    }
}
