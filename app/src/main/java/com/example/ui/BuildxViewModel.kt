package com.example.ui

import android.annotation.SuppressLint
import android.app.Application
import android.provider.Settings
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiChatRepository
import com.example.data.AiResponseDepth
import com.example.data.ChatConversation
import com.example.data.ChatHistoryRepository
import com.example.data.ChatMessage
import com.example.data.ChatResult
import com.example.data.CloudDeviceLockResult
import com.example.data.DeveloperApiDashboard
import com.example.data.DeveloperApiRepository
import com.example.data.AiProviderType
import com.example.data.DeviceBindResult
import com.example.data.ExternalAiProvider
import com.example.data.ExternalAiProvidersStore
import com.example.data.ExternalProvidersState
import com.example.data.KeylessMultiProviderChatRepository
import com.example.data.LiveChatProgress
import com.example.data.PreferencesRepository
import com.example.data.RemoteNotification
import com.example.data.UserCloudRepository
import com.example.data.UserPreferences
import com.example.data.authStateFlow
import com.example.data.maskEmailForDisplay
import com.example.ui.components.VoiceOrbPhase
import com.example.ui.voice.NovaVoiceOption
import com.example.ui.voice.VoiceAssistantManager
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

import com.example.assistant.AssistantActionResult
import com.example.assistant.PhoneAssistantController
import com.example.data.HubModel
import com.example.data.RewardsRepository
import com.example.data.RewardsSummary

data class NovaChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val liveProgress: LiveChatProgress = LiveChatProgress(),
    val errorMessage: String? = null,
    val selectedModel: HubModel = HubModel.CHAT,
    val selectedImageAspect: String = "1:1",
    val selectedMode: AiChatMode = AiChatMode.GENERAL,
    val selectedDepth: AiResponseDepth = AiResponseDepth.MEDIUM,
    val dailyLimit: Int = 500,
    val usedToday: Int = 0,
    val tokenBalance: Int = 0,
    val remainingToday: Int = 500,
    val offerActive: Boolean = false,
    val offerLabel: String = "Free Unlimited until Feb 27",
    val offerEndsAt: String = "2027-02-27T23:59:59.000Z",
    val maxPromptChars: Int = 4000,
    val draftPrompt: String = "",
    val promptScreenControlSetup: Boolean = false
)

data class VoiceOverlayUiState(
    val isOpen: Boolean = false,
    val phase: VoiceOrbPhase = VoiceOrbPhase.READY,
    val liveUserTranscript: String = "",
    val liveAssistantText: String = "",
    val rmsLevel: Float = 0f,
    val errorMessage: String? = null
)

data class DeveloperApiUiState(
    val dashboard: DeveloperApiDashboard? = null,
    val isLoading: Boolean = false,
    val isCreating: Boolean = false,
    val errorMessage: String? = null,
    val newlyCreatedRawKey: String? = null
)

