package com.example.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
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
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class ImgGenStyle(val id: String, val label: String) {
    REALISTIC("realistic", "Realistic"),
    ANIME("anime", "Anime"),
    RENDER_3D("3d_render", "3D Render"),
    DIGITAL_ART("digital_art", "Digital Art"),
    CYBERPUNK("cyberpunk", "Cyberpunk"),
    MINIMAL_LOGO("minimal_logo", "Minimal Logo")
}

enum class ImgGenAspectRatio(val id: String, val label: String) {
    SQUARE("1:1", "1:1"),
    LANDSCAPE_4_3("4:3", "4:3"),
    PORTRAIT_3_4("3:4", "3:4"),
    WIDE_16_9("16:9", "16:9"),
    STORY_9_16("9:16", "9:16")
}

data class ImgGenQuotaState(
    val used: Int = 0,
    val limit: Int = 5,
    val remaining: Int = 5,
    val quotaMode: String = "daily",
    val enabled: Boolean = true,
    val ready: Boolean = true,
    val maxPromptChars: Int = 500,
    val loadedFromServer: Boolean = false
)

data class GeneratedImageItem(
    val id: Long,
    val prompt: String,
    val styleLabel: String,
    val aspectRatio: String,
    val providerName: String,
    val bitmap: Bitmap,
    val isFallback: Boolean = false,
    val warningMessage: String? = null
)

sealed interface ImgGenResult {
    data class Success(
        val item: GeneratedImageItem,
        val quota: ImgGenQuotaState
    ) : ImgGenResult

    data class LimitReached(
        val message: String,
        val quota: ImgGenQuotaState
    ) : ImgGenResult

    data class DeviceLocked(val message: String) : ImgGenResult
    data class Banned(val message: String) : ImgGenResult
    data class Error(val message: String, val quota: ImgGenQuotaState? = null) : ImgGenResult
}

class ImgGenServiceException(
    val code: String,
    override val message: String
) : Exception(message)

class AiImageGenService {
    private val proxyBaseUrl: String = BuildConfig.CHAT_PROXY_URL.trim().trimEnd('/')
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private suspend fun authToken(): String? {
        val user = Firebase.auth.currentUser ?: return null
        return try {
            user.getIdToken(false).await().token
        } catch (_: Exception) {
            try {
                user.getIdToken(true).await().token
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun fetchStatus(deviceId: String): Result<ImgGenQuotaState> = withContext(Dispatchers.IO) {
        if (proxyBaseUrl.isBlank()) {
            return@withContext Result.failure(IllegalStateException("AI server URL is not configured."))
        }
        val token = authToken() ?: return@withContext Result.failure(IllegalStateException("Please sign in with Google."))
        try {
            val req = Request.Builder()
                .url("$proxyBaseUrl/api/image-gen/status")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("X-Device-Id", deviceId)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                if (!resp.isSuccessful) {
                    val code = json?.optString("code").orEmpty()
                    val msg = json?.optString("error").orEmpty().ifBlank { "Could not check quota." }
                    return@withContext Result.failure(ImgGenServiceException(code, msg))
                }
                if (json == null) return@withContext Result.failure(IllegalStateException("Invalid server response."))
                Result.success(parseQuota(json, loaded = true))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateImage(
        prompt: String,
        style: ImgGenStyle,
        aspectRatio: ImgGenAspectRatio,
        deviceId: String
    ): ImgGenResult = withContext(Dispatchers.IO) {
        if (proxyBaseUrl.isBlank()) {
            return@withContext ImgGenResult.Error("AI server is not configured yet.")
        }
        val token = authToken()
            ?: return@withContext ImgGenResult.Error("Please sign in with Google to generate images.")

        try {
            val payload = JSONObject()
                .put("prompt", prompt.trim())
                .put("style", style.id)
                .put("aspectRatio", aspectRatio.id)
                .toString()

            val req = Request.Builder()
                .url("$proxyBaseUrl/api/image-gen")
                .addHeader("Authorization", "Bearer $token")
                .addHeader("X-Device-Id", deviceId)
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                val code = json?.optString("code").orEmpty()
                val serverMsg = json?.optString("error").orEmpty()
                val quota = json?.takeIf { it.has("limit") }?.let { parseQuota(it, loaded = true) }

                when {
                    resp.isSuccessful && json != null && json.optBoolean("ok", false) -> {
                        val b64 = json.optString("imageBase64", "")
                        if (b64.isBlank()) {
                            return@withContext ImgGenResult.Error("Server returned an empty image.", quota)
                        }
                        val decoded = withContext(Dispatchers.Default) {
                            runCatching {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            }.getOrNull()
                        } ?: return@withContext ImgGenResult.Error("Could not decode generated image.", quota)

                        val providerLabel = json.optString("providerName").ifBlank { "RojKit AI" }
                        val isFallback = json.optBoolean("isFallback", false) ||
                            providerLabel.contains("pollinations", ignoreCase = true)
                        val rawWarning = json.optString("warningMessage", "").trim()
                        val warningMessage = when {
                            rawWarning.isNotBlank() -> rawWarning
                            isFallback -> "Our primary server is busy right now, so this image may be lower quality."
                            else -> null
                        }
                        val item = GeneratedImageItem(
                            id = System.currentTimeMillis(),
                            prompt = prompt.trim(),
                            styleLabel = style.label,
                            aspectRatio = aspectRatio.label,
                            providerName = providerLabel,
                            bitmap = decoded,
                            isFallback = isFallback,
                            warningMessage = warningMessage
                        )
                        ImgGenResult.Success(
                            item = item,
                            quota = quota ?: ImgGenQuotaState(loadedFromServer = true)
                        )
                    }
                    code == "IMG_GEN_LIMIT" -> ImgGenResult.LimitReached(
                        message = serverMsg.ifBlank { "Daily AI image limit reached." },
                        quota = quota ?: ImgGenQuotaState(remaining = 0, used = 5, limit = 5, loadedFromServer = true)
                    )
                    code == "DEVICE_LOCKED" -> ImgGenResult.DeviceLocked(
                        serverMsg.ifBlank { "This device is already linked to another Gmail account." }
                    )
                    code == "BANNED" -> ImgGenResult.Banned(
                        serverMsg.ifBlank { "Your account has been restricted." }
                    )
                    else -> ImgGenResult.Error(
                        serverMsg.ifBlank { "AI image server is busy right now. Please try again." },
                        quota
                    )
                }
            }
        } catch (e: Exception) {
            ImgGenResult.Error("Connection timed out or offline. Please check internet and retry.")
        }
    }

    private fun parseQuota(json: JSONObject, loaded: Boolean): ImgGenQuotaState {
        val limit = json.optInt("limit", 5).coerceAtLeast(1)
        val used = json.optInt("used", 0).coerceAtLeast(0)
        val remaining = json.optInt("remaining", (limit - used).coerceAtLeast(0)).coerceAtLeast(0)
        return ImgGenQuotaState(
            used = used,
            limit = limit,
            remaining = remaining,
            quotaMode = if (json.optString("quotaMode") == "lifetime") "lifetime" else "daily",
            enabled = json.optBoolean("enabled", true),
            ready = json.optBoolean("ready", true),
            maxPromptChars = json.optInt("maxPromptChars", 500).coerceIn(60, 1000),
            loadedFromServer = loaded
        )
    }
}
