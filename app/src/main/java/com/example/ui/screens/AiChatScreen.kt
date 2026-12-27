package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiResponseDepth
import com.example.data.ChatMessage
import com.example.data.LiveChatProgress
import com.example.data.LivePhase
import com.example.data.ReadAloudUiState
import com.example.data.WebSearchPreference
import com.example.data.WebSearchService
import com.example.data.WebSource
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatAmberBg
import com.example.ui.theme.CatAmberFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleLight
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import kotlin.math.roundToInt

private val ChatGptEmerald = Color(0xFF10A37F)
private val ChatGptEmeraldDeep = Color(0xFF0D8A6B)
private val ChatGptBadgeBrush = Brush.linearGradient(listOf(ChatGptEmerald, ChatGptEmeraldDeep))

private fun estimateLiveOutputTokens(text: String): Int {
    val clean = text.trim()
    if (clean.isEmpty()) return 0
    return (clean.length / 3.8).roundToInt().coerceAtLeast(1)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    messages: List<ChatMessage>,
    isSending: Boolean,
    chatStatusText: String? = null,
    liveProgress: LiveChatProgress = LiveChatProgress(),
    errorMessage: String?,
    remainingToday: Int,
    dailyLimit: Int,
    usedToday: Int = (dailyLimit - remainingToday).coerceAtLeast(0),
    maxChars: Int,
    resetLabel: String,
    selectedMode: AiChatMode = AiChatMode.GENERAL,
    selectedDepth: AiResponseDepth = AiResponseDepth.LOW,
    webSearchPreference: WebSearchPreference = WebSearchPreference.AUTO,
    readAloudState: ReadAloudUiState = ReadAloudUiState(),
    onSelectMode: (AiChatMode) -> Unit = {},
    onSelectDepth: (AiResponseDepth) -> Unit = {},
    onCycleWebSearch: () -> Unit = {},
    onToggleReadAloud: (Long, String) -> Unit = { _, _ -> },
    onCycleReadAloudVoice: () -> Unit = {},
    onDismissReadAloudError: () -> Unit = {},
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit = {},
    onContinueMessage: (Long) -> Unit = {},
    onRegenerateLast: () -> Unit = {},
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onReportMessage: (String, String, String, (Boolean) -> Unit) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    var draft by remember { mutableStateOf("") }
    var reportingMessage by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("INACCURATE") }
    var reportNote by remember { mutableStateOf("") }
    var reportNotice by remember { mutableStateOf<String?>(null) }
    var copiedMsgId by remember { mutableStateOf<Long?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val canvasColor = if (isDark) Color(0xFF141518) else Color(0xFFFFFFFF)
    val composerColor = if (isDark) Color(0xFF212328) else Color(0xFFF4F4F5)
    val userBubbleColor = if (isDark) Color(0xFF2B2E35) else Color(0xFFF4F4F5)
    val userBubbleText = if (isDark) Color(0xFFF3F4F6) else Color(0xFF111827)
    val surfaceBorder = if (isDark) Color(0xFF31343D) else Color(0xFFE5E7EB)
    val pillBg = if (isDark) Color(0xFF1E2025) else Color(0xFFF7F7F8)
    val primaryActionBg = if (isDark) Color(0xFFF9FAFB) else Color(0xFF111827)
    val primaryActionFg = if (isDark) Color(0xFF111827) else Color(0xFFFFFFFF)

    val conversationMessages = remember(messages) {
        messages.filter { it.id != 1L }
    }
    val lastAssistantId = remember(conversationMessages) {
        conversationMessages.lastOrNull { !it.isUser }?.id
    }
    val streamingMsg = remember(conversationMessages) {
        conversationMessages.lastOrNull { !it.isUser && it.isStreaming }
    }
    val hasActiveStreamingMsg = streamingMsg != null
    val liveStreamingTokens = remember(streamingMsg?.text) {
        streamingMsg?.text?.let { estimateLiveOutputTokens(it) } ?: 0
    }
    val limitReached = remainingToday <= 0

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Start a new chat?") },
            text = { Text("This clears the current messages on your screen.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearChat()
                }) { Text("New Chat", color = CatRedFg) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val reportReasons = remember {
        listOf(
            "INACCURATE" to "Inaccurate information",
            "INAPPROPRIATE" to "Inappropriate content",
            "UNSAFE" to "Harmful or unsafe",
            "OTHER" to "Other issue"
        )
    }

    if (reportingMessage != null) {
        AlertDialog(
            onDismissRequest = { reportingMessage = null },
            title = { Text("Report Response") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    reportReasons.forEach { (code, label) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { reportReason = code }
                                .padding(end = 6.dp)
                        ) {
                            RadioButton(selected = reportReason == code, onClick = { reportReason = code })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedTextField(
                        value = reportNote,
                        onValueChange = { if (it.length <= 300) reportNote = it },
                        label = { Text("Optional note") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = reportingMessage.orEmpty()
                    val reason = reportReason
                    val note = reportNote
                    reportingMessage = null
                    reportNote = ""
                    onReportMessage(target, reason, note) { ok ->
                        reportNotice = if (ok) "Report submitted." else "Could not submit report right now."
                    }
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportingMessage = null }) { Text("Cancel") }
            }
        )
    }

    LaunchedEffect(
        conversationMessages.size,
        conversationMessages.lastOrNull()?.text?.length,
        isSending,
        liveProgress.phase,
        liveProgress.foundSources.size
    ) {
        val totalItems = listState.layoutInfo.totalItemsCount
        if (totalItems > 0) {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (lastVisible >= totalItems - 3 || !hasActiveStreamingMsg) {
                if (hasActiveStreamingMsg) {
                    listState.scrollToItem(totalItems - 1)
                } else {
                    listState.animateScrollToItem(totalItems - 1)
                }
            }
        }
    }

    val starterPrompts = remember(selectedMode, selectedDepth) {
        if (selectedMode == AiChatMode.CODER) {
            listOf(
                StarterPrompt("Compact HTML Notepad", "Build a clean notepad app in single-file HTML/CSS/JS", AiChatMode.CODER, AiResponseDepth.LOW),
                StarterPrompt("Scientific Calculator", "Build a modern scientific calculator in single-file HTML/CSS/JS", AiChatMode.CODER, AiResponseDepth.MEDIUM),
                StarterPrompt("Kotlin Flow Retry", "Write a clean Kotlin Coroutines Flow retry example", AiChatMode.CODER, AiResponseDepth.LOW)
            )
        } else {
            listOf(
                StarterPrompt("Today's Top News", "Today's top India & world news headlines", AiChatMode.GENERAL, AiResponseDepth.LOW),
                StarterPrompt("Taaza Khabar Hindi", "Aaj ki taaza khabar short mein batao", AiChatMode.GENERAL, AiResponseDepth.LOW),
                StarterPrompt("Compose vs XML", "Explain Android Compose vs XML with pros and cons in detail", AiChatMode.GENERAL, AiResponseDepth.MEDIUM)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasColor)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // ChatGPT-style Clean Header
        Surface(
            color = canvasColor,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "RojKit",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (selectedMode == AiChatMode.CODER) {
                                    softTint(RojPurple, RojPurpleSoft)
                                } else {
                                    ChatGptEmerald.copy(alpha = 0.14f)
                                }
                            ) {
                                Text(
                                    text = if (selectedMode == AiChatMode.CODER) "Coder" else "Chat",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (selectedMode == AiChatMode.CODER) {
                                        if (isDark) RojPurpleLight else RojPurple
                                    } else {
                                        ChatGptEmerald
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Live daily token meter
                        val tokenMeterText = when {
                            isSending && liveStreamingTokens > 0 ->
                                "Live • ~$liveStreamingTokens gen • $remainingToday/$dailyLimit tok left"
                            limitReached -> "Limit reached ($usedToday/$dailyLimit tok) • $resetLabel"
                            else -> "$remainingToday / $dailyLimit tokens left • $usedToday used"
                        }
                        Text(
                            text = tokenMeterText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSending) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = when {
                                limitReached -> CatRedFg
                                isSending -> ChatGptEmerald
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg,
                        border = BorderStroke(1.dp, surfaceBorder),
                        onClick = onCycleReadAloudVoice,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_voice_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.RecordVoiceOver,
                                contentDescription = "Switch voice",
                                tint = ChatGptEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = readAloudState.voice.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = { if (conversationMessages.isNotEmpty()) showClearConfirm = true else onClearChat() }
                    ) {
                        Icon(
                            imageVector = AppIcons.DeleteOutline,
                            contentDescription = "New chat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Sleek Mode & Depth Switchers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp, top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SegmentedPillGroup(
                        options = AiChatMode.entries,
                        selected = selectedMode,
                        onSelect = onSelectMode,
                        tagPrefix = "chat_mode",
                        labelFor = { it.label },
                        pillBg = pillBg,
                        borderColor = surfaceBorder,
                        isDark = isDark
                    )
                    SegmentedPillGroup(
                        options = AiResponseDepth.entries,
                        selected = selectedDepth,
                        onSelect = onSelectDepth,
                        tagPrefix = "chat_depth",
                        labelFor = { it.label },
                        pillBg = pillBg,
                        borderColor = surfaceBorder,
                        isDark = isDark
                    )
                }
                HorizontalDivider(color = surfaceBorder)
            }
        }

        // Status / error banners
        ChatNoticeBanner(
            text = readAloudState.errorMessage,
            fg = CatAmberFg,
            bg = softTint(CatAmberFg, CatAmberBg),
            onDismiss = onDismissReadAloudError
        )
        ChatNoticeBanner(
            text = reportNotice,
            fg = MaterialTheme.colorScheme.onPrimaryContainer,
            bg = softTint(RojPurple, RojPurpleSoft),
            onDismiss = { reportNotice = null }
        )
        ChatNoticeBanner(
            text = errorMessage,
            fg = CatRedFg,
            bg = softTint(CatRedFg, CatRedBg),
            onDismiss = onDismissError
        )

        // ChatGPT Home Empty State OR Message Stream
        if (conversationMessages.isEmpty() && !isSending) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(ChatGptBadgeBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (selectedMode == AiChatMode.CODER) AppIcons.Code else AppIcons.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(25.dp)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = if (selectedMode == AiChatMode.CODER) "What are we building?" else "What can I help with?",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.4).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "$remainingToday/$dailyLimit tokens today  •  Chat 3–9 tok  •  Coder 12–22 tok",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        starterPrompts.forEach { starter ->
                            val starterCost = remember(starter) {
                                AiChatHelpers.estimateChatTokenCost(
                                    prompt = starter.prompt,
                                    mode = starter.mode,
                                    depth = starter.depth
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pillBg,
                                border = BorderStroke(1.dp, surfaceBorder),
                                onClick = {
                                    if (!limitReached) {
                                        onSelectMode(starter.mode)
                                        onSelectDepth(starter.depth)
                                        onSendMessage(starter.prompt)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = starter.title,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = starter.prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ChatGptEmerald.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "~$starterCost tok",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = ChatGptEmerald,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(conversationMessages, key = { it.id }) { msg ->
                    if (msg.isUser) {
                        // ChatGPT-style clean soft right-aligned user pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomStart = 20.dp,
                                    bottomEnd = 6.dp
                                ),
                                color = userBubbleColor,
                                border = BorderStroke(0.5.dp, surfaceBorder),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                        color = userBubbleText,
                                        modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        val isLastAssistant = msg.id == lastAssistantId
                        val isStreamingNow = msg.isStreaming
                        val mayBeIncomplete = !isStreamingNow && AiChatHelpers.looksIncompleteReply(msg.text)
                        val msgOutTokens = remember(msg.text) { estimateLiveOutputTokens(msg.text) }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // ChatGPT assistant header with live token counter
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(ChatGptBadgeBrush),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        AppIcons.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                                Text(
                                    text = "RojKit AI",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isStreamingNow) {
                                    LiveTokenBadge(
                                        tokensCount = msgOutTokens,
                                        isLive = true
                                    )
                                } else if (msgOutTokens > 0) {
                                    LiveTokenBadge(
                                        tokensCount = msgOutTokens,
                                        isLive = false
                                    )
                                }
                            }

                            SelectionContainer {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MarkdownMessageContent(
                                        markdown = if (isStreamingNow) "${msg.text} ▋" else msg.text,
                                        textColor = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (!isStreamingNow && msg.sources.isNotEmpty()) {
                                        WebSourcesSection(
                                            sources = msg.sources,
                                            searchQuery = msg.searchQuery,
                                            onOpenUrl = { url ->
                                                if (WebSearchService.isValidHttpUrl(url)) {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    if (!isStreamingNow && mayBeIncomplete) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = softTint(CatAmberFg, CatAmberBg)
                                        ) {
                                            Text(
                                                text = "Cut short — tap Continue below to finish seamlessly",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = CatAmberFg,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (!isStreamingNow) {
                                AssistantActionBar(
                                    msg = msg,
                                    isCopied = copiedMsgId == msg.id,
                                    isLastAssistant = isLastAssistant,
                                    mayBeIncomplete = mayBeIncomplete,
                                    limitReached = limitReached,
                                    isSending = isSending,
                                    readAloudState = readAloudState,
                                    onToggleReadAloud = { onToggleReadAloud(msg.id, msg.text) },
                                    onCopy = {
                                        clipboard.setText(AnnotatedString(msg.text))
                                        copiedMsgId = msg.id
                                    },
                                    onShare = {
                                        runCatching {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, msg.text)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share reply"))
                                        }
                                    },
                                    onContinue = { onContinueMessage(msg.id) },
                                    onRegenerate = onRegenerateLast,
                                    onReport = {
                                        reportReason = "INACCURATE"
                                        reportNote = ""
                                        reportingMessage = msg.text
                                    }
                                )
                            }
                        }
                    }
                }

                val showLiveActivityCard = isSending && (
                    !hasActiveStreamingMsg ||
                        liveProgress.phase == LivePhase.SEARCHING_WEB ||
                        liveProgress.phase == LivePhase.READING_SOURCES ||
                        liveProgress.phase == LivePhase.THINKING ||
                        (liveProgress.phase == LivePhase.WRITING && liveProgress.statusText.contains("part", ignoreCase = true))
                    )
                if (showLiveActivityCard) {
                    item(key = "live_activity_card") {
                        LiveAiActivityCard(
                            progress = liveProgress,
                            fallbackStatus = chatStatusText,
                            mode = selectedMode,
                            onOpenUrl = { url ->
                                if (WebSearchService.isValidHttpUrl(url)) {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // ChatGPT Floating Bottom Composer Pill with Live Token Counter + Send / Stop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                color = composerColor,
                border = BorderStroke(1.dp, surfaceBorder),
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 4.dp)
                ) {
                    TextField(
                        value = draft,
                        onValueChange = { next ->
                            draft = if (next.length <= maxChars) next else next.take(maxChars)
                        },
                        enabled = !limitReached && !isSending,
                        placeholder = {
                            Text(
                                text = when {
                                    limitReached -> "Daily token limit reached • $resetLabel"
                                    isSending -> "Generating response..."
                                    webSearchPreference == WebSearchPreference.ALWAYS_ON -> "Ask with live web search..."
                                    selectedMode == AiChatMode.CODER && selectedDepth == AiResponseDepth.LOW ->
                                        "Describe code to write..."
                                    selectedMode == AiChatMode.CODER ->
                                        "Describe full app or code to build..."
                                    else -> "Message RojKit AI..."
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        maxLines = 5,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_message_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val searchBg = when (webSearchPreference) {
                                WebSearchPreference.ALWAYS_ON -> ChatGptEmerald
                                WebSearchPreference.AUTO -> Color.Transparent
                                WebSearchPreference.OFF -> Color.Transparent
                            }
                            val searchFg = when (webSearchPreference) {
                                WebSearchPreference.ALWAYS_ON -> Color.White
                                WebSearchPreference.AUTO -> MaterialTheme.colorScheme.onSurface
                                WebSearchPreference.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val searchBorder = when (webSearchPreference) {
                                WebSearchPreference.ALWAYS_ON -> Color.Transparent
                                WebSearchPreference.AUTO -> surfaceBorder
                                WebSearchPreference.OFF -> surfaceBorder
                            }
                            val searchText = when (webSearchPreference) {
                                WebSearchPreference.ALWAYS_ON -> "Web ON"
                                WebSearchPreference.AUTO -> "Web"
                                WebSearchPreference.OFF -> "Web Off"
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = searchBg,
                                border = BorderStroke(1.dp, searchBorder),
                                onClick = onCycleWebSearch,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("chat_web_search_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Public,
                                        contentDescription = "Toggle live web search",
                                        tint = searchFg,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = searchText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = searchFg
                                    )
                                }
                            }

                            val estimatedTok = if (draft.isNotBlank()) {
                                AiChatHelpers.estimateChatTokenCost(
                                    prompt = draft,
                                    mode = selectedMode,
                                    depth = selectedDepth,
                                    webSearchRequested = webSearchPreference == WebSearchPreference.ALWAYS_ON
                                )
                            } else 0
                            val overQuota = estimatedTok > remainingToday && draft.isNotBlank()
                            val liveFooterText = when {
                                isSending && liveStreamingTokens > 0 ->
                                    "Live ~$liveStreamingTokens tok • $remainingToday/$dailyLimit"
                                isSending -> "Thinking • $remainingToday/$dailyLimit tok"
                                draft.isNotEmpty() -> "~$estimatedTok tok • $remainingToday/$dailyLimit left"
                                else -> "$remainingToday/$dailyLimit tok left"
                            }
                            Text(
                                text = liveFooterText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (isSending || draft.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = when {
                                    overQuota || draft.length >= maxChars || limitReached -> CatRedFg
                                    isSending -> ChatGptEmerald
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val canSend = draft.isNotBlank() && !limitReached && !isSending
                        val actionEnabled = isSending || canSend
                        val sendContainerColor = when {
                            isSending -> primaryActionBg
                            canSend -> primaryActionBg
                            else -> surfaceBorder
                        }
                        val sendIconTint = when {
                            isSending -> primaryActionFg
                            canSend -> primaryActionFg
                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = actionEnabled) {
                                    if (isSending) {
                                        onStopGeneration()
                                    } else {
                                        val toSend = draft
                                        draft = ""
                                        onSendMessage(toSend)
                                    }
                                }
                                .testTag("chat_send_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(sendContainerColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSending) AppIcons.Stop else Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = if (isSending) "Stop generating" else "Send",
                                    tint = sendIconTint,
                                    modifier = Modifier.size(17.dp)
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
private fun LiveTokenBadge(
    tokensCount: Int,
    isLive: Boolean
) {
    val transition = rememberInfiniteTransition(label = "live_tok_pulse")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tok_dot_alpha"
    )
    Surface(
        shape = RoundedCornerShape(50),
        color = if (isLive) ChatGptEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isLive) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(ChatGptEmerald)
                )
            }
            Text(
                text = if (isLive) "Live • ~$tokensCount tok" else "~$tokensCount tok",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (isLive) ChatGptEmerald else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class StarterPrompt(
    val title: String,
    val prompt: String,
    val mode: AiChatMode,
    val depth: AiResponseDepth
)

@Composable
private fun <T> SegmentedPillGroup(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    tagPrefix: String,
    labelFor: (T) -> String,
    pillBg: Color,
    borderColor: Color,
    isDark: Boolean
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pillBg,
        border = BorderStroke(0.5.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val rawId = when (option) {
                    is AiChatMode -> option.id
                    is AiResponseDepth -> option.id
                    else -> option.toString().lowercase()
                }
                val thumbColor = when {
                    isSelected && isDark -> Color(0xFF2D3039)
                    isSelected -> Color.White
                    else -> Color.Transparent
                }
                val textColor = if (isSelected) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = thumbColor,
                    border = if (isSelected) BorderStroke(0.5.dp, borderColor) else null,
                    onClick = { onSelect(option) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${tagPrefix}_$rawId")
                ) {
                    Text(
                        text = labelFor(option),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatNoticeBanner(
    text: String?,
    fg: Color,
    bg: Color,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = !text.isNullOrBlank()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            color = bg
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = text.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = fg, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun AssistantActionBar(
    msg: ChatMessage,
    isCopied: Boolean,
    isLastAssistant: Boolean,
    mayBeIncomplete: Boolean,
    limitReached: Boolean,
    isSending: Boolean,
    readAloudState: ReadAloudUiState,
    onToggleReadAloud: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onContinue: () -> Unit,
    onRegenerate: () -> Unit,
    onReport: () -> Unit
) {
    val isReadingThis = readAloudState.activeMessageId == msg.id
    val isLoadingVoice = isReadingThis && readAloudState.isLoading
    val isPlayingVoice = isReadingThis && readAloudState.isPlaying
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onToggleReadAloud,
            modifier = Modifier.testTag("chat_read_aloud_button")
        ) {
            when {
                isLoadingVoice -> {
                    CircularProgressIndicator(
                        color = ChatGptEmerald,
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                }
                isPlayingVoice -> {
                    Icon(AppIcons.Stop, contentDescription = "Stop reading", tint = ChatGptEmerald, modifier = Modifier.size(18.dp))
                }
                else -> {
                    Icon(AppIcons.VolumeUp, contentDescription = "Read aloud", tint = iconTint, modifier = Modifier.size(17.dp))
                }
            }
        }
        IconButton(onClick = onCopy) {
            Icon(
                if (isCopied) Icons.Rounded.Check else AppIcons.ContentCopy,
                contentDescription = if (isCopied) "Copied" else "Copy reply",
                tint = if (isCopied) ChatGptEmerald else iconTint,
                modifier = Modifier.size(16.dp)
            )
        }
        IconButton(onClick = onShare) {
            Icon(Icons.Rounded.Share, contentDescription = "Share reply", tint = iconTint, modifier = Modifier.size(16.dp))
        }
        if ((mayBeIncomplete || isLastAssistant) && !limitReached && !isSending) {
            Surface(
                shape = RoundedCornerShape(50),
                color = if (mayBeIncomplete) ChatGptEmerald else ChatGptEmerald.copy(alpha = 0.14f),
                onClick = onContinue,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("chat_continue_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = if (mayBeIncomplete) Color.White else ChatGptEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Continue",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (mayBeIncomplete) Color.White else ChatGptEmerald,
                        maxLines = 1
                    )
                }
            }
        }
        if (isLastAssistant && !limitReached && !isSending) {
            IconButton(
                onClick = onRegenerate,
                modifier = Modifier.testTag("chat_regenerate_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Regenerate reply", tint = iconTint, modifier = Modifier.size(17.dp))
            }
        }
        IconButton(
            onClick = onReport,
            modifier = Modifier.testTag("chat_report_button")
        ) {
            Icon(AppIcons.Flag, contentDescription = "Report reply", tint = iconTint, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun WebSourcesSection(
    sources: List<WebSource>,
    searchQuery: String?,
    onOpenUrl: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(AppIcons.Public, contentDescription = null, tint = ChatGptEmerald, modifier = Modifier.size(14.dp))
                Text(
                    text = "Sources (${sources.size})",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = ChatGptEmerald
                )
            }
            if (!searchQuery.isNullOrBlank()) {
                Text(
                    text = searchQuery.take(36),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(sources, key = { "${it.index}_${it.url}" }) { src ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { onOpenUrl(src.url) },
                    modifier = Modifier
                        .width(210.dp)
                        .testTag("web_source_card_${src.index}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Surface(shape = CircleShape, color = ChatGptEmerald) {
                                Text(
                                    text = "${src.index}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            if (src.isNews) {
                                Surface(shape = RoundedCornerShape(4.dp), color = softTint(CatAmberFg, CatAmberBg)) {
                                    Text(
                                        text = "NEWS",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = CatAmberFg,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = buildString {
                                    append(src.domain)
                                    if (src.publishedAt.isNotBlank()) append(" • ${src.publishedAt}")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = src.title,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (src.snippet.isNotBlank()) {
                            Text(
                                text = src.snippet,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveAiActivityCard(
    progress: LiveChatProgress,
    fallbackStatus: String?,
    mode: AiChatMode,
    onOpenUrl: (String) -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "live_ai_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )
    val isSearchPhase = progress.phase == LivePhase.SEARCHING_WEB || progress.phase == LivePhase.READING_SOURCES
    val titleText = progress.statusText.ifBlank {
        fallbackStatus?.takeIf { it.isNotBlank() } ?: if (mode == AiChatMode.CODER) "Writing code..." else "Thinking..."
    }
    val accent = if (isSearchPhase) CatAmberFg else ChatGptEmerald

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .widthIn(max = 680.dp)
            .fillMaxWidth()
            .testTag("live_ai_activity_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(accent)
                )
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!progress.searchQuery.isNullOrBlank()) {
                    Text(
                        text = progress.searchQuery.orEmpty().take(24),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (progress.foundSources.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(end = 2.dp)
                ) {
                    items(progress.foundSources, key = { "live_${it.index}_${it.url}" }) { src ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = { onOpenUrl(src.url) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "[${src.index}]",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = ChatGptEmerald
                                )
                                Text(
                                    text = src.domain,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (progress.thinkingPreview.isNotBlank() && progress.phase == LivePhase.THINKING) {
                Text(
                    text = progress.thinkingPreview,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
