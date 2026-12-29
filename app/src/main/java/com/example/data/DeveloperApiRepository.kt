package com.example.data

import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class DeveloperApiKeyItem(
    val id: String,
    val label: String,
    val keyMasked: String,
    val enabled: Boolean,
    val dailyLimit: Int,
    val monthlyLimit: Int, // 0 = Unlimited
    val usedToday: Int,
    val usedThisMonth: Int,
    val remainingToday: Int,
    val remainingThisMonth: Int,
    val totalRequests: Int,
    val expiresAt: String,
    val expiryDays: Int,
    val isExpired: Boolean,
    val createdAt: String,
    val lastUsedAt: String
)

data class DeveloperApiDashboard(
    val baseUrl: String,
    val chatEndpoint: String,
    val imageEndpoint: String,
    val voiceEndpoint: String,
    val modelsEndpoint: String,
    val defaultModel: String,
    val defaultImageModel: String,
    val defaultVoiceModel: String,
    val availableModels: List<String>,
    val maxKeysPerUser: Int,
    val maxExpiryDays: Int,
    val defaultDailyLimit: Int,
    val defaultMonthlyLimit: Int,
    val todayTotalRequests: Int,
    val monthTotalRequests: Int,
    val offerActive: Boolean,
    val offerLabel: String,
    val offerEndsAt: String,
    val keys: List<DeveloperApiKeyItem>
)

data class CreatedApiKeyResult(
    val rawApiKey: String,
    val baseUrl: String,
    val chatEndpoint: String,
    val imageEndpoint: String,
    val voiceEndpoint: String,
    val defaultModel: String,
    val defaultImageModel: String,
    val defaultVoiceModel: String,
    val warning: String,
    val key: DeveloperApiKeyItem
)

/**
 * Manages Ai Api Hub developer API keys (aah-...), expiry up to 2 years (730 days),
 * monthly limits, today's aggregate request stats, and endpoints for both
 * ai-api-hub (chat) and ai-api-hub-image (image generation).
 */
