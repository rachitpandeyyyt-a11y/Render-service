package com.example.ui

import android.annotation.SuppressLint
import android.app.Application
import android.content.Intent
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
        UserAppQuotaStatus(appsBuiltCount = 0, maxAppsPerUser = 1, canBuildNewApp = true, builtApp = null)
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

    private val _previewWorkspace = MutableStateFlow(PreviewWorkspaceState())
    val previewWorkspace: StateFlow<PreviewWorkspaceState> = _previewWorkspace.asStateFlow()

    private var activeChatJob: Job? = null
    private var activeBuildJob: Job? = null
    private var previewLoadJob: Job? = null
    private var cachedDeviceId: String = ""
    private var serverDailyLimit: Int = 40
    private var serverMaxApps: Int = 1

    init {
        val bundled = aiRepo.loadBundledTemplates()
        if (bundled.isNotEmpty()) {
            _templates.value = bundled
        }
        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _isDarkTheme.value = prefs.darkTheme
                if (prefs.builtAppJson.isNotBlank() && _appQuotaStatus.value.builtApp == null) {
                    decodeBuiltAppRecord(prefs.builtAppJson)?.let { cachedApp ->
                        _appQuotaStatus.value = UserAppQuotaStatus(
                            appsBuiltCount = 1,
                            maxAppsPerUser = serverMaxApps,
                            canBuildNewApp = false,
                            builtApp = cachedApp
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
            _appQuotaStatus.value = quota
            val built = quota.builtApp
            if (built != null) {
                prefsRepo.saveBuiltAppCache(encodeBuiltAppRecord(built))
            } else if (quota.appsBuiltCount == 0) {
                prefsRepo.saveBuiltAppCache("")
            }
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
                    val perms = ApkBinaryPatcher.normalizePermissions(
                        template.permissions + bundle.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(html)
                    )
                    _previewWorkspace.update { cur ->
                        cur.copy(
                            activeSpec = initialSpec.copy(permissions = perms, inlineHtml = html.ifBlank { null }),
                            htmlCode = html.ifBlank { null },
                            extraAssets = bundle.toExtraAssetsMap(),
                            isLoading = false,
                            errorMessage = if (html.isBlank()) "Template has no index.html." else null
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

    fun openSpecInPreviewTab(spec: ParsedBuildxAppSpec, switchToPreviewTab: Boolean = true) {
        previewLoadJob?.cancel()
        val inline = spec.inlineHtml?.trim()?.takeIf { it.isNotEmpty() }
        if (inline != null) {
            val perms = ApkBinaryPatcher.normalizePermissions(
                spec.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(inline)
            )
            _previewWorkspace.update { cur ->
                PreviewWorkspaceState(
                    selectedTab = if (switchToPreviewTab) 1 else cur.selectedTab,
                    activeSpec = spec.copy(permissions = perms, inlineHtml = inline),
                    htmlCode = inline,
                    extraAssets = cur.extraAssets.takeIf { cur.activeSpec?.matchedTemplateId == spec.matchedTemplateId } ?: emptyMap(),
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
                        val perms = ApkBinaryPatcher.normalizePermissions(
                            spec.permissions + bundle.permissions + ApkBinaryPatcher.detectPermissionsFromHtml(html)
                        )
                        _previewWorkspace.update { cur ->
                            cur.copy(
                                activeSpec = spec.copy(permissions = perms, inlineHtml = html.ifBlank { null }),
                                htmlCode = html.ifBlank { null },
                                extraAssets = bundle.toExtraAssetsMap(),
                                isLoading = false,
                                errorMessage = if (html.isBlank()) "Template has no index.html." else null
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
        if (builtApp.html.isNotBlank()) {
            openHtmlPreview(builtApp.html)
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
                        openHtmlPreview(html)
                    } else {
                        Toast.makeText(appContext, "No HTML found in saved app.", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    Toast.makeText(appContext, "Could not load app preview.", Toast.LENGTH_SHORT).show()
                }
            }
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
                    statusText = if (attachHtml) "Customizing app HTML with Buildx AI..." else "Checking templates & preparing Buildx AI..."
                )
            )
        }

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
        messageId: Long? = null
    ) {
        if (_apkBuildState.value.isBuilding) return
        val cleanName = customAppName?.trim()?.ifBlank { null } ?: spec.appName.ifBlank { "Buildx App" }
        val cleanPackage = ApkBinaryPatcher.sanitizePackageName(
            customPackageName?.trim()?.ifBlank { null } ?: spec.packageName,
            cleanName
        )
        val effectiveSpec = spec.copy(
            appName = cleanName.take(30),
            packageName = cleanPackage
        )

        activeBuildJob?.cancel()
        activeBuildJob = viewModelScope.launch {
            _apkBuildState.value = BuildxApkBuildState(
                isBuilding = true,
                progressPercent = 6,
                progressLabel = "Verifying 1-app account slot...",
                activeMessageId = messageId
            )

            val deviceId = getOrCreateDeviceId()
            var extraAssets: Map<String, ByteArray> = emptyMap()
            var htmlForClaim = effectiveSpec.inlineHtml.orEmpty()
            var mergedPermissions = ApkBinaryPatcher.normalizePermissions(effectiveSpec.permissions)
            var finalTemplateName = effectiveSpec.matchedTemplateName

            // Step 1: Enforce 1-app per user limit on Render backend before building APK
            when (val claim = aiRepo.claimBuiltApp(deviceId, effectiveSpec, htmlForClaim)) {
                is AppClaimResult.Success -> {
                    _appQuotaStatus.value = claim.status
                    claim.status.builtApp?.let { prefsRepo.saveBuiltAppCache(encodeBuiltAppRecord(it)) }
                }
                is AppClaimResult.LimitReached -> {
                    if (claim.existingApp != null) {
                        _appQuotaStatus.value = UserAppQuotaStatus(
                            appsBuiltCount = 1,
                            maxAppsPerUser = serverMaxApps,
                            canBuildNewApp = false,
                            builtApp = claim.existingApp
                        )
                        prefsRepo.saveBuiltAppCache(encodeBuiltAppRecord(claim.existingApp))
                    }
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = claim.message,
                        activeMessageId = messageId,
                        limitReachedApp = claim.existingApp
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

            // Step 2: Fetch template zip files from Render or bundled 138-template archive if template-backed
            if (effectiveSpec.isTemplateBacked && !effectiveSpec.matchedTemplateId.isNullOrBlank()) {
                _apkBuildState.update {
                    it.copy(progressPercent = 18, progressLabel = "Loading ${effectiveSpec.matchedTemplateName ?: "template"} files...")
                }
                val bundleRes = aiRepo.fetchTemplateBundle(
                    templateId = effectiveSpec.matchedTemplateId,
                    appName = effectiveSpec.appName,
                    packageName = effectiveSpec.packageName
                )
                val bundle: TemplateBundle? = bundleRes.getOrNull()
                if (bundle != null) {
                    extraAssets = bundle.toExtraAssetsMap()
                    mergedPermissions = ApkBinaryPatcher.normalizePermissions(mergedPermissions + bundle.permissions)
                    if (htmlForClaim.isBlank()) {
                        htmlForClaim = bundle.indexHtmlText().orEmpty()
                    }
                    if (finalTemplateName.isNullOrBlank()) finalTemplateName = bundle.name
                } else if (htmlForClaim.isBlank()) {
                    _apkBuildState.value = BuildxApkBuildState(
                        isBuilding = false,
                        errorMessage = bundleRes.exceptionOrNull()?.message ?: "Could not load template bundle.",
                        activeMessageId = messageId
                    )
                    return@launch
                }
            }

            if (htmlForClaim.isNotBlank()) {
                mergedPermissions = ApkBinaryPatcher.normalizePermissions(
                    mergedPermissions + ApkBinaryPatcher.detectPermissionsFromHtml(htmlForClaim)
                )
            }

            if (extraAssets.isEmpty() && htmlForClaim.isBlank()) {
                _apkBuildState.value = BuildxApkBuildState(
                    isBuilding = false,
                    errorMessage = "No HTML app code or template bundle found in this response.",
                    activeMessageId = messageId
                )
                return@launch
            }

            // Step 3: Build & sign APK purely on-device (no remote compiler)
            val webConfig = WebAppConfig(
                appName = effectiveSpec.appName,
                url = "https://localhost/",
                packageName = effectiveSpec.packageName,
                versionName = effectiveSpec.versionName.ifBlank { "1.0.0" },
                versionCode = (_appQuotaStatus.value.builtApp?.rebuildCount ?: 1).coerceAtLeast(1),
                themeColorHex = effectiveSpec.themeColorHex,
                splashEnabled = true,
                splashSubtitle = finalTemplateName?.let { "Built with Buildx • $it" } ?: "Built with Buildx Studio",
                splashDurationMs = 800,
                orientation = "portrait",
                fullscreen = false,
                showToolbar = false,
                showProgressBar = false,
                pullToRefresh = false,
                permissions = mergedPermissions
            )

            val buildOutcome = withContext(Dispatchers.IO) {
                runCatching {
                    Web2ApkBuilder.buildApk(
                        context = appContext,
                        rawConfig = webConfig,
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

    fun rebuildSavedApp() {
        val saved = _appQuotaStatus.value.builtApp ?: return
        val spec = ParsedBuildxAppSpec(
            appName = saved.appName,
            packageName = saved.packageName,
            versionName = saved.versionName,
            themeColorHex = saved.themeColorHex,
            matchedTemplateId = saved.templateId.ifBlank { null },
            matchedTemplateName = saved.templateName.ifBlank { null },
            permissions = saved.permissions,
            inlineHtml = saved.html.ifBlank { null }
        )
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

    fun openHtmlPreview(html: String) {
        _previewHtml.value = html
    }

    fun closeHtmlPreview() {
        _previewHtml.value = null
    }

    fun clearApkError() {
        _apkBuildState.update { it.copy(errorMessage = null, limitReachedApp = null) }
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
            put("builtAt", record.builtAt)
            put("lastBuiltAt", record.lastBuiltAt)
            put("rebuildCount", record.rebuildCount)
        }.toString()
    }

    private fun decodeBuiltAppRecord(raw: String): BuiltAppRecord? {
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
            BuiltAppRecord(
                appName = name.ifBlank { "Buildx App" },
                packageName = pkg,
                templateId = obj.optString("templateId", ""),
                templateName = obj.optString("templateName", ""),
                permissions = perms,
                versionName = obj.optString("versionName", "1.0.0"),
                themeColorHex = obj.optString("themeColorHex", "#2563EB"),
                html = obj.optString("html", ""),
                builtAt = obj.optString("builtAt", ""),
                lastBuiltAt = obj.optString("lastBuiltAt", ""),
                rebuildCount = obj.optInt("rebuildCount", 1).coerceAtLeast(1)
            )
        }.getOrNull()
    }
}
