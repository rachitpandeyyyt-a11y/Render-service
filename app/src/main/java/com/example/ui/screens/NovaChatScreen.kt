package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiResponseDepth
import com.example.data.ChatConversation
import com.example.data.ChatMessage
import com.example.data.HubModel
import com.example.data.RemoteNotification
import com.example.ui.NovaChatUiState
import com.example.ui.components.FileShareHelper
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.DarkUserBubble
import com.example.ui.theme.HubCyan
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubGold
import com.example.ui.theme.HubRose
import com.example.ui.theme.HubViolet
import com.example.ui.theme.LightUserBubble
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import kotlin.math.max

private enum class PendingMicAction { DICTATION, VOICE_OVERLAY }
private val IMAGE_ASPECTS = listOf("1:1", "4:3", "3:4", "16:9", "9:16")

@Composable
fun NovaChatScreen(
    user: FirebaseUser,
    chatState: NovaChatUiState,
    conversations: List<ChatConversation>,
    activeConversationId: String,
    isDarkTheme: Boolean,
    autoVoiceEnabled: Boolean,
    activeVoiceLabel: String,
    activeProviderName: String = "Ai Api Hub",
    isDictating: Boolean,
    isSpeaking: Boolean,
    speakingMessageId: Long?,
    screenControlEnabled: Boolean = false,
    notifications: List<RemoteNotification>,
    unreadNotificationCount: Int,
    announcementText: String,
    applyBottomNavPadding: Boolean = true,
    onToggleDarkTheme: () -> Unit,
    onToggleAutoVoice: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenProviders: () -> Unit = {},
    onOpenScreenControl: () -> Unit = {},
    onOpenRewards: () -> Unit = {},
    onSelectModel: (HubModel) -> Unit = {},
    onSelectImageAspect: (String) -> Unit = {},
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onDraftChange: (String) -> Unit,
    onDepthChange: (AiResponseDepth) -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onContinueMessage: (ChatMessage) -> Unit,
    onRegenerateLast: () -> Unit,
    onToggleDictation: () -> Unit,
    onOpenVoiceOverlay: () -> Unit,
    onToggleReadAloud: (ChatMessage) -> Unit,
    onStopSpeaking: () -> Unit,
    onReportMessage: (snippet: String, reason: String, note: String) -> Unit,
    onMarkNotificationsRead: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val listState = rememberLazyListState()
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var reportTargetSnippet by remember { mutableStateOf<String?>(null) }
    var pendingMicAction by remember { mutableStateOf<PendingMicAction?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingMicAction
        pendingMicAction = null
        if (granted) {
            when (action) {
                PendingMicAction.DICTATION -> onToggleDictation()
                PendingMicAction.VOICE_OVERLAY -> onOpenVoiceOverlay()
                null -> Unit
            }
        } else {
            Toast.makeText(context, "Microphone permission is required for voice chat.", Toast.LENGTH_SHORT).show()
        }
    }

    fun requestMicAndRun(action: PendingMicAction) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (action == PendingMicAction.DICTATION) onToggleDictation() else onOpenVoiceOverlay()
        } else {
            pendingMicAction = action
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(chatState.messages.size, chatState.messages.lastOrNull()?.text?.length, chatState.messages.lastOrNull()?.imageLocalPath) {
        if (chatState.messages.isNotEmpty()) {
            listState.scrollToItem(chatState.messages.lastIndex)
        }
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications") },
            text = {
                if (notifications.isEmpty()) {
                    Text("No announcements right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        notifications.take(8).forEach { n ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(2.dp))
                                    Text(n.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Delete Account?") },
            text = { Text("This permanently deletes your Google sign-in profile from Ai Api Hub. Local chat history on this phone can also be cleared from the drawer.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (reportTargetSnippet != null) {
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTargetSnippet = null },
            title = { Text("Report response") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Help us improve Ai Api Hub by describing the issue.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(400) },
                        label = { Text("What went wrong?") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val snippet = reportTargetSnippet.orEmpty()
                    reportTargetSnippet = null
                    onReportMessage(snippet, "quality", note)
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetSnippet = null }) { Text("Cancel") }
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            HubHistoryDrawer(
                user = user,
                conversations = conversations,
                activeConversationId = activeConversationId,
                chatState = chatState,
                isDarkTheme = isDarkTheme,
                activeVoiceLabel = activeVoiceLabel,
                activeProviderName = activeProviderName,
                screenControlEnabled = screenControlEnabled,
                unreadNotificationCount = unreadNotificationCount,
                onNewChat = {
                    scope.launch { drawerState.close() }
                    onNewChat()
                },
                onSelectConversation = { id ->
                    scope.launch { drawerState.close() }
                    onSelectConversation(id)
                },
                onDeleteConversation = onDeleteConversation,
                onToggleDarkTheme = onToggleDarkTheme,
                onOpenVoiceSettings = {
                    scope.launch { drawerState.close() }
                    onOpenVoiceSettings()
                },
                onOpenProviders = {
                    scope.launch { drawerState.close() }
                    onOpenProviders()
                },
                onOpenScreenControl = {
                    scope.launch { drawerState.close() }
                    onOpenScreenControl()
                },
                onOpenRewards = {
                    scope.launch { drawerState.close() }
                    onOpenRewards()
                },
                onOpenNotifications = {
                    scope.launch { drawerState.close() }
                    onMarkNotificationsRead()
                    showNotificationsDialog = true
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    onSignOut()
                },
                onDeleteAccount = {
                    scope.launch { drawerState.close() }
                    showDeleteAccountDialog = true
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                HubTopBar(
                    offerActive = chatState.offerActive,
                    remainingToday = chatState.remainingToday,
                    dailyLimit = chatState.dailyLimit,
                    tokenBalance = chatState.tokenBalance,
                    activeProviderName = activeProviderName,
                    autoVoiceEnabled = autoVoiceEnabled,
                    isSpeaking = isSpeaking,
                    unreadNotificationCount = unreadNotificationCount,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onToggleAutoVoice = onToggleAutoVoice,
                    onStopSpeaking = onStopSpeaking,
                    onOpenRewards = onOpenRewards,
                    onNewChat = onNewChat
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .then(if (applyBottomNavPadding && !imeOpen) Modifier.navigationBarsPadding() else Modifier)
            ) {
                // Glowing Free Unlimited Offer Banner (auto-hidden when keyboard is open)
                AnimatedVisibility(visible = chatState.offerActive && !imeOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF9D174D), Color(0xFF7E22CE), Color(0xFFBE185D))
                                )
                            )
                            .clickable { onOpenRewards() }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = HubGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${chatState.offerLabel.ifBlank { "Free Unlimited until Feb 27" }} • Anaya AI • EKOAHAM Cloud",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "+300 TG",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = HubGold
                            )
                        }
                    }
                }

                // Official 2-Model Switcher (ai-api-hub | ai-api-hub-image)
                HubModelSwitcher(
                    selectedModel = chatState.selectedModel,
                    onSelectModel = onSelectModel,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = if (imeOpen) 2.dp else 4.dp)
                )

                AnimatedVisibility(visible = announcementText.isNotBlank() && !imeOpen) {
                    Surface(
                        color = softTint(HubEmerald, BuildxBlueSoft),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = announcementText,
                            style = MaterialTheme.typography.bodySmall,
                            color = HubEmerald,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = !chatState.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = chatState.errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRegenerateLast) {
                                Text("Retry", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = if (chatState.messages.isEmpty()) Alignment.Center else Alignment.TopCenter
                ) {
                    if (chatState.messages.isEmpty()) {
                        HubEmptyState(
                            selectedModel = chatState.selectedModel,
                            isKeyboardOpen = imeOpen,
                            screenControlEnabled = screenControlEnabled,
                            onPickStarter = { starter -> onSendPrompt(starter) },
                            onStartVoice = { requestMicAndRun(PendingMicAction.VOICE_OVERLAY) },
                            onOpenRewards = onOpenRewards,
                            onOpenScreenControl = onOpenScreenControl,
                            onOpenProviders = onOpenProviders
                        )
                    } else {
                        val lastAssistantId = remember(chatState.messages) {
                            chatState.messages.lastOrNull { !it.isUser }?.id
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxHeight()
                                .widthIn(max = 760.dp)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(chatState.messages, key = { it.id }) { msg ->
                                if (msg.isUser) {
                                    UserMessageBubble(
                                        text = msg.text,
                                        isImagePrompt = msg.modelId == HubModel.IMAGE.id,
                                        onCopy = {
                                            context.getSystemService(ClipboardManager::class.java)
                                                ?.setPrimaryClip(ClipData.newPlainText("Prompt", msg.text))
                                            Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    val isLastAssistant = msg.id == lastAssistantId
                                    val showContinue = !msg.isStreaming && isLastAssistant &&
                                        msg.imageLocalPath.isNullOrBlank() &&
                                        AiChatHelpers.looksIncompleteReply(msg.text)
                                    AssistantMessageRow(
                                        message = msg,
                                        statusText = if (msg.isStreaming) chatState.liveProgress.statusText else "",
                                        isSpeakingThis = isSpeaking && speakingMessageId == msg.id,
                                        isLastAssistant = isLastAssistant && !chatState.isSending,
                                        showContinue = showContinue && !chatState.isSending,
                                        onToggleReadAloud = { onToggleReadAloud(msg) },
                                        onCopy = {
                                            context.getSystemService(ClipboardManager::class.java)
                                                ?.setPrimaryClip(ClipData.newPlainText("Ai Api Hub", msg.text))
                                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                        },
                                        onShare = { FileShareHelper.shareText(context, msg.text, "Share Ai Api Hub reply") },
                                        onSaveImage = { path, mime ->
                                            scope.launch {
                                                val ok = saveImageToGallery(context, path, mime)
                                                Toast.makeText(
                                                    context,
                                                    if (ok != null) "Saved to Pictures/AiApiHub" else "Could not save image",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        onShareImage = { path, mime ->
                                            scope.launch {
                                                val uri = saveImageToGallery(context, path, mime)
                                                if (uri != null) {
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = mime.ifBlank { "image/png" }
                                                        putExtra(Intent.EXTRA_STREAM, uri)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    runCatching {
                                                        context.startActivity(Intent.createChooser(intent, "Share generated image"))
                                                    }
                                                } else {
                                                    Toast.makeText(context, "Could not prepare image for sharing", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onContinue = { onContinueMessage(msg) },
                                        onRegenerate = onRegenerateLast,
                                        onReport = { reportTargetSnippet = msg.text.take(600) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating Glass Composer
                HubComposerBar(
                    chatState = chatState,
                    activeVoiceLabel = activeVoiceLabel,
                    isDictating = isDictating,
                    onDraftChange = onDraftChange,
                    onDepthChange = onDepthChange,
                    onSelectImageAspect = onSelectImageAspect,
                    onOpenVoiceSettings = onOpenVoiceSettings,
                    onMicClick = { requestMicAndRun(PendingMicAction.DICTATION) },
                    onVoiceOverlayClick = { requestMicAndRun(PendingMicAction.VOICE_OVERLAY) },
                    onSendClick = { onSendPrompt(chatState.draftPrompt) },
                    onStopClick = onStopGeneration
                )
            }
        }
    }
}

@Composable
private fun HubTopBar(
    offerActive: Boolean,
    remainingToday: Int,
    dailyLimit: Int,
    tokenBalance: Int,
    activeProviderName: String,
    autoVoiceEnabled: Boolean,
    isSpeaking: Boolean,
    unreadNotificationCount: Int,
    onOpenDrawer: () -> Unit,
    onToggleAutoVoice: () -> Unit,
    onStopSpeaking: () -> Unit,
    onOpenRewards: () -> Unit,
    onNewChat: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button")
            ) {
                BadgedBox(badge = { if (unreadNotificationCount > 0) Badge() }) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open menu & chat history",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onOpenRewards() }
                    .padding(horizontal = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Anaya AI",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    if (offerActive) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = HubEmerald.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "UNLIMITED",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = HubEmerald,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = if (offerActive) {
                        "$activeProviderName • Powered by EKOAHAM Cloud"
                    } else {
                        "$activeProviderName • $remainingToday left • EKOAHAM Cloud"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(6.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = if (autoVoiceEnabled || isSpeaking) softTint(HubEmerald, BuildxBlueSoft) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (autoVoiceEnabled || isSpeaking) HubEmerald.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
                ),
                onClick = { if (isSpeaking && !autoVoiceEnabled) onStopSpeaking() else onToggleAutoVoice() },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("auto_voice_toggle")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (isSpeaking) AppIcons.VolumeUp else AppIcons.RecordVoiceOver,
                        contentDescription = if (autoVoiceEnabled) "Auto Voice on" else "Auto Voice off",
                        tint = if (autoVoiceEnabled || isSpeaking) HubEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isSpeaking) "Stop" else "HD Voice",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = if (autoVoiceEnabled || isSpeaking) HubEmerald else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("new_chat_button")
            ) {
                Icon(
                    imageVector = AppIcons.EditNote,
                    contentDescription = "New chat",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun HubModelSwitcher(
    selectedModel: HubModel,
    onSelectModel: (HubModel) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(HubModel.CHAT, HubModel.IMAGE).forEach { model ->
                val selected = model == selectedModel
                val accent = if (model == HubModel.CHAT) HubEmerald else HubViolet
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) accent.copy(alpha = 0.2f) else Color.Transparent,
                    border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
                    onClick = { onSelectModel(model) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("model_tab_${model.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (model == HubModel.CHAT) AppIcons.AutoAwesome else AppIcons.Image,
                            contentDescription = null,
                            tint = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = model.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp
                            ),
                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HubEmptyState(
    selectedModel: HubModel,
    isKeyboardOpen: Boolean,
    screenControlEnabled: Boolean,
    onPickStarter: (String) -> Unit,
    onStartVoice: () -> Unit,
    onOpenRewards: () -> Unit,
    onOpenScreenControl: () -> Unit,
    onOpenProviders: () -> Unit
) {
    val isImage = selectedModel == HubModel.IMAGE
    if (isKeyboardOpen) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isImage) AppIcons.Image else AppIcons.AutoAwesome,
                contentDescription = null,
                tint = (if (isImage) HubViolet else HubEmerald).copy(alpha = 0.85f),
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = if (isImage) "Describe your watermark-free image below" else "How can Anaya AI help you today?",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    val starters = remember(selectedModel) {
        if (isImage) {
            listOf(
                "Cyberpunk Mumbai street at night in rain, 4k neon",
                "Minimalist pink & rose-gold futuristic AI assistant emblem",
                "Cozy Himalayan cafe overlooking snowy mountains at sunrise",
                "Sleek isometric 3D smart home studio desk setup"
            )
        } else {
            listOf(
                "What can you do, Anaya AI?",
                "YouTube kholo",
                "Torch ON",
                "5 min timer",
                "Screenshot lo",
                "Explain quantum computing simply"
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 540.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(92.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = CircleShape,
                    spotColor = (if (isImage) HubViolet else HubRose).copy(alpha = 0.6f)
                )
                .background(
                    Brush.linearGradient(listOf(HubRose, HubViolet)),
                    shape = CircleShape
                )
                .padding(3.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_anaya_ai_avatar_1798863566261),
                contentDescription = "Anaya AI logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (isImage) "Watermark-Free Image Studio" else "Hi, I'm Anaya AI",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isImage) {
                "Type any scene, logo, or artwork prompt and pick an aspect ratio below."
            } else {
                "Your smart voice & Android assistant • Fast answers, voice mode, images & hands-free device control."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = HubRose.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, HubRose.copy(alpha = 0.35f))
        ) {
            Text(
                text = "Powered by EKOAHAM Cloud",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = HubRose,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            starters.forEach { prompt ->
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isImage) HubViolet.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    onClick = { onPickStarter(prompt) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickHubPill(
                icon = AppIcons.GraphicEq,
                label = "HD Voice Orb",
                accent = HubCyan,
                onClick = onStartVoice,
                testTag = "empty_state_voice_button"
            )
            QuickHubPill(
                icon = AppIcons.TouchApp,
                label = if (screenControlEnabled) "Screen ON" else "BG & Screen",
                accent = if (screenControlEnabled) HubEmerald else HubRose,
                onClick = onOpenScreenControl,
                testTag = "empty_state_screen_button"
            )
            QuickHubPill(
                icon = AppIcons.Api,
                label = "AI Providers",
                accent = HubViolet,
                onClick = onOpenProviders,
                testTag = "empty_state_providers_button"
            )
            QuickHubPill(
                icon = AppIcons.WorkspacePremium,
                label = "Rewards +300",
                accent = HubGold,
                onClick = onOpenRewards,
                testTag = "empty_state_rewards_button"
            )
        }
    }
}

@Composable
private fun QuickHubPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
        }
    }
}

@Composable
private fun UserMessageBubble(
    text: String,
    isImagePrompt: Boolean,
    onCopy: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = if (isImagePrompt) HubViolet.copy(alpha = 0.22f) else if (isDark) DarkUserBubble else LightUserBubble,
            border = if (isImagePrompt) BorderStroke(1.dp, HubViolet.copy(alpha = 0.45f)) else null,
            onClick = onCopy,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
            )
        }
    }
}

@Composable
private fun AssistantMessageRow(
    message: ChatMessage,
    statusText: String,
    isSpeakingThis: Boolean,
    isLastAssistant: Boolean,
    showContinue: Boolean,
    onToggleReadAloud: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onSaveImage: (path: String, mime: String) -> Unit,
    onShareImage: (path: String, mime: String) -> Unit,
    onContinue: () -> Unit,
    onRegenerate: () -> Unit,
    onReport: () -> Unit
) {
    val isImageMsg = message.modelId == HubModel.IMAGE.id
    val badgeAccent = if (isImageMsg) HubViolet else HubEmerald
    val estTok = remember(message.text) { max(1, message.text.length / 4) }
    val inf = rememberInfiniteTransition(label = "stream_pulse")
    val pulseAlpha by inf.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    val loadedBitmap = remember(message.imageLocalPath) {
        val path = message.imageLocalPath
        if (!path.isNullOrBlank() && File(path).exists()) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        } else null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_anaya_ai_avatar_1798863566261),
                contentDescription = "Anaya AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
            )
            Text(
                text = "Anaya AI",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeAccent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (isImageMsg) "Watermark-Free" else if (message.isStreaming) "Live • ~$estTok" else "Smart Assistant",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = badgeAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        if (message.text.isBlank() && message.isStreaming) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(badgeAccent)
                )
                Text(
                    text = statusText.ifBlank { "Thinking..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            if (loadedBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, HubViolet.copy(alpha = 0.4f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Image(
                            bitmap = loadedBitmap,
                            contentDescription = "Generated image",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = HubEmerald.copy(alpha = 0.16f),
                                onClick = {
                                    onSaveImage(
                                        message.imageLocalPath.orEmpty(),
                                        message.imageMime.orEmpty().ifBlank { "image/png" }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(AppIcons.SaveAlt, contentDescription = null, tint = HubEmerald, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = HubEmerald)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = HubCyan.copy(alpha = 0.16f),
                                onClick = {
                                    onShareImage(
                                        message.imageLocalPath.orEmpty(),
                                        message.imageMime.orEmpty().ifBlank { "image/png" }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = HubCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = HubCyan)
                                }
                            }
                        }
                    }
                }
            }
            if (message.text.isNotBlank()) {
                MarkdownMessageContent(
                    markdown = message.text,
                    textColor = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (!message.isStreaming && message.text.isNotBlank() && loadedBitmap == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MiniActionIcon(
                    icon = if (isSpeakingThis) AppIcons.Stop else AppIcons.VolumeUp,
                    contentDescription = if (isSpeakingThis) "Stop reading" else "Read aloud in HD",
                    tint = if (isSpeakingThis) HubEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onToggleReadAloud,
                    testTag = "read_aloud_button"
                )
                MiniActionIcon(
                    icon = AppIcons.ContentCopy,
                    contentDescription = "Copy response",
                    onClick = onCopy
                )
                MiniActionIcon(
                    icon = Icons.Rounded.Share,
                    contentDescription = "Share response",
                    onClick = onShare
                )
                if (isLastAssistant) {
                    MiniActionIcon(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Regenerate response",
                        onClick = onRegenerate
                    )
                }
                MiniActionIcon(
                    icon = AppIcons.Flag,
                    contentDescription = "Report response",
                    onClick = onReport
                )
                if (showContinue) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(HubEmerald, BuildxBlueSoft),
                        onClick = onContinue,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "Continue",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = HubEmerald,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniActionIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit,
    testTag: String = ""
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun HubComposerBar(
    chatState: NovaChatUiState,
    activeVoiceLabel: String,
    isDictating: Boolean,
    onDraftChange: (String) -> Unit,
    onDepthChange: (AiResponseDepth) -> Unit,
    onSelectImageAspect: (String) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onMicClick: () -> Unit,
    onVoiceOverlayClick: () -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit
) {
    val isImage = chatState.selectedModel == HubModel.IMAGE
    val accent = if (isImage) HubViolet else HubEmerald
    val hasDraft = chatState.draftPrompt.isNotBlank()
    val estCost = remember(chatState.draftPrompt, chatState.selectedDepth, isImage) {
        if (chatState.draftPrompt.isBlank() || isImage || chatState.offerActive) 0
        else AiChatHelpers.estimateChatTokenCost(chatState.draftPrompt, AiChatMode.GENERAL, chatState.selectedDepth)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Utility row: Voice Picker + Depth (chat) OR Aspect Ratio (image)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isImage) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ratio:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    IMAGE_ASPECTS.forEach { ratio ->
                        CompactSegmentPill(
                            label = ratio,
                            selected = chatState.selectedImageAspect == ratio,
                            accent = HubViolet,
                            onClick = { onSelectImageAspect(ratio) }
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onOpenVoiceSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("composer_voice_picker")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.RecordVoiceOver,
                            contentDescription = "Choose online HD voice",
                            tint = HubCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = activeVoiceLabel.substringBefore(" • ").ifBlank { "Anaya Hindi" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactSegmentPill(
                        label = "Fast",
                        selected = chatState.selectedDepth == AiResponseDepth.LOW,
                        accent = HubEmerald,
                        onClick = { onDepthChange(AiResponseDepth.LOW) }
                    )
                    CompactSegmentPill(
                        label = "Deep",
                        selected = chatState.selectedDepth == AiResponseDepth.MEDIUM,
                        accent = HubEmerald,
                        onClick = { onDepthChange(AiResponseDepth.MEDIUM) }
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                when {
                    isDictating -> HubCyan.copy(alpha = 0.8f)
                    isImage -> HubViolet.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.outline
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 14.dp, top = 13.dp, bottom = 6.dp)
                ) {
                    if (chatState.draftPrompt.isEmpty()) {
                        Text(
                            text = when {
                                isDictating -> "Listening… speak now"
                                isImage -> "Describe a watermark-free image..."
                                else -> "Ask Anaya AI or say a command..."
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                            color = if (isDictating) HubCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = chatState.draftPrompt,
                        onValueChange = onDraftChange,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            lineHeight = 22.sp
                        ),
                        cursorBrush = SolidColor(accent),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_prompt_input")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            isImage -> "ai-api-hub-image · ${chatState.selectedImageAspect}"
                            chatState.offerActive -> "${chatState.selectedModel.label} · ${chatState.selectedDepth.label}"
                            estCost > 0 -> "~$estCost tok · ${chatState.remainingToday} left"
                            else -> "${chatState.remainingToday} left · ${chatState.tokenBalance} wallet"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = if (chatState.offerActive && !isImage) HubEmerald.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMicClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("composer_mic_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.Mic,
                                contentDescription = if (isDictating) "Stop voice input" else "Voice input",
                                tint = if (isDictating) HubCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        val btnColor = when {
                            chatState.isSending -> MaterialTheme.colorScheme.onBackground
                            hasDraft -> accent
                            else -> MaterialTheme.colorScheme.onBackground
                        }
                        Surface(
                            shape = CircleShape,
                            color = btnColor,
                            onClick = {
                                when {
                                    chatState.isSending -> onStopClick()
                                    hasDraft -> onSendClick()
                                    else -> onVoiceOverlayClick()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("composer_primary_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when {
                                        chatState.isSending -> AppIcons.Stop
                                        hasDraft -> Icons.AutoMirrored.Rounded.Send
                                        else -> AppIcons.GraphicEq
                                    },
                                    contentDescription = when {
                                        chatState.isSending -> "Stop generating"
                                        hasDraft -> if (isImage) "Generate image" else "Send message"
                                        else -> "Open Live Voice Mode"
                                    },
                                    tint = if (hasDraft && !chatState.isSending) Color.White else MaterialTheme.colorScheme.background,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSegmentPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.5f)) else null,
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun HubHistoryDrawer(
    user: FirebaseUser,
    conversations: List<ChatConversation>,
    activeConversationId: String,
    chatState: NovaChatUiState,
    isDarkTheme: Boolean,
    activeVoiceLabel: String,
    activeProviderName: String,
    screenControlEnabled: Boolean,
    unreadNotificationCount: Int,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenProviders: () -> Unit,
    onOpenScreenControl: () -> Unit,
    onOpenRewards: () -> Unit,
    onOpenNotifications: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered by remember(conversations, searchQuery) {
        derivedStateOf {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) conversations
            else conversations.filter { it.title.lowercase().contains(q) }
        }
    }
    val grouped = remember(filtered) { groupConversationsByDate(filtered) }

    ModalDrawerSheet(
        modifier = Modifier.width(308.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_anaya_ai_avatar_1798863566261),
                    contentDescription = "Anaya AI",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Anaya AI",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "Powered by EKOAHAM Cloud",
                        style = MaterialTheme.typography.labelSmall,
                        color = HubRose
                    )
                }
                IconButton(onClick = onToggleDarkTheme) {
                    Icon(
                        imageVector = if (isDarkTheme) AppIcons.LightMode else AppIcons.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme"
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = HubEmerald,
                onClick = onNewChat,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("drawer_new_chat_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New chat", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Hub Quick Actions: Rewards + API Keys + Online Voices
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = HubGold.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, HubGold.copy(alpha = 0.45f)),
                onClick = onOpenRewards,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_rewards_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(AppIcons.WorkspacePremium, contentDescription = null, tint = HubGold, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Rewards & Redeem", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = HubGold)
                        Text("Telegram +300 • Invite Friends", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${chatState.tokenBalance}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold), color = HubGold)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, (if (screenControlEnabled) HubEmerald else HubRose).copy(alpha = 0.35f)),
                    onClick = onOpenScreenControl,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_screen_control_button")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(
                                AppIcons.TouchApp,
                                contentDescription = null,
                                tint = if (screenControlEnabled) HubEmerald else HubRose,
                                modifier = Modifier.size(16.dp)
                            )
                            Text("Screen", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                        Text(
                            text = if (screenControlEnabled) "Active • Ready" else "Tap to enable",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (screenControlEnabled) HubEmerald else HubRose,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, HubCyan.copy(alpha = 0.3f)),
                    onClick = onOpenVoiceSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_voice_settings_button")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(AppIcons.RecordVoiceOver, contentDescription = null, tint = HubCyan, modifier = Modifier.size(16.dp))
                            Text("HD Voices", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                        Text(
                            text = activeVoiceLabel.substringBefore(" • ").ifBlank { "Anaya Hindi" },
                            style = MaterialTheme.typography.labelSmall,
                            color = HubCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // External AI Providers Setup (Ai Api Hub pre-configured + Gemini free key + Custom)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = HubViolet.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, HubViolet.copy(alpha = 0.42f)),
                onClick = onOpenProviders,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("drawer_ai_providers_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(AppIcons.Api, contentDescription = null, tint = HubViolet, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "AI Providers Setup",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = HubViolet
                        )
                        Text(
                            "Active: $activeProviderName • Gemini & Custom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Quick Website, APK Download & Telegram Support (@STHelpDeskBot)
            val drawerContext = LocalContext.current
            fun openDrawerUrl(url: String) {
                runCatching {
                    drawerContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }.onFailure {
                    Toast.makeText(drawerContext, "Could not open link", Toast.LENGTH_SHORT).show()
                }
            }
            val siteBase = remember {
                com.example.BuildConfig.CHAT_PROXY_URL.ifBlank { "https://render-service-dzbh.onrender.com" }.trimEnd('/')
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, HubCyan.copy(alpha = 0.35f)),
                    onClick = { openDrawerUrl(siteBase) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("drawer_check_website_btn")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(AppIcons.Public, contentDescription = "Website", tint = HubCyan, modifier = Modifier.size(16.dp))
                        Text("Website", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = HubCyan, maxLines = 1)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubViolet.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, HubViolet.copy(alpha = 0.35f)),
                    onClick = { openDrawerUrl("$siteBase/download") },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("drawer_download_apk_btn")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(AppIcons.SaveAlt, contentDescription = "Download APK", tint = HubViolet, modifier = Modifier.size(16.dp))
                        Text("APK", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = HubViolet, maxLines = 1)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HubEmerald.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.35f)),
                    onClick = { openDrawerUrl("https://t.me/STHelpDeskBot") },
                    modifier = Modifier.weight(1.2f).height(48.dp).testTag("drawer_support_bot_btn")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(AppIcons.ChatBubble, contentDescription = "Support Bot", tint = HubEmerald, modifier = Modifier.size(16.dp))
                        Text("Support", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), color = HubEmerald, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search chats
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text("Search chats", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(HubEmerald),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { searchQuery = "" }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // History List
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (grouped.isEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching chats" else "Your saved chats will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp)
                        )
                    }
                } else {
                    grouped.forEach { (section, list) ->
                        item(key = "hdr_$section") {
                            Text(
                                text = section,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                        items(list, key = { it.id }) { conv ->
                            val selected = conv.id == activeConversationId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) softTint(HubEmerald, BuildxBlueSoft) else Color.Transparent,
                                onClick = { onSelectConversation(conv.id) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = if (selected) HubEmerald else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onDeleteConversation(conv.id) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            AppIcons.DeleteOutline,
                                            contentDescription = "Delete chat",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(8.dp))

            // Token meter
            val ratio = when {
                chatState.offerActive -> 1f
                chatState.dailyLimit > 0 -> (chatState.remainingToday.toFloat() / chatState.dailyLimit.toFloat()).coerceIn(0f, 1f)
                else -> 0f
            }
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        if (chatState.offerActive) "Offer Mode" else "Daily tokens",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        if (chatState.offerActive) "FREE UNLIMITED" else "${chatState.remainingToday} / ${chatState.dailyLimit} left",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = HubEmerald
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    color = HubEmerald,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(softTint(HubEmerald, BuildxBlueSoft)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = HubEmerald, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(9.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName?.takeIf { it.isNotBlank() } ?: "User",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = user.email.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onOpenNotifications, modifier = Modifier.size(48.dp)) {
                        BadgedBox(badge = { if (unreadNotificationCount > 0) Badge() }) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onSignOut) {
                    Icon(AppIcons.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign out")
                }
                TextButton(onClick = onDeleteAccount) {
                    Text("Delete account", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        }
    }
}

private suspend fun saveImageToGallery(context: Context, localPath: String, mime: String): Uri? =
    withContext(Dispatchers.IO) {
        val srcFile = File(localPath)
        if (!srcFile.exists()) return@withContext null
        val safeMime = mime.ifBlank { "image/png" }
        val ext = if (safeMime.contains("jpeg") || safeMime.contains("jpg")) "jpg" else "png"
        val fileName = "AiApiHub_${System.currentTimeMillis()}.$ext"
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, safeMime)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/AiApiHub")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching null
            resolver.openOutputStream(uri)?.use { out ->
                srcFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }.getOrNull()
    }

private fun groupConversationsByDate(list: List<ChatConversation>): List<Pair<String, List<ChatConversation>>> {
    val startOfToday = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L

    val today = mutableListOf<ChatConversation>()
    val yesterday = mutableListOf<ChatConversation>()
    val earlier = mutableListOf<ChatConversation>()
    for (c in list.sortedByDescending { it.updatedAt }) {
        when {
            c.updatedAt >= startOfToday -> today.add(c)
            c.updatedAt >= startOfYesterday -> yesterday.add(c)
            else -> earlier.add(c)
        }
    }
    return buildList {
        if (today.isNotEmpty()) add("Today" to today)
        if (yesterday.isNotEmpty()) add("Yesterday" to yesterday)
        if (earlier.isNotEmpty()) add("Previous" to earlier)
    }
}
