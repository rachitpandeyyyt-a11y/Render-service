package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.assistant.AnayaBackgroundService
import com.example.assistant.HubAccessibilityService
import com.example.assistant.PhoneAssistantController
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.ExternalAiProvidersDialog
import com.example.ui.components.RewardsDialog
import com.example.ui.components.VoiceChatOverlay
import com.example.ui.components.VoiceSettingsDialog
import com.example.ui.screens.NovaChatScreen
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubLavender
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
    val providersState by vm.externalProvidersState.collectAsStateWithLifecycle()
    val liveGeminiModels by vm.geminiAvailableModels.collectAsStateWithLifecycle()
    val isRefreshingGeminiModels by vm.isRefreshingGeminiModels.collectAsStateWithLifecycle()
    val geminiModelsStatus by vm.geminiModelsStatus.collectAsStateWithLifecycle()

    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val announcementText by vm.announcementText.collectAsStateWithLifecycle()

    var showVoiceSettings by remember { mutableStateOf(false) }
    var showRewards by remember { mutableStateOf(false) }
    var showProvidersDialog by remember { mutableStateOf(false) }
    var showScreenControlDialog by remember { mutableStateOf(false) }

    var screenControlEnabled by remember { mutableStateOf(HubAccessibilityService.isEnabled(context)) }
    val bgServiceRunning by AnayaBackgroundService.isRunning.collectAsStateWithLifecycle()
    var bgEnabled by remember(bgServiceRunning) {
        mutableStateOf(bgServiceRunning || AnayaBackgroundService.isPrefEnabled(context))
    }
    val bubbleFlowEnabled by HubAccessibilityService.bubbleEnabledFlow.collectAsStateWithLifecycle()
    var bubbleEnabled by remember(bubbleFlowEnabled) {
        mutableStateOf(HubAccessibilityService.isFloatingBubbleEnabled(context))
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            AnayaBackgroundService.start(context)
            bgEnabled = true
            Toast.makeText(context, "Anaya AI Background Mode ON", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notification permission helps keep Anaya AI active in background", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleBackgroundMode(turnOn: Boolean) {
        if (turnOn) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return
                }
            }
            AnayaBackgroundService.start(context)
            bgEnabled = true
            Toast.makeText(context, "Anaya AI Background Mode ON", Toast.LENGTH_SHORT).show()
        } else {
            AnayaBackgroundService.stop(context)
            bgEnabled = false
            Toast.makeText(context, "Background Mode stopped", Toast.LENGTH_SHORT).show()
        }
    }

    // Refresh live Accessibility & bubble status whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                screenControlEnabled = HubAccessibilityService.isEnabled(context)
                bubbleEnabled = HubAccessibilityService.isFloatingBubbleEnabled(context)
                bgEnabled = AnayaBackgroundService.isRunning.value || AnayaBackgroundService.isPrefEnabled(context)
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
        availableVoices.firstOrNull { it.id == selectedVoiceId }?.label ?: "Anaya Hindi • Built-in Offline"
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
        // Single-tab full-height experience: Anaya Chat + Watermark-Free Image Studio + Offline/HD Voice + Background Control + AI Providers
        NovaChatScreen(
            user = signedInUser,
            chatState = chatState,
            conversations = conversations,
            activeConversationId = activeConversationId,
            isDarkTheme = isDarkTheme,
            autoVoiceEnabled = autoVoiceEnabled,
            activeVoiceLabel = activeVoiceLabel,
            activeProviderName = providersState.activeProvider.name.substringBefore(" ("),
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
            onOpenProviders = { showProvidersDialog = true },
            onOpenScreenControl = {
                screenControlEnabled = HubAccessibilityService.isEnabled(context)
                bubbleEnabled = HubAccessibilityService.isFloatingBubbleEnabled(context)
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

        if (showProvidersDialog) {
            ExternalAiProvidersDialog(
                state = providersState,
                liveGeminiModels = liveGeminiModels,
                isRefreshingGeminiModels = isRefreshingGeminiModels,
                geminiModelsStatus = geminiModelsStatus,
                onRefreshGeminiModels = { apiKey -> vm.refreshGeminiModels(apiKey) },
                onSelectProvider = { id ->
                    vm.selectExternalProvider(id)
                    val chosen = providersState.providers.firstOrNull { it.id == id }?.name ?: "Provider"
                    Toast.makeText(context, "Switched to $chosen", Toast.LENGTH_SHORT).show()
                },
                onSaveGeminiConfig = { key, model ->
                    vm.saveGeminiProviderConfig(key, model)
                    Toast.makeText(context, "Gemini settings saved", Toast.LENGTH_SHORT).show()
                },
                onAddCustomProvider = { name, url, model, key ->
                    vm.addCustomProvider(name, url, model, key)
                    Toast.makeText(context, "Added $name", Toast.LENGTH_SHORT).show()
                },
                onDeleteCustomProvider = { id ->
                    vm.deleteCustomProvider(id)
                    Toast.makeText(context, "Provider removed", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showProvidersDialog = false }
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
                bgModeEnabled = bgEnabled,
                floatingBubbleEnabled = bubbleEnabled,
                onToggleBgMode = { toggleBackgroundMode(it) },
                onToggleFloatingBubble = { enable ->
                    if (enable && !screenControlEnabled) {
                        Toast.makeText(context, "Enable Anaya AI Screen Assistant first for floating bubble", Toast.LENGTH_SHORT).show()
                        PhoneAssistantController.openAccessibilitySettings(context)
                    } else {
                        HubAccessibilityService.setFloatingBubbleEnabled(context, enable)
                        bubbleEnabled = enable
                        Toast.makeText(
                            context,
                            if (enable) "Floating Anaya AI bubble ON" else "Floating bubble hidden",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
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
    bgModeEnabled: Boolean,
    floatingBubbleEnabled: Boolean,
    onToggleBgMode: (Boolean) -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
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
                Text("Anaya AI Background & Screen", fontWeight = FontWeight.Bold)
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
                            "Accessibility Active — Anaya AI can control any screen on command."
                        } else {
                            "Enable \"Anaya AI Screen Assistant\" in Accessibility Settings for full phone control."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enabled) HubEmerald else HubRose,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                // Background Mode switch
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run in Background",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Persistent notification for instant open & bubble toggle",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = bgModeEnabled,
                            onCheckedChange = onToggleBgMode,
                            modifier = Modifier.testTag("bg_mode_switch")
                        )
                    }
                }

                // Floating Heart Bubble switch
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Floating Quick Bubble",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = HubLavender
                            )
                            Text(
                                text = "Draggable ✦ button over any app (Back, Home, Shot, Scroll)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = floatingBubbleEnabled,
                            onCheckedChange = onToggleFloatingBubble,
                            modifier = Modifier.testTag("floating_bubble_switch")
                        )
                    }
                }

                Text(
                    text = "Works right now: Open apps, Torch ON/OFF, Volume, Timers, Alarms & Search.\nWith Accessibility: Back, Home, Recents, Notifications, Screenshot, Lock, Scroll, Swipe & Tap visible buttons.",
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
                Text(
                    text = "Powered by EKOAHAM Cloud",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = HubRose
                )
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
