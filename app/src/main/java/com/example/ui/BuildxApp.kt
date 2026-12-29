package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.RewardsDialog
import com.example.ui.components.VoiceChatOverlay
import com.example.ui.components.VoiceSettingsDialog
import com.example.ui.screens.ApiHubTabScreen
import com.example.ui.screens.NovaChatScreen
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubCyan
import com.example.ui.theme.HubEmerald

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

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Chat, 1 = API Keys
    var showVoiceSettings by remember { mutableStateOf(false) }
    var showRewards by remember { mutableStateOf(false) }

    val activeVoiceLabel = remember(availableVoices, selectedVoiceId) {
        availableVoices.firstOrNull { it.id == selectedVoiceId }?.label ?: "Aditi • Indian HD"
    }

    val apiTodayRequests = developerApiState.dashboard?.todayTotalRequests ?: 0
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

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

    fun switchToApiKeysTab() {
        selectedTab = 1
        vm.loadDeveloperApiKeys()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (selectedTab == 0) {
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
                        applyBottomNavPadding = false,
                        onToggleDarkTheme = { vm.toggleDarkTheme() },
                        onToggleAutoVoice = { vm.toggleAutoVoice() },
                        onOpenVoiceSettings = { showVoiceSettings = true },
                        onOpenDeveloperApi = { switchToApiKeysTab() },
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
                } else {
                    ApiHubTabScreen(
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
                        onOpenRewards = {
                            showRewards = true
                            vm.loadRewards()
                        }
                    )
                }
            }

            // Sleek 2-Tab Bottom Bar: Chat | API Keys (hidden while keyboard is open to avoid dead gap)
            if (!imeOpen) {
                HubTwoTabBar(
                    selectedTab = selectedTab,
                    apiTodayRequests = apiTodayRequests,
                    onSelectChat = { selectedTab = 0 },
                    onSelectApiKeys = { switchToApiKeysTab() }
                )
            }
        }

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

@Composable
private fun HubTwoTabBar(
    selectedTab: Int,
    apiTodayRequests: Int,
    onSelectChat: () -> Unit,
    onSelectApiKeys: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HubTabItem(
                    selected = selectedTab == 0,
                    icon = AppIcons.ChatBubble,
                    label = "Chat",
                    accent = HubEmerald,
                    onClick = onSelectChat,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bottom_tab_chat")
                )
                HubTabItem(
                    selected = selectedTab == 1,
                    icon = AppIcons.Key,
                    label = if (apiTodayRequests > 0) "API Keys · $apiTodayRequests" else "API Keys",
                    accent = HubCyan,
                    onClick = onSelectApiKeys,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bottom_tab_api_keys")
                )
            }
        }
    }
}

@Composable
private fun HubTabItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.42f)) else null,
        onClick = onClick,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
