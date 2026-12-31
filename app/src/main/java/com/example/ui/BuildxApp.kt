package com.example.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.assistant.HubAccessibilityService
import com.example.assistant.PhoneAssistantController
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.RewardsDialog
import com.example.ui.components.VoiceChatOverlay
import com.example.ui.components.VoiceSettingsDialog
import com.example.ui.screens.NovaChatScreen
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubRose

@Composable
fun BuildxApp(vm: BuildxViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
    val rewardsState by vm.rewardsState.collectAsStateWithLifecycle()

    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val announcementText by vm.announcementText.collectAsStateWithLifecycle()

    var showVoiceSettings by remember { mutableStateOf(false) }
    var showRewards by remember { mutableStateOf(false) }
    var showScreenControlDialog by remember { mutableStateOf(false) }
    var screenControlEnabled by remember { mutableStateOf(HubAccessibilityService.isEnabled(context)) }

    // Refresh live Accessibility status whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                screenControlEnabled = HubAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(chatState.promptScreenControlSetup) {
        if (chatState.promptScreenControlSetup) {
            screenControlEnabled = HubAccessibilityService.isEnabled(context)
            showScreenControlDialog = true
            vm.dismissScreenControlPrompt()
        }
    }

    val activeVoiceLabel = remember(availableVoices, selectedVoiceId) {
        availableVoices.firstOrNull { it.id == selectedVoiceId }?.label ?: "Aditi • Indian HD"
    }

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
        // Single-tab full-height experience: Anaya Chat + Watermark-Free Image Studio + HD Voice + Screen Control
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
            screenControlEnabled = screenControlEnabled,
            notifications = notifications,
            unreadNotificationCount = unreadCount,
            announcementText = announcementText,
            applyBottomNavPadding = true,
            onToggleDarkTheme = { vm.toggleDarkTheme() },
            onToggleAutoVoice = { vm.toggleAutoVoice() },
            onOpenVoiceSettings = { showVoiceSettings = true },
            onOpenScreenControl = {
                screenControlEnabled = HubAccessibilityService.isEnabled(context)
                showScreenControlDialog = true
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

        if (showScreenControlDialog) {
            ScreenControlSetupDialog(
                enabled = screenControlEnabled,
                onOpenAccessibility = {
                    PhoneAssistantController.openAccessibilitySettings(context)
                },
                onOpenAssistantPicker = {
                    PhoneAssistantController.openAssistantSettings(context)
                },
                onDismiss = { showScreenControlDialog = false }
            )
        }
    }
}

@Composable
private fun ScreenControlSetupDialog(
    enabled: Boolean,
    onOpenAccessibility: () -> Unit,
    onOpenAssistantPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = AppIcons.TouchApp,
                    contentDescription = null,
                    tint = if (enabled) HubEmerald else HubRose,
                    modifier = Modifier.size(22.dp)
                )
                Text("Anaya Screen Control", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (enabled) HubEmerald else HubRose).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (enabled) {
                            "Active — Anaya can control your screen on command."
                        } else {
                            "Optional — Enable \"Ai Api Hub Assistant\" in Accessibility Settings for screen actions."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enabled) HubEmerald else HubRose,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Text(
                    text = "Works right now (no setup needed):\n• Open any app (\"YouTube kholo\")\n• Torch ON / OFF\n• Volume up/down/mute & music control\n• Timers, alarms & dialer\n• YouTube / Google search & settings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Unlocked with Accessibility Service:\n• Back, Home, Recents, Notifications\n• Quick Settings, Screenshot & Lock Screen\n• Scroll up/down & Tap visible buttons\n\nNo background reading or tracking — actions run only when you ask.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onOpenAssistantPicker,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Default Voice Assistant Settings")
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (enabled) HubEmerald else HubRose,
                    contentColor = Color.White
                ),
                onClick = {
                    onOpenAccessibility()
                    onDismiss()
                }
            ) {
                Text(if (enabled) "Open Settings" else "Enable Access")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