class DeveloperApiRepository {
    private val baseOrigin = BuildConfig.CHAT_PROXY_URL.trimEnd('/')
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private suspend fun requireIdToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in with Google first.")
        return user.getIdToken(false).await().token
            ?: throw IllegalStateException("Unable to verify your Google session.")
    }

    suspend fun fetchApiKeys(): Result<DeveloperApiDashboard> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val req = Request.Builder()
                .url("$baseOrigin/api/user/api-keys")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .get()
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty()
                        .ifBlank {
                            if (res.code == 404) "Server update in progress. Please try again shortly."
                            else "Failed to load API keys (HTTP ${res.code})."
                        }
                    throw IllegalStateException(err)
                }
                val root = json ?: throw IllegalStateException("Invalid server response.")
                val modelsArr = root.optJSONArray("availableModels")
                val models = buildList {
                    if (modelsArr != null) {
                        for (i in 0 until modelsArr.length()) {
                            val m = modelsArr.optString(i)
                            if (m.isNotBlank()) add(m)
                        }
                    }
                    if (isEmpty()) {
                        add(HubModel.CHAT.id)
                        add(HubModel.IMAGE.id)
                        add(HubModel.VOICE.id)
                    }
                }
                val keysArr = root.optJSONArray("keys")
                val keys = buildList {
                    if (keysArr != null) {
                        for (i in 0 until keysArr.length()) {
                            keysArr.optJSONObject(i)?.let { add(parseKeyItem(it)) }
                        }
                    }
                }
                val fallbackBase = "$baseOrigin/v1"
                val baseUrl = root.optString("baseUrl", fallbackBase).ifBlank { fallbackBase }
                val todaySum = root.optInt("todayTotalRequests", keys.sumOf { it.usedToday })
                val monthSum = root.optInt("monthTotalRequests", keys.sumOf { it.usedThisMonth })
                DeveloperApiDashboard(
                    baseUrl = baseUrl,
                    chatEndpoint = root.optString("chatEndpoint", "$baseUrl/chat/completions").ifBlank { "$baseUrl/chat/completions" },
                    imageEndpoint = root.optString("imageEndpoint", "$baseUrl/images/generations").ifBlank { "$baseUrl/images/generations" },
                    voiceEndpoint = root.optString("voiceEndpoint", "$baseUrl/audio/speech").ifBlank { "$baseUrl/audio/speech" },
                    modelsEndpoint = root.optString("modelsEndpoint", "$baseUrl/models").ifBlank { "$baseUrl/models" },
                    defaultModel = root.optString("defaultModel", HubModel.CHAT.id).ifBlank { HubModel.CHAT.id },
                    defaultImageModel = root.optString("defaultImageModel", HubModel.IMAGE.id).ifBlank { HubModel.IMAGE.id },
                    defaultVoiceModel = root.optString("defaultVoiceModel", HubModel.VOICE.id).ifBlank { HubModel.VOICE.id },
                    availableModels = models,
                    maxKeysPerUser = root.optInt("maxKeysPerUser", 10),
                    maxExpiryDays = root.optInt("maxExpiryDays", 730),
                    defaultDailyLimit = root.optInt("defaultDailyLimit", 1000),
                    defaultMonthlyLimit = root.optInt("defaultMonthlyLimit", 10000),
                    todayTotalRequests = todaySum,
                    monthTotalRequests = monthSum,
                    offerActive = root.optBoolean("offerActive", false),
                    offerLabel = root.optString("offerLabel", "Free Unlimited until Feb 27"),
                    offerEndsAt = root.optString("offerEndsAt", ""),
                    keys = keys
                )
            }
        }
    }

    suspend fun createApiKey(
        label: String,
        expiryDays: Int,
        monthlyLimit: Int
    ): Result<CreatedApiKeyResult> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject()
                .put("label", label.trim().ifEmpty { "AiApiHub Key" }.take(48))
                .put("expiryDays", expiryDays.coerceIn(1, 730))
                .put("monthlyLimit", monthlyLimit.coerceAtLeast(0))
            val req = Request.Builder()
                .url("$baseOrigin/api/user/api-keys")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty()
                        .ifBlank {
                            if (res.code == 404) "Server update in progress. Please try again shortly."
                            else "Failed to create API key (HTTP ${res.code})."
                        }
                    throw IllegalStateException(err)
                }
                val root = json ?: throw IllegalStateException("Invalid server response.")
                val rawKey = root.optString("apiKey", "")
                if (rawKey.isBlank()) throw IllegalStateException("Server did not return an API key.")
                val baseUrl = root.optString("baseUrl", "$baseOrigin/v1").ifBlank { "$baseOrigin/v1" }
                CreatedApiKeyResult(
                    rawApiKey = rawKey,
                    baseUrl = baseUrl,
                    chatEndpoint = root.optString("chatEndpoint", "$baseUrl/chat/completions"),
                    imageEndpoint = root.optString("imageEndpoint", "$baseUrl/images/generations"),
                    voiceEndpoint = root.optString("voiceEndpoint", "$baseUrl/audio/speech"),
                    defaultModel = root.optString("defaultModel", HubModel.CHAT.id),
                    defaultImageModel = root.optString("defaultImageModel", HubModel.IMAGE.id),
                    defaultVoiceModel = root.optString("defaultVoiceModel", HubModel.VOICE.id),
                    warning = root.optString("warning", "Copy this key now. It will not be shown again."),
                    key = parseKeyItem(root.optJSONObject("key") ?: JSONObject())
                )
            }
        }
    }

    suspend fun revokeApiKey(keyId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val req = Request.Builder()
                .url("$baseOrigin/api/user/api-keys/$keyId")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .delete()
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    val err = runCatching { JSONObject(body).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Failed to revoke API key (HTTP ${res.code})."
                    throw IllegalStateException(err)
                }
            }
        }
    }

    private fun parseKeyItem(obj: JSONObject): DeveloperApiKeyItem {
        return DeveloperApiKeyItem(
            id = obj.optString("id", ""),
            label = obj.optString("label", "API Key").ifBlank { "API Key" },
            keyMasked = obj.optString("keyMasked", "aah-..."),
            enabled = obj.optBoolean("enabled", true),
            dailyLimit = obj.optInt("dailyLimit", 1000),
            monthlyLimit = obj.optInt("monthlyLimit", 10000),
            usedToday = obj.optInt("usedToday", 0),
            usedThisMonth = obj.optInt("usedThisMonth", 0),
            remainingToday = obj.optInt("remainingToday", 1000),
            remainingThisMonth = obj.optInt("remainingThisMonth", 10000),
            totalRequests = obj.optInt("totalRequests", 0),
            expiresAt = obj.optString("expiresAt", ""),
            expiryDays = obj.optInt("expiryDays", 365),
            isExpired = obj.optBoolean("isExpired", false),
            createdAt = obj.optString("createdAt", ""),
            lastUsedAt = obj.optString("lastUsedAt", "")
        )
    }
}