data class RewardsUiState(
    val summary: RewardsSummary = RewardsSummary(),
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

class BuildxViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val prefsRepo = PreferencesRepository(appContext)
    private val cloudRepo = UserCloudRepository(appContext)
    private val historyRepo = ChatHistoryRepository(appContext)
    private val developerApiRepo = DeveloperApiRepository()
    private val rewardsRepo = RewardsRepository(appContext)
    private val aiRepo: AiChatRepository = KeylessMultiProviderChatRepository(appContext)
    private val externalProvidersStore = ExternalAiProvidersStore(appContext)
    private val voiceManager = VoiceAssistantManager(appContext)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _isDarkTheme = MutableStateFlow(true)
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _autoVoiceEnabled = MutableStateFlow(false)
    val autoVoiceEnabled: StateFlow<Boolean> = _autoVoiceEnabled.asStateFlow()

    private fun ensureFirebaseAuth(): FirebaseAuth? {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(appContext) }
        }
        return runCatching { Firebase.auth }.getOrNull()
    }

    private val _currentUser = MutableStateFlow(ensureFirebaseAuth()?.currentUser)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _isVerifyingDevice = MutableStateFlow(false)
    val isVerifyingDevice: StateFlow<Boolean> = _isVerifyingDevice.asStateFlow()

    private val _authErrorMessage = MutableStateFlow<String?>(null)
    val authErrorMessage: StateFlow<String?> = _authErrorMessage.asStateFlow()

    private val _notifications = MutableStateFlow<List<RemoteNotification>>(emptyList())
    val notifications: StateFlow<List<RemoteNotification>> = _notifications.asStateFlow()

    private val _unreadNotificationCount = MutableStateFlow(0)
    val unreadNotificationCount: StateFlow<Int> = _unreadNotificationCount.asStateFlow()

    private val _announcementText = MutableStateFlow("")
    val announcementText: StateFlow<String> = _announcementText.asStateFlow()

    private val _maintenanceMode = MutableStateFlow(false)
    val maintenanceMode: StateFlow<Boolean> = _maintenanceMode.asStateFlow()

    private val _conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    val conversations: StateFlow<List<ChatConversation>> = _conversations.asStateFlow()

    private val _activeConversationId = MutableStateFlow(UUID.randomUUID().toString())
    val activeConversationId: StateFlow<String> = _activeConversationId.asStateFlow()

    private val _chatUiState = MutableStateFlow(NovaChatUiState())
    val chatUiState: StateFlow<NovaChatUiState> = _chatUiState.asStateFlow()

    private val _voiceOverlay = MutableStateFlow(VoiceOverlayUiState())
    val voiceOverlay: StateFlow<VoiceOverlayUiState> = _voiceOverlay.asStateFlow()

    private val _developerApiState = MutableStateFlow(DeveloperApiUiState())
    val developerApiState: StateFlow<DeveloperApiUiState> = _developerApiState.asStateFlow()

    private val _rewardsState = MutableStateFlow(RewardsUiState())
    val rewardsState: StateFlow<RewardsUiState> = _rewardsState.asStateFlow()

    private val _externalProvidersState = MutableStateFlow(externalProvidersStore.load())
    val externalProvidersState: StateFlow<ExternalProvidersState> = _externalProvidersState.asStateFlow()

    private val _geminiAvailableModels = MutableStateFlow(ExternalAiProvidersStore.GEMINI_MODELS)
    val geminiAvailableModels: StateFlow<List<String>> = _geminiAvailableModels.asStateFlow()

    private val _isRefreshingGeminiModels = MutableStateFlow(false)
    val isRefreshingGeminiModels: StateFlow<Boolean> = _isRefreshingGeminiModels.asStateFlow()

    private val _geminiModelsStatus = MutableStateFlow<String?>(null)
    val geminiModelsStatus: StateFlow<String?> = _geminiModelsStatus.asStateFlow()

    val isDictating: StateFlow<Boolean> = voiceManager.isListening
    val isSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val isLoadingVoice: StateFlow<Boolean> = voiceManager.isLoadingVoice
    val speakingMessageId: StateFlow<Long?> = voiceManager.speakingMessageId
    val availableVoices: StateFlow<List<NovaVoiceOption>> = voiceManager.availableVoices
    val selectedVoiceId: StateFlow<String> = voiceManager.selectedVoiceId
    val speechRate: StateFlow<Float> = voiceManager.speechRate

    private var activeChatJob: Job? = null
    private var cachedDeviceId: String = ""
    private var serverDailyLimit: Int = 500
    private var lastVoicePromptText: String = ""
    private var lastSubmittedFromVoice: Boolean = false

    init {
        viewModelScope.launch {
            val saved = historyRepo.loadConversations()
            _conversations.value = saved
        }

        viewModelScope.launch {
            prefsRepo.preferences.collect { prefs ->
                _isDarkTheme.value = prefs.darkTheme
                _autoVoiceEnabled.value = prefs.autoVoiceEnabled
                voiceManager.applyVoiceSettings(prefs.selectedVoiceId, prefs.speechRate)
                recomputeUnreadNotifications()
                recomputeDisplayedTokens(prefs)
            }
        }

        viewModelScope.launch {
            voiceManager.rmsLevel.collect { rms ->
                _voiceOverlay.update { it.copy(rmsLevel = rms) }
            }
        }
        viewModelScope.launch {
            voiceManager.isListening.collect { listening ->
                if (_voiceOverlay.value.isOpen && listening) {
                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.LISTENING, errorMessage = null) }
                }
            }
        }
        viewModelScope.launch {
            voiceManager.isSpeaking.collect { speaking ->
                if (_voiceOverlay.value.isOpen) {
                    _voiceOverlay.update {
                        if (speaking) it.copy(phase = VoiceOrbPhase.SPEAKING)
                        else if (it.phase == VoiceOrbPhase.SPEAKING) it.copy(phase = VoiceOrbPhase.READY)
                        else it
                    }
                }
            }
        }
        viewModelScope.launch {
            voiceManager.voiceError.collect { err ->
                if (_voiceOverlay.value.isOpen) {
                    _voiceOverlay.update { it.copy(errorMessage = err) }
                }
            }
        }

        viewModelScope.launch {
            aiRepo.warmUpServer()
            syncRemoteConfig()
            syncNotifications()
        }

        viewModelScope.launch {
            val auth = ensureFirebaseAuth() ?: return@launch
            auth.authStateFlow().collect { user ->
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
        // Keep the existing device ID prefix so users retain their synced backend quota seamlessly.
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
            user.displayName?.takeIf { it.isNotBlank() }?.let { prefsRepo.setDisplayName(it) }
            cloudRepo.ensureUserDocument(user, PreferencesRepository.utcDateKeyFor(System.currentTimeMillis()))
            rewardsRepo.loadCachedSummary(user.uid)?.let { cached ->
                applyRewardsSummary(cached, null)
            }
            _isVerifyingDevice.value = false
            syncChatQuotaStatus(deviceId)
            loadRewards()
            loadDeveloperApiKeys()
        }
    }

    fun clearAuthError() {
        _authErrorMessage.value = null
    }

    fun toggleDarkTheme() {
        viewModelScope.launch { prefsRepo.setDarkTheme(!_isDarkTheme.value) }
    }

    fun toggleAutoVoice() {
        val next = !_autoVoiceEnabled.value
        if (!next) voiceManager.stopSpeaking()
        viewModelScope.launch { prefsRepo.setAutoVoiceEnabled(next) }
    }

    fun selectVoice(voiceId: String) {
        voiceManager.applyVoiceSettings(voiceId, voiceManager.speechRate.value)
        viewModelScope.launch { prefsRepo.setSelectedVoiceId(voiceId) }
    }

    fun selectSpeechRate(rate: Float) {
        voiceManager.applyVoiceSettings(voiceManager.selectedVoiceId.value, rate)
        viewModelScope.launch { prefsRepo.setSpeechRate(rate) }
    }

    fun previewVoice(voiceId: String, rate: Float) {
        voiceManager.previewVoice(voiceId, rate)
        viewModelScope.launch {
            prefsRepo.setSelectedVoiceId(voiceId)
            prefsRepo.setSpeechRate(rate)
        }
    }

    fun currentVoiceLabel(): String = voiceManager.currentVoiceLabel()

    // --- Developer API Keys ---

    fun loadDeveloperApiKeys() {
        _developerApiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            val res = developerApiRepo.fetchApiKeys()
            res.fold(
                onSuccess = { dash ->
                    _developerApiState.update { it.copy(dashboard = dash, isLoading = false, errorMessage = null) }
                },
                onFailure = { err ->
                    _developerApiState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Unable to load API keys.") }
                }
            )
        }
    }

    fun createDeveloperApiKey(label: String, expiryDays: Int = 365, monthlyLimit: Int = 10000) {
        _developerApiState.update { it.copy(isCreating = true, errorMessage = null) }
        viewModelScope.launch {
            val res = developerApiRepo.createApiKey(label, expiryDays, monthlyLimit)
            res.fold(
                onSuccess = { created ->
                    _developerApiState.update { cur ->
                        val nextDash = cur.dashboard?.let { d ->
                            d.copy(keys = listOf(created.key) + d.keys.filterNot { it.id == created.key.id })
                        }
                        cur.copy(
                            isCreating = false,
                            dashboard = nextDash,
                            newlyCreatedRawKey = created.rawApiKey,
                            errorMessage = null
                        )
                    }
                    if (_developerApiState.value.dashboard == null) {
                        loadDeveloperApiKeys()
                    }
                },
                onFailure = { err ->
                    _developerApiState.update { it.copy(isCreating = false, errorMessage = err.message ?: "Could not create API key.") }
                }
            )
        }
    }

    fun revokeDeveloperApiKey(keyId: String) {
        viewModelScope.launch {
            val res = developerApiRepo.revokeApiKey(keyId)
            res.fold(
                onSuccess = {
                    _developerApiState.update { cur ->
                        cur.copy(
                            dashboard = cur.dashboard?.copy(keys = cur.dashboard.keys.filterNot { it.id == keyId }),
                            errorMessage = null
                        )
                    }
                    Toast.makeText(appContext, "API key revoked", Toast.LENGTH_SHORT).show()
                },
                onFailure = { err ->
                    _developerApiState.update { it.copy(errorMessage = err.message ?: "Could not revoke API key.") }
                }
            )
        }
    }

    fun dismissCreatedApiKey() {
        _developerApiState.update { it.copy(newlyCreatedRawKey = null) }
    }

    // --- Rewards (Redeem, Invite, Telegram +300) ---

    fun loadRewards() {
        _rewardsState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            rewardsRepo.fetchRewards().fold(
                onSuccess = { summary -> applyRewardsSummary(summary, null) },
                onFailure = { err ->
                    _rewardsState.update { it.copy(isLoading = false, errorMessage = err.message) }
                }
            )
        }
    }

    fun redeemCode(code: String) {
        val clean = code.trim()
        if (clean.isEmpty()) return
        _rewardsState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            rewardsRepo.redeemCode(clean).fold(
                onSuccess = { (summary, msg) -> applyRewardsSummary(summary, msg) },
                onFailure = { err ->
                    _rewardsState.update { it.copy(isSubmitting = false, errorMessage = err.message ?: "Redeem failed.") }
                }
            )
        }
    }

    fun claimInviteCode(code: String) {
        val clean = code.trim()
        if (clean.isEmpty()) return
        _rewardsState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            rewardsRepo.claimInviteCode(clean).fold(
                onSuccess = { (summary, msg) -> applyRewardsSummary(summary, msg) },
                onFailure = { err ->
                    _rewardsState.update { it.copy(isSubmitting = false, errorMessage = err.message ?: "Invite claim failed.") }
                }
            )
        }
    }

    fun claimTelegramReward(target: String) {
        _rewardsState.update { it.copy(isSubmitting = true, errorMessage = null, statusMessage = null) }
        viewModelScope.launch {
            rewardsRepo.claimTelegramReward(target).fold(
                onSuccess = { (summary, msg) -> applyRewardsSummary(summary, msg) },
                onFailure = { err ->
                    _rewardsState.update { it.copy(isSubmitting = false, errorMessage = err.message ?: "Could not claim bonus.") }
                }
            )
        }
    }

    fun clearRewardsFeedback() {
        _rewardsState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    private fun applyRewardsSummary(summary: RewardsSummary, message: String?) {
        _rewardsState.update {
            it.copy(
                summary = summary,
                isLoading = false,
                isSubmitting = false,
                errorMessage = null,
                statusMessage = message
            )
        }
        serverDailyLimit = summary.dailyLimit
        _chatUiState.update {
            it.copy(
                dailyLimit = summary.dailyLimit,
                usedToday = summary.usedToday,
                tokenBalance = summary.tokenBalance,
                remainingToday = summary.remainingToday,
                offerActive = summary.offerActive,
                offerLabel = summary.offerLabel,
                offerEndsAt = summary.offerEndsAt
            )
        }
    }

    // --- Active Model Switcher (ai-api-hub vs ai-api-hub-image) ---

    fun selectModel(model: HubModel) {
        _chatUiState.update { it.copy(selectedModel = model, errorMessage = null) }
    }

    fun selectImageAspect(aspect: String) {
        _chatUiState.update { it.copy(selectedImageAspect = aspect) }
    }

    fun setDraftPrompt(text: String) {
        _chatUiState.update { it.copy(draftPrompt = text.take(it.maxPromptChars)) }
    }

    fun setChatMode(@Suppress("UNUSED_PARAMETER") mode: AiChatMode) {
        _chatUiState.update { it.copy(selectedMode = AiChatMode.GENERAL) }
    }

    fun setChatDepth(depth: AiResponseDepth) {
        _chatUiState.update { it.copy(selectedDepth = depth) }
    }

    fun dismissError() {
        _chatUiState.update { it.copy(errorMessage = null) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            syncRemoteConfig()
            syncNotifications()
            syncChatQuotaStatus(getOrCreateDeviceId())
        }
    }

    fun markAllNotificationsRead() {
        val ids = _notifications.value.map { it.id }
        viewModelScope.launch {
            prefsRepo.markNotificationIdsRead(ids)
            _unreadNotificationCount.value = 0
        }
    }

    fun signOut() {
        stopGeneration()
        voiceManager.cancelListening()
        voiceManager.stopSpeaking()
        Firebase.auth.signOut()
    }

    fun deleteAccount(onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            stopGeneration()
            voiceManager.cancelListening()
            voiceManager.stopSpeaking()
            val user = Firebase.auth.currentUser
            if (user == null) {
                onComplete(false, "Not signed in.")
                return@launch
            }
            try {
                user.delete().awaitDeleteCompat()
                onComplete(true, "Account deleted.")
            } catch (e: Exception) {
                onComplete(false, e.localizedMessage ?: "Please sign in again before deleting your account.")
            }
        }
    }

    private suspend fun com.google.android.gms.tasks.Task<Void>.awaitDeleteCompat() {
        kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
            addOnCompleteListener { task ->
                if (task.isSuccessful) cont.resumeWith(Result.success(Unit))
                else cont.resumeWith(Result.failure(task.exception ?: IllegalStateException("Delete failed")))
            }
        }
    }

    // --- Conversations / Drawer History ---

    fun startNewChat() {
        stopGeneration()
        voiceManager.stopSpeaking()
        persistActiveConversation()
        _activeConversationId.value = UUID.randomUUID().toString()
        _chatUiState.update { it.copy(messages = emptyList(), errorMessage = null, draftPrompt = "") }
    }

    fun selectConversation(conversationId: String) {
        if (conversationId == _activeConversationId.value) return
        stopGeneration()
        voiceManager.stopSpeaking()
        persistActiveConversation()
        val found = _conversations.value.firstOrNull { it.id == conversationId } ?: return
        _activeConversationId.value = found.id
        _chatUiState.update { it.copy(messages = found.messages, errorMessage = null, draftPrompt = "") }
    }

    fun deleteConversation(conversationId: String) {
        val updated = _conversations.value.filterNot { it.id == conversationId }
        _conversations.value = updated
        if (_activeConversationId.value == conversationId) {
            stopGeneration()
            voiceManager.stopSpeaking()
            _activeConversationId.value = UUID.randomUUID().toString()
            _chatUiState.update { it.copy(messages = emptyList(), errorMessage = null) }
        }
        viewModelScope.launch { historyRepo.saveConversations(updated) }
    }

    private fun persistActiveConversation() {
        val currentMsgs = _chatUiState.value.messages.filter { !(it.isStreaming && it.text.isBlank()) }
        if (currentMsgs.isEmpty()) return
        val cid = _activeConversationId.value
        val firstUserPrompt = currentMsgs.firstOrNull { it.isUser }?.text.orEmpty()
        val title = ChatHistoryRepository.buildTitleFromPrompt(firstUserPrompt)
        val updatedConv = ChatConversation(
            id = cid,
            title = title,
            updatedAt = System.currentTimeMillis(),
            messages = currentMsgs.map { it.copy(isStreaming = false) }
        )
        val nextList = (listOf(updatedConv) + _conversations.value.filterNot { it.id == cid })
            .sortedByDescending { it.updatedAt }
        _conversations.value = nextList
        viewModelScope.launch { historyRepo.saveConversations(nextList) }
    }

    // --- Voice Input (STT) & Output (TTS) & Hands-Free Voice Mode ---

    fun toggleMessageReadAloud(message: ChatMessage) {
        if (voiceManager.speakingMessageId.value == message.id && voiceManager.isSpeaking.value) {
            voiceManager.stopSpeaking()
        } else {
            voiceManager.speak(message.text, messageId = message.id)
        }
    }

    fun stopSpeaking() {
        voiceManager.stopSpeaking()
    }

    fun toggleInlineDictation() {
        if (voiceManager.isListening.value) {
            voiceManager.stopListening()
            return
        }
        val baseDraft = _chatUiState.value.draftPrompt.trim()
        voiceManager.startListening(
            onPartial = { partial ->
                val merged = if (baseDraft.isEmpty()) partial else "$baseDraft $partial"
                _chatUiState.update { it.copy(draftPrompt = merged.take(it.maxPromptChars)) }
            },
            onFinal = { finalText ->
                val merged = if (baseDraft.isEmpty()) finalText else "$baseDraft $finalText"
                _chatUiState.update { it.copy(draftPrompt = merged.take(it.maxPromptChars)) }
            },
            onError = { msg ->
                Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    fun openVoiceOverlay() {
        stopGeneration()
        voiceManager.stopSpeaking()
        _voiceOverlay.value = VoiceOverlayUiState(
            isOpen = true,
            phase = VoiceOrbPhase.READY,
            errorMessage = null
        )
        startVoiceOverlayListening()
    }

    fun closeVoiceOverlay() {
        voiceManager.cancelListening()
        voiceManager.stopSpeaking()
        _voiceOverlay.value = VoiceOverlayUiState(isOpen = false)
    }

    fun toggleVoiceOverlayMic() {
        if (voiceManager.isListening.value) {
            voiceManager.stopListening()
            _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.READY) }
        } else if (!_chatUiState.value.isSending) {
            startVoiceOverlayListening()
        }
    }

    fun interruptVoiceOverlaySpeaking() {
        voiceManager.stopSpeaking()
        startVoiceOverlayListening()
    }

    private fun startVoiceOverlayListening() {
        if (!_voiceOverlay.value.isOpen) return
        lastVoicePromptText = ""
        _voiceOverlay.update {
            it.copy(
                phase = VoiceOrbPhase.LISTENING,
                liveUserTranscript = "",
                errorMessage = null
            )
        }
        voiceManager.startListening(
            onPartial = { partial ->
                lastVoicePromptText = partial
                _voiceOverlay.update { it.copy(liveUserTranscript = partial, phase = VoiceOrbPhase.LISTENING) }
            },
            onFinal = { finalText ->
                lastVoicePromptText = finalText
                _voiceOverlay.update {
                    it.copy(
                        liveUserTranscript = finalText,
                        phase = VoiceOrbPhase.THINKING,
                        errorMessage = null
                    )
                }
                sendChatMessage(finalText, fromVoice = true)
            },
            onError = { err ->
                if (_voiceOverlay.value.isOpen) {
                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.READY, errorMessage = err) }
                }
            }
        )
    }

    // --- Messaging ---

    fun stopGeneration() {
        activeChatJob?.cancel()
        activeChatJob = null
        _chatUiState.update { state ->
            state.copy(
                isSending = false,
                liveProgress = LiveChatProgress(),
                messages = state.messages.map { if (it.isStreaming) it.copy(isStreaming = false) else it }
            )
        }
        persistActiveConversation()
    }

    fun selectExternalProvider(providerId: String) {
        val current = _externalProvidersState.value
        if (current.providers.none { it.id == providerId }) return
        val updated = current.copy(activeProviderId = providerId)
        _externalProvidersState.value = updated
        externalProvidersStore.save(updated)
    }

    fun saveGeminiProviderConfig(apiKey: String, model: String) {
        val current = _externalProvidersState.value
        val safeModel = ExternalAiProvidersStore.normalizeGeminiModel(model)
        val updatedList = current.providers.map { p ->
            if (p.id == ExternalAiProvidersStore.ID_GEMINI) {
                p.copy(apiKey = apiKey.trim(), model = safeModel)
            } else p
        }
        val updated = current.copy(providers = updatedList)
        _externalProvidersState.value = updated
        externalProvidersStore.save(updated)
    }

    fun refreshGeminiModels(apiKey: String) {
        if (_isRefreshingGeminiModels.value) return
        val key = apiKey.trim().ifBlank {
            _externalProvidersState.value.providers
                .firstOrNull { it.id == ExternalAiProvidersStore.ID_GEMINI }
                ?.apiKey
                .orEmpty()
                .trim()
        }
        if (key.isEmpty()) {
            _geminiModelsStatus.value = "Enter your Gemini API key first to fetch live models."
            return
        }
        _isRefreshingGeminiModels.value = true
        _geminiModelsStatus.value = "Checking Google AI for active Gemini models..."
        viewModelScope.launch {
            externalProvidersStore.fetchLiveGeminiModels(key).fold(
                onSuccess = { discovered ->
                    val merged = (discovered + ExternalAiProvidersStore.GEMINI_MODELS).distinct()
                    _geminiAvailableModels.value = merged
                    _geminiModelsStatus.value = "Found ${discovered.size} active Gemini models"
                },
                onFailure = { err ->
                    _geminiModelsStatus.value = err.message ?: "Could not fetch live Gemini models."
                }
            )
            _isRefreshingGeminiModels.value = false
        }
    }

    fun addCustomProvider(name: String, baseUrl: String, model: String, apiKey: String) {
        val current = _externalProvidersState.value
        val newProvider = ExternalAiProvider(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            type = AiProviderType.OPENAI_COMPATIBLE,
            baseUrl = baseUrl.trim(),
            apiKey = apiKey.trim(),
            model = model.trim().ifBlank { "gpt-4o-mini" },
            isBuiltIn = false
        )
        val updated = current.copy(
            providers = current.providers + newProvider,
            activeProviderId = newProvider.id
        )
        _externalProvidersState.value = updated
        externalProvidersStore.save(updated)
    }

    fun deleteCustomProvider(providerId: String) {
        val current = _externalProvidersState.value
        val updatedList = current.providers.filterNot { !it.isBuiltIn && it.id == providerId }
        val nextActive = if (current.activeProviderId == providerId) {
            ExternalAiProvidersStore.ID_AI_API_HUB
        } else current.activeProviderId
        val updated = ExternalProvidersState(providers = updatedList, activeProviderId = nextActive)
        _externalProvidersState.value = updated
        externalProvidersStore.save(updated)
    }

    fun sendChatMessage(rawPrompt: String, fromVoice: Boolean = false) {
        val state = _chatUiState.value
        val prompt = rawPrompt.trim().take(state.maxPromptChars)
        if (prompt.isEmpty() || state.isSending) return
        if (_maintenanceMode.value && _externalProvidersState.value.activeProvider.type == AiProviderType.AI_API_HUB) {
            _chatUiState.update { it.copy(errorMessage = "Anaya hub is under brief maintenance. You can switch to Gemini in AI Providers.") }
            return
        }

        // Route to ai-api-hub-image model when Image Studio is selected (unless triggered from live Voice overlay)
        if (!fromVoice && state.selectedModel == HubModel.IMAGE) {
            sendImageGenerationRequest(prompt, state.selectedImageAspect)
            return
        }

        // Direct phone & screen control commands run instantly (like Google Assistant)
        val directAction = PhoneAssistantController.tryExecuteDirectCommand(appContext, prompt)
        if (directAction is AssistantActionResult.Handled) {
            voiceManager.stopSpeaking()
            if (!fromVoice) voiceManager.cancelListening()
            val userMsg = ChatMessage(id = System.nanoTime(), text = prompt, isUser = true)
            val assistantMsgId = System.nanoTime() + 1L
            val replyMsg = ChatMessage(
                id = assistantMsgId,
                text = directAction.reply,
                isUser = false,
                isStreaming = false,
                quotaCost = 0
            )
            _chatUiState.update {
                it.copy(
                    messages = it.messages + userMsg + replyMsg,
                    draftPrompt = if (fromVoice) it.draftPrompt else "",
                    isSending = false,
                    errorMessage = null,
                    liveProgress = LiveChatProgress(),
                    promptScreenControlSetup = directAction.needsAccessibilitySetup
                )
            }
            persistActiveConversation()
            val shouldSpeak = (fromVoice && _voiceOverlay.value.isOpen) || _autoVoiceEnabled.value
            if (shouldSpeak) {
                val speakSnippet = AiChatHelpers.stripMarkdownForSpeech(directAction.reply).take(220)
                if (_voiceOverlay.value.isOpen) {
                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.SPEAKING, liveAssistantText = speakSnippet) }
                }
                voiceManager.speak(
                    rawText = directAction.reply,
                    messageId = assistantMsgId,
                    onDone = {
                        if (fromVoice && _voiceOverlay.value.isOpen) {
                            startVoiceOverlayListening()
                        }
                    }
                )
            } else if (fromVoice && _voiceOverlay.value.isOpen) {
                _voiceOverlay.update {
                    it.copy(
                        phase = VoiceOrbPhase.READY,
                        liveAssistantText = AiChatHelpers.stripMarkdownForSpeech(directAction.reply).take(220)
                    )
                }
            }
            return
        }

        lastSubmittedFromVoice = fromVoice
        val mode = AiChatMode.GENERAL
        val depth = if (fromVoice) AiResponseDepth.LOW else state.selectedDepth
        val estimatedCost = if (state.offerActive) 0 else AiChatHelpers.estimateChatTokenCost(prompt, mode, depth)

        voiceManager.stopSpeaking()
        if (!fromVoice) voiceManager.cancelListening()

        val userMsg = ChatMessage(id = System.nanoTime(), text = prompt, isUser = true)
        val assistantMsgId = System.nanoTime() + 1L
        val placeholderMsg = ChatMessage(
            id = assistantMsgId,
            text = "",
            isUser = false,
            isStreaming = true,
            quotaCost = estimatedCost
        )
        val historySnapshot = state.messages + userMsg

        _chatUiState.update {
            it.copy(
                messages = it.messages + userMsg + placeholderMsg,
                draftPrompt = if (fromVoice) it.draftPrompt else "",
                isSending = true,
                errorMessage = null,
                liveProgress = LiveChatProgress(phase = com.example.data.LivePhase.THINKING, statusText = "Thinking...")
            )
        }
        if (fromVoice && _voiceOverlay.value.isOpen) {
            _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.THINKING, liveAssistantText = "") }
        }

        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            val activeProvider = _externalProvidersState.value.activeProvider
            if (activeProvider.type != AiProviderType.AI_API_HUB) {
                try {
                    val historyPairs = historySnapshot.dropLast(1).map {
                        (if (it.isUser) "user" else "assistant") to it.text
                    }
                    val extResult = externalProvidersStore.sendMessage(activeProvider, prompt, historyPairs)
                    _externalProvidersState.value = externalProvidersStore.load()
                    extResult.fold(
                        onSuccess = { rawReply ->
                            val cleanSpecReply = AiChatHelpers.stripBuildxAppBlocks(rawReply)
                            val (cleanReply, needsScreenSetup) = PhoneAssistantController.executeInlineTags(appContext, cleanSpecReply)
                            _chatUiState.update { cur ->
                                cur.copy(
                                    isSending = false,
                                    liveProgress = LiveChatProgress(),
                                    promptScreenControlSetup = needsScreenSetup,
                                    messages = cur.messages.map { m ->
                                        if (m.id == assistantMsgId) {
                                            m.copy(text = cleanReply, isStreaming = false, quotaCost = 0)
                                        } else m
                                    }
                                )
                            }
                            persistActiveConversation()
                            val shouldSpeak = (fromVoice && _voiceOverlay.value.isOpen) || _autoVoiceEnabled.value
                            if (shouldSpeak) {
                                val speakSnippet = AiChatHelpers.stripMarkdownForSpeech(cleanReply).take(220)
                                if (_voiceOverlay.value.isOpen) {
                                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.SPEAKING, liveAssistantText = speakSnippet) }
                                }
                                voiceManager.speak(
                                    rawText = cleanReply,
                                    messageId = assistantMsgId,
                                    onDone = {
                                        if (fromVoice && _voiceOverlay.value.isOpen) startVoiceOverlayListening()
                                    }
                                )
                            } else if (fromVoice && _voiceOverlay.value.isOpen) {
                                _voiceOverlay.update {
                                    it.copy(
                                        phase = VoiceOrbPhase.READY,
                                        liveAssistantText = AiChatHelpers.stripMarkdownForSpeech(cleanReply).take(220)
                                    )
                                }
                            }
                        },
                        onFailure = { err ->
                            _chatUiState.update { cur ->
                                cur.copy(
                                    isSending = false,
                                    liveProgress = LiveChatProgress(),
                                    errorMessage = err.message ?: "${activeProvider.name} request failed.",
                                    messages = cur.messages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                                )
                            }
                            if (fromVoice && _voiceOverlay.value.isOpen) {
                                _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.READY, errorMessage = err.message ?: "Provider error") }
                            }
                        }
                    )
                } catch (ce: CancellationException) {
                    throw ce
                }
                return@launch
            }

            val deviceId = getOrCreateDeviceId()
            val userId = _currentUser.value?.uid.orEmpty()
            val dateKey = PreferencesRepository.utcDateKeyFor(System.currentTimeMillis())
            try {
                val result = aiRepo.sendMessage(
                    userPrompt = prompt,
                    history = historySnapshot,
                    userId = userId,
                    deviceId = deviceId,
                    mode = mode,
                    depth = depth,
                    onProgress = { progress ->
                        _chatUiState.update { it.copy(liveProgress = progress) }
                    },
                    onPartialReply = { partial ->
                        val visiblePartial = PhoneAssistantController.stripActionTags(partial)
                        _chatUiState.update { cur ->
                            cur.copy(
                                messages = cur.messages.map { m ->
                                    if (m.id == assistantMsgId) m.copy(text = visiblePartial, isStreaming = true) else m
                                }
                            )
                        }
                        if (fromVoice && _voiceOverlay.value.isOpen) {
                            _voiceOverlay.update { it.copy(liveAssistantText = AiChatHelpers.stripMarkdownForSpeech(visiblePartial).take(220)) }
                        }
                    }
                )
                handleChatResult(result, assistantMsgId, dateKey, estimatedCost, fromVoice)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _chatUiState.update { cur ->
                    cur.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        errorMessage = e.localizedMessage ?: "Something went wrong. Please retry.",
                        messages = cur.messages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                    )
                }
                if (fromVoice && _voiceOverlay.value.isOpen) {
                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.READY, errorMessage = "Couldn't reach Anaya AI — tap mic to retry") }
                }
            }
        }
    }

    private fun sendImageGenerationRequest(prompt: String, aspectRatio: String) {
        val userMsg = ChatMessage(
            id = System.nanoTime(),
            text = prompt,
            isUser = true,
            modelId = HubModel.IMAGE.id
        )
        val assistantMsgId = System.nanoTime() + 1L
        val placeholder = ChatMessage(
            id = assistantMsgId,
            text = "Generating image ($aspectRatio)...",
            isUser = false,
            isStreaming = true,
            modelId = HubModel.IMAGE.id,
            imageAspectRatio = aspectRatio
        )
        _chatUiState.update {
            it.copy(
                messages = it.messages + userMsg + placeholder,
                draftPrompt = "",
                isSending = true,
                errorMessage = null,
                liveProgress = LiveChatProgress(com.example.data.LivePhase.THINKING, "Creating your image...")
            )
        }
        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            rewardsRepo.generateImage(prompt, aspectRatio, deviceId).fold(
                onSuccess = { img ->
                    val caption = buildString {
                        append("Watermark-free image ready (${img.width}×${img.height})")
                        if (img.warningMessage.isNotBlank()) append("\n\n_${img.warningMessage}_")
                    }
                    _chatUiState.update { cur ->
                        cur.copy(
                            isSending = false,
                            liveProgress = LiveChatProgress(),
                            messages = cur.messages.map { m ->
                                if (m.id == assistantMsgId) {
                                    m.copy(
                                        text = caption,
                                        isStreaming = false,
                                        imageLocalPath = img.localFilePath,
                                        imageMime = img.mime,
                                        imageAspectRatio = img.aspectRatio
                                    )
                                } else m
                            }
                        )
                    }
                    persistActiveConversation()
                },
                onFailure = { err ->
                    _chatUiState.update { cur ->
                        cur.copy(
                            isSending = false,
                            liveProgress = LiveChatProgress(),
                            errorMessage = err.message ?: "Image generation failed. Please retry.",
                            messages = cur.messages.filterNot { it.id == assistantMsgId }
                        )
                    }
                }
            )
        }
    }

    fun continueChatMessage(targetMessage: ChatMessage) {
        val state = _chatUiState.value
        if (state.isSending || targetMessage.isUser) return
        val historySnapshot = state.messages
        _chatUiState.update { cur ->
            cur.copy(
                isSending = true,
                errorMessage = null,
                liveProgress = LiveChatProgress(com.example.data.LivePhase.WRITING, "Continuing response..."),
                messages = cur.messages.map { m ->
                    if (m.id == targetMessage.id) m.copy(isStreaming = true) else m
                }
            )
        }
        activeChatJob?.cancel()
        activeChatJob = viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val userId = _currentUser.value?.uid.orEmpty()
            val dateKey = PreferencesRepository.utcDateKeyFor(System.currentTimeMillis())
            try {
                val result = aiRepo.continueMessage(
                    history = historySnapshot,
                    partialReply = targetMessage.text,
                    mode = AiChatMode.GENERAL,
                    depth = state.selectedDepth,
                    userId = userId,
                    deviceId = deviceId,
                    onProgress = { p -> _chatUiState.update { it.copy(liveProgress = p) } },
                    onPartialReply = { partial ->
                        _chatUiState.update { cur ->
                            cur.copy(messages = cur.messages.map { m ->
                                if (m.id == targetMessage.id) m.copy(text = partial, isStreaming = true) else m
                            })
                        }
                    }
                )
                handleChatResult(result, targetMessage.id, dateKey, 4, fromVoice = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _chatUiState.update { cur ->
                    cur.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        errorMessage = e.localizedMessage ?: "Could not continue response.",
                        messages = cur.messages.map { if (it.id == targetMessage.id) it.copy(isStreaming = false) else it }
                    )
                }
            }
        }
    }

    fun regenerateLast() {
        val state = _chatUiState.value
        if (state.isSending) return
        val lastUserMsg = state.messages.lastOrNull { it.isUser } ?: return
        val trimmed = state.messages.dropLastWhile { !it.isUser }.dropLast(1)
        _chatUiState.update { it.copy(messages = trimmed, errorMessage = null) }
        sendChatMessage(lastUserMsg.text, fromVoice = false)
    }

    fun dismissScreenControlPrompt() {
        _chatUiState.update { it.copy(promptScreenControlSetup = false) }
    }

    fun submitAiReport(snippet: String, reason: String, note: String) {
        viewModelScope.launch {
            val deviceId = getOrCreateDeviceId()
            val res = aiRepo.submitReport(snippet, reason, note, deviceId)
            val msg = if (res.isSuccess) "Report submitted. Thank you!" else "Could not submit report right now."
            Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun handleChatResult(
        result: ChatResult,
        assistantMsgId: Long,
        dateKey: String,
        estimatedCost: Int,
        fromVoice: Boolean
    ) {
        when (result) {
            is ChatResult.Success -> {
                result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                val effectiveDate = result.serverEpochMs?.let { PreferencesRepository.utcDateKeyFor(it) } ?: dateKey
                val charged = result.tokensCharged ?: estimatedCost
                if (result.dailyLimit != null && result.usedToday != null) {
                    serverDailyLimit = result.dailyLimit
                    prefsRepo.syncProxyChatUsage(effectiveDate, result.usedToday)
                    _chatUiState.update {
                        it.copy(
                            dailyLimit = result.dailyLimit,
                            usedToday = result.usedToday,
                            remainingToday = (result.dailyLimit - result.usedToday).coerceAtLeast(0)
                        )
                    }
                } else {
                    prefsRepo.recordChatMessageForDate(effectiveDate, serverDailyLimit, charged)
                }

                val (cleanReply, needsScreenSetup) = PhoneAssistantController.executeInlineTags(appContext, result.reply)
                _chatUiState.update { cur ->
                    cur.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        promptScreenControlSetup = needsScreenSetup,
                        messages = cur.messages.map { m ->
                            if (m.id == assistantMsgId) {
                                m.copy(text = cleanReply, isStreaming = false, quotaCost = charged)
                            } else m
                        }
                    )
                }
                persistActiveConversation()

                val shouldSpeak = (fromVoice && _voiceOverlay.value.isOpen) || _autoVoiceEnabled.value
                if (shouldSpeak) {
                    val speakSnippet = AiChatHelpers.stripMarkdownForSpeech(cleanReply).take(220)
                    if (_voiceOverlay.value.isOpen) {
                        _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.SPEAKING, liveAssistantText = speakSnippet) }
                    }
                    voiceManager.speak(
                        rawText = cleanReply,
                        messageId = assistantMsgId,
                        onDone = {
                            if (fromVoice && _voiceOverlay.value.isOpen) {
                                startVoiceOverlayListening()
                            }
                        }
                    )
                }
            }

            is ChatResult.Error -> {
                result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                if (result.dailyLimit != null && result.usedToday != null) {
                    serverDailyLimit = result.dailyLimit
                    val effectiveDate = result.serverEpochMs?.let { PreferencesRepository.utcDateKeyFor(it) } ?: dateKey
                    prefsRepo.syncProxyChatUsage(effectiveDate, result.usedToday)
                }
                _chatUiState.update { cur ->
                    cur.copy(
                        isSending = false,
                        liveProgress = LiveChatProgress(),
                        errorMessage = result.message,
                        messages = cur.messages.filterNot { it.id == assistantMsgId && it.text.isBlank() }
                            .map { if (it.id == assistantMsgId) it.copy(isStreaming = false) else it }
                    )
                }
                if (fromVoice && _voiceOverlay.value.isOpen) {
                    _voiceOverlay.update { it.copy(phase = VoiceOrbPhase.READY, errorMessage = result.message) }
                }
            }
        }
    }

    // --- Backend Config & Notifications ---

    private suspend fun syncRemoteConfig() {
        val cfg = aiRepo.fetchRemoteConfig() ?: return
        serverDailyLimit = cfg.dailyLimit
        _maintenanceMode.value = cfg.maintenanceMode
        _announcementText.value = cfg.announcementText
        cfg.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
        _chatUiState.update {
            it.copy(
                dailyLimit = cfg.dailyLimit,
                maxPromptChars = cfg.maxPromptChars,
                offerActive = cfg.offerActive,
                offerLabel = cfg.offerLabel,
                offerEndsAt = cfg.offerEndsAt,
                remainingToday = if (cfg.offerActive) 999999 else (cfg.dailyLimit - it.usedToday).coerceAtLeast(0) + it.tokenBalance
            )
        }
        _rewardsState.update { cur ->
            cur.copy(
                summary = cur.summary.copy(
                    offerActive = cfg.offerActive,
                    offerLabel = cfg.offerLabel,
                    offerEndsAt = cfg.offerEndsAt,
                    telegramGroupUrl = cfg.telegramGroupUrl,
                    telegramChannelUrl = cfg.telegramChannelUrl,
                    telegramGroupBonus = cfg.telegramGroupBonus,
                    telegramChannelBonus = cfg.telegramChannelBonus,
                    inviteBonusTokens = cfg.inviteBonusTokens
                )
            )
        }
    }

    private suspend fun syncNotifications() {
        val payload = aiRepo.fetchNotifications() ?: return
        _notifications.value = payload.notifications
        if (payload.announcementText.isNotBlank()) _announcementText.value = payload.announcementText
        payload.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
        recomputeUnreadNotifications()
    }

    private suspend fun syncChatQuotaStatus(deviceId: String) {
        val status = aiRepo.fetchChatStatus(deviceId) ?: return
        serverDailyLimit = status.dailyLimit
        status.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
        prefsRepo.syncProxyChatUsage(status.dateKey, status.usedToday)
        _chatUiState.update {
            it.copy(
                dailyLimit = status.dailyLimit,
                maxPromptChars = status.maxPromptChars,
                usedToday = status.usedToday,
                tokenBalance = status.tokenBalance,
                remainingToday = status.remainingToday,
                offerActive = status.offerActive || status.unlimited,
                offerLabel = status.offerLabel.ifBlank { it.offerLabel },
                offerEndsAt = status.offerEndsAt.ifBlank { it.offerEndsAt }
            )
        }
    }

    private fun recomputeUnreadNotifications() {
        val readIds = preferences.value.readNotificationIds
        _unreadNotificationCount.value = _notifications.value.count { it.id !in readIds }
    }

    private fun recomputeDisplayedTokens(prefs: UserPreferences) {
        val todayKey = PreferencesRepository.utcDateKeyFor(System.currentTimeMillis())
        val proxyUsed = if (prefs.proxyChatDateKey == todayKey) prefs.proxyChatUsedToday else 0
        val localUsed = if (prefs.chatDateKey == todayKey) prefs.chatCountToday else 0
        val used = maxOf(proxyUsed, localUsed)
        val limit = serverDailyLimit.coerceAtLeast(1)
        _chatUiState.update {
            it.copy(
                dailyLimit = limit,
                usedToday = used,
                remainingToday = if (it.offerActive) 999999 else (limit - used).coerceAtLeast(0) + it.tokenBalance
            )
        }
    }

    override fun onCleared() {
        voiceManager.release()
        super.onCleared()
    }
}
