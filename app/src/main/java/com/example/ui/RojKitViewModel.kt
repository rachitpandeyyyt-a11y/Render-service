package com.example.ui

import android.app.Application
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiChatRepository
import com.example.data.AiImageGenService
import com.example.data.AlarmEntity
import com.example.data.ApiResult
import com.example.data.BgRemoverService
import com.example.data.GeneratedImageItem
import com.example.data.ImgGenAspectRatio
import com.example.data.ImgGenQuotaState
import com.example.data.ImgGenResult
import com.example.data.ImgGenServiceException
import com.example.data.ImgGenStyle
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.data.CalcHistoryEntity
import com.example.data.CalorieLogEntity
import com.example.data.ChatMessage
import com.example.data.ChatResult
import com.example.data.CityWeatherResult
import com.example.data.CloudDeviceLockResult
import com.example.data.DictionaryEntry
import com.example.data.ExchangeRatesResult
import com.example.data.FactResult
import com.example.data.KeylessMultiProviderChatRepository
import com.example.data.LanguageApiService
import com.example.data.LanguageOption
import com.example.data.NoteEntity
import com.example.data.PlannerItemEntity
import com.example.data.PreferencesRepository
import com.example.data.PublicToolsApiService
import com.example.data.QrHistoryEntity
import com.example.data.RojKitDatabase
import com.example.data.RojKitRepository
import com.example.data.SecureNoteEntity
import com.example.data.TodoEntity
import com.example.data.TranslationResult
import com.example.data.TriviaQuestion
import com.example.data.UserAccount
import com.example.data.UserCloudRepository
import com.example.data.UserPreferences
import com.example.data.VaultItemEntity
import com.example.data.WaterLogEntity
import com.example.data.WikiSummaryResult
import com.example.data.authStateFlow
import com.example.data.maskEmailForDisplay
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import com.example.data.DeviceBindResult
import com.example.data.RemoteNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AppNotification(
    val id: Int,
    val title: String,
    val message: String,
    val timeLabel: String,
    val unread: Boolean = true,
    val remoteId: String? = null,
    val type: String = "info"
)

class RojKitViewModel(application: Application) : AndroidViewModel(application) {
    val db by lazy(LazyThreadSafetyMode.NONE) { RojKitDatabase.getInstance(application) }
    val repo by lazy(LazyThreadSafetyMode.NONE) { RojKitRepository(db) }
    val prefsRepo = PreferencesRepository(application)
    val userCloudRepo by lazy(LazyThreadSafetyMode.NONE) { UserCloudRepository(application) }
    val languageApi by lazy(LazyThreadSafetyMode.NONE) { LanguageApiService() }
    val supportedLanguages: List<LanguageOption> get() = languageApi.supportedLanguages
    val publicToolsApi by lazy(LazyThreadSafetyMode.NONE) { PublicToolsApiService() }
    val chatRepo: AiChatRepository by lazy(LazyThreadSafetyMode.NONE) { KeylessMultiProviderChatRepository() }
    val bgRemoverService by lazy(LazyThreadSafetyMode.NONE) { BgRemoverService() }
    val aiImageGenService by lazy(LazyThreadSafetyMode.NONE) { AiImageGenService() }

    private val _dailyChatLimit = MutableStateFlow(25)
    val dailyChatLimitFlow: StateFlow<Int> = _dailyChatLimit.asStateFlow()
    val dailyChatLimit: Int get() = _dailyChatLimit.value

    private val _dailyImgLimit = MutableStateFlow(5)
    val dailyImgLimitFlow: StateFlow<Int> = _dailyImgLimit.asStateFlow()

    private val _maxChatChars = MutableStateFlow(4000)
    val maxChatCharsFlow: StateFlow<Int> = _maxChatChars.asStateFlow()
    val maxChatChars: Int get() = _maxChatChars.value

