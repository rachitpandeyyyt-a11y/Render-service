package com.example.ui.components

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import kotlinx.coroutines.awaitCancellation

private enum class KbPanelMode { QWERTY, SYMBOLS_1, SYMBOLS_2, EMOJI, NUMERIC }

private val GlobalEmojiCategories: List<Pair<String, List<String>>> = listOf(
    "🔥 Top" to listOf(
        "😀", "😂", "🥰", "😍", "🤩", "😎", "🥳", "🤗",
        "🔥", "✨", "💫", "❤️", "💖", "💯", "🙌", "👏",
        "🚀", "🎉", "💎", "👑", "🦋", "🌈", "⭐", "🫶"
    ),
    "😊 Faces" to listOf(
        "😊", "😄", "😁", "🤣", "😉", "😌", "😇", "😘",
        "😜", "🤪", "🤓", "🧐", "🤔", "🤭", "😴", "😭",
        "🥺", "😤", "😱", "🤯", "🥶", "🥵", "🫡", "🤍"
    ),
    "💫 Aesthetic" to listOf(
        "🌙", "☀️", "🌸", "🌺", "🌹", "🍀", "🌿", "🍃",
        "☁️", "⚡", "❄️", "💧", "🪐", "🌌", "🎀", "🧸",
        "🎵", "🎶", "🎧", "📸", "🎨", "💌", "🕊️", "🔮"
    ),
    "✦ Symbols" to listOf(
        "★", "☆", "✦", "✧", "✩", "✪", "♡", "♥",
        "❥", "ツ", "♪", "♫", "✓", "✔", "✕", "➤",
        "➜", "❖", "◈", "◇", "◆", "『", "』", "꧁"
    )
)

private val KeyRowQ1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val KeyRowQ2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val KeyRowQ3 = listOf("z", "x", "c", "v", "b", "n", "m")
private val KeyRowS1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val KeyRowS2 = listOf("@", "#", "₹", "$", "_", "&", "-", "+", "(", ")")
private val KeyRowS3 = listOf("*", "\"", "'", ":", ";", "!", "?", "/", "•")
private val KeyRowS2_1 = listOf("~", "`", "|", "√", "π", "÷", "×", "¶", "∆", "€")
private val KeyRowS2_2 = listOf("£", "¢", "¥", "^", "°", "=", "{", "}", "\\", "%")
private val KeyRowS2_3 = listOf("©", "®", "™", "✓", "[", "]", "<", ">", "—")

private val KeyShape = RoundedCornerShape(9.dp)
private val PillKeyShape = RoundedCornerShape(50)

@Stable
private class ActiveInputSession(
    val inputConnection: InputConnection,
    val editorInfo: EditorInfo
) {
    val isNumericOnly: Boolean
        get() {
            val klass = editorInfo.inputType and InputType.TYPE_MASK_CLASS
            return klass == InputType.TYPE_CLASS_NUMBER || klass == InputType.TYPE_CLASS_PHONE
        }

    val isPassword: Boolean
        get() {
            val variation = editorInfo.inputType and InputType.TYPE_MASK_VARIATION
            return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        }

    val isMultiline: Boolean
        get() = (editorInfo.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0

    val imeAction: Int
        get() = editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION

    fun commitText(text: String) {
        inputConnection.commitText(text, 1)
    }

    fun backspace() {
        val selected = inputConnection.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            inputConnection.commitText("", 1)
            return
        }
        val before = inputConnection.getTextBeforeCursor(16, 0)?.toString().orEmpty()
        if (before.isEmpty()) return
        val afterDrop = dropLastUnicodeCluster(before)
        val deleteCount = (before.length - afterDrop.length).coerceAtLeast(1)
        inputConnection.deleteSurroundingText(deleteCount, 0)
    }

    fun clearAll() {
        val before = inputConnection.getTextBeforeCursor(2000, 0)?.length ?: 0
        val after = inputConnection.getTextAfterCursor(2000, 0)?.length ?: 0
        if (before > 0 || after > 0) {
            inputConnection.deleteSurroundingText(before, after)
        }
    }

    fun performPrimaryAction() {
        val action = imeAction
        if (isMultiline && (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED)) {
            commitText("\n")
            return
        }
        when (action) {
            EditorInfo.IME_ACTION_SEARCH,
            EditorInfo.IME_ACTION_SEND,
            EditorInfo.IME_ACTION_GO,
            EditorInfo.IME_ACTION_DONE,
            EditorInfo.IME_ACTION_NEXT -> {
                inputConnection.performEditorAction(action)
            }
            else -> {
                inputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
                inputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
            }
        }
    }
}

