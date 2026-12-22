package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ChatMessage
import com.example.ui.components.CircleIconButton
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import com.example.ui.theme.AppIcons
import kotlinx.coroutines.delay

private val ChatAvatarBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))
private val SendEnabledBrush = Brush.horizontalGradient(listOf(RojPurple, RojIndigo))
private val SendDisabledBrush = Brush.horizontalGradient(listOf(Color(0xFFC8C4E0), Color(0xFFB3AECB)))

@Composable
fun AiChatScreen(
    messages: List<ChatMessage>,
    isSending: Boolean,
    errorMessage: String?,
    remainingToday: Int,
    dailyLimit: Int,
    usedToday: Int = (dailyLimit - remainingToday).coerceAtLeast(0),
    maxChars: Int,
    resetLabel: String,
    onBack: () -> Unit,
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onDismissError: () -> Unit,
    onReportMessage: (String, String, String, (Boolean) -> Unit) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    var reportingMessage by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("INACCURATE") }
    var reportNote by remember { mutableStateOf("") }
    var reportNotice by remember { mutableStateOf<String?>(null) }
    var copiedMsgId by remember { mutableStateOf<Long?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    // Track message IDs already animated so scrolling back never replays the typing effect.
    val completedTypingIds = remember { mutableStateMapOf<Long, Boolean>() }
    val initialLastId = remember { messages.lastOrNull()?.id ?: 1L }
    LaunchedEffect(Unit) {
        messages.forEach { if (it.id <= initialLastId) completedTypingIds[it.id] = true }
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

    val quickPrompts = remember {
        listOf("Plan my day ✨", "Write a quick email 📧", "Password tips 🔐", "Kotlin code sample 💻")
    }
    val limitReached = remainingToday <= 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        // Clean Top Header (no internal provider/proxy details)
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

        // Error / Report Notice Banner (clean user-facing only)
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                    verticalAlignment = Alignment.Top
                ) {
                    if (!msg.isUser) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp, top = 2.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(ChatAvatarBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Column(horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start) {
                        val shouldAnimate = !msg.isUser && msg.id > initialLastId && completedTypingIds[msg.id] != true
                        var visibleLength by remember(msg.id) {
                            mutableIntStateOf(if (shouldAnimate) 0 else msg.text.length)
                        }
                        val isTypingNow = shouldAnimate && visibleLength < msg.text.length

                        LaunchedEffect(msg.id, shouldAnimate) {
                            if (!shouldAnimate) return@LaunchedEffect
                            val total = msg.text.length
                            val step = when {
                                total > 900 -> 36
                                total > 450 -> 20
                                total > 180 -> 12
                                else -> 6
                            }
                            while (visibleLength < total && completedTypingIds[msg.id] != true) {
                                visibleLength = (visibleLength + step).coerceAtMost(total)
                                delay(34L)
                            }
                            visibleLength = total
                            completedTypingIds[msg.id] = true
                        }

                        val displayText = if (isTypingNow) {
                            // Never split a surrogate pair (emoji) mid-code-point
                            var safeEnd = visibleLength.coerceIn(0, msg.text.length)
                            if (safeEnd > 0 && safeEnd < msg.text.length && Character.isHighSurrogate(msg.text[safeEnd - 1])) {
                                safeEnd--
                            }
                            msg.text.substring(0, safeEnd)
                        } else {
                            msg.text
                        }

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
                                .widthIn(max = 300.dp)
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
                                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                        MarkdownMessageContent(
                                            markdown = displayText,
                                            textColor = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isTypingNow) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "▌ Typing... tap to finish",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RojPurple
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (!msg.isUser && msg.id != 1L) {
                            val isCopied = copiedMsgId == msg.id
                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 40.dp, top = 4.dp)) {
                        CircularProgressIndicator(color = RojPurple, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Typing...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Starter Chips (when chat is fresh)
        if (!limitReached && messages.size <= 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickPrompts) { prompt ->
                    AssistChip(
                        onClick = { onSendMessage(prompt) },
                        label = { Text(prompt) },
                        shape = RoundedCornerShape(50)
                    )
                }
            }
        }

        // Composer with 4000-char limit & live counter
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { next ->
                            draft = if (next.length <= maxChars) next else next.take(maxChars)
                        },
                        enabled = !limitReached && !isSending,
                        placeholder = {
                            Text(if (limitReached) "Daily limit reached • $resetLabel" else "Message RojKit Chat...")
                        },
                        maxLines = 4,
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
                if (draft.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${draft.length} / $maxChars",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (draft.length >= maxChars) CatRedFg else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.End).padding(end = 60.dp)
                    )
                }
            }
        }
    }
}
