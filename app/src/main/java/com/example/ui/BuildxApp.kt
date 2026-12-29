package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.DeveloperApiDialog
import com.example.ui.components.RewardsDialog
import com.example.ui.components.VoiceChatOverlay
import com.example.ui.components.VoiceSettingsDialog
import com.example.ui.screens.NovaChatScreen

@Composable
fun BuildxApp(vm: BuildxViewModel) {
    val context = LocalContext.current
    val currentUser by vm.currentUser.collectAsStateWithLifecycle()
    val isDarkTheme by vm.isDarkTheme.collectAsStateWithLifecycle()
    val autoVoiceEnabled by vm.autoVoiceEnabled.collectAsStateWithLifecycle()
    val isVerifyingDevice by vm.isVerifyingDevice.collectAsStateWithLifecycle()
    val authErrorMessage by vm.authErrorMessage.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()

    val chatState by vm.chatUiState.collectAsStateWithLifecycle()
    val conversations by vm.conversations.collectAsStateWithLifecycle()
    val activeConversationId by vm.activeConversationId.collectAsStateWithLifecycle()
    val voiceOverlay by vm.voiceOverlay.collectAsStateWithLifecycle()
    val isDictating by vm.isDictating.collectAsStateWithLifecycle()
    val isSpeaking by vm.isSpeaking.collectAsStateWithLifecycle()
    val isLoadingVoice by vm.isLoadingVoice.collectAsStateWithLifecycle()
    val speakingMessageId by vm.speakingMessageId.collectAsStateWithLifecycle()
    val availableVoices by vm.availableVoices.collectAsStateWithLifecycle()
    val selectedVoiceId by vm.selectedVoiceId.collectAsStateWithLifecycle()
    val speechRate by vm.speechRate.collectAsStateWithLifecycle()
    val developerApiState by vm.developerApiState.collectAsStateWithLifecycle()
    val rewardsState by vm.rewardsState.collectAsStateWithLifecycle()

    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val announcementText by vm.announcementText.collectAsStateWithLifecycle()

    var showVoiceSettings by remember { mutableStateOf(false) }
    var showDeveloperApi by remember { mutableStateOf(false) }
    var showRewards by remember { mutableStateOf(false) }

    val activeVoiceLabel = remember(availableVoices, selectedVoiceId) {
        availableVoices.firstOrNull { it.id == selectedVoiceId }?.label ?: "Aditi • Indian HD"
    }

    val apiTodayRequests = developerApiState.dashboard?.todayTotalRequests ?: 0

    val signedInUser = currentUser
    if (signedInUser == null || isVerifyingDevice) {
        BuildxAuthGateScreen(
            dailyChatLimit = chatState.dailyLimit,
            boundEmailMasked = prefs.boundEmailMasked,
            externalError = authErrorMessage,
            isVerifyingDevice = isVerifyingDevice,
            onSignedIn = { vm.clearAuthError() }
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NovaChatScreen(
            user = signedInUser,
            chatState = chatState,
            conversations = conversations,
            activeConversationId = activeConversationId,
            isDarkTheme = isDarkTheme,
            autoVoiceEnabled = autoVoiceEnabled,
            activeVoiceLabel = activeVoiceLabel,
            isDictating = isDictating,
            isSpeaking = isSpeaking,
            speakingMessageId = speakingMessageId,
            apiTodayRequests = apiTodayRequests,
            notifications = notifications,
            unreadNotificationCount = unreadCount,
            announcementText = announcementText,
            onToggleDarkTheme = { vm.toggleDarkTheme() },
            onToggleAutoVoice = { vm.toggleAutoVoice() },
            onOpenVoiceSettings = { showVoiceSettings = true },
            onOpenDeveloperApi = {
                showDeveloperApi = true
                vm.loadDeveloperApiKeys()
            },
            onOpenRewards = {
                showRewards = true
                vm.loadRewards()
            },
            onSelectModel = { vm.selectModel(it) },
            onSelectImageAspect = { vm.selectImageAspect(it) },
            onNewChat = { vm.startNewChat() },
            onSelectConversation = { vm.selectConversation(it) },
            onDeleteConversation = { vm.deleteConversation(it) },
            onDraftChange = { vm.setDraftPrompt(it) },
            onDepthChange = { vm.setChatDepth(it) },
            onSendPrompt = { vm.sendChatMessage(it) },
            onStopGeneration = { vm.stopGeneration() },
            onContinueMessage = { vm.continueChatMessage(it) },
            onRegenerateLast = { vm.regenerateLast() },
            onToggleDictation = { vm.toggleInlineDictation() },
            onOpenVoiceOverlay = { vm.openVoiceOverlay() },
            onToggleReadAloud = { vm.toggleMessageReadAloud(it) },
            onStopSpeaking = { vm.stopSpeaking() },
            onReportMessage = { snippet, reason, note -> vm.submitAiReport(snippet, reason, note) },
            onMarkNotificationsRead = { vm.markAllNotificationsRead() },
            onSignOut = { vm.signOut() },
            onDeleteAccount = {
                vm.deleteAccount { _, message ->
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }
            }
        )

        if (voiceOverlay.isOpen) {
            VoiceChatOverlay(
                phase = voiceOverlay.phase,
                rmsLevel = voiceOverlay.rmsLevel,
                liveUserTranscript = voiceOverlay.liveUserTranscript,
                liveAssistantText = voiceOverlay.liveAssistantText,
                voiceError = voiceOverlay.errorMessage,
                activeVoiceLabel = activeVoiceLabel,
                isLoadingVoice = isLoadingVoice,
                onOpenVoicePicker = { showVoiceSettings = true },
                onToggleMic = { vm.toggleVoiceOverlayMic() },
                onInterruptSpeaking = { vm.interruptVoiceOverlaySpeaking() },
                onClose = { vm.closeVoiceOverlay() }
            )
        }

        if (showVoiceSettings) {
            VoiceSettingsDialog(
                voices = availableVoices,
                selectedVoiceId = selectedVoiceId,
                speechRate = speechRate,
                isSpeaking = isSpeaking,
                isLoadingVoice = isLoadingVoice,
                onSelectVoice = { vm.selectVoice(it) },
                onSelectSpeed = { vm.selectSpeechRate(it) },
                onPreviewVoice = { id, rate -> vm.previewVoice(id, rate) },
                onStopSpeaking = { vm.stopSpeaking() },
                onDismiss = { showVoiceSettings = false }
            )
        }

        if (showDeveloperApi) {
            DeveloperApiDialog(
                dashboard = developerApiState.dashboard,
                isLoading = developerApiState.isLoading,
                isCreating = developerApiState.isCreating,
                errorMessage = developerApiState.errorMessage,
                newlyCreatedRawKey = developerApiState.newlyCreatedRawKey,
                onDismissReveal = { vm.dismissCreatedApiKey() },
                onRefresh = { vm.loadDeveloperApiKeys() },
                onCreateKey = { label, expiryDays, monthlyLimit ->
                    vm.createDeveloperApiKey(label, expiryDays, monthlyLimit)
                },
                onRevokeKey = { id -> vm.revokeDeveloperApiKey(id) },
                onDismiss = { showDeveloperApi = false }
            )
        }

        if (showRewards) {
            RewardsDialog(
                state = rewardsState,
                onRefresh = { vm.loadRewards() },
                onRedeemCode = { vm.redeemCode(it) },
                onClaimInvite = { vm.claimInviteCode(it) },
                onClaimTelegram = { vm.claimTelegramReward(it) },
                onClearFeedback = { vm.clearRewardsFeedback() },
                onDismiss = { showRewards = false }
            )
        }
    }
}