/**
 * Wraps the entire app so EVERY TextField / OutlinedTextField / BasicTextField inside RojKit
 * uses RojKit's fast custom in-app keyboard (with Unicode font styles, emojis & numeric pad).
 * The Android system keyboard never pops up inside RojKit, while WhatsApp & all other apps
 * continue using the normal Android keyboard completely untouched.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RojKitGlobalKeyboardHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var activeSession by remember { mutableStateOf<ActiveInputSession?>(null) }
    var selectedStyle by remember { mutableStateOf(UnicodeFontStyle.NORMAL) }

    val dismissKeyboard: () -> Unit = remember(focusManager) {
        {
            activeSession = null
            focusManager.clearFocus(force = true)
        }
    }

    BackHandler(enabled = activeSession != null) {
        dismissKeyboard()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            InterceptPlatformTextInput(
                interceptor = { request, _ ->
                    val editorInfo = EditorInfo()
                    val connection = request.createInputConnection(editorInfo)
                    val session = ActiveInputSession(connection, editorInfo)
                    activeSession = session
                    try {
                        // Never delegate to nextHandler -> suppresses the Android system IME
                        awaitCancellation()
                    } finally {
                        if (activeSession === session) {
                            activeSession = null
                        }
                    }
                }
            ) {
                content()
            }
        }

        val session = activeSession
        AnimatedVisibility(
            visible = session != null,
            enter = slideInVertically(
                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                initialOffsetY = { it }
            ),
            exit = slideOutVertically(
                animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
                targetOffsetY = { it }
            )
        ) {
            if (session != null) {
                GlobalKeyboardDock(
                    session = session,
                    selectedStyle = selectedStyle,
                    onSelectStyle = { selectedStyle = it },
                    onDismiss = dismissKeyboard
                )
            }
        }
    }
}

@Composable
private fun GlobalKeyboardDock(
    session: ActiveInputSession,
    selectedStyle: UnicodeFontStyle,
    onSelectStyle: (UnicodeFontStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val isDark = LocalIsDarkTheme.current

    var panelMode by remember(session) {
        mutableStateOf(if (session.isNumericOnly) KbPanelMode.NUMERIC else KbPanelMode.QWERTY)
    }
    var shiftLevel by remember { mutableIntStateOf(0) } // 0 = lower, 1 = once, 2 = caps lock
    var emojiCatIndex by remember { mutableIntStateOf(0) }
    var showUnicodeBar by remember { mutableStateOf(false) }

    val activeStyle = if (session.isPassword || session.isNumericOnly) UnicodeFontStyle.NORMAL else selectedStyle

    val panelBg = if (isDark) Color(0xFF141126) else Color(0xFFEBE8F5)
    val keyBg = if (isDark) Color(0xFF241F3E) else Color.White
    val keyLip = if (isDark) Color(0xFF0E0B1A) else Color(0xFFD0C9E6)
    val specialBg = if (isDark) Color(0xFF312A54) else Color(0xFFDAD4EE)
    val keyFg = if (isDark) Color(0xFFF5F3FF) else Color(0xFF1B1633)

    val actionIcon = when (session.imeAction) {
        EditorInfo.IME_ACTION_SEARCH -> Icons.Rounded.Search
        EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Rounded.Send
        EditorInfo.IME_ACTION_DONE -> Icons.Rounded.Check
        else -> null
    }

    val emitChar: (String) -> Unit = { raw ->
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        session.commitText(raw)
        if (shiftLevel == 1) shiftLevel = 0
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("global_in_app_keyboard"),
        color = panelBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 5.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Compact Top Toolbar (Mode toggles + Paste + Hide)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!session.isPassword && !session.isNumericOnly) {
                    ToolbarChip(
                        label = if (panelMode == KbPanelMode.EMOJI) "ABC" else "😀",
                        active = panelMode == KbPanelMode.EMOJI,
                        bg = specialBg,
                        fg = keyFg,
                        onClick = {
                            panelMode = if (panelMode == KbPanelMode.EMOJI) KbPanelMode.QWERTY else KbPanelMode.EMOJI
                        }
                    )
                    ToolbarChip(
                        label = if (activeStyle == UnicodeFontStyle.NORMAL) "𝐀 Fonts" else activeStyle.preview,
                        active = showUnicodeBar || activeStyle != UnicodeFontStyle.NORMAL,
                        bg = specialBg,
                        fg = keyFg,
                        onClick = {
                            showUnicodeBar = !showUnicodeBar
                            if (panelMode == KbPanelMode.EMOJI) panelMode = KbPanelMode.QWERTY
                        }
                    )
                } else {
                    Text(
                        text = if (session.isNumericOnly) "Numeric Pad" else "Secure Input",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }

                Spacer(Modifier.weight(1f))

                if (!session.isPassword) {
                    ToolbarChip(
                        label = "Paste",
                        active = false,
                        bg = keyBg,
                        fg = keyFg,
                        onClick = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isNotEmpty()) {
                                val out = if (activeStyle == UnicodeFontStyle.NORMAL) clip
                                else UnicodeTextTransformer.transformString(clip, activeStyle)
                                emitChar(out)
                            }
                        }
                    )
                }

                Surface(
                    shape = PillKeyShape,
                    color = keyBg,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                    },
                    modifier = Modifier
                        .size(width = 38.dp, height = 32.dp)
                        .testTag("global_kb_hide_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Hide keyboard",
                            tint = keyFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Optional collapsible Unicode Styles strip
            if (showUnicodeBar && !session.isPassword && !session.isNumericOnly && panelMode != KbPanelMode.EMOJI) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    UnicodeFontStyle.entries.forEach { style ->
                        val isActive = style == activeStyle
                        Surface(
                            shape = PillKeyShape,
                            color = if (isActive) RojPurple else keyBg,
                            border = if (isActive) null else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStyle(style)
                            }
                        ) {
                            Text(
                                text = style.preview,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isActive) Color.White else keyFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            when (panelMode) {
                KbPanelMode.NUMERIC -> {
                    NumericKeypadLayout(
                        keyBg = keyBg,
                        keyLip = keyLip,
                        specialBg = specialBg,
                        keyFg = keyFg,
                        actionIcon = actionIcon,
                        onDigit = emitChar,
                        onBackspace = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.backspace()
                        },
                        onAction = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.performPrimaryAction()
                            if (!session.isMultiline) onDismiss()
                        }
                    )
                }

                KbPanelMode.EMOJI -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GlobalEmojiCategories.forEachIndexed { idx, (label, _) ->
                            val isActive = idx == emojiCatIndex
                            Surface(
                                shape = PillKeyShape,
                                color = if (isActive) RojPurple else keyBg,
                                onClick = { emojiCatIndex = idx }
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isActive) Color.White else keyFg,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                    val emojis = GlobalEmojiCategories.getOrElse(emojiCatIndex) { GlobalEmojiCategories.first() }.second
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(8),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp),
                        contentPadding = PaddingValues(2.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(emojis) { emoji ->
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .clip(KeyShape)
                                    .background(keyBg)
                                    .clickable { emitChar(emoji) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    BottomKbRow(
                        leftLabel = "ABC",
                        spaceLabel = "Space",
                        rightLabel = ".",
                        isEmojiMode = true,
                        specialBg = specialBg,
                        keyBg = keyBg,
                        keyLip = keyLip,
                        keyFg = keyFg,
                        actionIcon = actionIcon,
                        onToggleSymbols = { panelMode = KbPanelMode.QWERTY },
                        onSpace = { emitChar(" ") },
                        onDotOrBackspace = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.backspace()
                        },
                        onSymbolQuick = { emitChar("✦") },
                        onPrimaryAction = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.performPrimaryAction()
                            if (!session.isMultiline && session.imeAction != EditorInfo.IME_ACTION_NONE) onDismiss()
                        }
                    )
                }

                KbPanelMode.QWERTY, KbPanelMode.SYMBOLS_1, KbPanelMode.SYMBOLS_2 -> {
                    val isSymbols = panelMode != KbPanelMode.QWERTY
                    val row1 = when (panelMode) {
                        KbPanelMode.SYMBOLS_1 -> KeyRowS1
                        KbPanelMode.SYMBOLS_2 -> KeyRowS2_1
                        else -> KeyRowQ1
                    }
                    val row2 = when (panelMode) {
                        KbPanelMode.SYMBOLS_1 -> KeyRowS2
                        KbPanelMode.SYMBOLS_2 -> KeyRowS2_2
                        else -> KeyRowQ2
                    }
                    val row3 = when (panelMode) {
                        KbPanelMode.SYMBOLS_1 -> KeyRowS3
                        KbPanelMode.SYMBOLS_2 -> KeyRowS2_3
                        else -> KeyRowQ3
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                    ) {
                        row1.forEach { raw ->
                            val ch = if (!isSymbols && shiftLevel > 0) raw.uppercase() else raw
                            val out = if (isSymbols || activeStyle == UnicodeFontStyle.NORMAL) ch
                            else UnicodeTextTransformer.transformChar(ch[0], activeStyle)
                            FastKey(out, keyBg, keyLip, keyFg, Modifier.weight(1f)) { emitChar(out) }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (isSymbols) 0.dp else 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                    ) {
                        row2.forEach { raw ->
                            val ch = if (!isSymbols && shiftLevel > 0) raw.uppercase() else raw
                            val out = if (isSymbols || activeStyle == UnicodeFontStyle.NORMAL) ch
                            else UnicodeTextTransformer.transformChar(ch[0], activeStyle)
                            FastKey(out, keyBg, keyLip, keyFg, Modifier.weight(1f)) { emitChar(out) }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                    ) {
                        val shiftLabel = when (panelMode) {
                            KbPanelMode.SYMBOLS_1 -> "=\\<"
                            KbPanelMode.SYMBOLS_2 -> "123"
                            else -> when (shiftLevel) {
                                2 -> "⇪"
                                1 -> "⬆"
                                else -> "⇧"
                            }
                        }
                        FastActionKey(
                            label = shiftLabel,
                            bg = if (!isSymbols && shiftLevel > 0) softTint(RojPurple, RojPurpleSoft) else specialBg,
                            fg = if (!isSymbols && shiftLevel > 0) RojPurple else keyFg,
                            modifier = Modifier.weight(1.45f)
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            panelMode = when (panelMode) {
                                KbPanelMode.SYMBOLS_1 -> KbPanelMode.SYMBOLS_2
                                KbPanelMode.SYMBOLS_2 -> KbPanelMode.SYMBOLS_1
                                else -> {
                                    shiftLevel = (shiftLevel + 1) % 3
                                    KbPanelMode.QWERTY
                                }
                            }
                        }

                        row3.forEach { raw ->
                            val ch = if (!isSymbols && shiftLevel > 0) raw.uppercase() else raw
                            val out = if (isSymbols || activeStyle == UnicodeFontStyle.NORMAL) ch
                            else UnicodeTextTransformer.transformChar(ch[0], activeStyle)
                            FastKey(out, keyBg, keyLip, keyFg, Modifier.weight(1f)) { emitChar(out) }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1.45f)
                                .height(42.dp)
                                .clip(KeyShape)
                                .background(specialBg)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    session.backspace()
                                }
                                .testTag("global_kb_backspace"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Backspace,
                                contentDescription = "Backspace",
                                tint = keyFg,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    BottomKbRow(
                        leftLabel = if (isSymbols) "ABC" else "?123",
                        spaceLabel = if (activeStyle == UnicodeFontStyle.NORMAL) "RojKit Keyboard" else "${activeStyle.label} • Space",
                        rightLabel = ".",
                        isEmojiMode = false,
                        specialBg = specialBg,
                        keyBg = keyBg,
                        keyLip = keyLip,
                        keyFg = keyFg,
                        actionIcon = actionIcon,
                        onToggleSymbols = {
                            panelMode = if (isSymbols) KbPanelMode.QWERTY else KbPanelMode.SYMBOLS_1
                        },
                        onSpace = { emitChar(" ") },
                        onDotOrBackspace = { emitChar(".") },
                        onSymbolQuick = { emitChar(",") },
                        onPrimaryAction = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            session.performPrimaryAction()
                            if (!session.isMultiline && session.imeAction != EditorInfo.IME_ACTION_NONE) onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomKbRow(
    leftLabel: String,
    spaceLabel: String,
    rightLabel: String,
    isEmojiMode: Boolean,
    specialBg: Color,
    keyBg: Color,
    keyLip: Color,
    keyFg: Color,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    onToggleSymbols: () -> Unit,
    onSpace: () -> Unit,
    onDotOrBackspace: () -> Unit,
    onSymbolQuick: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FastActionKey(leftLabel, specialBg, keyFg, Modifier.weight(1.4f), onToggleSymbols)
        FastKey(if (isEmojiMode) "✦" else ",", keyBg, keyLip, if (isEmojiMode) RojPurple else keyFg, Modifier.weight(0.95f), onClick = onSymbolQuick)
        Box(
            modifier = Modifier
                .weight(3.8f)
                .height(42.dp)
                .background(keyLip, KeyShape)
                .padding(bottom = 1.5.dp)
                .clip(KeyShape)
                .background(keyBg)
                .clickable(onClick = onSpace)
                .testTag("global_kb_space"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = spaceLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        if (isEmojiMode) {
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .height(42.dp)
                    .clip(KeyShape)
                    .background(specialBg)
                    .clickable(onClick = onDotOrBackspace),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Backspace, contentDescription = "Backspace", tint = keyFg, modifier = Modifier.size(18.dp))
            }
        } else {
            FastKey(rightLabel, keyBg, keyLip, keyFg, Modifier.weight(0.95f), onClick = onDotOrBackspace)
        }
        Box(
            modifier = Modifier
                .weight(1.45f)
                .height(42.dp)
                .clip(KeyShape)
                .background(RojPurple)
                .clickable(onClick = onPrimaryAction)
                .testTag("global_kb_action"),
            contentAlignment = Alignment.Center
        ) {
            if (actionIcon != null) {
                Icon(actionIcon, contentDescription = "Action", tint = Color.White, modifier = Modifier.size(19.dp))
            } else {
                Text("↵", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun NumericKeypadLayout(
    keyBg: Color,
    keyLip: Color,
    specialBg: Color,
    keyFg: Color,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector?,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onAction: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9")
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { d ->
                    FastKey(d, keyBg, keyLip, keyFg, Modifier.weight(1f), heightDp = 46) { onDigit(d) }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FastKey(".", keyBg, keyLip, keyFg, Modifier.weight(1f), heightDp = 46) { onDigit(".") }
            FastKey("0", keyBg, keyLip, keyFg, Modifier.weight(1f), heightDp = 46) { onDigit("0") }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(KeyShape)
                    .background(specialBg)
                    .clickable(onClick = onBackspace),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Backspace, contentDescription = "Backspace", tint = keyFg, modifier = Modifier.size(20.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(KeyShape)
                    .background(RojPurple)
                    .clickable(onClick = onAction),
                contentAlignment = Alignment.Center
            ) {
                if (actionIcon != null) {
                    Icon(actionIcon, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(20.dp))
                } else {
                    Text("Done", color = Color.White, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}

@Composable
private fun ToolbarChip(
    label: String,
    active: Boolean,
    bg: Color,
    fg: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = PillKeyShape,
        color = if (active) RojPurple else bg,
        onClick = onClick,
        modifier = Modifier.height(32.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 11.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) Color.White else fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun FastKey(
    label: String,
    bg: Color,
    lip: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    heightDp: Int = 42,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(heightDp.dp)
            .background(lip, KeyShape)
            .padding(bottom = 1.5.dp)
            .clip(KeyShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun FastActionKey(
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(KeyShape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1
        )
    }
}
