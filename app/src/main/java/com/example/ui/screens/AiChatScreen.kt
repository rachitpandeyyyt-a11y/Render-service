package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.ChatMessage
import com.example.data.WebSearchPreference
import com.example.data.WebSearchService
import com.example.data.WebSource
import com.example.ui.components.CircleIconButton
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatAmberBg
import com.example.ui.theme.CatAmberFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import kotlinx.coroutines.delay

private val ChatAvatarBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))
private val SendEnabledBrush = Brush.horizontalGradient(listOf(RojPurple, RojIndigo))
private val SendDisabledBrush = Brush.horizontalGradient(listOf(Color(0xFFC8C4E0), Color(0xFFB3AECB)))

private data class PromptTemplate(
    val title: String,
    val subtitle: String,
    val emoji: String,
    val mode: AiChatMode,
    val starterText: String
)

private val PromptTemplates = listOf(
    PromptTemplate(
        title = "Today's Top News",
        subtitle = "Breaking India & World headlines with sources",
        emoji = "📰",
        mode = AiChatMode.WEB_SEARCH,
        starterText = "Give me today's top breaking news headlines in India & the World with key takeaways."
    ),
    PromptTemplate(
        title = "Live Web Research",
        subtitle = "Search verified web sources, prices & events",
        emoji = "🌐",
        mode = AiChatMode.WEB_SEARCH,
        starterText = "Search the web for the latest verified updates on: "
    ),
    PromptTemplate(
        title = "Complete Code Builder",
        subtitle = "Generate full working code without skipped parts",
        emoji = "💻",
        mode = AiChatMode.CODER,
        starterText = "Write complete, runnable code with proper error handling for: "
    ),
    PromptTemplate(
        title = "Debug & Fix Error",
        subtitle = "Paste a stacktrace or broken code to fix",
        emoji = "🛠️",
        mode = AiChatMode.CODER,
        starterText = "Find the root cause of this bug and give the complete fixed code:\n\n"
    ),
    PromptTemplate(
        title = "Step-by-Step Breakdown",
        subtitle = "Learn concepts clearly with real examples",
        emoji = "💡",
        mode = AiChatMode.EXPLAIN,
        starterText = "Explain step-by-step with simple examples: "
    ),
    PromptTemplate(
        title = "Hinglish Guide",
        subtitle = "Samjho simple Hindi + English mix me",
        emoji = "🇮🇳",
        mode = AiChatMode.HINGLISH,
        starterText = "Isko aasaan Hinglish me detail aur example ke saath samjhao: "
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatScreen(
    messages: List<ChatMessage>,
    isSending: Boolean,
    chatStatusText: String? = null,
    errorMessage: String?,
    remainingToday: Int,
    dailyLimit: Int,
    usedToday: Int = (dailyLimit - remainingToday).coerceAtLeast(0),
    maxChars: Int,
    resetLabel: String,
    selectedMode: AiChatMode = AiChatMode.GENERAL,
    webSearchPreference: WebSearchPreference = WebSearchPreference.AUTO,
    onSelectMode: (AiChatMode) -> Unit = {},
    onCycleWebSearch: () -> Unit = {},
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onVerifyLastWithWeb: () -> Unit = {},
    onContinueMessage: (Long) -> Unit = {},
    onRegenerateLast: () -> Unit = {},
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onReportMessage: (String, String, String, (Boolean) -> Unit) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    var reportingMessage by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("INACCURATE") }
    var reportNote by remember { mutableStateOf("") }
    var reportNotice by remember { mutableStateOf<String?>(null) }
    var copiedMsgId by remember { mutableStateOf<Long?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showPromptStudio by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // Track message IDs already animated so scrolling back never replays typing.
    val completedTypingIds = remember { mutableStateMapOf<Long, Boolean>() }
    val initialLastId = remember { messages.lastOrNull()?.id ?: 1L }
    LaunchedEffect(Unit) {
        messages.forEach { if (it.id <= initialLastId) completedTypingIds[it.id] = true }
    }

    val lastAssistantId = remember(messages) {
        messages.lastOrNull { !it.isUser && it.id != 1L }?.id
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Chat?") },
            text = { Text("This clears the current conversation on screen.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearChat()
                }) { Text("Clear", color = CatRedFg) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPromptStudio) {
        ModalBottomSheet(onDismissRequest = { showPromptStudio = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.AutoFixHigh, contentDescription = null, tint = RojPurple)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Power Prompt Studio",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
                Text(
                    "Pick a template to auto-switch AI mode and prefill your prompt.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PromptTemplates.forEach { tpl ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        onClick = {
                            onSelectMode(tpl.mode)
                            draft = tpl.starterText.take(maxChars)
                            showPromptStudio = false
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tpl.emoji, fontSize = 22.sp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        tpl.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = softTint(RojPurple, RojPurpleSoft)
                                    ) {
                                        Text(
                                            tpl.mode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = RojPurple,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    tpl.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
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
            title = { Text("Report AI Response") },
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
                            RadioButton(
                                selected = reportReason == code,
                                onClick = { reportReason = code }
                            )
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
                        reportNotice = if (ok) "Thanks — your report was submitted." else "Could not submit report right now."
                    }
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportingMessage = null }) { Text("Cancel") }
            }
        )
    }

    LaunchedEffect(messages.size, isSending) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickPrompts = remember(selectedMode) {
        when (selectedMode) {
            AiChatMode.WEB_SEARCH -> listOf(
                "Today's top India & world news 📰" to AiChatMode.WEB_SEARCH,
                "Latest AI & tech news today 🌐" to AiChatMode.WEB_SEARCH,
                "Aaj ki taaza khabar batao 🇮🇳" to AiChatMode.WEB_SEARCH,
                "Latest cricket & sports updates 🏏" to AiChatMode.WEB_SEARCH
            )
            AiChatMode.CODER -> listOf(
                "Build a clean REST API in Node.js" to AiChatMode.CODER,
                "Write Kotlin Coroutines Flow example" to AiChatMode.CODER,
                "Create responsive Login UI in Compose" to AiChatMode.CODER,
                "Explain SQL JOINs with query examples" to AiChatMode.CODER
            )
            AiChatMode.HINGLISH -> listOf(
                "Aaj ki top news Hinglish me batao 📰" to AiChatMode.HINGLISH,
                "DSA roadmap beginners ke liye batao" to AiChatMode.HINGLISH,
                "Kotlin aur Java me difference samjhao" to AiChatMode.HINGLISH
            )
            else -> listOf(
                "Today's top news & headlines 📰" to AiChatMode.WEB_SEARCH,
                "Latest tech & AI updates 🌐" to AiChatMode.WEB_SEARCH,
                "Build full Jetpack Compose screen 💻" to AiChatMode.CODER,
                "Explain recursion step-by-step 💡" to AiChatMode.EXPLAIN,
                "Hinglish me Android sikhao 🇮🇳" to AiChatMode.HINGLISH
            )
        }
    }
    val limitReached = remainingToday <= 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Clean Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                testTag = "chat_back_button"
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "RojKit Chat",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (limitReached) softTint(CatRedFg, CatRedBg) else softTint(RojPurple, RojPurpleSoft)
                    ) {
                        Text(
                            "Used $usedToday/$dailyLimit • $remainingToday left",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (limitReached) CatRedFg else RojPurple,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (remainingToday <= 5) {
                        Text(
                            resetLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                onClick = { if (messages.size > 1) showClearConfirm = true else onClearChat() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        AppIcons.DeleteOutline,
                        contentDescription = "Clear chat",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // ChatGPT-style AI Mode Selector Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AiChatMode.entries, key = { it.id }) { mode ->
                val isSelected = mode == selectedMode
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMode(mode) },
                    label = {
                        Text(
                            "${mode.emoji} ${mode.label}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    },
                    shape = RoundedCornerShape(50),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = RojPurple,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("chat_mode_${mode.id}")
                )
            }
        }

        // Error / Report Notice Banner
        AnimatedVisibility(visible = !reportNotice.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = softTint(RojPurple, RojPurpleSoft)
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(reportNotice.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                    IconButton(onClick = { reportNotice = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = softTint(CatRedFg, CatRedBg),
                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = CatRedFg,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = CatRedFg, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Messages List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isLastAssistant = !msg.isUser && msg.id == lastAssistantId
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.Top
                ) {
                    if (!msg.isUser) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp, top = 2.dp)
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(ChatAvatarBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                    Column(
                        modifier = if (msg.isUser) Modifier else Modifier.weight(1f, fill = false),
                        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
                    ) {
                        val shouldAnimate = !msg.isUser && msg.id > initialLastId && completedTypingIds[msg.id] != true
                        var visibleLength by remember(msg.id) {
                            mutableIntStateOf(if (shouldAnimate) 0 else msg.text.length)
                        }
                        val isTypingNow = shouldAnimate && visibleLength < msg.text.length

                        LaunchedEffect(msg.id, shouldAnimate) {
                            if (!shouldAnimate) return@LaunchedEffect
                            val total = msg.text.length
                            val step = when {
                                total > 2000 -> 140
                                total > 900 -> 64
                                total > 450 -> 28
                                total > 180 -> 16
                                else -> 8
                            }
                            while (visibleLength < total && completedTypingIds[msg.id] != true) {
                                visibleLength = (visibleLength + step).coerceAtMost(total)
                                delay(24L)
                            }
                            visibleLength = total
                            completedTypingIds[msg.id] = true
                        }

                        val displayText = if (isTypingNow) {
                            var safeEnd = visibleLength.coerceIn(0, msg.text.length)
                            if (safeEnd > 0 && safeEnd < msg.text.length && Character.isHighSurrogate(msg.text[safeEnd - 1])) {
                                safeEnd--
                            }
                            msg.text.substring(0, safeEnd)
                        } else {
                            msg.text
                        }

                        val mayBeIncomplete = !msg.isUser && msg.id != 1L && !isTypingNow &&
                            AiChatHelpers.looksIncompleteReply(msg.text)

                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                                bottomEnd = if (msg.isUser) 4.dp else 18.dp
                            ),
                            color = if (msg.isUser) RojPurple else MaterialTheme.colorScheme.surface,
                            border = if (msg.isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            tonalElevation = 0.dp,
                            modifier = Modifier
                                .widthIn(max = if (msg.isUser) 300.dp else 580.dp)
                                .then(
                                    if (isTypingNow) {
                                        Modifier.clickable {
                                            visibleLength = msg.text.length
                                            completedTypingIds[msg.id] = true
                                        }
                                    } else Modifier
                                )
                        ) {
                            SelectionContainer {
                                if (msg.isUser) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                                    )
                                } else {
                                    Column(modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp)) {
                                        MarkdownMessageContent(
                                            markdown = displayText,
                                            textColor = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isTypingNow) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "▌ Typing... tap to show full reply",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RojPurple
                                            )
                                        } else {
                                            if (msg.sources.isNotEmpty()) {
                                                Spacer(Modifier.height(10.dp))
                                                WebSourcesSection(
                                                    sources = msg.sources,
                                                    searchQuery = msg.searchQuery,
                                                    onOpenUrl = { url ->
                                                        if (WebSearchService.isValidHttpUrl(url)) {
                                                            runCatching {
                                                                context.startActivity(
                                                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                            if (mayBeIncomplete) {
                                                Spacer(Modifier.height(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = softTint(CatAmberFg, CatAmberBg)
                                                ) {
                                                    Text(
                                                        text = "Looks cut off — tap Continue below to finish",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = CatAmberFg,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!msg.isUser && msg.id != 1L && !isTypingNow) {
                            val isCopied = copiedMsgId == msg.id
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(msg.text))
                                        copiedMsgId = msg.id
                                    }
                                ) {
                                    Icon(
                                        if (isCopied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                        contentDescription = if (isCopied) "Copied" else "Copy reply",
                                        tint = if (isCopied) RojPurple else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        runCatching {
                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, msg.text)
                                            }
                                            context.startActivity(Intent.createChooser(sendIntent, "Share AI reply"))
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = "Share reply",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if ((mayBeIncomplete || isLastAssistant) && !limitReached && !isSending) {
                                    AssistChip(
                                        onClick = { onContinueMessage(msg.id) },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = if (mayBeIncomplete) Color.White else RojPurple,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                "Continue",
                                                maxLines = 1,
                                                color = if (mayBeIncomplete) Color.White else RojPurple
                                            )
                                        },
                                        colors = AssistChipDefaults.assistChipColors(
                                            containerColor = if (mayBeIncomplete) RojPurple else softTint(RojPurple, RojPurpleSoft)
                                        ),
                                        border = null,
                                        shape = RoundedCornerShape(50),
                                        modifier = Modifier.testTag("chat_continue_button")
                                    )
                                }
                                if (isLastAssistant && !limitReached && !isSending) {
                                    IconButton(
                                        onClick = onRegenerateLast,
                                        modifier = Modifier.testTag("chat_regenerate_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Regenerate reply",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        reportReason = "INACCURATE"
                                        reportNote = ""
                                        reportingMessage = msg.text
                                    },
                                    modifier = Modifier.testTag("chat_report_button")
                                ) {
                                    Icon(
                                        AppIcons.Flag,
                                        contentDescription = "Report reply",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isSending) {
                item(key = "typing_indicator") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 38.dp, top = 4.dp)) {
                        CircularProgressIndicator(color = RojPurple, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            chatStatusText ?: "${selectedMode.label} mode thinking...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Follow-up Transform Chips (after a reply) OR Starter Chips (fresh chat)
        if (!limitReached && !isSending) {
            if (messages.size <= 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(quickPrompts) { (prompt, targetMode) ->
                        AssistChip(
                            onClick = {
                                onSelectMode(targetMode)
                                onSendMessage(prompt)
                            },
                            label = { Text(prompt, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            } else if (lastAssistantId != null) {
                val followUps = remember {
                    listOf(
                        "Make shorter ✂️" to "Summarize your previous answer concisely.",
                        "Explain more 🔍" to "Explain your previous answer in more detail with step-by-step examples.",
                        "Full code 💻" to "Give the complete, runnable code implementation without skipping any part.",
                        "In Hinglish 🇮🇳" to "Explain your previous answer in easy Hinglish."
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "verify_web") {
                        AssistChip(
                            onClick = onVerifyLastWithWeb,
                            label = { Text("Verify with Web 🌐", style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(50),
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = softTint(RojPurple, RojPurpleSoft),
                                labelColor = RojPurple
                            ),
                            border = null
                        )
                    }
                    items(followUps) { (label, prompt) ->
                        AssistChip(
                            onClick = { onSendMessage(prompt) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            shape = RoundedCornerShape(50)
                        )
                    }
                }
            }
        }

        // Docked Multi-line Composer with Web Search Toggle, Prompt Studio & character limit
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val searchPillBg = when (webSearchPreference) {
                        WebSearchPreference.ALWAYS_ON -> RojPurple
                        WebSearchPreference.AUTO -> softTint(RojPurple, RojPurpleSoft)
                        WebSearchPreference.OFF -> MaterialTheme.colorScheme.surfaceVariant
                    }
                    val searchPillFg = when (webSearchPreference) {
                        WebSearchPreference.ALWAYS_ON -> Color.White
                        WebSearchPreference.AUTO -> RojPurple
                        WebSearchPreference.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val searchLabel = when (webSearchPreference) {
                        WebSearchPreference.ALWAYS_ON -> "🌐 Web Search ON"
                        WebSearchPreference.AUTO -> "🌐 Auto Search"
                        WebSearchPreference.OFF -> "🌐 Search Off"
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = searchPillBg,
                        onClick = onCycleWebSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_web_search_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                AppIcons.Public,
                                contentDescription = "Toggle live web search",
                                tint = searchPillFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = searchLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = searchPillFg
                            )
                        }
                    }
                    Text(
                        text = if (draft.isNotEmpty()) "${selectedMode.label} • ${draft.length}/$maxChars" else "${selectedMode.emoji} ${selectedMode.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draft.length >= maxChars) CatRedFg else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(
                        onClick = { showPromptStudio = true },
                        enabled = !limitReached && !isSending,
                        modifier = Modifier.testTag("chat_prompt_studio_button")
                    ) {
                        Icon(
                            AppIcons.AutoFixHigh,
                            contentDescription = "Prompt templates",
                            tint = RojPurple
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { next ->
                            draft = if (next.length <= maxChars) next else next.take(maxChars)
                        },
                        enabled = !limitReached && !isSending,
                        placeholder = {
                            Text(
                                if (limitReached) "Daily limit reached • $resetLabel"
                                else if (webSearchPreference == WebSearchPreference.ALWAYS_ON && selectedMode != AiChatMode.WEB_SEARCH) {
                                    "Ask anything with live Web & News Search..."
                                } else {
                                    selectedMode.placeholder
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 6,
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RojPurple,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    Spacer(Modifier.width(8.dp))
                    val canSend = draft.isNotBlank() && !limitReached && !isSending
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (canSend) SendEnabledBrush else SendDisabledBrush)
                            .testTag("chat_send_button"),
                        shape = CircleShape,
                        color = Color.Transparent,
                        enabled = canSend,
                        onClick = {
                            val toSend = draft
                            draft = ""
                            onSendMessage(toSend)
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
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
            Surface(
                shape = RoundedCornerShape(50),
                color = softTint(RojPurple, RojPurpleSoft)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        AppIcons.Public,
                        contentDescription = null,
                        tint = RojPurple,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "Sources (${sources.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = RojPurple
                    )
                }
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
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    onClick = { onOpenUrl(src.url) },
                    modifier = Modifier
                        .width(214.dp)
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
                            Surface(
                                shape = CircleShape,
                                color = RojPurple
                            ) {
                                Text(
                                    text = "${src.index}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                            if (src.isNews) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = softTint(CatAmberFg, CatAmberBg)
                                ) {
                                    Text(
                                        text = "NEWS",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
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
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
