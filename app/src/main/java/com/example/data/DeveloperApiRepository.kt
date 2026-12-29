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
    val usedToday: Int,
    val remainingToday: Int,
    val totalRequests: Int,
    val createdAt: String,
    val lastUsedAt: String
)

data class DeveloperApiDashboard(
    val baseUrl: String,
    val chatEndpoint: String,
    val modelsEndpoint: String,
    val defaultModel: String,
    val availableModels: List<String>,
    val maxKeysPerUser: Int,
    val defaultDailyLimit: Int,
    val keys: List<DeveloperApiKeyItem>
)

data class CreatedApiKeyResult(
    val rawApiKey: String,
    val baseUrl: String,
    val chatEndpoint: String,
    val defaultModel: String,
    val warning: String,
    val key: DeveloperApiKeyItem
)

/**
 * Calls the Render backend's Firebase-authenticated Developer API key endpoints
 * so users can generate OpenAI-compatible API keys and copy their Base URL.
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
                            if (res.code == 404) "Redeploy your updated Render backend to enable user API keys."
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
                        add("nova-1")
                        add("nova-1-fast")
                        add("nova-1-deep")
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
                DeveloperApiDashboard(
                    baseUrl = baseUrl,
                    chatEndpoint = root.optString("chatEndpoint", "$baseUrl/chat/completions").ifBlank { "$baseUrl/chat/completions" },
                    modelsEndpoint = root.optString("modelsEndpoint", "$baseUrl/models").ifBlank { "$baseUrl/models" },
                    defaultModel = root.optString("defaultModel", "nova-1").ifBlank { "nova-1" },
                    availableModels = models,
                    maxKeysPerUser = root.optInt("maxKeysPerUser", 5),
                    defaultDailyLimit = root.optInt("defaultDailyLimit", 100),
                    keys = keys
                )
            }
        }
    }

    suspend fun createApiKey(label: String): Result<CreatedApiKeyResult> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject().put("label", label.trim().ifEmpty { "My Nova Key" }.take(48))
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
                            if (res.code == 404) "Redeploy your updated Render backend to create API keys."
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
                    defaultModel = root.optString("defaultModel", "nova-1"),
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
            keyMasked = obj.optString("keyMasked", "nv-..."),
            enabled = obj.optBoolean("enabled", true),
            dailyLimit = obj.optInt("dailyLimit", 100),
            usedToday = obj.optInt("usedToday", 0),
            remainingToday = obj.optInt("remainingToday", 100),
            totalRequests = obj.optInt("totalRequests", 0),
            createdAt = obj.optString("createdAt", ""),
            lastUsedAt = obj.optString("lastUsedAt", "")
        )
    }
}
