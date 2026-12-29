package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.RemoteNotification
import com.example.ui.NovaChatUiState
import com.example.ui.components.FileShareHelper
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.DarkUserBubble
import com.example.ui.theme.LightUserBubble
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NovaCyan
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaMint
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch
import java.util.Calendar
import kotlin.math.max

private enum class PendingMicAction { DICTATION, VOICE_OVERLAY }

@Composable
fun NovaChatScreen(
    user: FirebaseUser,
    chatState: NovaChatUiState,
    conversations: List<ChatConversation>,
    activeConversationId: String,
    isDarkTheme: Boolean,
    autoVoiceEnabled: Boolean,
    activeVoiceLabel: String,
    isDictating: Boolean,
    isSpeaking: Boolean,
    speakingMessageId: Long?,
    notifications: List<RemoteNotification>,
    unreadNotificationCount: Int,
    announcementText: String,
    onToggleDarkTheme: () -> Unit,
    onToggleAutoVoice: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenDeveloperApi: () -> Unit,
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

    LaunchedEffect(chatState.messages.size, chatState.messages.lastOrNull()?.text?.length) {
        if (chatState.messages.isNotEmpty()) {
            val lastIdx = chatState.messages.lastIndex
            listState.scrollToItem(lastIdx)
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
            text = { Text("This permanently deletes your Google sign-in profile from Nova AI. Local chat history on this phone can also be cleared from the drawer.") },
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
                    Text("Help us improve Nova AI by describing the issue.", style = MaterialTheme.typography.bodySmall)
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
            NovaHistoryDrawer(
                user = user,
                conversations = conversations,
                activeConversationId = activeConversationId,
                chatState = chatState,
                isDarkTheme = isDarkTheme,
                activeVoiceLabel = activeVoiceLabel,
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
                onOpenDeveloperApi = {
                    scope.launch { drawerState.close() }
                    onOpenDeveloperApi()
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
                NovaTopBar(
                    remainingToday = chatState.remainingToday,
                    dailyLimit = chatState.dailyLimit,
                    autoVoiceEnabled = autoVoiceEnabled,
                    isSpeaking = isSpeaking,
                    unreadNotificationCount = unreadNotificationCount,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onToggleAutoVoice = onToggleAutoVoice,
                    onStopSpeaking = onStopSpeaking,
                    onNewChat = onNewChat
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                AnimatedVisibility(visible = announcementText.isNotBlank()) {
                    Surface(
                        color = softTint(NovaEmerald, BuildxBlueSoft),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = announcementText,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaEmerald,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                AnimatedVisibility(visible = !chatState.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                    contentAlignment = Alignment.TopCenter
                ) {
                    if (chatState.messages.isEmpty()) {
                        NovaEmptyState(
                            onPickStarter = { starter ->
                                onSendPrompt(starter)
                            },
                            onStartVoice = { requestMicAndRun(PendingMicAction.VOICE_OVERLAY) }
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
                                        onCopy = {
                                            context.getSystemService(ClipboardManager::class.java)
                                                ?.setPrimaryClip(ClipData.newPlainText("Prompt", msg.text))
                                            Toast.makeText(context, "Message copied", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                } else {
                                    val isLastAssistant = msg.id == lastAssistantId
                                    val showContinue = !msg.isStreaming && isLastAssistant &&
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
                                                ?.setPrimaryClip(ClipData.newPlainText("Nova AI", msg.text))
                                            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                        },
                                        onShare = { FileShareHelper.shareText(context, msg.text, "Share Nova AI reply") },
                                        onContinue = { onContinueMessage(msg) },
                                        onRegenerate = onRegenerateLast,
                                        onReport = { reportTargetSnippet = msg.text.take(600) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Floating rounded ChatGPT-style composer
                NovaComposerBar(
                    chatState = chatState,
                    activeVoiceLabel = activeVoiceLabel,
                    isDictating = isDictating,
                    onDraftChange = onDraftChange,
                    onDepthChange = onDepthChange,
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
private fun NovaTopBar(
    remainingToday: Int,
    dailyLimit: Int,
    autoVoiceEnabled: Boolean,
    isSpeaking: Boolean,
    unreadNotificationCount: Int,
    onOpenDrawer: () -> Unit,
    onToggleAutoVoice: () -> Unit,
    onStopSpeaking: () -> Unit,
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
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("drawer_menu_button")
            ) {
                BadgedBox(
                    badge = {
                        if (unreadNotificationCount > 0) Badge()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Open chat history",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = "Nova AI",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1
                )
                val used = (dailyLimit - remainingToday).coerceAtLeast(0)
                Text(
                    text = "$remainingToday/$dailyLimit tokens left • $used used",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Auto Voice pill toggle matching screenshot style
            Surface(
                shape = RoundedCornerShape(50),
                color = if (autoVoiceEnabled || isSpeaking) softTint(NovaEmerald, BuildxBlueSoft) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (autoVoiceEnabled || isSpeaking) NovaEmerald.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline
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
                        tint = if (autoVoiceEnabled || isSpeaking) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (isSpeaking) "Stop" else "Auto Voice",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.5.sp
                        ),
                        color = if (autoVoiceEnabled || isSpeaking) NovaEmerald else MaterialTheme.colorScheme.onSurface,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NovaEmptyState(
    onPickStarter: (String) -> Unit,
    onStartVoice: () -> Unit
) {
    val starters = remember {
        listOf(
            "Explain quantum computing simply",
            "Write a professional leave email",
            "Plan my 7-day fitness routine",
            "Help me brainstorm YouTube ideas"
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_nova_logo),
            contentDescription = "Nova AI",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
        )
        Spacer(Modifier.height(18.dp))
        Text(
            text = "What can I help with?",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Ask anything, chat by voice, or get help with daily tasks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            starters.forEach { prompt ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { onPickStarter(prompt) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = softTint(NovaCyan, Color(0xFFE0F2FE)),
            border = BorderStroke(1.dp, NovaCyan.copy(alpha = 0.35f)),
            onClick = onStartVoice,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("empty_state_voice_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(AppIcons.GraphicEq, contentDescription = null, tint = NovaCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "Start live voice chat",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = NovaCyan
                )
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    text: String,
    onCopy: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = if (isDark) DarkUserBubble else LightUserBubble,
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
    onContinue: () -> Unit,
    onRegenerate: () -> Unit,
    onReport: () -> Unit
) {
    val estTok = remember(message.text) { max(1, message.text.length / 4) }
    val inf = rememberInfiniteTransition(label = "stream_pulse")
    val pulseAlpha by inf.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse_alpha"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row: emblem + Nova AI + live token badge
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_nova_logo),
                contentDescription = "Nova AI",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
            )
            Text(
                text = "Nova AI",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = if (message.isStreaming) "Live • ~$estTok gen" else "~$estTok tok",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
                    color = if (message.isStreaming) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        .background(NovaEmerald)
                )
                Text(
                    text = statusText.ifBlank { "Thinking..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            MarkdownMessageContent(
                markdown = message.text,
                textColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (!message.isStreaming && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MiniActionIcon(
                    icon = if (isSpeakingThis) AppIcons.Stop else AppIcons.VolumeUp,
                    contentDescription = if (isSpeakingThis) "Stop reading" else "Read aloud",
                    tint = if (isSpeakingThis) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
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
                        color = softTint(NovaEmerald, BuildxBlueSoft),
                        onClick = onContinue,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "Continue",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = NovaEmerald,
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
private fun NovaComposerBar(
    chatState: NovaChatUiState,
    activeVoiceLabel: String,
    isDictating: Boolean,
    onDraftChange: (String) -> Unit,
    onDepthChange: (AiResponseDepth) -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onMicClick: () -> Unit,
    onVoiceOverlayClick: () -> Unit,
    onSendClick: () -> Unit,
    onStopClick: () -> Unit
) {
    val hasDraft = chatState.draftPrompt.isNotBlank()
    val estCost = remember(chatState.draftPrompt, chatState.selectedDepth) {
        if (chatState.draftPrompt.isBlank()) 0
        else AiChatHelpers.estimateChatTokenCost(chatState.draftPrompt, AiChatMode.GENERAL, chatState.selectedDepth)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 760.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Minimal ChatGPT-style utility row: Voice picker on left, Fast/Deep on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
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
                        contentDescription = "Choose voice",
                        tint = NovaEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = activeVoiceLabel.substringBefore(" • ").ifBlank { "Auto" },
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
                    onClick = { onDepthChange(AiResponseDepth.LOW) }
                )
                CompactSegmentPill(
                    label = "Deep",
                    selected = chatState.selectedDepth == AiResponseDepth.MEDIUM,
                    onClick = { onDepthChange(AiResponseDepth.MEDIUM) }
                )
            }
        }

        // Rounded floating composer card
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                1.dp,
                if (isDictating) NovaEmerald.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline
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
                            text = if (isDictating) "Listening… speak now" else "Message Nova AI...",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = if (isDictating) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = chatState.draftPrompt,
                        onValueChange = onDraftChange,
                        textStyle = TextStyle(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.5.sp,
                            lineHeight = 22.sp
                        ),
                        cursorBrush = SolidColor(NovaEmerald),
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
                        text = if (estCost > 0) "~$estCost tok • ${chatState.remainingToday} left"
                        else "${chatState.remainingToday}/${chatState.dailyLimit} tok left",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                tint = if (isDictating) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Spacer(Modifier.width(2.dp))

                        // Primary circular button: Stop / Send / Live Voice Orb
                        val btnColor = when {
                            chatState.isSending -> MaterialTheme.colorScheme.onBackground
                            hasDraft -> NovaEmerald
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
                                        hasDraft -> "Send message"
                                        else -> "Open Voice Mode"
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
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) softTint(NovaEmerald, BuildxBlueSoft) else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.45f)) else null,
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = if (selected) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun NovaHistoryDrawer(
    user: FirebaseUser,
    conversations: List<ChatConversation>,
    activeConversationId: String,
    chatState: NovaChatUiState,
    isDarkTheme: Boolean,
    activeVoiceLabel: String,
    unreadNotificationCount: Int,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onToggleDarkTheme: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenDeveloperApi: () -> Unit,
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
        modifier = Modifier.width(304.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Drawer Brand Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_nova_logo),
                    contentDescription = "Nova AI",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Nova AI",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onToggleDarkTheme) {
                    Icon(
                        imageVector = if (isDarkTheme) AppIcons.LightMode else AppIcons.DarkMode,
                        contentDescription = if (isDarkTheme) "Switch to light theme" else "Switch to dark theme"
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // New Chat Button
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = NovaEmerald,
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
                    Text("New chat", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Search chats input
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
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
                            cursorBrush = SolidColor(NovaEmerald),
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

            Spacer(Modifier.height(10.dp))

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
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp)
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
                                color = if (selected) softTint(NovaEmerald, BuildxBlueSoft) else Color.Transparent,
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
                                        color = if (selected) NovaEmerald else MaterialTheme.colorScheme.onSurface,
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

            // Quick settings: Voice & Speech + Developer API
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onOpenVoiceSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_voice_settings_button")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(AppIcons.RecordVoiceOver, contentDescription = null, tint = NovaEmerald, modifier = Modifier.size(16.dp))
                            Text("Voice", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        }
                        Text(
                            text = activeVoiceLabel.substringBefore(" • ").ifBlank { "Auto" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    onClick = onOpenDeveloperApi,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("drawer_developer_api_button")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(AppIcons.Code, contentDescription = null, tint = NovaEmerald, modifier = Modifier.size(16.dp))
                            Text("API Keys", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                        }
                        Text(
                            text = "Base URL & /v1",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Daily token meter
            val ratio = if (chatState.dailyLimit > 0) {
                (chatState.remainingToday.toFloat() / chatState.dailyLimit.toFloat()).coerceIn(0f, 1f)
            } else 0f
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Daily tokens", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${chatState.remainingToday} / ${chatState.dailyLimit} left",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = NovaEmerald
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    color = NovaEmerald,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                )
            }

            Spacer(Modifier.height(10.dp))

            // User profile card + quick actions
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
                            .background(softTint(NovaEmerald, BuildxBlueSoft)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = NovaEmerald, modifier = Modifier.size(18.dp))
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

            Spacer(Modifier.height(6.dp))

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