    private val _proxyDateKey = MutableStateFlow("")
    private val _proxyUsedToday = MutableStateFlow<Int?>(null)
    val proxyUsedToday: StateFlow<Int?> = _proxyUsedToday.asStateFlow()

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val auth = Firebase.auth
            val initialUser = auth.currentUser
            if (initialUser != null) {
                _currentUser.value = initialUser
                onUserSignedIn(initialUser, refreshUpdates = false)
            }
            auth.authStateFlow().collect { user ->
                _currentUser.value = user
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val cloudAccount: StateFlow<UserAccount?> by lazy(LazyThreadSafetyMode.NONE) {
        currentUser
            .flatMapLatest { user ->
                if (user == null) {
                    flowOf(null)
                } else {
                    userCloudRepo.observeUserAccount(user.uid)
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            Log.w("RojKitVM", "Error observing user account", firestoreError ?: error)
                            emit(null)
                        }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    }

    private val _optimisticDarkTheme = MutableStateFlow<Boolean?>(null)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val isDarkTheme: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        prefsRepo.preferences.map { it.darkTheme }.distinctUntilChanged(),
        _optimisticDarkTheme
    ) { saved, optimistic ->
        optimistic ?: saved
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val favoriteIds: StateFlow<List<String>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.favoriteIds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val calcHistory: StateFlow<List<CalcHistoryEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.calcHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val notes: StateFlow<List<NoteEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val todos: StateFlow<List<TodoEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.todos.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val plannerItems: StateFlow<List<PlannerItemEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.plannerItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val alarms: StateFlow<List<AlarmEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.alarms.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val waterLogs: StateFlow<List<WaterLogEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.todayWater().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val calorieLogs: StateFlow<List<CalorieLogEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.todayCalories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val vaultItems: StateFlow<List<VaultItemEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.vaultItems.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val secureNotes: StateFlow<List<SecureNoteEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.secureNotes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    val qrHistory: StateFlow<List<QrHistoryEntity>> by lazy(LazyThreadSafetyMode.NONE) {
        repo.qrHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _vaultUnlocked = MutableStateFlow(false)
    val vaultUnlocked: StateFlow<Boolean> = _vaultUnlocked.asStateFlow()

    private val defaultNotifications = listOf(
        AppNotification(1, "Welcome to RojKit", "All everyday tools are ready to use right away.", "Ready", false),
        AppNotification(2, "RojKit AI", "Ask anything directly — up to 25 messages per day.", "Daily", false),
        AppNotification(3, "Direct Language Tools", "Translator & Dictionary connect directly to public online services.", "Live", false)
    )

    private val _notifications = MutableStateFlow(defaultNotifications)
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    val hasUnreadNotifications: StateFlow<Boolean> = _notifications
        .map { list -> list.any { it.unread } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _notificationsRefreshing = MutableStateFlow(false)
    val notificationsRefreshing: StateFlow<Boolean> = _notificationsRefreshing.asStateFlow()

    private val _announcementBanner = MutableStateFlow("")
    val announcementBanner: StateFlow<String> = _announcementBanner.asStateFlow()

    private val _maintenanceMode = MutableStateFlow(false)
    val maintenanceMode: StateFlow<Boolean> = _maintenanceMode.asStateFlow()

    private val _deviceLockError = MutableStateFlow<String?>(null)
    val deviceLockError: StateFlow<String?> = _deviceLockError.asStateFlow()

    private var lastLiveSyncElapsedMs: Long = 0L
    private var cachedDeviceId: String? = null

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                id = 1L,
                text = "Hi! I am RojKit AI. Ask me anything — you have 25 messages every day.",
                isUser = false
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _chatSending = MutableStateFlow(false)
    val chatSending: StateFlow<Boolean> = _chatSending.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _imgGenQuota = MutableStateFlow(ImgGenQuotaState())
    val imgGenQuota: StateFlow<ImgGenQuotaState> = _imgGenQuota.asStateFlow()

    private val _imgGenGenerating = MutableStateFlow(false)
    val imgGenGenerating: StateFlow<Boolean> = _imgGenGenerating.asStateFlow()

    private val _imgGenError = MutableStateFlow<String?>(null)
    val imgGenError: StateFlow<String?> = _imgGenError.asStateFlow()

    private val _imgGenHistory = MutableStateFlow<List<GeneratedImageItem>>(emptyList())
    val imgGenHistory: StateFlow<List<GeneratedImageItem>> = _imgGenHistory.asStateFlow()

    fun clearImgGenError() {
        _imgGenError.value = null
    }

    fun refreshImgGenStatus() {
        val user = currentUser.value
        if (user == null) {
            _imgGenQuota.value = ImgGenQuotaState()
            _imgGenError.value = null
            return
        }
        viewModelScope.launch {
            val deviceId = resolveDeviceId()
            aiImageGenService.fetchStatus(deviceId)
                .onSuccess { serverQuota ->
                    _imgGenQuota.value = serverQuota
                    _dailyImgLimit.value = serverQuota.limit
                }
                .onFailure { err ->
                    if (err is ImgGenServiceException && err.code == "DEVICE_LOCKED") {
                        forceRejectSignIn(err.message)
                        return@launch
                    }
                    if (err is ImgGenServiceException && err.code == "BANNED") {
                        _imgGenError.value = err.message
                    }
                }
        }
    }

    fun generateAiImage(
        prompt: String,
        style: ImgGenStyle,
        aspect: ImgGenAspectRatio,
        onSuccess: (GeneratedImageItem) -> Unit
    ) {
        if (_imgGenGenerating.value) return
        val user = currentUser.value
        if (user == null) {
            _imgGenError.value = "Please sign in with Google to generate images."
            return
        }
        val clean = prompt.trim()
        if (clean.length < 3) {
            _imgGenError.value = "Please describe what you want to create (min 3 characters)."
            return
        }
        _imgGenError.value = null
        _imgGenGenerating.value = true
        viewModelScope.launch {
            try {
                val deviceId = resolveDeviceId()
                when (val result = aiImageGenService.generateImage(clean, style, aspect, deviceId)) {
                    is ImgGenResult.Success -> {
                        _imgGenQuota.value = result.quota
                        _dailyImgLimit.value = result.quota.limit
                        _imgGenHistory.value = (listOf(result.item) + _imgGenHistory.value).take(6)
                        onSuccess(result.item)
                    }
                    is ImgGenResult.LimitReached -> {
                        _imgGenQuota.value = result.quota
                        _dailyImgLimit.value = result.quota.limit
                        _imgGenError.value = result.message
                    }
                    is ImgGenResult.DeviceLocked -> {
                        forceRejectSignIn(result.message)
                    }
                    is ImgGenResult.Banned -> {
                        _imgGenError.value = result.message
                    }
                    is ImgGenResult.Error -> {
                        result.quota?.let { _imgGenQuota.value = it }
                        _imgGenError.value = result.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _imgGenError.value = "Could not generate image: ${e.message ?: "Please retry."}"
            } finally {
                _imgGenGenerating.value = false
            }
        }
    }

    private suspend fun resolveDeviceId(): String {
        cachedDeviceId?.let { return it }
        val androidId = Settings.Secure.getString(
            getApplication<Application>().contentResolver,
            Settings.Secure.ANDROID_ID
        )?.takeIf { it.isNotBlank() && it != "9774d56d682e549c" }
        val raw = if (androidId != null) {
            androidId
        } else {
            val saved = prefsRepo.preferences.first().fallbackDeviceId
            if (saved.isNotBlank()) {
                saved
            } else {
                UUID.randomUUID().toString().also { prefsRepo.setFallbackDeviceId(it) }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest("rojkit:$raw".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24).also { cachedDeviceId = it }
    }

    private fun formatNotificationTime(iso: String): String {
        if (iso.isBlank()) return "LIVE"
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = parser.parse(iso.take(19)) ?: return "LIVE"
            val now = System.currentTimeMillis()
            val diffMin = ((now - parsed.time) / 60_000L).coerceAtLeast(0L)
            when {
                diffMin < 1L -> "Just now"
                diffMin < 60L -> "${diffMin}m ago"
                diffMin < 1440L -> "${diffMin / 60L}h ago"
                else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(parsed.time))
            }
        } catch (_: Exception) {
            "LIVE"
        }
    }

    private fun mergeNotifications(
        remoteList: List<RemoteNotification>,
        readIds: Set<String>,
        dailyLimit: Int
    ): List<AppNotification> {
        val remoteMapped = remoteList.map { r ->
            AppNotification(
                id = (r.id.hashCode() and 0x7FFFFFFF) + 1000,
                title = r.title,
                message = r.message,
                timeLabel = formatNotificationTime(r.createdAt),
                unread = r.id !in readIds,
                remoteId = r.id,
                type = r.type
            )
        }
        val defaults = defaultNotifications.map { n ->
            if (n.id == 2) n.copy(message = "Ask anything directly — up to $dailyLimit messages per day.") else n
        }
        return remoteMapped + defaults
    }

    private fun effectiveNowUtcMs(p: UserPreferences): Long {
        val nowElapsed = SystemClock.elapsedRealtime()
        return if (p.chatServerEpochMs > 0L && nowElapsed >= p.chatServerElapsedMs) {
            p.chatServerEpochMs + (nowElapsed - p.chatServerElapsedMs)
        } else {
            System.currentTimeMillis()
        }
    }

    fun todayDateKey(p: UserPreferences = preferences.value): String =
        PreferencesRepository.utcDateKeyFor(effectiveNowUtcMs(p))

    fun clearDeviceLockError() {
        _deviceLockError.value = null
    }

    fun refreshRemoteChatConfig() {
        refreshLiveUpdates(force = true)
    }

    fun refreshLiveUpdates(force: Boolean = false) {
        if (!chatRepo.usesServerProxy) return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (!force && lastLiveSyncElapsedMs > 0L && (nowElapsed - lastLiveSyncElapsedMs) < 30_000L) {
            return
        }
        lastLiveSyncElapsedMs = nowElapsed
        viewModelScope.launch {
            _notificationsRefreshing.value = true
            try {
                // Fetch config and notifications concurrently (config call also wakes Render)
                val (remote, notifPayload) = coroutineScope {
                    val configDeferred = async { chatRepo.fetchRemoteConfig() }
                    val notifDeferred = async { chatRepo.fetchNotifications() }
                    configDeferred.await() to notifDeferred.await()
                }
                val currentLimit = remote?.dailyLimit ?: _dailyChatLimit.value
                if (remote != null) {
                    _dailyChatLimit.value = remote.dailyLimit
                    _dailyImgLimit.value = remote.imgGenLimitPerAccount
                    _maxChatChars.value = remote.maxPromptChars
                    _maintenanceMode.value = remote.maintenanceMode
                    _announcementBanner.value = remote.announcementText
                    val greetingText = "Hi! I am RojKit AI. Ask me anything — you have ${remote.dailyLimit} messages every day."
                    val existingMsgs = _chatMessages.value
                    if (existingMsgs.size == 1 && existingMsgs.first().id == 1L && existingMsgs.first().text != greetingText) {
                        _chatMessages.value = listOf(
                            ChatMessage(id = 1L, text = greetingText, isUser = false)
                        )
                    }
                    remote.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                }
                if (notifPayload != null) {
                    if (remote == null || notifPayload.announcementText.isNotEmpty()) {
                        _announcementBanner.value = notifPayload.announcementText
                    }
                    val readIds = prefsRepo.preferences.first().readNotificationIds
                    _notifications.value = mergeNotifications(notifPayload.notifications, readIds, currentLimit)
                    if (remote?.serverEpochMs == null) {
                        notifPayload.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                    }
                } else if (remote != null) {
                    _notifications.value = _notifications.value.map { n ->
                        if (n.id == 2 && n.remoteId == null) {
                            n.copy(message = "Ask anything directly — up to ${remote.dailyLimit} messages per day.")
                        } else {
                            n
                        }
                    }
                }
            } finally {
                _notificationsRefreshing.value = false
            }
        }
    }

    fun refreshChatStatus() {
        if (!chatRepo.usesServerProxy) return
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val deviceId = resolveDeviceId()
            val status = chatRepo.fetchChatStatus(deviceId) ?: return@launch
            if (currentUser.value?.uid != user.uid) return@launch
            status.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
            _dailyChatLimit.value = status.dailyLimit
            _maxChatChars.value = status.maxPromptChars
            _proxyDateKey.value = status.dateKey
            _proxyUsedToday.value = status.usedToday
            prefsRepo.syncProxyChatUsage(status.dateKey, status.usedToday)
        }
    }

    private suspend fun forceRejectSignIn(message: String) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(getApplication()).clearCredentialState(ClearCredentialStateRequest())
            } catch (_: Exception) {
            }
            Firebase.auth.signOut()
        }
        onUserSignedOut()
        _deviceLockError.value = message
    }

    fun onUserSignedIn(user: FirebaseUser, refreshUpdates: Boolean = true) {
        _chatError.value = null
        _deviceLockError.value = null
        if (refreshUpdates) {
            refreshLiveUpdates(force = true)
        }
        viewModelScope.launch {
            val prefs = prefsRepo.preferences.first()
            val boundUid = prefs.boundUid
            if (boundUid.isNotBlank() && boundUid != user.uid) {
                val hint = prefs.boundEmailMasked.ifBlank { "another Google account" }
                forceRejectSignIn(
                    "This phone is already linked to $hint. Only 1 account sign-up and sign-in is allowed per phone."
                )
                return@launch
            }

            val deviceId = resolveDeviceId()
            var renderVerifiedAllowed = false

            if (chatRepo.usesServerProxy) {
                when (val bindResult = chatRepo.verifyDeviceBinding(deviceId)) {
                    is DeviceBindResult.Locked -> {
                        forceRejectSignIn(bindResult.message)
                        return@launch
                    }
                    is DeviceBindResult.Banned -> {
                        forceRejectSignIn(bindResult.message)
                        return@launch
                    }
                    is DeviceBindResult.Allowed -> {
                        renderVerifiedAllowed = true
                    }
                    DeviceBindResult.Unavailable -> {
                        // Fall through to Firestore immutable /device_locks check
                    }
                }
            }

            when (val cloudLock = userCloudRepo.verifyOrClaimDeviceLock(user, deviceId)) {
                CloudDeviceLockResult.Allowed -> {
                    prefsRepo.bindDeviceAccount(user.uid, maskEmailForDisplay(user.email))
                    userCloudRepo.ensureUserDocument(user, todayDateKey())
                }
                is CloudDeviceLockResult.Locked -> {
                    forceRejectSignIn(
                        "This phone is already linked to ${cloudLock.boundEmailMasked}. Only 1 account sign-up and sign-in is allowed per phone."
                    )
                }
                is CloudDeviceLockResult.Unavailable -> {
                    if (boundUid == user.uid || renderVerifiedAllowed) {
                        prefsRepo.bindDeviceAccount(user.uid, maskEmailForDisplay(user.email))
                        userCloudRepo.ensureUserDocument(user, todayDateKey())
                    } else {
                        forceRejectSignIn(
                            "Could not verify single-account device lock. Please check your internet connection and try again."
                        )
                    }
                }
            }
        }
    }

    fun onUserSignedOut() {
        _proxyUsedToday.value = null
        _proxyDateKey.value = ""
        _imgGenQuota.value = ImgGenQuotaState()
        _imgGenError.value = null
        _imgGenHistory.value = emptyList()
        viewModelScope.launch { prefsRepo.clearProxyChatUsage() }
        clearChat()
    }

    fun usedChatMessagesToday(
        p: UserPreferences,
        account: UserAccount? = cloudAccount.value,
        serverUsedOverride: Int? = _proxyUsedToday.value
    ): Int {
        val today = todayDateKey(p)
        return if (chatRepo.usesServerProxy) {
            when {
                serverUsedOverride != null && _proxyDateKey.value == today -> serverUsedOverride
                p.proxyChatDateKey == today -> p.proxyChatUsedToday
                else -> 0
            }
        } else if (account != null) {
            when {
                account.chatDateKey.isBlank() -> 0
                today > account.chatDateKey -> 0
                else -> account.chatCountToday.toInt()
            }
        } else {
            when {
                p.chatDateKey.isBlank() -> 0
                today > p.chatDateKey -> 0
                else -> p.chatCountToday
            }
        }
    }

    fun remainingChatMessages(
        p: UserPreferences,
        account: UserAccount? = cloudAccount.value,
        limitOverride: Int = dailyChatLimit,
        serverUsedOverride: Int? = _proxyUsedToday.value
    ): Int {
        val used = usedChatMessagesToday(p, account, serverUsedOverride)
        return (limitOverride - used).coerceAtLeast(0)
    }

    fun chatResetLabel(p: UserPreferences): String {
        val nowUtc = effectiveNowUtcMs(p)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowUtc
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val remainingMs = (cal.timeInMillis - nowUtc).coerceAtLeast(60_000L)
        val hours = remainingMs / 3_600_000L
        val minutes = (remainingMs % 3_600_000L) / 60_000L
        return if (hours > 0) "Resets in ${hours}h ${minutes}m" else "Resets in ${minutes}m"
    }

    fun dismissChatError() {
        _chatError.value = null
    }

    fun sendChatMessage(text: String) {
        val clean = text.trim().take(maxChatChars)
        if (clean.isEmpty() || _chatSending.value) return
        val user = Firebase.auth.currentUser
        if (user == null) {
            _chatError.value = "Please sign in with Google to use RojKit Chat."
            return
        }
        val currentPrefs = preferences.value
        val dateKey = todayDateKey(currentPrefs)
        val userHash = MessageDigest.getInstance("SHA-256")
            .digest("rojkit:${user.uid}".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)

        viewModelScope.launch {
            _chatError.value = null
            _chatSending.value = true
            var reservedLocally = false
            try {
                if (!chatRepo.usesServerProxy) {
                    val reserveResult = userCloudRepo.reserveChatMessage(user, dateKey, dailyChatLimit)
                    val allowed = reserveResult.getOrElse {
                        _chatError.value = "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection."
                        return@launch
                    }
                    if (!allowed) {
                        _chatError.value = "Daily limit of $dailyChatLimit messages reached. ${chatResetLabel(preferences.value)}."
                        return@launch
                    }
                    reservedLocally = true
                }
                val deviceId = resolveDeviceId()
                val userMsg = ChatMessage(id = System.currentTimeMillis(), text = clean, isUser = true)
                _chatMessages.value = _chatMessages.value + userMsg
                when (val result = chatRepo.sendMessage(clean, _chatMessages.value, userHash, deviceId)) {
                    is ChatResult.Success -> {
                        result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                        result.dailyLimit?.let { _dailyChatLimit.value = it }
                        val serverDateKey = result.serverEpochMs?.let { PreferencesRepository.utcDateKeyFor(it) } ?: dateKey
                        if (result.usedToday != null) {
                            _proxyDateKey.value = serverDateKey
                            _proxyUsedToday.value = result.usedToday
                            prefsRepo.syncProxyChatUsage(serverDateKey, result.usedToday)
                        }
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            id = System.currentTimeMillis() + 1L,
                            text = result.reply,
                            isUser = false
                        )
                    }
                    is ChatResult.Error -> {
                        result.serverEpochMs?.let { prefsRepo.syncServerTime(it) }
                        result.dailyLimit?.let { _dailyChatLimit.value = it }
                        val serverDateKey = result.serverEpochMs?.let { PreferencesRepository.utcDateKeyFor(it) } ?: dateKey
                        if (result.usedToday != null) {
                            _proxyDateKey.value = serverDateKey
                            _proxyUsedToday.value = result.usedToday
                            prefsRepo.syncProxyChatUsage(serverDateKey, result.usedToday)
                        }
                        if (reservedLocally && !result.handledByProxy) {
                            userCloudRepo.refundChatMessage(user.uid, dateKey)
                        }
                        if (result.deviceLocked) {
                            forceRejectSignIn(result.message)
                        } else {
                            _chatError.value = if (result.dailyLimitReached) {
                                "Daily limit of $dailyChatLimit messages reached. ${chatResetLabel(preferences.value)}."
                            } else {
                                result.message
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("RojKitVM", "Unexpected chat error", e)
                if (reservedLocally) {
                    try { userCloudRepo.refundChatMessage(user.uid, dateKey) } catch (_: Exception) {}
                }
                _chatError.value = "Something went wrong. Please check your connection and try again."
            } finally {
                _chatSending.value = false
            }
        }
    }

    fun reportAiMessage(messageText: String, reason: String, note: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (chatRepo.usesServerProxy) {
                val deviceId = resolveDeviceId()
                val proxyRes = chatRepo.submitReport(
                    messageSnippet = messageText,
                    reason = reason,
                    note = note,
                    deviceId = deviceId
                )
                if (proxyRes.isSuccess) {
                    onComplete(true)
                    return@launch
                }
            }
            val res = userCloudRepo.submitAiReport(messageSnippet = messageText, reason = reason, note = note)
            onComplete(res.isSuccess)
        }
    }

    suspend fun deleteCloudAccountData(uid: String): Result<Unit> =
        userCloudRepo.deleteAccountData(uid)

    fun clearChat() {
        _chatError.value = null
        _chatMessages.value = listOf(
            ChatMessage(
                id = 1L,
                text = "Chat cleared! Ask me anything to start fresh.",
                isUser = false
            )
        )
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun markNotificationsRead() {
        val current = _notifications.value
        val remoteIds = current.mapNotNull { it.remoteId }
        _notifications.value = current.map { it.copy(unread = false) }
        if (remoteIds.isNotEmpty()) {
            viewModelScope.launch {
                prefsRepo.markNotificationIdsRead(remoteIds)
            }
        }
    }

    fun toggleFavorite(toolId: String) {
        viewModelScope.launch {
            val isFav = toolId in favoriteIds.value
            repo.toggleFavorite(toolId, isFav)
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        _optimisticDarkTheme.value = enabled
        viewModelScope.launch {
            prefsRepo.setDarkTheme(enabled)
            _optimisticDarkTheme.value = null
        }
    }

    fun setDisplayName(name: String) {
        viewModelScope.launch { prefsRepo.setDisplayName(name) }
    }

    fun setProUnlocked(unlocked: Boolean) {
        viewModelScope.launch { prefsRepo.setProUnlocked(unlocked) }
    }

    // Calculator
    fun addCalcHistory(expr: String, res: String) {
        viewModelScope.launch { repo.addCalcHistory(expr, res) }
    }

    fun clearCalcHistory() {
        viewModelScope.launch { repo.clearCalcHistory() }
    }

    // Productivity
    fun saveNote(note: NoteEntity) { viewModelScope.launch { repo.saveNote(note) } }
    fun deleteNote(id: Int) { viewModelScope.launch { repo.deleteNote(id) } }
    fun saveTodo(todo: TodoEntity) { viewModelScope.launch { repo.saveTodo(todo) } }
    fun toggleTodo(todo: TodoEntity) { viewModelScope.launch { repo.updateTodo(todo.copy(isDone = !todo.isDone)) } }
    fun deleteTodo(id: Int) { viewModelScope.launch { repo.deleteTodo(id) } }
    fun addPlannerItem(slot: String, time: String, task: String) {
        viewModelScope.launch { repo.addPlannerItem(PlannerItemEntity(slot = slot, timeLabel = time, task = task)) }
    }
    fun togglePlannerItem(item: PlannerItemEntity) {
        viewModelScope.launch { repo.updatePlannerItem(item.copy(isDone = !item.isDone)) }
    }
    fun deletePlannerItem(id: Int) { viewModelScope.launch { repo.deletePlannerItem(id) } }

    // Time
    fun addAlarm(hour: Int, minute: Int, label: String) {
        viewModelScope.launch { repo.addAlarm(AlarmEntity(hour = hour, minute = minute, label = label)) }
    }
    fun toggleAlarm(alarm: AlarmEntity) {
        viewModelScope.launch { repo.updateAlarm(alarm.copy(enabled = !alarm.enabled)) }
    }
    fun deleteAlarm(id: Int) { viewModelScope.launch { repo.deleteAlarm(id) } }

    // Health
    fun addWater(ml: Int) { viewModelScope.launch { repo.addWater(ml) } }
    fun resetWater() { viewModelScope.launch { repo.resetWater() } }
    fun setWaterGoal(ml: Int) { viewModelScope.launch { prefsRepo.setWaterGoal(ml) } }
    fun addManualSteps(delta: Int) { viewModelScope.launch { prefsRepo.addManualSteps(delta) } }
    fun resetManualSteps() { viewModelScope.launch { prefsRepo.resetManualSteps() } }
    fun setStepGoal(goal: Int) { viewModelScope.launch { prefsRepo.setStepGoal(goal) } }
    fun addCalorie(name: String, kcal: Int, meal: String) {
        viewModelScope.launch { repo.addCalorie(name, kcal, meal) }
    }
    fun deleteCalorie(id: Int) { viewModelScope.launch { repo.deleteCalorie(id) } }
    fun setCalorieGoal(goal: Int) { viewModelScope.launch { prefsRepo.setCalorieGoal(goal) } }

    // Security Vault
    fun setVaultPin(pin: String) {
        viewModelScope.launch {
            prefsRepo.setVaultPin(pin)
            _vaultUnlocked.value = true
        }
    }

    fun tryUnlockVault(pin: String): Boolean {
        val p = preferences.value
        val ok = prefsRepo.verifyVaultPin(pin, p.vaultPinHash, p.vaultPinSalt)
        if (ok) _vaultUnlocked.value = true
        return ok
    }

    fun lockVault() {
        _vaultUnlocked.value = false
    }

    fun addVaultItem(title: String, category: String, secret: String) {
        viewModelScope.launch {
            repo.addVaultItem(VaultItemEntity(title = title, category = category, secretValue = secret))
        }
    }
    fun deleteVaultItem(id: Int) { viewModelScope.launch { repo.deleteVaultItem(id) } }

    fun addSecureNote(title: String, content: String) {
        viewModelScope.launch {
            repo.addSecureNote(SecureNoteEntity(title = title, content = content))
        }
    }
    fun deleteSecureNote(id: Int) { viewModelScope.launch { repo.deleteSecureNote(id) } }

    // QR History
    fun addQrHistory(payload: String, type: String) {
        viewModelScope.launch { repo.addQrHistory(payload, type) }
    }
    fun deleteQrHistory(id: Int) { viewModelScope.launch { repo.deleteQrHistory(id) } }

    // Live Online Language API wrappers
    suspend fun translateText(text: String, sourceCode: String, targetCode: String): ApiResult<TranslationResult> =
        languageApi.translate(text, sourceCode, targetCode)

    suspend fun lookupWord(word: String): ApiResult<DictionaryEntry> =
        languageApi.lookupWord(word)

    // Keyless Public Online Tool APIs
    suspend fun fetchExchangeRates(base: String): ApiResult<ExchangeRatesResult> =
        publicToolsApi.fetchExchangeRates(base)

    suspend fun fetchWeatherAndAqi(cityQuery: String): ApiResult<CityWeatherResult> =
        publicToolsApi.fetchWeatherAndAqi(cityQuery)

    suspend fun searchWikipedia(query: String): ApiResult<List<String>> =
        publicToolsApi.searchWikipedia(query)

    suspend fun fetchWikiSummary(title: String): ApiResult<WikiSummaryResult> =
        publicToolsApi.fetchWikiSummary(title)

    suspend fun fetchTriviaQuestion(difficulty: String = "", categoryId: Int? = null): ApiResult<TriviaQuestion> =
        publicToolsApi.fetchTriviaQuestion(difficulty, categoryId)

    suspend fun fetchRandomFact(): FactResult =
        publicToolsApi.fetchRandomFact()
}
