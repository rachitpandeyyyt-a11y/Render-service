package com.example.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiChatRepository
import com.example.data.AiResponseDepth
import com.example.data.AppClaimResult
import com.example.data.AppCustomizationConfig
import com.example.data.BuiltAppRecord
import com.example.data.ChatMessage
import com.example.data.ChatResult
import com.example.data.CloudDeviceLockResult
import com.example.data.DeviceBindResult
import com.example.data.KeylessMultiProviderChatRepository
import com.example.data.LiveChatProgress
import com.example.data.ParsedBuildxAppSpec
import com.example.data.PreferencesRepository
import com.example.data.PreviewWorkspaceState
import com.example.data.RemoteNotification
import com.example.data.TemplateBundle
import com.example.data.TemplateMatchInfo
import com.example.data.TemplateSummary
import com.example.data.UserAppQuotaStatus
import com.example.data.UserCloudRepository
import com.example.data.UserPreferences
import com.example.data.authStateFlow
import com.example.data.maskEmailForDisplay
import com.example.ui.components.FileShareHelper
import com.example.util.ApkBinaryPatcher
import com.example.util.Web2ApkBuilder
import com.example.util.Web2ApkResult
import com.example.util.WebAppConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class BuildxChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val liveProgress: LiveChatProgress = LiveChatProgress(),
    val errorMessage: String? = null,
    val selectedMode: AiChatMode = AiChatMode.CODER,
    val selectedDepth: AiResponseDepth = AiResponseDepth.MEDIUM,
    val dailyLimit: Int = 40,
    val usedToday: Int = 0,
    val remainingToday: Int = 40,
    val maxPromptChars: Int = 4000,
    val draftPrompt: String = ""
)

data class BuildxApkBuildState(
    val isBuilding: Boolean = false,
    val progressPercent: Int = 0,
    val progressLabel: String = "",
    val lastResult: Web2ApkResult? = null,
    val savedDownloadPath: String? = null,
    val errorMessage: String? = null,
    val activeMessageId: Long? = null,
    val limitReachedApp: BuiltAppRecord? = null
)

data class PreviewDialogState(
    val htmlCode: String,
    val extraAssets: Map<String, ByteArray> = emptyMap(),
    val permissions: List<String> = emptyList()
)

class BuildxViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefsRepo = PreferencesRepository(appContext)
    private val cloudRepo = UserCloudRepository(appContext)
    private val aiRepo: AiChatRepository = KeylessMultiProviderChatRepository(appContext)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _isDarkTheme = MutableStateFlow(false)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _currentUser = MutableStateFlow(Firebase.auth.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isVerifyingDevice = MutableStateFlow(false)
    val isVerifyingDevice: StateFlow<Boolean> = _isVerifyingDevice.asStateFlow()

    private val _authErrorMessage = MutableStateFlow<String?>(null)
    val authErrorMessage: StateFlow<String?> = _authErrorMessage.asStateFlow()

    private val _templates = MutableStateFlow<List<TemplateSummary>>(emptyList())
    val templates: StateFlow<List<TemplateSummary>> = _templates.asStateFlow()

    private val _templatesLoading = MutableStateFlow(false)
    val templatesLoading: StateFlow<Boolean> = _templatesLoading.asStateFlow()

    private val _appQuotaStatus = MutableStateFlow(
        UserAppQuotaStatus(appsBuiltCount = 0, maxAppsPerUser = 5, canBuildNewApp = true, builtApps = emptyList(), builtApp = null)
    )
    val appQuotaStatus: StateFlow<UserAppQuotaStatus> = _appQuotaStatus.asStateFlow()

    private val _notifications = MutableStateFlow<List<RemoteNotification>>(emptyList())
    val notifications: StateFlow<List<RemoteNotification>> = _notifications.asStateFlow()

    private val _unreadNotificationCount = MutableStateFlow(0)
    val unreadNotificationCount: StateFlow<Int> = _unreadNotificationCount.asStateFlow()

    private val _announcementText = MutableStateFlow("")
    val announcementText: StateFlow<String> = _announcementText.asStateFlow()

    private val _maintenanceMode = MutableStateFlow(false)
    val maintenanceMode: StateFlow<Boolean> = _maintenanceMode.asStateFlow()

    private val _chatUiState = MutableStateFlow(BuildxChatUiState())
    val chatUiState: StateFlow<BuildxChatUiState> = _chatUiState.asStateFlow()

    private val _apkBuildState = MutableStateFlow(BuildxApkBuildState())
    val apkBuildState: StateFlow<BuildxApkBuildState> = _apkBuildState.asStateFlow()

    private val _previewHtml = MutableStateFlow<String?>(null)
    val previewHtml: StateFlow<String?> = _previewHtml.asStateFlow()

    private val _previewDialog = MutableStateFlow<PreviewDialogState?>(null)
    val previewDialog: StateFlow<PreviewDialogState?> = _previewDialog.asStateFlow()

    private val _previewWorkspace = MutableStateFlow(PreviewWorkspaceState())
    val previewWorkspace: StateFlow<PreviewWorkspaceState> = _previewWorkspace.asStateFlow()

    private val _customIconBitmap = MutableStateFlow<Bitmap?>(null)
    val customIconBitmap: StateFlow<Bitmap?> = _customIconBitmap.asStateFlow()

    private val _customizationConfig = MutableStateFlow(AppCustomizationConfig())
    val customizationConfig: StateFlow<AppCustomizationConfig> = _customizationConfig.asStateFlow()

    private var activeChatJob: Job? = null
    private var activeBuildJob: Job? = null
    private var previewLoadJob: Job? = null
    private var cachedDeviceId: String = ""
    private var serverDailyLimit: Int = 40
    private var serverMaxApps: Int = 5

    init {
        val bundled = aiRepo.loadBundledTemplates()
        if (bundled.isNotEmpty()) {
            _templates.value = bundled
        }
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _isDarkTheme.value = prefs.darkTheme
                if (_appQuotaStatus.value.builtApps.isEmpty()) {
                    val restoredList = decodeBuiltAppsList(prefs.builtAppsJson).ifEmpty {
                        decodeBuiltAppRecord(prefs.builtAppJson)?.let { listOf(it) } ?: emptyList()
                    }
                    if (restoredList.isNotEmpty()) {
                        val maxApps = serverMaxApps.coerceAtLeast(1)
                        _appQuotaStatus.value = UserAppQuotaStatus(
                            appsBuiltCount = restoredList.size,
                            maxAppsPerUser = maxApps,
                            canBuildNewApp = restoredList.size < maxApps,
                            builtApps = restoredList,
                            builtApp = restoredList.firstOrNull()
                        )
                    }
                }
                recomputeUnreadNotifications()
                recomputeDisplayedTokens(prefs)
            }
        }

        viewModelScope.launch {
            aiRepo.warmUpServer()
            syncRemoteConfigAndTemplates()
            syncNotifications()
        }

        viewModelScope.launch {
            Firebase.auth.authStateFlow().collect { user ->
                _currentUser.value = user
                if (user != null) {
                    onAuthenticatedUserObserved(user)
                } else {
                    _isVerifyingDevice.value = false
                }
            }
        }
    }

    private suspend fun getOrCreateDeviceId(): String {
        if (cachedDeviceId.isNotBlank()) return cachedDeviceId
        @SuppressLint("HardwareIds")
        val androidId = runCatching {
            Settings.Secure.getString(appContext.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().trim()
        val resolved = if (androidId.length >= 8 && androidId != "9774d56d682e549c") {
            "bx_$androidId"
        } else {
            val saved = preferences.value.fallbackDeviceId
            if (saved.length >= 8) saved else {
                val created = "bx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                prefsRepo.setFallbackDeviceId(created)
                created
            }
        }
        cachedDeviceId = resolved
        return resolved
    }

    private fun onAuthenticatedUserObserved(user: FirebaseUser) {
        viewModelScope.launch {
            _isVerifyingDevice.value = true
            val deviceId = getOrCreateDeviceId()

            val localBoundUid = preferences.value.boundUid
            val localBoundEmail = preferences.value.boundEmailMasked
            if (localBoundUid.isNotBlank() && localBoundUid != user.uid) {
                val hint = localBoundEmail.ifBlank { "another Google account" }
                _authErrorMessage.value = "This device is linked to $hint. Only 1 Google account is allowed per device."
                _isVerifyingDevice.value = false
                Firebase.auth.signOut()
                return@launch
            }

            when (val proxyBind = aiRepo.verifyDeviceBinding(deviceId)) {
                is DeviceBindResult.Locked -> {
                    _authErrorMessage.value = proxyBind.message
                    _isVerifyingDevice.value = false
                    Firebase.auth.signOut()
                    return@launch
                }
                is DeviceBindResult.Banned -> {
                    _authErrorMessage.value = proxyBind.message
                    _isVerifyingDevice.value = false
                    Firebase.auth.signOut()
                    return@launch
                }
                DeviceBindResult.Allowed, DeviceBindResult.Unavailable -> Unit
            }

            when (val cloudLock = cloudRepo.verifyOrClaimDeviceLock(user, deviceId)) {
                is CloudDeviceLockResult.Locked -> {
                    _authErrorMessage.value = "This device is linked to ${cloudLock.boundEmailMasked}. Only 1 Google account is allowed per phone."
                    _isVerifyingDevice.value = false
                    Firebase.auth.signOut()
                    return@launch
                }
                is CloudDeviceLockResult.Allowed, is CloudDeviceLockResult.Unavailable -> Unit
            }

            prefsRepo.bindDeviceAccount(user.uid, maskEmailForDisplay(user.email))
            prefsRepo.setChatUserId(user.uid)
            val dateKey = PreferencesRepository.utcDateKeyFor(System.currentTimeMillis())
            cloudRepo.ensureUserDocument(user, dateKey)
            _authErrorMessage.value = null
            _isVerifyingDevice.value = false

            refreshAllStudioData()
        }
    }

    fun clearAuthError() {
        _authErrorMessage.value = null
    }

    fun refreshAllStudioData() {
        viewModelScope.launch {
            syncRemoteConfigAndTemplates()
            syncNotifications()
            syncUserChatAndAppStatus()
        }
    }

    private suspend fun syncRemoteConfigAndTemplates() {
        _templatesLoading.value = true
        val config = aiRepo.fetchRemoteConfig()
        if (config != null) {
            serverDailyLimit = config.dailyLimit
            serverMaxApps = config.maxAppsPerUser
            _maintenanceMode.value = config.maintenanceMode
            _announcementText.value = config.announcementText
            config.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
            _chatUiState.update {
                it.copy(
                    dailyLimit = config.dailyLimit,
                    maxPromptChars = config.maxPromptChars
                )
            }
        }
        val list = aiRepo.fetchTemplates()
        if (list.isNotEmpty()) {
            _templates.value = list
        }
        _templatesLoading.value = false
        recomputeDisplayedTokens(preferences.value)
    }

    private suspend fun syncNotifications() {
        val payload = aiRepo.fetchNotifications() ?: return
        _notifications.value = payload.notifications
        if (payload.announcementText.isNotBlank()) {
            _announcementText.value = payload.announcementText
        }
        recomputeUnreadNotifications()
    }

    private fun recomputeUnreadNotifications() {
        val readIds = preferences.value.readNotificationIds
        _unreadNotificationCount.value = _notifications.value.count { it.id !in readIds }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            val ids = _notifications.value.map { it.id }
            prefsRepo.markNotificationIdsRead(ids)
            _unreadNotificationCount.value = 0
        }
    }

    private suspend fun syncUserChatAndAppStatus() {
        val deviceId = getOrCreateDeviceId()
        val chatStatus = aiRepo.fetchChatStatus(deviceId)
        if (chatStatus != null) {
            serverDailyLimit = chatStatus.dailyLimit
            chatStatus.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
            prefsRepo.syncProxyChatUsage(chatStatus.dateKey, chatStatus.usedToday)
            _chatUiState.update {
                it.copy(
                    dailyLimit = chatStatus.dailyLimit,
                    usedToday = chatStatus.usedToday,
                    remainingToday = chatStatus.remainingToday,
                    maxPromptChars = chatStatus.maxPromptChars
                )
            }
        }
        val quota = aiRepo.fetchAppQuotaStatus(deviceId)
        if (quota != null) {
            serverMaxApps = quota.maxAppsPerUser.coerceAtLeast(1)
            _appQuotaStatus.value = quota
            persistBuiltAppsList(quota.builtApps)
        }
    }

    private suspend fun persistBuiltAppsList(apps: List<BuiltAppRecord>) {
        if (apps.isEmpty()) {
            prefsRepo.saveBuiltAppsCache("")
            prefsRepo.saveBuiltAppCache("")
        } else {
            prefsRepo.saveBuiltAppsCache(encodeBuiltAppsList(apps))
            prefsRepo.saveBuiltAppCache(encodeBuiltAppRecord(apps.first()))
        }
    }

    private fun recomputeDisplayedTokens(prefs: UserPreferences) {
        val today = PreferencesRepository.utcDateKeyFor(System.currentTimeMillis())
        val used = if (prefs.proxyChatDateKey == today) {
            prefs.proxyChatUsedToday
        } else if (prefs.chatDateKey == today) {
            prefs.chatCountToday
        } else {
            0
        }
        val limit = serverDailyLimit.coerceAtLeast(1)
        _chatUiState.update {
            it.copy(
                dailyLimit = limit,
                usedToday = used.coerceAtLeast(0),
                remainingToday = (limit - used).coerceAtLeast(0)
            )
        }
    }

    fun toggleDarkTheme() {
        viewModelScope.launch {
            prefsRepo.setDarkTheme(!_isDarkTheme.value)
        }
    }

    fun setChatMode(mode: AiChatMode) {
        _chatUiState.update { it.copy(selectedMode = mode) }
    }

    fun setChatDepth(depth: AiResponseDepth) {
        _chatUiState.update { it.copy(selectedDepth = depth) }
    }

    fun setDraftPrompt(text: String) {
        _chatUiState.update { it.copy(draftPrompt = text) }
    }

    fun clearChat() {
        activeChatJob?.cancel()
        _chatUiState.update {
            it.copy(
                messages = emptyList(),
                isSending = false,
                liveProgress = LiveChatProgress(),
                errorMessage = null
            )
        }
    }

    fun stopGeneration() {
        activeChatJob?.cancel()
        activeChatJob = null
        _chatUiState.update { state ->
            val finalized = state.messages.map { msg ->
                if (msg.isStreaming) {
                    val spec = if (!msg.isUser) {
                        AiChatHelpers.parseBuildxAppSpec(msg.text, msg.templateMatch, _templates.value)
                    } else null
                    msg.copy(isStreaming = false, appSpec = spec ?: msg.appSpec)
                } else msg
            }
            state.copy(
                messages = finalized,
                isSending = false,
                liveProgress = LiveChatProgress()
            )
        }
    }

    fun selectBuilderTab(tabIndex: Int) {
        _previewWorkspace.update { it.copy(selectedTab = tabIndex.coerceIn(0, 1)) }
    }

    fun openTemplateInPreview(template: TemplateSummary, switchToPreviewTab: Boolean = true) {
        val cleanPkg = ApkBinaryPatcher.sanitizePackageName("", template.name)
        val initialSpec = ParsedBuildxAppSpec(
            appName = template.name,
            packageName = cleanPkg,
            matchedTemplateId = template.id,
            matchedTemplateName = template.name,
            permissions = template.permissions
        )
        previewLoadJob?.cancel()
        _previewWorkspace.update {
            PreviewWorkspaceState(
                selectedTab = if (switchToPreviewTab) 1 else it.selectedTab,
                activeSpec = initialSpec,
                htmlCode = null,
                isLoading = true,
                errorMessage = null
            )
        }
        previewLoadJob = viewModelScope.launch {
            val res = aiRepo.fetchTemplateBundle(template.id, template.name, cleanPkg)
            res.fold(
                onSuccess = { bundle ->
                    val html = bundle.indexHtmlText().orEmpty()
                    val extras = bundle.toExtraAssetsMap()
                    val textScan = buildString {
                        appendLine(html)
                        extras.forEach { (k, v) ->
                            if (k.endsWith(".js", true) || k.endsWith(".mjs", true)) appendLine(v.toString(Charsets.UTF_8))
                        }
                    }
                    val perms = ApkBinaryPatcher.normalizePermissions(
                        template.permissions + bundle.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(textScan)
                    )
                    val loadedSpec = initialSpec.copy(permissions = perms, inlineHtml = html.ifBlank { null })
                    syncCustomizationFromSpec(loadedSpec)
                    _previewWorkspace.update { cur ->
                        cur.copy(
                            activeSpec = loadedSpec,
                            htmlCode = html.ifBlank { null },
                            extraAssets = extras,
                            isLoading = false,
                            errorMessage = if (html.isBlank()) "Template has no main entry screen." else null
                        )
                    }
                },
                onFailure = { err ->
                    _previewWorkspace.update { cur ->
                        cur.copy(
                            isLoading = false,
                            errorMessage = err.localizedMessage ?: "Failed to load template preview."
                        )
                    }
                }
            )
        }
    }

    fun openBuiltAppInAiStudio(builtApp: BuiltAppRecord, targetTab: Int = 0) {
        val loadedSpec = ParsedBuildxAppSpec(
            appName = builtApp.appName,
            packageName = builtApp.packageName,
            versionName = builtApp.versionName,
            themeColorHex = builtApp.themeColorHex,
            matchedTemplateId = builtApp.templateId.ifBlank { null },
            matchedTemplateName = builtApp.templateName.ifBlank { null },
            permissions = builtApp.permissions,
            inlineHtml = builtApp.html.ifBlank { null },
            extraFiles = builtApp.extraFiles,
            orientation = builtApp.orientation,
            fullscreen = builtApp.fullscreen,
            splashEnabled = builtApp.splashEnabled,
            splashSubtitle = builtApp.splashSubtitle
        )
        syncCustomizationFromSpec(loadedSpec)
        val existingExtraAssets = builtApp.toExtraAssetsMap()
        val hasInline = builtApp.html.isNotBlank()
        previewLoadJob?.cancel()
        _previewWorkspace.value = PreviewWorkspaceState(
            selectedTab = targetTab.coerceIn(0, 1),
            activeSpec = loadedSpec,
            htmlCode = builtApp.html.ifBlank { null },
            extraAssets = existingExtraAssets,
            isLoading = !hasInline && builtApp.templateId.isNotBlank(),
            errorMessage = null
        )

        if (builtApp.templateId.isNotBlank() && (!hasInline || existingExtraAssets.isEmpty())) {
            previewLoadJob = viewModelScope.launch {
                val res = aiRepo.fetchTemplateBundle(
                    templateId = builtApp.templateId,
                    appName = builtApp.appName,
                    packageName = builtApp.packageName
                )
                res.onSuccess { bundle ->
                    val html = builtApp.html.ifBlank { bundle.indexHtmlText().orEmpty() }
                    val mergedExtras = LinkedHashMap<String, ByteArray>().apply {
                        putAll(bundle.toExtraAssetsMap())
                        putAll(existingExtraAssets)
                    }
                    val perms = ApkBinaryPatcher.normalizePermissions(
                        builtApp.permissions + bundle.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(html)
                    )
                    _previewWorkspace.update { cur ->
                        if (cur.activeSpec?.packageName != builtApp.packageName) cur
                        else cur.copy(
                            activeSpec = loadedSpec.copy(permissions = perms, inlineHtml = html.ifBlank { null }),
                            htmlCode = html.ifBlank { null },
                            extraAssets = mergedExtras,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }.onFailure { err ->
                    _previewWorkspace.update { cur ->
                        cur.copy(
                            isLoading = false,
                            errorMessage = if (cur.htmlCode.isNullOrBlank()) {
                                err.localizedMessage ?: "Could not load project modules."
                            } else null
                        )
                    }
                }
            }
        }
    }

    fun openSpecInPreviewTab(spec: ParsedBuildxAppSpec, switchToPreviewTab: Boolean = true) {
        previewLoadJob?.cancel()
        syncCustomizationFromSpec(spec)
        val inline = spec.inlineHtml?.trim()?.takeIf { it.isNotEmpty() }
        val specExtraAssets = spec.toExtraAssetsMap()
        if (inline != null) {
            val allScan = buildString {
                appendLine(inline)
                spec.extraFiles.values.forEach { appendLine(it) }
            }
            val perms = ApkBinaryPatcher.normalizePermissions(
                spec.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(allScan)
            )
            _previewWorkspace.update { cur ->
                val baseExtras = if (cur.activeSpec?.matchedTemplateId == spec.matchedTemplateId) cur.extraAssets else emptyMap()
                val mergedExtras = LinkedHashMap<String, ByteArray>().apply {
                    putAll(baseExtras)
                    putAll(specExtraAssets)
                }
                PreviewWorkspaceState(
                    selectedTab = if (switchToPreviewTab) 1 else cur.selectedTab,
                    activeSpec = spec.copy(permissions = perms, inlineHtml = inline),
                    htmlCode = inline,
                    extraAssets = mergedExtras,
                    isLoading = false,
                    errorMessage = null
                )
            }
            return
        }

        val tplId = spec.matchedTemplateId
        if (!tplId.isNullOrBlank()) {
            _previewWorkspace.update { cur ->
                PreviewWorkspaceState(
                    selectedTab = if (switchToPreviewTab) 1 else cur.selectedTab,
                    activeSpec = spec,
                    htmlCode = null,
                    isLoading = true,
                    errorMessage = null
                )
            }
            previewLoadJob = viewModelScope.launch {
                val res = aiRepo.fetchTemplateBundle(tplId, spec.appName, spec.normalizedPackage())
                res.fold(
                    onSuccess = { bundle ->
                        val html = bundle.indexHtmlText().orEmpty()
                        val mergedExtras = LinkedHashMap<String, ByteArray>().apply {
                            putAll(bundle.toExtraAssetsMap())
                            putAll(specExtraAssets)
                        }
                        val perms = ApkBinaryPatcher.normalizePermissions(
                            spec.permissions + bundle.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(html)
                        )
                        _previewWorkspace.update { cur ->
                            cur.copy(
                                activeSpec = spec.copy(permissions = perms, inlineHtml = html.ifBlank { null }),
                                htmlCode = html.ifBlank { null },
                                extraAssets = mergedExtras,
                                isLoading = false,
                                errorMessage = if (html.isBlank()) "Template has no main entry screen." else null
                            )
                        }
                    },
                    onFailure = { err ->
                        _previewWorkspace.update { cur ->
                            cur.copy(
                                isLoading = false,
                                errorMessage = err.localizedMessage ?: "Failed to load template."
                            )
                        }
                    }
                )
            }
        }
    }

    fun previewBuiltApp(builtApp: BuiltAppRecord) {
        val extras = builtApp.toExtraAssetsMap()
        if (builtApp.html.isNotBlank()) {
            openHtmlPreview(builtApp.html, extras, builtApp.permissions)
            return
        }
        if (builtApp.templateId.isNotBlank()) {
            viewModelScope.launch {
                val res = aiRepo.fetchTemplateBundle(
                    templateId = builtApp.templateId,
                    appName = builtApp.appName,
                    packageName = builtApp.packageName
                )
                res.onSuccess { bundle ->
                    val html = bundle.indexHtmlText().orEmpty()
                    if (html.isNotBlank()) {
                        val mergedExtras = LinkedHashMap<String, ByteArray>().apply {
                            putAll(bundle.toExtraAssetsMap())
                            putAll(extras)
                        }
                        openHtmlPreview(
                            html = html,
                            extraAssets = mergedExtras,
                            permissions = ApkBinaryPatcher.normalizePermissions(builtApp.permissions + bundle.permissions)
                        )
                    } else {
                        Toast.makeText(appContext, "No launch screen found in saved project.", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(appContext, "Could not load app preview.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun setCustomAppIconUri(uri: Uri?) {
        if (uri == null) {
            _customIconBitmap.value = null
            _customizationConfig.update { it.copy(customIconLabel = null) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }?.let { decoded ->
                    val maxSide = 512
                    if (decoded.width > maxSide || decoded.height > maxSide) {
                        val scale = maxSide.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                        Bitmap.createScaledBitmap(
                            decoded,
                            (decoded.width * scale).toInt().coerceAtLeast(48),
                            (decoded.height * scale).toInt().coerceAtLeast(48),
                            true
                        )
                    } else {
                        decoded
                    }
                }
            }.getOrNull()
            if (bmp != null) {
                _customIconBitmap.value = bmp
                _customizationConfig.update { it.copy(customIconLabel = "Custom Icon Selected") }
            }
        }
    }

    fun clearCustomAppIcon() {
        _customIconBitmap.value = null
        _customizationConfig.update { it.copy(customIconLabel = null) }
    }

    fun updateCustomizationConfig(config: AppCustomizationConfig) {
        _customizationConfig.value = config
    }

    private fun syncCustomizationFromSpec(spec: ParsedBuildxAppSpec) {
        _customizationConfig.update { cur ->
            cur.copy(
                appName = spec.appName,
                packageName = spec.normalizedPackage(),
                versionName = spec.versionName.ifBlank { "1.0.0" },
                themeColorHex = spec.themeColorHex.ifBlank { "#2563EB" },
                orientation = spec.orientation,
                fullscreen = spec.fullscreen,
                splashEnabled = spec.splashEnabled,
                splashSubtitle = spec.splashSubtitle.ifBlank { "Powered by Buildx" }
            )
        }
    }

    private fun shouldAttachActiveHtml(
        prompt: String,
        workspace: PreviewWorkspaceState,
        forceEdit: Boolean
    ): Boolean {
        if (workspace.htmlCode.isNullOrBlank()) return false
        if (forceEdit) return true
        if (AiChatHelpers.isFollowUpFixRequest(prompt)) return true
        val lower = prompt.lowercase()
        val explicitEditCue = Regex(
            """\b(this\s+app|current\s+app|current\s+template|this\s+template|above\s+app|edit|customize|customise|redesign|isme|isko|ise|is\s+app|color\s+change|theme\s+change|button\s+add)\b""",
            RegexOption.IGNORE_CASE
        )
        return explicitEditCue.containsMatchIn(lower)
    }

    fun sendChatMessage(rawInput: String, forceEditActiveHtml: Boolean = false) {
        val clean = rawInput.trim().take(_chatUiState.value.maxPromptChars)
        if (clean.isEmpty() || _chatUiState.value.isSending) return
        val user = _currentUser.value ?: return

        val stateSnapshot = _chatUiState.value
        val workspaceSnapshot = _previewWorkspace.value
        val attachHtml = shouldAttachActiveHtml(clean, workspaceSnapshot, forceEditActiveHtml)
        val effectiveMode = if (forceEditActiveHtml) AiChatMode.CODER else stateSnapshot.selectedMode
        val estimatedCost = AiChatHelpers.estimateChatTokenCost(clean, effectiveMode, stateSnapshot.selectedDepth)
        if (stateSnapshot.remainingToday <= 0) {
            _chatUiState.update {
                it.copy(errorMessage = "Daily AI token limit reached (${stateSnapshot.dailyLimit} tokens/day). Try again tomorrow.")
            }
            return
        }

        if (forceEditActiveHtml) {
            _previewWorkspace.update { it.copy(selectedTab = 0) }
        }

        val userMsgId = System.currentTimeMillis()
        val assistantMsgId = userMsgId + 1L
        val historyBefore = stateSnapshot.messages
        val userMsg = ChatMessage(id = userMsgId, text = clean, isUser = true, quotaCost = estimatedCost)
        val placeholderAssistant = ChatMessage(
            id = assistantMsgId,
            text = "",
            isUser = false,
            isStreaming = true
        )

        _chatUiState.update {
            it.copy(
                selectedMode = effectiveMode,
                messages = it.messages + userMsg + placeholderAssistant,
                isSending = true,
                errorMessage = null,
                draftPrompt = if (forceEditActiveHtml) it.draftPrompt else "",
                liveProgress = LiveChatProgress(
                    statusText = if (attachHtml) "Customizing your app with Buildx AI..." else "Checking templates & preparing Buildx AI..."
                )
            )
        }

        val workspaceTextFiles = if (attachHtml) {
            buildMap {
                workspaceSnapshot.activeSpec?.extraFiles?.forEach { (k, v) -> put(k, v) }
                workspaceSnapshot.extraAssets.forEach { (k, bytes) ->
                    val low = k.lowercase()
                    if ((low.endsWith(".css") || low.endsWith(".js") || low.endsWith(".mjs") || low.endsWith(".json")) && !containsKey(k)) {
                        put(k, bytes.toString(Charsets.UTF_8))
                    }
                }
            }
        } else emptyMap()

        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val result = aiRepo.sendMessage(
                userPrompt = clean,
                history = historyBefore,
                userId = user.uid,
                deviceId = deviceId,
                mode = effectiveMode,
                depth = stateSnapshot.selectedDepth,
                currentHtml = if (attachHtml) workspaceSnapshot.htmlCode else null,
                currentFiles = workspaceTextFiles,
                selectedTemplateId = if (attachHtml) workspaceSnapshot.activeSpec?.matchedTemplateId else null,
                onStatusUpdate = { status ->
                    _chatUiState.update { st ->
                        st.copy(liveProgress = st.liveProgress.copy(statusText = status))
                    }
                },
                onProgress = { progress ->
                    _chatUiState.update { st -> st.copy(liveProgress = progress) }
                },
                onPartialReply = { partial ->
                    _chatUiState.update { st ->
                        val updated = st.messages.map { m ->
                            if (m.id == assistantMsgId) m.copy(text = partial, isStreaming = true) else m
                        }
                        st.copy(messages = updated)
                    }
                }
            )
            handleChatTurnResult(assistantMsgId, result, estimatedCost)
        }
    }

    fun continueChatMessage(messageId: Long) {
        if (_chatUiState.value.isSending) return
        val user = _currentUser.value ?: return
        val state = _chatUiState.value
        val targetMsg = state.messages.firstOrNull { it.id == messageId && !it.isUser } ?: return
        val historyUpTo = state.messages.takeWhile { it.id != messageId }

        _chatUiState.update { st ->
            st.copy(
                isSending = true,
                errorMessage = null,
                messages = st.messages.map { m -> if (m.id == messageId) m.copy(isStreaming = true) else m }
            )
        }

        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val result = aiRepo.continueMessage(
                history = historyUpTo,
                partialReply = targetMsg.text,
                mode = state.selectedMode,
                depth = state.selectedDepth,
                userId = user.uid,
                deviceId = deviceId,
                onStatusUpdate = { status ->
                    _chatUiState.update { st -> st.copy(liveProgress = st.liveProgress.copy(statusText = status)) }
                },
                onProgress = { progress ->
                    _chatUiState.update { st -> st.copy(liveProgress = progress) }
                },
                onPartialReply = { partial ->
                    _chatUiState.update { st ->
                        st.copy(messages = st.messages.map { m -> if (m.id == messageId) m.copy(text = partial) else m })
                    }
                }
            )
            handleChatTurnResult(messageId, result, 4)
        }
    }

    fun regenerateLast() {
        val state = _chatUiState.value
        if (state.isSending) return
        val lastUserIdx = state.messages.indexOfLast { it.isUser }
        if (lastUserIdx < 0) return
        val lastPrompt = state.messages[lastUserIdx].text
        val trimmed = state.messages.take(lastUserIdx)
        _chatUiState.update { it.copy(messages = trimmed) }
        sendChatMessage(lastPrompt)
    }

    private suspend fun handleChatTurnResult(
        assistantMsgId: Long,
        result: ChatResult,
        fallbackCost: Int
    ) {
        when (result) {
            is ChatResult.Success -> {
                val parsedSpec = AiChatHelpers.parseBuildxAppSpec(
                    replyText = result.reply,
                    templateMatch = result.templateMatch,
                    availableTemplates = _templates.value
                )
                val charged = result.tokensCharged ?: fallbackCost
                result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                val dateKey = PreferencesRepository.utcDateKeyFor(result.serverEpochMs ?: System.currentTimeMillis())
                if (result.usedToday != null) {
                    prefsRepo.syncProxyChatUsage(dateKey, result.usedToday)
                }
                if (parsedSpec != null && parsedSpec.isReadyToBuild) {
                    openSpecInPreviewTab(parsedSpec, switchToPreviewTab = false)
                }
                _chatUiState.update { st ->
                    val newLimit = result.dailyLimit ?: st.dailyLimit
                    val newUsed = result.usedToday ?: (st.usedToday + charged)
                    st.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        dailyLimit = newLimit,
                        usedToday = newUsed,
                        remainingToday = (newLimit - newUsed).coerceAtLeast(0),
                        messages = st.messages.map { msg ->
                            if (msg.id == assistantMsgId) {
                                msg.copy(
                                    text = result.reply,
                                    isStreaming = false,
                                    quotaCost = charged,
                                    templateMatch = result.templateMatch ?: msg.templateMatch,
                                    appSpec = parsedSpec
                                )
                            } else msg
                        }
                    )
                }
            }
            is ChatResult.Error -> {
                result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                if (result.deviceLocked) {
                    _authErrorMessage.value = result.message
                    Firebase.auth.signOut()
                }
                _chatUiState.update { st ->
                    val newLimit = result.dailyLimit ?: st.dailyLimit
                    val newUsed = result.usedToday ?: st.usedToday
                    st.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        errorMessage = result.message,
                        dailyLimit = newLimit,
                        usedToday = newUsed,
                        remainingToday = (newLimit - newUsed).coerceAtLeast(0),
                        messages = st.messages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                            .map { m -> if (m.id == assistantMsgId) m.copy(isStreaming = false) else m }
                    )
                }
            }
        }
    }

    fun submitAiReport(messageSnippet: String, reason: String, note: String) {
        viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val res = aiRepo.submitReport(messageSnippet, reason, note, deviceId)
            cloudRepo.submitAiReport(messageSnippet, reason, note)
            val msg = if (res.isSuccess) "Report submitted. Thank you!" else "Saved report feedback."
            Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun buildApkFromSpec(
        spec: ParsedBuildxAppSpec,
        customAppName: String? = null,
        customPackageName: String? = null,
        customization: AppCustomizationConfig? = null,
        messageId: Long? = null
    ) {
        if (_apkBuildState.value.isBuilding) return
        val activeCust = customization ?: _customizationConfig.value
        val cleanName = customAppName?.trim()?.ifBlank { null }
            ?: activeCust.appName.trim().ifBlank { null }
            ?: spec.appName.ifBlank { "Buildx App" }
        val cleanPackage = ApkBinaryPatcher.sanitizePackageName(
            customPackageName?.trim()?.ifBlank { null }
                ?: activeCust.packageName.trim().ifBlank { null }
                ?: spec.packageName,
            cleanName
        )
        val mergedTheme = activeCust.themeColorHex.takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }
            ?: spec.themeColorHex
        val mergedVersion = activeCust.versionName.trim().ifBlank { spec.versionName.ifBlank { "1.0.0" } }
        val mergedOrientation = activeCust.orientation.ifBlank { spec.orientation }
        val mergedSplashSub = activeCust.splashSubtitle.trim().ifBlank { spec.splashSubtitle.ifBlank { "Powered by Buildx" } }

        val effectiveSpec = spec.copy(
            appName = cleanName.take(30),
            packageName = cleanPackage,
            versionName = mergedVersion,
            themeColorHex = mergedTheme,
            orientation = mergedOrientation,
            fullscreen = activeCust.fullscreen,
            splashEnabled = activeCust.splashEnabled,
            splashSubtitle = mergedSplashSub
        )

        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            val currentCount = _appQuotaStatus.value.appsBuiltCount
            val currentMax = _appQuotaStatus.value.maxAppsPerUser.coerceAtLeast(1)
            _apkBuildState.value = BuildxApkBuildState(
                isBuilding = true,
                progressPercent = 6,
                progressLabel = "Verifying project slot ($currentCount/$currentMax)...",
                activeMessageId = messageId
            )

            val deviceId = getOrCreateDeviceId()
            val extraAssets = LinkedHashMap<String, ByteArray>()
            val workspace = _previewWorkspace.value
            if (workspace.activeSpec?.packageName == effectiveSpec.packageName ||
                workspace.activeSpec?.matchedTemplateId == effectiveSpec.matchedTemplateId
            ) {
                extraAssets.putAll(workspace.extraAssets)
            }
            extraAssets.putAll(effectiveSpec.toExtraAssetsMap())

            var htmlForClaim = effectiveSpec.inlineHtml.orEmpty()
            var mergedPermissions = ApkBinaryPatcher.normalizePermissions(effectiveSpec.permissions)
            var finalTemplateName = effectiveSpec.matchedTemplateName

            // Step 1: Enforce per-user project slots on backend
            when (val claim = aiRepo.claimBuiltApp(deviceId, effectiveSpec, htmlForClaim)) {
                is AppClaimResult.Success -> {
                    val updatedStatus = if (!aiRepo.usesServerProxy) {
                        mergeLocalProjectClaim(claim.status.builtApp)
                    } else {
                        claim.status
                    }
                    _appQuotaStatus.value = updatedStatus
                    persistBuiltAppsList(updatedStatus.builtApps)
                }
                is AppClaimResult.LimitReached -> {
                    if (claim.existingApp != null && _appQuotaStatus.value.builtApps.isEmpty()) {
                        val fallbackStatus = UserAppQuotaStatus(
                            appsBuiltCount = 1,
                            maxAppsPerUser = serverMaxApps,
                            canBuildNewApp = false,
                            builtApps = listOf(claim.existingApp),
                            builtApp = claim.existingApp
                        )
                        _appQuotaStatus.value = fallbackStatus
                        persistBuiltAppsList(fallbackStatus.builtApps)
                    }
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = claim.message,
                        activeMessageId = messageId,
                        limitReachedApp = claim.existingApp ?: _appQuotaStatus.value.builtApps.firstOrNull()
                    )
                    return@launch
                }
                is AppClaimResult.DeviceLocked -> {
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = claim.message,
                        activeMessageId = messageId
                    )
                    _authErrorMessage.value = claim.message
                    Firebase.auth.signOut()
                    return@launch
                }
                is AppClaimResult.Banned -> {
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = claim.message,
                        activeMessageId = messageId
                    )
                    Firebase.auth.signOut()
                    return@launch
                }
                is AppClaimResult.Error -> {
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = claim.message,
                        activeMessageId = messageId
                    )
                    return@launch
                }
            }

            // Step 2: Fetch template bundle if template-backed
            if (effectiveSpec.isTemplateBacked && !effectiveSpec.matchedTemplateId.isNullOrBlank()) {
                _apkBuildState.update {
                    it.copy(progressPercent = 18, progressLabel = "Loading ${effectiveSpec.matchedTemplateName ?: "template"} modules...")
                }
                val bundleRes = aiRepo.fetchTemplateBundle(
                    templateId = effectiveSpec.matchedTemplateId,
                    appName = effectiveSpec.appName,
                    packageName = effectiveSpec.packageName
                )
                val bundle: TemplateBundle? = bundleRes.getOrNull()
                if (bundle != null) {
                    val mergedTemplate = LinkedHashMap<String, ByteArray>()
                    mergedTemplate.putAll(bundle.toExtraAssetsMap())
                    mergedTemplate.putAll(extraAssets)
                    extraAssets.clear()
                    extraAssets.putAll(mergedTemplate)
                    mergedPermissions = ApkBinaryPatcher.normalizePermissions(mergedPermissions + bundle.permissions)
                    if (htmlForClaim.isBlank()) {
                        htmlForClaim = bundle.indexHtmlText().orEmpty()
                    }
                    if (finalTemplateName.isNullOrBlank()) finalTemplateName = bundle.name
                } else if (htmlForClaim.isBlank() && extraAssets.isEmpty()) {
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = bundleRes.exceptionOrNull()?.message ?: "Could not load template modules.",
                        activeMessageId = messageId
                    )
                    return@launch
                }
            }

            val allCodeToScan = buildString {
                if (htmlForClaim.isNotBlank()) appendLine(htmlForClaim)
                extraAssets.forEach { (k, v) ->
                    val low = k.lowercase()
                    if (low.endsWith(".html") || low.endsWith(".js") || low.endsWith(".mjs") || low.endsWith(".json")) {
                        appendLine(v.toString(Charsets.UTF_8))
                    }
                }
            }
            if (allCodeToScan.isNotBlank()) {
                mergedPermissions = ApkBinaryPatcher.normalizePermissions(
                    mergedPermissions + ApkBinaryPatcher.detectPermissionsFromHtml(allCodeToScan)
                )
            }

            if (extraAssets.isEmpty() && htmlForClaim.isBlank()) {
                _apkBuildState.value = BuildxApkBuildState(
                    isBuilding = false,
                    errorMessage = "No app code or template modules found in this project.",
                    activeMessageId = messageId
                )
                return@launch
            }

            // Step 3: Build & sign APK purely on-device
            val existingMatch = _appQuotaStatus.value.builtApps.firstOrNull { it.packageName == effectiveSpec.packageName }
            val webConfig = WebAppConfig(
                appName = effectiveSpec.appName,
                url = "https://localhost/",
                packageName = effectiveSpec.packageName,
                versionName = effectiveSpec.versionName.ifBlank { "1.0.0" },
                versionCode = (existingMatch?.rebuildCount ?: 1).coerceAtLeast(1),
                themeColorHex = effectiveSpec.themeColorHex,
                splashEnabled = effectiveSpec.splashEnabled,
                splashSubtitle = effectiveSpec.splashSubtitle.ifBlank {
                    finalTemplateName?.let { "Powered by Buildx • $it" } ?: "Powered by Buildx"
                },
                splashDurationMs = 750,
                orientation = effectiveSpec.orientation,
                fullscreen = effectiveSpec.fullscreen,
                showToolbar = false,
                showProgressBar = false,
                pullToRefresh = false,
                permissions = mergedPermissions
            )

            val iconToUse = _customIconBitmap.value
            val buildOutcome = withContext(Dispatchers.IO) {
                runCatching {
                    Web2ApkBuilder.buildApk(
                        context = appContext,
                        rawConfig = webConfig,
                        customIcon = iconToUse,
                        inlineHtmlContent = htmlForClaim.ifBlank { null },
                        extraAssetFiles = extraAssets,
                        onProgress = { pct, label ->
                            val scaled = 22 + ((pct * 78) / 100)
                            _apkBuildState.update { st ->
                                st.copy(progressPercent = scaled.coerceIn(22, 100), progressLabel = label)
                            }
                        }
                    )
                }
            }

            buildOutcome.fold(
                onSuccess = { apkRes ->
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        progressPercent = 100,
                        progressLabel = "APK signed & ready!",
                        lastResult = apkRes,
                        activeMessageId = messageId
                    )
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = err.localizedMessage ?: "APK build failed.",
                        activeMessageId = messageId
                    )
                }
            )
        }
    }

    private fun mergeLocalProjectClaim(claimed: BuiltAppRecord?): UserAppQuotaStatus {
        val current = _appQuotaStatus.value
        val existingList = current.builtApps.toMutableList()
        if (claimed != null) {
            val idx = existingList.indexOfFirst { it.packageName == claimed.packageName }
            if (idx >= 0) {
                val prev = existingList[idx]
                existingList[idx] = claimed.copy(rebuildCount = prev.rebuildCount + 1)
            } else {
                existingList.add(0, claimed)
            }
        }
        val maxApps = serverMaxApps.coerceAtLeast(5)
        return UserAppQuotaStatus(
            appsBuiltCount = existingList.size,
            maxAppsPerUser = maxApps,
            canBuildNewApp = existingList.size < maxApps,
            builtApps = existingList,
            builtApp = existingList.firstOrNull()
        )
    }

    fun deleteProject(packageName: String) {
        viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val res = aiRepo.deleteBuiltApp(deviceId, packageName)
            res.fold(
                onSuccess = { status ->
                    val nextStatus = if (!aiRepo.usesServerProxy) {
                        val remaining = _appQuotaStatus.value.builtApps.filterNot { it.packageName == packageName }
                        UserAppQuotaStatus(
                            appsBuiltCount = remaining.size,
                            maxAppsPerUser = serverMaxApps.coerceAtLeast(5),
                            canBuildNewApp = remaining.size < serverMaxApps.coerceAtLeast(5),
                            builtApps = remaining,
                            builtApp = remaining.firstOrNull()
                        )
                    } else {
                        status
                    }
                    _appQuotaStatus.value = nextStatus
                    persistBuiltAppsList(nextStatus.builtApps)
                    Toast.makeText(appContext, "Project removed.", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    Toast.makeText(appContext, err.localizedMessage ?: "Could not delete project.", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }

    fun rebuildSavedApp(target: BuiltAppRecord? = null) {
        val saved = target ?: _appQuotaStatus.value.builtApps.firstOrNull() ?: _appQuotaStatus.value.builtApp ?: return
        val spec = ParsedBuildxAppSpec(
            appName = saved.appName,
            packageName = saved.packageName,
            versionName = saved.versionName,
            themeColorHex = saved.themeColorHex,
            matchedTemplateId = saved.templateId.ifBlank { null },
            matchedTemplateName = saved.templateName.ifBlank { null },
            permissions = saved.permissions,
            inlineHtml = saved.html.ifBlank { null },
            extraFiles = saved.extraFiles,
            orientation = saved.orientation,
            fullscreen = saved.fullscreen,
            splashEnabled = saved.splashEnabled,
            splashSubtitle = saved.splashSubtitle
        )
        syncCustomizationFromSpec(spec)
        buildApkFromSpec(spec = spec, messageId = null)
    }

    fun saveApkToDownloads(apkResult: Web2ApkResult) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = Web2ApkBuilder.saveApkToDownloads(appContext, apkResult.file, apkResult.file.name)
            withContext(Dispatchers.Main) {
                saved.fold(
                    onSuccess = { path ->
                        _apkBuildState.update { it.copy(savedDownloadPath = path) }
                        Toast.makeText(appContext, "Saved to $path", Toast.LENGTH_LONG).show()
                    },
                    onFailure = { err ->
                        Toast.makeText(appContext, err.localizedMessage ?: "Could not save APK.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    fun installApk(apkFile: File) {
        runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        }.onFailure {
            Toast.makeText(
                appContext,
                "Tap Share APK or Save to Downloads to install on this device.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun shareApk(apkFile: File) {
        FileShareHelper.shareFile(
            context = appContext,
            file = apkFile,
            mimeType = "application/vnd.android.package-archive",
            chooserTitle = "Share or Install APK"
        )
    }

    fun openHtmlPreview(
        html: String,
        extraAssets: Map<String, ByteArray> = emptyMap(),
        permissions: List<String> = emptyList()
    ) {
        _previewHtml.value = html
        _previewDialog.value = PreviewDialogState(
            htmlCode = html,
            extraAssets = extraAssets,
            permissions = permissions
        )
    }

    fun closeHtmlPreview() {
        _previewHtml.value = null
        _previewDialog.value = null
    }

    fun clearApkError() {
        _apkBuildState.update { it.copy(errorMessage = null, limitReachedApp = null) }
    }

    private fun encodeBuiltAppsList(records: List<BuiltAppRecord>): String {
        val arr = JSONArray()
        records.forEach { arr.put(JSONObject(encodeBuiltAppRecord(it))) }
        return arr.toString()
    }

    private fun decodeBuiltAppsList(raw: String): List<BuiltAppRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    decodeBuiltAppRecord(item.toString())?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeBuiltAppRecord(record: BuiltAppRecord): String {
        return JSONObject().apply {
            put("appName", record.appName)
            put("packageName", record.packageName)
            put("templateId", record.templateId)
            put("templateName", record.templateName)
            put("permissions", JSONArray(record.permissions))
            put("versionName", record.versionName)
            put("themeColorHex", record.themeColorHex)
            put("html", record.html.take(220_000))
            put("orientation", record.orientation)
            put("fullscreen", record.fullscreen)
            put("splashEnabled", record.splashEnabled)
            put("splashSubtitle", record.splashSubtitle)
            if (record.extraFiles.isNotEmpty()) {
                val fObj = JSONObject()
                record.extraFiles.entries.take(24).forEach { (k, v) ->
                    fObj.put(k, v.take(100_000))
                }
                put("extraFiles", fObj)
            }
            put("builtAt", record.builtAt)
            put("lastBuiltAt", record.lastBuiltAt)
            put("rebuildCount", record.rebuildCount)
        }.toString()
    }

    private fun decodeBuiltAppRecord(raw: String): BuiltAppRecord? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val name = obj.optString("appName", "").trim()
            val pkg = obj.optString("packageName", "").trim()
            if (name.isBlank() && pkg.isBlank()) return null
            val permsArr = obj.optJSONArray("permissions")
            val perms = buildList {
                if (permsArr != null) {
                    for (i in 0 until permsArr.length()) {
                        val p = permsArr.optString(i, "").trim()
                        if (p.isNotEmpty()) add(p)
                    }
                }
            }
            val filesMap = linkedMapOf<String, String>()
            val filesObj = obj.optJSONObject("extraFiles") ?: obj.optJSONObject("files")
            if (filesObj != null) {
                val keys = filesObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = filesObj.optString(k, "")
                    if (k.isNotBlank() && v.isNotBlank()) filesMap[k] = v
                }
            }
            BuiltAppRecord(
                appName = name.ifBlank { "Buildx App" },
                packageName = pkg,
                templateId = obj.optString("templateId", ""),
                templateName = obj.optString("templateName", ""),
                permissions = perms,
                versionName = obj.optString("versionName", "1.0.0"),
                themeColorHex = obj.optString("themeColorHex", "#2563EB"),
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
        }.getOrNull()
    }
}
