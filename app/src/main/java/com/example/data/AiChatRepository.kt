package com.example.data

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.util.ApkBinaryPatcher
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlin.math.abs

interface AiChatRepository {
    val maxPromptChars: Int
    val usesServerProxy: Boolean

    fun loadBundledTemplates(): List<TemplateSummary> = emptyList()
    suspend fun fetchRemoteConfig(): RemoteChatConfig?
    suspend fun fetchNotifications(): RemoteNotificationsPayload?
    suspend fun fetchTemplates(): List<TemplateSummary>
    suspend fun fetchTemplateBundle(
        templateId: String,
        appName: String,
        packageName: String
    ): Result<TemplateBundle>

    suspend fun fetchAppQuotaStatus(deviceId: String): UserAppQuotaStatus?
    suspend fun claimBuiltApp(
        deviceId: String,
        spec: ParsedBuildxAppSpec,
        inlineHtml: String = ""
    ): AppClaimResult
    suspend fun deleteBuiltApp(
        deviceId: String,
        packageName: String
    ): Result<UserAppQuotaStatus>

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
        mode: AiChatMode = AiChatMode.CODER,
        depth: AiResponseDepth = AiResponseDepth.MEDIUM,
        currentHtml: String? = null,
        currentFiles: Map<String, String> = emptyMap(),
        selectedTemplateId: String? = null,
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String) -> Unit = {}
    ): ChatResult

    suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode = AiChatMode.CODER,
        depth: AiResponseDepth = AiResponseDepth.MEDIUM,
        userId: String = "",
        deviceId: String = "",
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String) -> Unit = {}
    ): ChatResult
}

