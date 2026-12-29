package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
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
import java.io.File

/**
 * Handles Ai Api Hub Rewards (Redeem codes, Invite/Referral, Telegram +300 bonus)
 * and in-app ai-api-hub-image generation via the Render backend.
 */
class RewardsRepository(private val appContext: Context) {
    private val baseOrigin = BuildConfig.CHAT_PROXY_URL.trimEnd('/')
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val imageClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 20, readSec = 90, writeSec = 20)
    }

    private suspend fun requireIdToken(): String {
        val user = Firebase.auth.currentUser
            ?: throw IllegalStateException("Please sign in with Google first.")
        return user.getIdToken(false).await().token
            ?: throw IllegalStateException("Unable to verify your Google session.")
    }

    suspend fun fetchRewards(): Result<RewardsSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val req = Request.Builder()
                .url("$baseOrigin/api/user/rewards")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .get()
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank {
                        if (res.code == 404) "Redeploy your updated Render backend to enable Rewards & Redeem."
                        else "Failed to load rewards (HTTP ${res.code})."
                    }
                    throw IllegalStateException(err)
                }
                parseSummary(json ?: JSONObject())
            }
        }
    }

    suspend fun redeemCode(code: String): Result<Pair<RewardsSummary, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject().put("code", code.trim().uppercase())
            val req = Request.Builder()
                .url("$baseOrigin/api/user/redeem")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank {
                        if (res.code == 404) "Redeploy backend to enable Redeem codes."
                        else "Redeem failed (HTTP ${res.code})."
                    }
                    throw IllegalStateException(err)
                }
                val root = json ?: JSONObject()
                parseSummary(root) to root.optString("message", "Tokens added to your wallet!")
            }
        }
    }

    suspend fun claimInviteCode(code: String): Result<Pair<RewardsSummary, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject().put("code", code.trim().uppercase())
            val req = Request.Builder()
                .url("$baseOrigin/api/user/invite/claim")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank {
                        if (res.code == 404) "Redeploy backend to enable Invite codes."
                        else "Invite claim failed (HTTP ${res.code})."
                    }
                    throw IllegalStateException(err)
                }
                val root = json ?: JSONObject()
                parseSummary(root) to root.optString("message", "Invite bonus unlocked!")
            }
        }
    }

    suspend fun claimTelegramReward(target: String): Result<Pair<RewardsSummary, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject().put("target", target)
            val req = Request.Builder()
                .url("$baseOrigin/api/user/rewards/telegram")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            SharedHttpClient.base.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful) {
                    val err = json?.optString("error").orEmpty().ifBlank {
                        if (res.code == 404) "Redeploy backend to claim Telegram rewards."
                        else "Reward claim failed (HTTP ${res.code})."
                    }
                    throw IllegalStateException(err)
                }
                val root = json ?: JSONObject()
                parseSummary(root) to root.optString("message", "Telegram bonus unlocked!")
            }
        }
    }

    suspend fun generateImage(
        prompt: String,
        aspectRatio: String = "1:1",
        deviceId: String = ""
    ): Result<ImageGenResult> = withContext(Dispatchers.IO) {
        runCatching {
            val token = requireIdToken()
            val payload = JSONObject()
                .put("prompt", prompt.trim())
                .put("aspectRatio", aspectRatio)
                .put("style", "none")
            val reqBuilder = Request.Builder()
                .url("$baseOrigin/api/image-gen")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMedia))
            if (deviceId.isNotBlank()) reqBuilder.header("X-Device-Id", deviceId)
            imageClient.newCall(reqBuilder.build()).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                if (!res.isSuccessful || json?.optBoolean("ok", false) != true) {
                    val err = json?.optString("error").orEmpty()
                        .ifBlank { "ai-api-hub-image is busy right now. Please try again." }
                    throw IllegalStateException(err)
                }
                val b64 = json.optString("imageBase64", "")
                if (b64.isBlank()) throw IllegalStateException("Server returned an empty image.")
                val rawBytes = Base64.decode(b64, Base64.DEFAULT)
                val mime = json.optString("mime", "image/png").ifBlank { "image/png" }
                val isFallback = json.optBoolean("isFallback", false)
                val serverCropped = json.optBoolean("watermarkCropped", false)
                val (finalBytes, finalW, finalH) = if (isFallback && !serverCropped) {
                    cropBottomWatermark(rawBytes, mime, cropPercent = 8)
                } else {
                    Triple(rawBytes, json.optInt("width", 1024), json.optInt("height", 1024))
                }
                val ext = if (mime.contains("jpeg") || mime.contains("jpg")) "jpg" else "png"
                val imgDir = File(appContext.filesDir, "hub_images").apply { mkdirs() }
                val outFile = File(imgDir, "img_${System.currentTimeMillis()}.$ext")
                outFile.writeBytes(finalBytes)
                ImageGenResult(
                    localFilePath = outFile.absolutePath,
                    mime = mime,
                    aspectRatio = json.optString("aspectRatio", aspectRatio),
                    width = finalW,
                    height = finalH,
                    warningMessage = json.optString("warningMessage", "")
                )
            }
        }
    }

    private fun cropBottomWatermark(
        rawBytes: ByteArray,
        mime: String,
        cropPercent: Int = 8
    ): Triple<ByteArray, Int, Int> {
        return runCatching {
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return Triple(rawBytes, 1024, 1024)
            val w = bmp.width
            val h = bmp.height
            val trimPx = (h * cropPercent) / 100
            if (w < 64 || h < 64 || trimPx < 8 || h - trimPx < 64) {
                bmp.recycle()
                return Triple(rawBytes, w, h)
            }
            val newH = h - trimPx
            val cropped = Bitmap.createBitmap(bmp, 0, 0, w, newH)
            if (cropped !== bmp) bmp.recycle()
            val out = ByteArrayOutputStream()
            val fmt = if (mime.contains("jpeg") || mime.contains("jpg")) {
                Bitmap.CompressFormat.JPEG
            } else {
                Bitmap.CompressFormat.PNG
            }
            cropped.compress(fmt, 92, out)
            cropped.recycle()
            Triple(out.toByteArray(), w, newH)
        }.getOrElse { Triple(rawBytes, 1024, 1024) }
    }

    private fun parseSummary(obj: JSONObject): RewardsSummary {
        return RewardsSummary(
            offerActive = obj.optBoolean("offerActive", false),
            offerLabel = obj.optString("offerLabel", "Free Unlimited until Jan 1"),
            offerEndsAt = obj.optString("offerEndsAt", "2027-01-01T23:59:59.000Z"),
            dailyLimit = obj.optInt("dailyLimit", 500),
            usedToday = obj.optInt("usedToday", 0),
            tokenBalance = obj.optInt("tokenBalance", 0),
            remainingToday = obj.optInt("remainingToday", 500),
            inviteCode = obj.optString("inviteCode", ""),
            referredByCode = obj.optString("referredByCode", ""),
            referralCount = obj.optInt("referralCount", 0),
            inviteBonusTokens = obj.optInt("inviteBonusTokens", 500),
            telegramGroupUrl = obj.optString("telegramGroupUrl", "https://t.me/+nD1tEjd_cio1NTI1"),
            telegramChannelUrl = obj.optString("telegramChannelUrl", "https://t.me/AIAPIHUB_Official"),
            telegramGroupBonus = obj.optInt("telegramGroupBonus", 150),
            telegramChannelBonus = obj.optInt("telegramChannelBonus", 150),
            claimedTelegramGroup = obj.optBoolean("claimedTelegramGroup", false),
            claimedTelegramChannel = obj.optBoolean("claimedTelegramChannel", false),
            redeemedCount = obj.optInt("redeemedCount", 0)
        )
    }
}