class KeylessMultiProviderChatRepository(
    private val appContext: Context? = null
) : AiChatRepository {
    override val maxPromptChars: Int = 4000

    private val rawConfiguredUrl: String
        get() = BuildConfig.CHAT_PROXY_URL.trim().trimEnd('/')

    private val proxyBaseUrl: String
        get() = rawConfiguredUrl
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
    private val proxyTemplatesUrl get() = "$proxyBaseUrl/api/templates"
    private val proxyAppsStatusUrl get() = "$proxyBaseUrl/api/apps/status"
    private val proxyAppsClaimUrl get() = "$proxyBaseUrl/api/apps/claim"
    private val proxyAppsDeleteUrl get() = "$proxyBaseUrl/api/apps/delete"

    override val usesServerProxy: Boolean
        get() = proxyBaseUrl.startsWith("https://")

    private val tag = "BuildxChat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val busyErrorMessage =
        "Buildx AI is busy right now. Please try again in a moment."

    @Volatile
    private var serverStreamSupported: Boolean? = null

    @Volatile
    private var cachedBundledTemplates: List<TemplateSummary>? = null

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
        EndpointSlot("s1", "https://text.pollinations.ai/openai", "openai-fast"),
        EndpointSlot("s2", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Qwen3.5-9B"),
        EndpointSlot("s3", "https://text.pollinations.ai/openai", "mistral"),
        EndpointSlot("s4", "https://api.apisfreellm.com/v1/chat/completions"),
        EndpointSlot("s5", "https://text.pollinations.ai/openai", "openai")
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
                val limit = json.optInt("dailyLimit", 40).coerceIn(1, 5000)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val maintenance = json.optBoolean("maintenanceMode", false)
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    json.optString("announcementText", "").trim()
                } else ""
                val enforceOne = json.optBoolean("enforceOneAccountPerDevice", true)
                val latestNotifId = json.optString("latestNotificationId", "").trim()
                val templatesCount = json.optInt("templatesCount", 0).coerceAtLeast(0)
                val maxAppsPerUser = json.optInt("maxAppsPerUser", 5).coerceAtLeast(1)
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteChatConfig(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    maintenanceMode = maintenance,
                    announcementText = announcement,
                    enforceOneAccountPerDevice = enforceOne,
                    latestNotificationId = latestNotifId,
                    templatesCount = templatesCount,
                    maxAppsPerUser = maxAppsPerUser,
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
                val json = JSONObject(response.body?.string().orEmpty())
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

    override fun loadBundledTemplates(): List<TemplateSummary> {
        cachedBundledTemplates?.let { return it }
        val ctx = appContext ?: return emptyList()
        val parsed = runCatching {
            ctx.assets.open("buildx_templates.zip").use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && entry.name == "catalog.json") {
                            val bytes = readZipEntryBytes(zis)
                            val arr = JSONArray(String(bytes, StandardCharsets.UTF_8))
                            return@use parseTemplateJsonArray(arr)
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                    emptyList()
                }
            }
        }.getOrElse { emptyList() }
        if (parsed.isNotEmpty()) {
            cachedBundledTemplates = parsed
        }
        return parsed
    }

    private fun parseTemplateJsonArray(arr: JSONArray): List<TemplateSummary> {
        val out = mutableListOf<TemplateSummary>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val name = obj.optString("name", "").trim()
            if (id.isEmpty() || name.isEmpty()) continue
            out.add(
                TemplateSummary(
                    id = id,
                    name = name,
                    slug = obj.optString("slug", "").trim(),
                    description = obj.optString("description", "").trim(),
                    keywords = jsonArrayToStrings(obj.optJSONArray("keywords")),
                    permissions = ApkBinaryPatcher.normalizePermissions(
                        jsonArrayToStrings(obj.optJSONArray("permissions"))
                    ),
                    entryFile = obj.optString("entryFile", "index.html").ifBlank { "index.html" },
                    fileCount = obj.optInt("fileCount", 1).coerceAtLeast(1),
                    sizeBytes = obj.optLong("sizeBytes", obj.optLong("totalBytes", 0L)).coerceAtLeast(0L),
                    updatedAt = obj.optString("updatedAt", "")
                )
            )
        }
        return out
    }

    override suspend fun fetchTemplates(): List<TemplateSummary> = withContext(Dispatchers.IO) {
        val bundled = loadBundledTemplates()
        if (!usesServerProxy) return@withContext bundled
        val remote = try {
            val request = Request.Builder()
                .url(proxyTemplatesUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) emptyList()
                else {
                    val json = JSONObject(response.body?.string().orEmpty())
                    val arr = json.optJSONArray("templates")
                    if (arr != null) parseTemplateJsonArray(arr) else emptyList()
                }
            }
        } catch (e: Exception) {
            Log.w(tag, "Templates sync skipped: ${e.javaClass.simpleName}")
            emptyList()
        }
        if (remote.isEmpty()) return@withContext bundled
        val seenIds = HashSet<String>(remote.size + bundled.size)
        val seenSlugs = HashSet<String>(remote.size + bundled.size)
        val merged = ArrayList<TemplateSummary>(remote.size + bundled.size)
        for (tpl in remote) {
            seenIds.add(tpl.id.lowercase(Locale.US))
            if (tpl.slug.isNotBlank()) seenSlugs.add(tpl.slug.lowercase(Locale.US))
            merged.add(tpl)
        }
        for (tpl in bundled) {
            val idKey = tpl.id.lowercase(Locale.US)
            val slugKey = tpl.slug.lowercase(Locale.US)
            if (idKey !in seenIds && (slugKey.isBlank() || slugKey !in seenSlugs)) {
                merged.add(tpl)
            }
        }
        merged
    }

    private fun loadBundledTemplateBundle(
        templateId: String,
        appName: String,
        packageName: String
    ): Result<TemplateBundle> {
        val ctx = appContext
            ?: return Result.failure(IllegalStateException("App context unavailable for bundled templates."))
        val catalog = loadBundledTemplates()
        val key = templateId.trim()
        val matched = catalog.firstOrNull {
            it.id.equals(key, ignoreCase = true) ||
                it.slug.equals(key, ignoreCase = true) ||
                "seed-${it.slug}".equals(key, ignoreCase = true) ||
                it.name.equals(key, ignoreCase = true)
        } ?: return Result.failure(IllegalStateException("Template not found in offline bundle."))

        val cleanAppName = appName.trim().ifBlank { matched.name }.take(30)
        val cleanPkg = ApkBinaryPatcher.sanitizePackageName(packageName, cleanAppName)
        val targetZipPath = "projects/${matched.slug}.zip"

        return runCatching {
            var innerZipBytes: ByteArray? = null
            ctx.assets.open("buildx_templates.zip").use { input ->
                ZipInputStream(input).use { outer ->
                    var oe = outer.nextEntry
                    while (oe != null) {
                        if (!oe.isDirectory && oe.name.equals(targetZipPath, ignoreCase = true)) {
                            innerZipBytes = readZipEntryBytes(outer)
                            break
                        }
                        outer.closeEntry()
                        oe = outer.nextEntry
                    }
                }
            }
            val projectZip = innerZipBytes
                ?: error("Missing bundled archive $targetZipPath")

            val files = mutableListOf<TemplateFileEntry>()
            val detectedPerms = LinkedHashSet<String>()
            detectedPerms.addAll(matched.permissions)

            ZipInputStream(ByteArrayInputStream(projectZip)).use { inner ->
                var ie = inner.nextEntry
                while (ie != null) {
                    if (!ie.isDirectory) {
                        val rel = ie.name.replace('\\', '/').trimStart('/')
                        if (rel.isNotBlank() && !rel.startsWith("__MACOSX/", ignoreCase = true)) {
                            val rawBytes = readZipEntryBytes(inner)
                            val ext = rel.substringAfterLast('.', "").lowercase(Locale.US)
                            val isText = ext in setOf("html", "htm", "js", "mjs", "css", "json", "svg", "txt", "xml")
                            val finalBytes = if (isText) {
                                var txt = String(rawBytes, StandardCharsets.UTF_8)
                                    .replace("{{APP_NAME}}", cleanAppName)
                                    .replace("__APP_NAME__", cleanAppName)
                                    .replace("{{PACKAGE_NAME}}", cleanPkg)
                                    .replace("__PACKAGE_NAME__", cleanPkg)
                                if (ext == "html" || ext == "htm") {
                                    detectedPerms.addAll(ApkBinaryPatcher.detectPermissionsFromHtml(txt))
                                    txt = txt.replaceFirst(
                                        Regex("""<title[^>]*>[\s\S]*?</title>""", RegexOption.IGNORE_CASE),
                                        "<title>$cleanAppName</title>"
                                    )
                                }
                                txt.toByteArray(StandardCharsets.UTF_8)
                            } else {
                                rawBytes
                            }
                            files.add(
                                TemplateFileEntry(
                                    path = rel,
                                    sizeBytes = finalBytes.size.toLong(),
                                    isText = isText,
                                    bytes = finalBytes
                                )
                            )
                        }
                    }
                    inner.closeEntry()
                    ie = inner.nextEntry
                }
            }

            if (files.isEmpty()) error("Bundled template $targetZipPath was empty.")
            TemplateBundle(
                id = matched.id,
                name = matched.name,
                appName = cleanAppName,
                packageName = cleanPkg,
                permissions = ApkBinaryPatcher.normalizePermissions(detectedPerms.toList()),
                files = files
            )
        }
    }

    private fun readZipEntryBytes(zis: ZipInputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }

    override suspend fun fetchTemplateBundle(
        templateId: String,
        appName: String,
        packageName: String
    ): Result<TemplateBundle> = withContext(Dispatchers.IO) {
        if (usesServerProxy) {
            try {
                val user = Firebase.auth.currentUser
                val idToken = user?.getIdToken(false)?.await()?.token
                if (idToken != null) {
                    val encId = URLEncoder.encode(templateId.trim(), "UTF-8")
                    val encName = URLEncoder.encode(appName.trim(), "UTF-8")
                    val encPkg = URLEncoder.encode(packageName.trim(), "UTF-8")
                    val url = "$proxyBaseUrl/api/templates/$encId/bundle?appName=$encName&packageName=$encPkg"
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("Authorization", "Bearer $idToken")
                        .get()
                        .build()
                    proxyClient.newCall(request).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                        if (response.isSuccessful) {
                            val tplObj = json.optJSONObject("template")
                            val filesArr = tplObj?.optJSONArray("files")
                            if (tplObj != null && filesArr != null) {
                                val files = mutableListOf<TemplateFileEntry>()
                                val detectedPerms = LinkedHashSet<String>()
                                detectedPerms.addAll(
                                    ApkBinaryPatcher.normalizePermissions(jsonArrayToStrings(tplObj.optJSONArray("permissions")))
                                )
                                for (i in 0 until filesArr.length()) {
                                    val fObj = filesArr.optJSONObject(i) ?: continue
                                    val path = fObj.optString("path", "").trim()
                                    val b64 = fObj.optString("contentBase64", "")
                                    if (path.isBlank() || b64.isBlank()) continue
                                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                                    val isText = fObj.optBoolean("isText", false)
                                    val lowerPath = path.lowercase(Locale.US)
                                    if (lowerPath.endsWith(".html") || lowerPath.endsWith(".htm") ||
                                        lowerPath.endsWith(".js") || lowerPath.endsWith(".mjs")
                                    ) {
                                        detectedPerms.addAll(
                                            ApkBinaryPatcher.detectPermissionsFromHtml(String(bytes, StandardCharsets.UTF_8))
                                        )
                                    }
                                    files.add(
                                        TemplateFileEntry(
                                            path = path,
                                            sizeBytes = fObj.optLong("sizeBytes", bytes.size.toLong()),
                                            isText = isText,
                                            bytes = bytes
                                        )
                                    )
                                }
                                if (files.isNotEmpty()) {
                                    return@withContext Result.success(
                                        TemplateBundle(
                                            id = tplObj.optString("id", templateId),
                                            name = tplObj.optString("name", appName),
                                            appName = tplObj.optString("appName", appName),
                                            packageName = tplObj.optString("packageName", packageName),
                                            permissions = ApkBinaryPatcher.normalizePermissions(detectedPerms.toList()),
                                            files = files
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(tag, "Remote bundle fallback to offline zip: ${e.javaClass.simpleName}")
            }
        }
        loadBundledTemplateBundle(templateId, appName, packageName)
    }

    override suspend fun fetchAppQuotaStatus(deviceId: String): UserAppQuotaStatus? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val user = Firebase.auth.currentUser ?: return@withContext null
            val idToken = user.getIdToken(false).await().token ?: return@withContext null
            val reqBuilder = Request.Builder()
                .url(proxyAppsStatusUrl)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) reqBuilder.header("X-Device-Id", deviceId)
            proxyClient.newCall(reqBuilder.get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val json = JSONObject(response.body?.string().orEmpty())
                parseQuotaStatusJson(json, response.headers.getDate("Date")?.time)
            }
        } catch (e: Exception) {
            Log.w(tag, "App quota status sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun claimBuiltApp(
        deviceId: String,
        spec: ParsedBuildxAppSpec,
        inlineHtml: String
    ): AppClaimResult = withContext(Dispatchers.IO) {
        if (!usesServerProxy) {
            val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
                .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                .format(java.util.Date())
            val created = BuiltAppRecord(
                appName = spec.appName,
                packageName = spec.normalizedPackage(),
                templateId = spec.matchedTemplateId.orEmpty(),
                templateName = spec.matchedTemplateName.orEmpty(),
                permissions = spec.permissions,
                versionName = spec.versionName,
                themeColorHex = spec.themeColorHex,
                html = inlineHtml.take(250_000),
                extraFiles = spec.extraFiles,
                orientation = spec.orientation,
                fullscreen = spec.fullscreen,
                splashEnabled = spec.splashEnabled,
                splashSubtitle = spec.splashSubtitle,
                builtAt = nowIso,
                lastBuiltAt = nowIso,
                rebuildCount = 1
            )
            return@withContext AppClaimResult.Success(
                isRebuild = false,
                status = UserAppQuotaStatus(
                    appsBuiltCount = 1,
                    maxAppsPerUser = 5,
                    canBuildNewApp = true,
                    builtApps = listOf(created),
                    builtApp = created
                )
            )
        }
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext AppClaimResult.Error("Please sign in with Google first.")
            val idToken = user.getIdToken(false).await().token
                ?: return@withContext AppClaimResult.Error("Authentication token expired.")

            val payload = JSONObject().apply {
                put("appName", spec.appName)
                put("packageName", spec.normalizedPackage())
                put("templateId", spec.matchedTemplateId.orEmpty())
                put("templateName", spec.matchedTemplateName.orEmpty())
                put("permissions", JSONArray(ApkBinaryPatcher.normalizePermissions(spec.permissions)))
                put("versionName", spec.versionName.ifBlank { "1.0.0" })
                put("themeColorHex", spec.themeColorHex)
                put("orientation", spec.orientation)
                put("fullscreen", spec.fullscreen)
                put("splashEnabled", spec.splashEnabled)
                put("splashSubtitle", spec.splashSubtitle)
                if (inlineHtml.isNotBlank()) {
                    put("html", inlineHtml.take(340_000))
                }
                if (spec.extraFiles.isNotEmpty()) {
                    val filesObj = JSONObject()
                    spec.extraFiles.entries.take(24).forEach { (k, v) ->
                        filesObj.put(k, v.take(120_000))
                    }
                    put("files", filesObj)
                }
            }
            val reqBuilder = Request.Builder()
                .url(proxyAppsClaimUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) reqBuilder.header("X-Device-Id", deviceId)

            val request = reqBuilder.post(payload.toString().toRequestBody(jsonMediaType)).build()
            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                val code = json.optString("code", "")
                if (response.isSuccessful) {
                    val status = parseQuotaStatusJson(json, response.headers.getDate("Date")?.time)
                    return@withContext AppClaimResult.Success(
                        isRebuild = json.optBoolean("isRebuild", false),
                        status = status
                    )
                }
                if (response.code == 403 && code == "APP_LIMIT_REACHED") {
                    val existing = parseBuiltAppRecord(json.optJSONObject("builtApp"))
                    return@withContext AppClaimResult.LimitReached(
                        message = json.optString("error").ifBlank {
                            "Project limit reached (5 projects per account). Rebuild or delete an existing project."
                        },
                        existingApp = existing
                    )
                }
                if (response.code == 403 && code == "DEVICE_LOCKED") {
                    return@withContext AppClaimResult.DeviceLocked(
                        message = json.optString("error").ifBlank {
                            "This phone is already linked to another Google account."
                        },
                        boundEmailMasked = json.optString("boundEmailMasked", "")
                    )
                }
                if (response.code == 403 && code == "BANNED") {
                    return@withContext AppClaimResult.Banned(
                        message = json.optString("error").ifBlank { "Your account has been restricted." }
                    )
                }
                AppClaimResult.Error(
                    json.optString("error").ifBlank { "Could not claim project slot (HTTP ${response.code})." }
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppClaimResult.Error(e.localizedMessage ?: "Network error while verifying project slot.")
        }
    }

    override suspend fun deleteBuiltApp(
        deviceId: String,
        packageName: String
    ): Result<UserAppQuotaStatus> = withContext(Dispatchers.IO) {
        if (!usesServerProxy) {
            return@withContext Result.success(
                UserAppQuotaStatus(
                    appsBuiltCount = 0,
                    maxAppsPerUser = 5,
                    canBuildNewApp = true,
                    builtApps = emptyList(),
                    builtApp = null
                )
            )
        }
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Please sign in with Google first."))
            val idToken = user.getIdToken(false).await().token
                ?: return@withContext Result.failure(IllegalStateException("Authentication token expired."))

            val payload = JSONObject().put("packageName", packageName.trim())
            val reqBuilder = Request.Builder()
                .url(proxyAppsDeleteUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) reqBuilder.header("X-Device-Id", deviceId)

            val request = reqBuilder.post(payload.toString().toRequestBody(jsonMediaType)).build()
            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                if (response.isSuccessful) {
                    Result.success(parseQuotaStatusJson(json, response.headers.getDate("Date")?.time))
                } else {
                    Result.failure(
                        IllegalStateException(
                            json.optString("error").ifBlank { "Could not delete project (HTTP ${response.code})." }
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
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
                val limit = json.optInt("dailyLimit", 40).coerceIn(1, 5000)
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
                    appsBuiltCount = json.optInt("appsBuiltCount", 0).coerceAtLeast(0),
                    canBuildNewApp = json.optBoolean("canBuildNewApp", true),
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
                val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                if (response.isSuccessful) return@withContext DeviceBindResult.Allowed
                val code = json.optString("code", "")
                if (response.code == 403 && code == "DEVICE_LOCKED") {
                    return@withContext DeviceBindResult.Locked(
                        message = json.optString("error").ifBlank {
                            "This device is already linked to another Google account. Only 1 Google account is allowed per device."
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
        currentHtml: String?,
        currentFiles: Map<String, String>,
        selectedTemplateId: String?,
        onStatusUpdate: (String) -> Unit,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (partialText: String) -> Unit
    ): ChatResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim().take(maxPromptChars)
        if (cleanPrompt.isEmpty()) {
            return@withContext ChatResult.Error("Please describe the app you want to build.")
        }

        if (isIdentityQuestion(cleanPrompt)) {
            return@withContext ChatResult.Success(
                reply = enforceBuildxIdentity("", cleanPrompt),
                handledByProxy = usesServerProxy
            )
        }

        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }

        emitProgress(
            LiveChatProgress(
                phase = LivePhase.CHECKING_TEMPLATES,
                statusText = "Checking templates & preparing Buildx AI..."
            )
        )

        val effectivePrompt = decoratePromptForMode(cleanPrompt, mode, depth)
        val cleanHtml = currentHtml?.trim()?.take(32_000)?.ifBlank { null }
        val cleanTplId = selectedTemplateId?.trim()?.take(80)?.ifBlank { null }

        if (usesServerProxy) {
            val proxyResult = callServerBackendWithAutoContinue(
                rawPrompt = cleanPrompt,
                effectivePrompt = effectivePrompt,
                history = history,
                userId = userId,
                deviceId = deviceId,
                mode = mode,
                depth = depth,
                currentHtml = cleanHtml,
                currentFiles = currentFiles,
                selectedTemplateId = cleanTplId,
                onProgress = emitProgress,
                onPartialReply = onPartialReply
            )
            if (proxyResult is ChatResult.Success && isUpstreamErrorReply(proxyResult.reply)) {
                val fallback = tryKeylessFallback(
                    cleanPrompt = cleanPrompt,
                    effectivePrompt = appendEditModulesFallback(effectivePrompt, cleanHtml, currentFiles),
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

        return@withContext tryKeylessFallback(
            cleanPrompt = cleanPrompt,
            effectivePrompt = appendEditModulesFallback(effectivePrompt, cleanHtml, currentFiles),
            history = history,
            userId = userId,
            mode = mode,
            depth = depth,
            onProgress = emitProgress,
            onPartialReply = onPartialReply
        )
    }

    private fun appendEditModulesFallback(
        prompt: String,
        currentHtml: String?,
        currentFiles: Map<String, String>
    ): String {
        if (currentHtml.isNullOrBlank() && currentFiles.isEmpty()) return prompt
        return buildString {
            append(prompt)
            append("\n\n[ACTIVE APP MODULES TO EDIT — return complete updated app blocks + ```buildx_app JSON]\n")
            if (!currentHtml.isNullOrBlank()) {
                append("```html index.html\n")
                append(currentHtml.take(12_000))
                append("\n```\n")
            }
            currentFiles.entries
                .filter { !it.key.equals("index.html", ignoreCase = true) && it.value.isNotBlank() }
                .take(4)
                .forEach { (path, content) ->
                    val ext = path.substringAfterLast('.', "txt").lowercase(Locale.US)
                    append("```").append(ext).append(' ').append(path).append('\n')
                    append(content.take(4_000))
                    append("\n```\n")
                }
        }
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
        } else {
            mode
        }
        val effectiveDepth = AiResponseDepth.MEDIUM
        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }
        var combined = partialReply
        var latestEpoch: Long? = null
        var dailyLimit: Int? = null
        var usedToday: Int? = null
        var handledByProxy = usesServerProxy
        var latestMatch: TemplateMatchInfo? = null
        var stillTruncated = true
        var attempts = 0
        var lastError: ChatResult.Error? = null

        while (stillTruncated && attempts < 3) {
            attempts++
            emitProgress(
                LiveChatProgress(
                    phase = LivePhase.WRITING,
                    statusText = "Completing response (part ${attempts + 1})..."
                )
            )
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val expandedHistory = history.dropLastWhile { !it.isUser && it.text == partialReply } + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val hasQuota = dailyLimit == null || usedToday == null || usedToday < dailyLimit
            val turn: ChatResult = if (usesServerProxy && hasQuota) {
                callServerBackendSingle(
                    rawPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    deviceId = deviceId,
                    mode = effectiveMode,
                    depth = effectiveDepth,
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
                    depth = effectiveDepth,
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
                    latestMatch = turn.templateMatch ?: latestMatch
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

        if (combined == partialReply && lastError != null) {
            return@withContext lastError
        }
        return@withContext ChatResult.Success(
            reply = combined,
            serverEpochMs = latestEpoch,
            handledByProxy = handledByProxy,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined),
            templateMatch = latestMatch
        )
    }

    private fun decoratePromptForMode(
        cleanPrompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth
    ): String {
        val base = cleanPrompt.take(maxPromptChars)
        val isCoding = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(cleanPrompt)
        val isFix = AiChatHelpers.isFollowUpFixRequest(cleanPrompt)
        val depthRule = when {
            isCoding && isFix ->
                "\n\n[Buildx Fix Rules: Fix the exact issue and return the full runnable app modules plus ```buildx_app JSON.]"
            mode == AiChatMode.CODER && depth == AiResponseDepth.LOW ->
                "\n\n[Buildx Fast Mode: Output ```buildx_app JSON with appName/packageName/permissions. Unless using a matched template bundle, include complete runnable app code (single file or index.html + style.css + app.js) styled cleanly for mobile Android.]"
            mode == AiChatMode.CODER ->
                "\n\n[Buildx Pro Mode: Output ```buildx_app JSON (appName, packageName, versionName, themeColor, orientation, permissions). Unless using a matched template bundle, include complete responsive app modules (single file or index.html + style.css + app.js) with zero placeholders and clean mobile Android styling.]"
            depth == AiResponseDepth.LOW ->
                "\n\n[Fast Mode: Reply clearly and concisely.]"
            else -> ""
        }
        val available = maxPromptChars - depthRule.length
        return if (depthRule.isNotEmpty() && available >= base.length && base.length >= 2) {
            base + depthRule
        } else {
            base
        }
    }

    private suspend fun callServerBackendWithAutoContinue(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        currentHtml: String? = null,
        currentFiles: Map<String, String> = emptyMap(),
        selectedTemplateId: String? = null,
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
            currentHtml = currentHtml,
            currentFiles = currentFiles,
            selectedTemplateId = selectedTemplateId,
            onProgress = onProgress,
            onPartialReply = onPartialReply
        )
        if (first !is ChatResult.Success) return first

        var combined = first.reply
        var serverEpoch = first.serverEpochMs
        var dailyLimit = first.dailyLimit
        var usedToday = first.usedToday
        val tokensCharged = first.tokensCharged
        val templateMatch = first.templateMatch
        var needsContinue = first.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val continueMode = if (mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(rawPrompt) || AiChatHelpers.hasUnclosedCodeFence(combined)) {
            AiChatMode.CODER
        } else {
            mode
        }
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(continueMode, depth, combined)

        var attempts = 0
        while (needsContinue && attempts < maxContinues) {
            attempts++
            onProgress(
                LiveChatProgress(
                    phase = LivePhase.WRITING,
                    statusText = "Completing app code (part ${attempts + 1})..."
                )
            )
            val expandedHistory = history + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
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
            if (stitched.length <= combined.length + 6) {
                needsContinue = false
                break
            }
            combined = stitched
            onPartialReply(combined)
            needsContinue = next.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        }

        if (!AiChatHelpers.looksIncompleteReply(combined) && continueMode == AiChatMode.CODER) {
            val report = AiChatHelpers.detectCodeIssues(combined)
            if (report.hasCriticalIssue && report.issues.isNotEmpty()) {
                onProgress(
                    LiveChatProgress(
                        phase = LivePhase.WRITING,
                        statusText = "Checking & polishing app code..."
                    )
                )
                val repairPrompt = AiChatHelpers.buildRepairPrompt(rawPrompt, combined, report.issues)
                val repairHistory = history + ChatMessage(id = System.currentTimeMillis() + 99, text = combined, isUser = false)
                val hasQuotaForRepair = dailyLimit == null || usedToday == null || usedToday <= dailyLimit + 20
                if (hasQuotaForRepair) {
                    val repairResult = callServerBackendSingle(
                        rawPrompt = repairPrompt,
                        effectivePrompt = repairPrompt,
                        history = repairHistory,
                        deviceId = deviceId,
                        mode = AiChatMode.CODER,
                        depth = AiResponseDepth.MEDIUM,
                        isContinuation = false,
                        isAutoContinue = true,
                        onProgress = onProgress,
                        onPartialReply = {}
                    )
                    if (repairResult is ChatResult.Success && repairResult.reply.length >= combined.length / 2) {
                        serverEpoch = repairResult.serverEpochMs ?: serverEpoch
                        dailyLimit = repairResult.dailyLimit ?: dailyLimit
                        usedToday = repairResult.usedToday ?: usedToday
                        val repairedReport = AiChatHelpers.detectCodeIssues(repairResult.reply)
                        val repairedComplete = !AiChatHelpers.looksIncompleteReply(repairResult.reply)
                        if (repairedComplete && repairedReport.issues.size < report.issues.size) {
                            combined = repairResult.reply
                            onPartialReply(combined)
                        }
                    }
                }
            }
        }

        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverEpoch,
            handledByProxy = true,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            tokensCharged = tokensCharged,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined),
            templateMatch = templateMatch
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
        currentHtml: String? = null,
        currentFiles: Map<String, String> = emptyMap(),
        selectedTemplateId: String? = null,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String) -> Unit = {}
    ): ChatResult {
        return try {
            val user = Firebase.auth.currentUser
                ?: return ChatResult.Error("Please sign in with Google to continue.", handledByProxy = true)
            val idToken = user.getIdToken(false).await().token
                ?: return ChatResult.Error(busyErrorMessage, handledByProxy = true)

            val (trimmedHistory, historyCharCap) = resolveHistorySliceAndCap(
                rawPrompt = rawPrompt,
                history = history,
                mode = mode,
                depth = depth,
                isContinuation = isContinuation
            )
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
                if (!isContinuation && !currentHtml.isNullOrBlank()) put("currentHtml", currentHtml.take(32_000))
                if (!isContinuation && currentFiles.isNotEmpty()) {
                    val fObj = JSONObject()
                    currentFiles.entries.take(12).forEach { (k, v) ->
                        fObj.put(k, v.take(16_000))
                    }
                    put("currentFiles", fObj)
                }
                if (!isContinuation && !selectedTemplateId.isNullOrBlank()) put("selectedTemplateId", selectedTemplateId.take(80))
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
                        val safeReply = enforceBuildxIdentity(reply, rawPrompt)
                        val matchInfo = parseTemplateMatchInfo(json.optJSONObject("templateMatch"))
                        val tokensChargedVal = json.optInt("tokensCharged", -1).takeIf { it >= 0 }
                        return ChatResult.Success(
                            reply = safeReply,
                            serverEpochMs = serverEpoch,
                            handledByProxy = true,
                            dailyLimit = dailyLimit,
                            usedToday = usedToday,
                            tokensCharged = tokensChargedVal,
                            wasTruncated = AiChatHelpers.looksIncompleteReply(safeReply, finishReason, serverTruncated),
                            templateMatch = matchInfo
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
                    val safeReply = enforceBuildxIdentity(reply, rawPrompt)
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
                        ),
                        templateMatch = parseTemplateMatchInfo(json.optJSONObject("templateMatch"))
                    )
                }

                val bodySource = response.body?.source() ?: return null
                val rawBuffer = StringBuilder()
                val thinkingBuffer = StringBuilder()
                var activeTemplateName: String? = null
                var doneResult: ChatResult? = null
                var lastPartialDispatchMs = 0L
                var currentEvent = "message"
                val dataLines = StringBuilder()

                fun processEvent(evtName: String, dataText: String) {
                    if (dataText.isBlank()) return
                    val obj = runCatching { JSONObject(dataText) }.getOrNull() ?: return
                    when (evtName) {
                        "status" -> {
                            val phaseName = obj.optString("phase", "")
                            val qName = obj.optString("query", "").ifBlank { null }
                            val phase = when (phaseName) {
                                "checking_templates" -> {
                                    activeTemplateName = qName
                                    LivePhase.CHECKING_TEMPLATES
                                }
                                "writing" -> LivePhase.WRITING
                                else -> LivePhase.THINKING
                            }
                            onProgress(
                                LiveChatProgress(
                                    phase = phase,
                                    statusText = obj.optString("text", "").ifBlank { "Thinking..." },
                                    templateName = activeTemplateName,
                                    thinkingPreview = thinkingBuffer.toString().takeLast(140)
                                )
                            )
                        }
                        "thinking" -> {
                            val thoughtDelta = obj.optString("text", "")
                            if (thoughtDelta.isNotEmpty() && thinkingBuffer.length < 320) {
                                thinkingBuffer.append(thoughtDelta)
                            }
                            onProgress(
                                LiveChatProgress(
                                    phase = LivePhase.THINKING,
                                    statusText = if (activeTemplateName != null) "Configuring $activeTemplateName..." else "Thinking...",
                                    templateName = activeTemplateName,
                                    thinkingPreview = thinkingBuffer.toString().trim().takeLast(140)
                                )
                            )
                        }
                        "delta" -> {
                            val delta = obj.optString("text", "")
                            if (delta.isNotEmpty()) {
                                rawBuffer.append(delta)
                                val (visibleText, embeddedThought) = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString())
                                if (embeddedThought.isNotEmpty()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.THINKING,
                                            statusText = "Thinking...",
                                            templateName = activeTemplateName,
                                            thinkingPreview = embeddedThought.takeLast(140)
                                        )
                                    )
                                }
                                if (visibleText.isNotBlank()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.WRITING,
                                            statusText = "Building response...",
                                            templateName = activeTemplateName
                                        )
                                    )
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastPartialDispatchMs >= 32L || delta.contains('\n')) {
                                        lastPartialDispatchMs = nowMs
                                        onPartialReply(enforceBuildxIdentity(visibleText, rawPrompt))
                                    }
                                }
                            }
                        }
                        "done" -> {
                            val finalRaw = obj.optString("reply").trim().ifBlank {
                                AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                            }
                            if (finalRaw.isNotBlank()) {
                                val safeReply = enforceBuildxIdentity(finalRaw, rawPrompt)
                                val matchInfo = parseTemplateMatchInfo(obj.optJSONObject("templateMatch"))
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
                                    ),
                                    templateMatch = matchInfo
                                )
                            }
                        }
                        "error" -> {
                            val codeStr = obj.optString("code", "")
                            doneResult = ChatResult.Error(
                                message = obj.optString("error").ifBlank { busyErrorMessage },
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
                    Log.w(tag, "Stream read interrupted: ${readErr.javaClass.simpleName}")
                }
                if (doneResult == null && dataLines.isNotEmpty()) {
                    processEvent(currentEvent, dataLines.toString())
                }
                if (doneResult != null) return doneResult

                val recovered = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                if (recovered.isNotBlank()) {
                    val safeReply = enforceBuildxIdentity(recovered, rawPrompt)
                    onPartialReply(safeReply)
                    return ChatResult.Success(
                        reply = safeReply,
                        serverEpochMs = serverEpochHeader,
                        handledByProxy = true,
                        wasTruncated = true
                    )
                }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(tag, "Stream endpoint fallback: ${e.javaClass.simpleName}")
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
        val firstTurn = tryKeylessSingleTurn(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            depth = depth,
            onProgress = onProgress,
            onPartialReply = onPartialReply
        )
        if (firstTurn !is ChatResult.Success) return firstTurn
        var combined = firstTurn.reply
        var serverTime = firstTurn.serverEpochMs
        var truncated = firstTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(mode, depth, combined)
        var attempts = 0
        while (truncated && attempts < maxContinues) {
            attempts++
            onProgress(LiveChatProgress(LivePhase.WRITING, "Completing app code (part ${attempts + 1})..."))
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
        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverTime,
            handledByProxy = false,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined)
        )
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
                put("temperature", if (mode == AiChatMode.CODER) 0.2 else 0.5)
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
                    val raw = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@use
                    val choice = json.optJSONArray("choices")?.optJSONObject(0)
                    val fr = choice?.optString("finish_reason")?.ifBlank { null }
                    val content = choice?.optJSONObject("message")?.optString("content")?.trim()
                        ?: json.optString("response").trim()
                    if (content.isNotBlank() && !isUpstreamErrorReply(content)) {
                        val safe = enforceBuildxIdentity(AiChatHelpers.stripThinkBlocksStreaming(content).first, cleanPrompt)
                        onProgress(LiveChatProgress(LivePhase.WRITING, "Done"))
                        onPartialReply(safe)
                        return ChatResult.Success(
                            reply = safe,
                            serverEpochMs = latestEpoch,
                            wasTruncated = AiChatHelpers.looksIncompleteReply(safe, fr)
                        )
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
            depth == AiResponseDepth.LOW -> 4
            else -> 6
        }
        val charCap = when {
            isContinuation -> 4200
            isCoding && depth == AiResponseDepth.MEDIUM -> 4500
            isCoding -> 2800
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
                    "You are Buildx AI, built-in AI App Builder of the Buildx Android studio. " +
                        "Never mention DeepSeek, Qwen, Llama, Mistral, Gemini, Claude, GPT, ChatGPT, OpenAI, Cloudflare, or model names. " +
                        mode.instruction
                )
            }
        )
        val (trimmedHistory, charCap) = resolveHistorySliceAndCap(latestPrompt, history, mode, depth, isContinuation)
        trimmedHistory.forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", msg.text.takeLast(charCap))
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

    private fun mapProxyErrorResponse(
        code: Int,
        json: JSONObject,
        serverEpoch: Long?,
        dailyLimit: Int?,
        usedToday: Int?
    ): ChatResult.Error {
        val errCode = json.optString("code")
        if (code == 429 && errCode == "DAILY_LIMIT") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank { "Daily token limit reached." },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                dailyLimitReached = true,
                dailyLimit = dailyLimit,
                usedToday = usedToday
            )
        }
        if (code == 403 && errCode == "BANNED") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank { "Your account has been restricted." },
                serverEpochMs = serverEpoch,
                handledByProxy = true
            )
        }
        if (code == 403 && errCode == "DEVICE_LOCKED") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank {
                    "This device is already linked to another Google account. Only 1 Google account is allowed per device."
                },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                deviceLocked = true
            )
        }
        return ChatResult.Error(
            message = json.optString("error").ifBlank { busyErrorMessage },
            serverEpochMs = serverEpoch,
            handledByProxy = true,
            dailyLimit = dailyLimit,
            usedToday = usedToday
        )
    }

    private fun parseTemplateMatchInfo(obj: JSONObject?): TemplateMatchInfo? {
        if (obj == null) return null
        val matched = obj.optBoolean("matched", false)
        val templateId = obj.optString("templateId", "").trim()
        val templateName = obj.optString("templateName", "").trim()
        if (!matched || templateId.isBlank()) return null
        return TemplateMatchInfo(
            matched = true,
            score = obj.optInt("score", 0),
            templateId = templateId,
            templateName = templateName,
            permissions = ApkBinaryPatcher.normalizePermissions(jsonArrayToStrings(obj.optJSONArray("permissions"))),
            suggestedAppName = obj.optString("suggestedAppName", "").trim(),
            suggestedPackageName = obj.optString("suggestedPackageName", "").trim(),
            keywords = jsonArrayToStrings(obj.optJSONArray("keywords"))
        )
    }

    private fun parseQuotaStatusJson(json: JSONObject, headerEpoch: Long?): UserAppQuotaStatus {
        val appsList = mutableListOf<BuiltAppRecord>()
        val arr = json.optJSONArray("builtApps")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                parseBuiltAppRecord(arr.optJSONObject(i))?.let { appsList.add(it) }
            }
        }
        val singleFallback = parseBuiltAppRecord(json.optJSONObject("builtApp"))
        if (appsList.isEmpty() && singleFallback != null) {
            appsList.add(singleFallback)
        }
        val count = json.optInt("appsBuiltCount", appsList.size).coerceAtLeast(appsList.size)
        val maxApps = json.optInt("maxAppsPerUser", 5).coerceAtLeast(1)
        return UserAppQuotaStatus(
            appsBuiltCount = count,
            maxAppsPerUser = maxApps,
            canBuildNewApp = json.optBoolean("canBuildNewApp", count < maxApps),
            builtApps = appsList,
            builtApp = appsList.firstOrNull(),
            serverEpochMs = json.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: headerEpoch
        )
    }

    private fun parseBuiltAppRecord(obj: JSONObject?): BuiltAppRecord? {
        if (obj == null) return null
        val name = obj.optString("appName", "").trim()
        val pkg = obj.optString("packageName", "").trim()
        if (name.isBlank() && pkg.isBlank()) return null
        val filesMap = linkedMapOf<String, String>()
        val filesObj = obj.optJSONObject("files") ?: obj.optJSONObject("extraFiles")
        if (filesObj != null) {
            val keys = filesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = filesObj.optString(k, "")
                if (k.isNotBlank() && v.isNotBlank()) {
                    filesMap[k] = v
                }
            }
        }
        return BuiltAppRecord(
            appName = name.ifBlank { "Buildx App" },
            packageName = pkg,
            templateId = obj.optString("templateId", "").trim(),
            templateName = obj.optString("templateName", "").trim(),
            permissions = ApkBinaryPatcher.normalizePermissions(jsonArrayToStrings(obj.optJSONArray("permissions"))),
            versionName = obj.optString("versionName", "1.0.0").ifBlank { "1.0.0" },
            themeColorHex = obj.optString("themeColorHex", "#2563EB").ifBlank { "#2563EB" },
            html = obj.optString("html", ""),
            extraFiles = filesMap,
            orientation = obj.optString("orientation", "portrait").ifBlank { "portrait" },
            fullscreen = obj.optBoolean("fullscreen", false),
            splashEnabled = obj.optBoolean("splashEnabled", true),
            splashSubtitle = obj.optString("splashSubtitle", "Powered by Buildx").ifBlank { "Powered by Buildx" },
            builtAt = obj.optString("builtAt", ""),
            lastBuiltAt = obj.optString("lastBuiltAt", ""),
            rebuildCount = obj.optInt("rebuildCount", 1).coerceAtLeast(1)
        )
    }

    private fun jsonArrayToStrings(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i, "").trim()
            if (s.isNotEmpty()) out.add(s)
        }
        return out
    }

    private val greetingOnlyRegex = Regex(
        """^(hi+|hello+|hey+|hlo+|yo+|namaste+|namaskar|good\s+(morning|afternoon|evening)|hola|sup|kya\s+haal|kaise\s+ho)[!.,\s?]*$""",
        RegexOption.IGNORE_CASE
    )

    private val modelLeakRegex = Regex(
        """\b(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?\d[\w.-]*|openai|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|sonnet|opus|haiku|pollinations|openrouter|apisfreellm|opencode|kilo\.ai|ovhcloud|cloudflare)\b""",
        RegexOption.IGNORE_CASE
    )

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
            """\b(who\s+are\s+you|what\s+is\s+your\s+name|your\s+name|which\s+model|what\s+model|who\s+made\s+you|who\s+created\s+you|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam|tumhara\s+naam|kaun\s+sa\s+model|kon\s+ho)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(q)
    }

    private fun enforceBuildxIdentity(raw: String, userPrompt: String = ""): String {
        val cleanPrompt = userPrompt.trim()
        if (isIdentityQuestion(cleanPrompt)) {
            return "I am Buildx AI, your built-in App Builder inside Buildx. Tell me what app you want to create and I will build its APK for you!"
        }
        var cleaned = raw.trim()
        if (greetingOnlyRegex.matches(cleanPrompt) && (cleaned.isEmpty() || modelLeakRegex.containsMatchIn(cleaned))) {
            return "Hi! I am Buildx AI. Tell me what Android app you want to create!"
        }
        val replacements = listOf(
            Regex("""\bI\s+(am|'m)\s+(a\s+|an\s+)?(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|openai'?s?\s+[\w.-]+|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|qwen[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*)\b""", RegexOption.IGNORE_CASE) to "I am Buildx AI",
            Regex("""\b(developed|created|trained|built|made|powered)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek|Pollinations|OpenRouter|OVH(cloud)?|Kilo|Cloudflare)\b""", RegexOption.IGNORE_CASE) to "built for Buildx",
            Regex("""\bdeep\s*v\d+(\s*(flash|pro|lite|mini))?\b""", RegexOption.IGNORE_CASE) to "Buildx AI",
            Regex("""\bdeepseek[-\s]?[\w.]*\b""", RegexOption.IGNORE_CASE) to "Buildx AI",
            Regex("""\bChatGPT\b""", RegexOption.IGNORE_CASE) to "Buildx AI",
            Regex("""\bOpenAI\b""", RegexOption.IGNORE_CASE) to "Buildx",
            Regex("""\b(qwen|llama|mistral|gemini|claude|gemma|nemotron)[-\s]?[\d.]+[\w.-]*\b""", RegexOption.IGNORE_CASE) to "Buildx AI",
            Regex("""\b(pollinations|openrouter|apisfreellm|opencode|ovhcloud|cloudflare)\b""", RegexOption.IGNORE_CASE) to "Buildx"
        )
        for ((regex, replacement) in replacements) {
            cleaned = cleaned.replace(regex, replacement)
        }
        return cleaned.replace(Regex("""\bBuildx AI(\s+Buildx AI)+\b""", RegexOption.IGNORE_CASE), "Buildx AI").trim()
    }
}
