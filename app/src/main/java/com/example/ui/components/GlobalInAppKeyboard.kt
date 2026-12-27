package com.example.ui.components

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

private val KeyRowDigits = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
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
private val DockTopShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
private val PillKeyShape = RoundedCornerShape(50)
private val ActionButtonBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))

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
        runCatching {
            inputConnection.beginBatchEdit()
            try {
                inputConnection.commitText(text, 1)
            } finally {
                inputConnection.endBatchEdit()
            }
        }
    }

    fun backspace() {
        runCatching {
            inputConnection.beginBatchEdit()
            try {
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
            } finally {
                inputConnection.endBatchEdit()
            }
        }
    }

    fun moveCursor(delta: Int) {
        runCatching {
            val code = if (delta < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            inputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            inputConnection.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        }
    }

    fun selectAll() {
        runCatching {
            inputConnection.performContextMenuAction(android.R.id.selectAll)
        }
    }

    fun clearAll() {
        runCatching {
            inputConnection.beginBatchEdit()
            try {
                inputConnection.finishComposingText()
                val selected = inputConnection.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    inputConnection.commitText("", 1)
                }
                val before = inputConnection.getTextBeforeCursor(10_000, 0)?.length ?: 0
                val after = inputConnection.getTextAfterCursor(10_000, 0)?.length ?: 0
                if (before > 0 || after > 0) {
                    inputConnection.deleteSurroundingText(before, after)
                }
            } finally {
                inputConnection.endBatchEdit()
            }
        }
    }

    fun performPrimaryAction() {
        val action = imeAction
        if (isMultiline && (action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED)) {
            commitText("\n")
            return
        }
        runCatching {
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
}

/**
 * Wraps the entire app so TextFields inside RojKit use RojKit's responsive custom keyboard.
 * Uses GPU-accelerated slide translation and keeps focus stable when toggling rows or typing.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RojKitGlobalKeyboardHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    var activeSession by remember { mutableStateOf<ActiveInputSession?>(null) }
    var lastRenderedSession by remember { mutableStateOf<ActiveInputSession?>(null) }
    var selectedStyle by remember { mutableStateOf(UnicodeFontStyle.NORMAL) }
    val defaultDockPx = remember(density) { with(density) { 218.dp.roundToPx() } }
    var dockHeightPx by remember { mutableIntStateOf(defaultDockPx) }

    if (activeSession != null) {
        lastRenderedSession = activeSession
    }

    val isVisible = activeSession != null
    val slideProgress by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isVisible) 150 else 120,
            easing = FastOutSlowInEasing
        ),
        finishedListener = { progress ->
            if (progress == 0f && activeSession == null) {
                lastRenderedSession = null
            }
        },
        label = "kb_slide"
    )

    val dismissKeyboard: () -> Unit = remember(focusManager) {
        {
            activeSession = null
            focusManager.clearFocus(force = true)
        }
    }

    BackHandler(enabled = isVisible) {
        dismissKeyboard()
    }

    val targetBottomDp = remember(isVisible, dockHeightPx, density) {
        if (isVisible) with(density) { dockHeightPx.toDp() } else 0.dp
    }
    val dockReservedBottom by animateDpAsState(
        targetValue = targetBottomDp,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "kb_bottom_inset"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = dockReservedBottom)
        ) {
            InterceptPlatformTextInput(
                interceptor = { request, _ ->
                    val editorInfo = EditorInfo()
                    val connection = request.createInputConnection(editorInfo)
                    val session = ActiveInputSession(connection, editorInfo)
                    activeSession = session
                    try {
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

        val dockSession = activeSession ?: lastRenderedSession
        if (dockSession != null && (isVisible || slideProgress > 0.01f)) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged {
                        if (it.height > 0 && kotlin.math.abs(it.height - dockHeightPx) > 6) {
                            dockHeightPx = it.height
                        }
                    }
                    .graphicsLayer {
                        val h = if (dockHeightPx > 0) dockHeightPx.toFloat() else size.height
                        translationY = (1f - slideProgress) * h
                        alpha = (slideProgress * 1.45f).coerceIn(0f, 1f)
                    }
            ) {
                GlobalKeyboardDock(
                    session = dockSession,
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

    // Key panel mode by numeric-ness instead of session object identity so recompositions
    // never abruptly reset the user's current keyboard mode mid-typing.
    val isNumeric = session.isNumericOnly
    var panelMode by remember(isNumeric) {
        mutableStateOf(if (isNumeric) KbPanelMode.NUMERIC else KbPanelMode.QWERTY)
    }
    var shiftLevel by remember { mutableIntStateOf(0) } // 0 = lower, 1 = once, 2 = caps lock
    var emojiCatIndex by remember { mutableIntStateOf(0) }
    var showUnicodeBar by remember { mutableStateOf(false) }
    var showNumberRow by remember { mutableStateOf(false) }

    val activeStyle = if (session.isPassword || isNumeric) UnicodeFontStyle.NORMAL else selectedStyle

    val panelBg = if (isDark) Color(0xFF12151D) else Color(0xFFECEFF4)
    val toolbarBg = if (isDark) Color(0xFF171B26) else Color(0xFFF3F5F9)
    val keyBg = if (isDark) Color(0xFF252B3B) else Color.White
    val keyPressedBg = if (isDark) Color(0xFF39425B) else Color(0xFFE0E5EF)
    val keyBorder = if (isDark) Color(0xFF30374A) else Color(0xFFDADFE9)
    val keyLip = if (isDark) Color(0xFF1A1E29) else Color(0xFFC9D0DE)
    val specialBg = if (isDark) Color(0xFF1D2230) else Color(0xFFDCE1EB)
    val keyFg = if (isDark) Color(0xFFF1F5F9) else Color(0xFF111827)
    val subtleFg = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)
    val borderColor = if (isDark) Color(0xFF262C3D) else Color(0xFFD6DCE7)

    val actionIcon = remember(session.imeAction) {
        when (session.imeAction) {
            EditorInfo.IME_ACTION_SEARCH -> Icons.Rounded.Search
            EditorInfo.IME_ACTION_SEND -> Icons.AutoMirrored.Rounded.Send
            EditorInfo.IME_ACTION_DONE -> Icons.Rounded.Check
            else -> AppIcons.KeyboardReturn
        }
    }

    val onKeyPress = remember(session, haptics) {
        { text: String ->
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            session.commitText(text)
            if (shiftLevel == 1) shiftLevel = 0
        }
    }

    val onBackspacePress = remember(session, haptics) {
        {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            session.backspace()
        }
    }

    // Only force-dismiss on explicit IME_ACTION_DONE. Keeping the keyboard open on
    // UNSPECIFIED/NEXT/SEARCH/SEND prevents unexpected interruption while editing.
    val onPrimaryAction = remember(session, haptics, onDismiss) {
        {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val action = session.imeAction
            session.performPrimaryAction()
            if (!session.isMultiline && action == EditorInfo.IME_ACTION_DONE) {
                onDismiss()
            }
        }
    }

    val isUpper = shiftLevel > 0
    val isSymbols = panelMode == KbPanelMode.SYMBOLS_1 || panelMode == KbPanelMode.SYMBOLS_2
    val transformedRows = remember(panelMode, isUpper, activeStyle) {
        val r1 = when (panelMode) {
            KbPanelMode.SYMBOLS_1 -> KeyRowS1
            KbPanelMode.SYMBOLS_2 -> KeyRowS2_1
            else -> KeyRowQ1
        }
        val r2 = when (panelMode) {
            KbPanelMode.SYMBOLS_1 -> KeyRowS2
            KbPanelMode.SYMBOLS_2 -> KeyRowS2_2
            else -> KeyRowQ2
        }
        val r3 = when (panelMode) {
            KbPanelMode.SYMBOLS_1 -> KeyRowS3
            KbPanelMode.SYMBOLS_2 -> KeyRowS2_3
            else -> KeyRowQ3
        }
        fun transform(list: List<String>): List<String> {
            if (panelMode != KbPanelMode.QWERTY) return list
            return list.map { raw ->
                val ch = if (isUpper) raw.uppercase() else raw
                if (activeStyle == UnicodeFontStyle.NORMAL) ch
                else UnicodeTextTransformer.transformChar(ch[0], activeStyle)
            }
        }
        Triple(transform(r1), transform(r2), transform(r3))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(panelBg)
            .navigationBarsPadding()
            .testTag("global_in_app_keyboard"),
        verticalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        // Clean flat edge-to-edge top hairline (no black corner shadow artifacts)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(borderColor)
        )
        // Compact top handle + scrollable ergonomic toolbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(toolbarBg)
                .padding(top = 4.dp, bottom = 4.dp, start = 6.dp, end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 30.dp, height = 3.dp)
                        .clip(CircleShape)
                        .background(subtleFg.copy(alpha = 0.38f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (!session.isPassword && !isNumeric) {
                            ToolbarChip(
                                label = if (panelMode == KbPanelMode.EMOJI) "ABC" else "😀",
                                active = panelMode == KbPanelMode.EMOJI,
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    panelMode = if (panelMode == KbPanelMode.EMOJI) KbPanelMode.QWERTY else KbPanelMode.EMOJI
                                }
                            )
                            ToolbarChip(
                                label = if (activeStyle == UnicodeFontStyle.NORMAL) "𝐀 Fonts" else activeStyle.preview,
                                active = showUnicodeBar || activeStyle != UnicodeFontStyle.NORMAL,
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    showUnicodeBar = !showUnicodeBar
                                    if (panelMode == KbPanelMode.EMOJI) panelMode = KbPanelMode.QWERTY
                                }
                            )
                            if (panelMode == KbPanelMode.QWERTY) {
                                ToolbarChip(
                                    label = "123",
                                    active = showNumberRow,
                                    bg = keyBg,
                                    borderColor = borderColor,
                                    fg = keyFg,
                                    onClick = { showNumberRow = !showNumberRow }
                                )
                            }
                        } else {
                            Text(
                                text = if (isNumeric) "Number Pad" else "Secure Input",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = subtleFg,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }

                        if (!session.isPassword) {
                            ToolbarIconChip(
                                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Move cursor left",
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    session.moveCursor(-1)
                                }
                            )
                            ToolbarIconChip(
                                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Move cursor right",
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    session.moveCursor(1)
                                }
                            )
                            ToolbarChip(
                                label = "Paste",
                                active = false,
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                leadingIcon = AppIcons.ContentPaste,
                                onClick = {
                                    val clip = clipboard.getText()?.text.orEmpty()
                                    if (clip.isNotEmpty()) {
                                        val out = if (activeStyle == UnicodeFontStyle.NORMAL) clip
                                        else UnicodeTextTransformer.transformString(clip, activeStyle)
                                        onKeyPress(out)
                                    }
                                }
                            )
                            ToolbarChip(
                                label = "All",
                                active = false,
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    session.selectAll()
                                }
                            )
                            ToolbarChip(
                                label = "Clear",
                                active = false,
                                bg = keyBg,
                                borderColor = borderColor,
                                fg = keyFg,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    session.clearAll()
                                }
                            )
                        }
                    }

                    androidx.compose.material3.IconButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("global_kb_hide_btn")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(keyBg)
                                .border(0.75.dp, borderColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Hide keyboard",
                                tint = keyFg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 5.dp, end = 5.dp, bottom = 5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Smoothly collapsible Unicode Styles strip
                AnimatedVisibility(
                    visible = showUnicodeBar && !session.isPassword && !isNumeric && panelMode != KbPanelMode.EMOJI,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        UnicodeFontStyle.entries.forEach { style ->
                            val isActive = style == activeStyle
                            val onStyleClick = remember(style, onSelectStyle, haptics) {
                                {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectStyle(style)
                                }
                            }
                            Surface(
                                shape = PillKeyShape,
                                color = if (isActive) RojPurple else keyBg,
                                border = if (isActive) null else BorderStroke(0.75.dp, borderColor),
                                onClick = onStyleClick,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = style.preview,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (isActive) Color.White else keyFg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                when (panelMode) {
                    KbPanelMode.NUMERIC -> {
                        NumericKeypadLayout(
                            keyBg = keyBg,
                            keyPressedBg = keyPressedBg,
                            keyLip = keyLip,
                            keyBorder = keyBorder,
                            specialBg = specialBg,
                            keyFg = keyFg,
                            actionIcon = actionIcon,
                            onDigit = onKeyPress,
                            onBackspace = onBackspacePress,
                            onAction = onPrimaryAction
                        )
                    }

                    KbPanelMode.EMOJI -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlobalEmojiCategories.forEachIndexed { idx, (label, _) ->
                                val isActive = idx == emojiCatIndex
                                Surface(
                                    shape = PillKeyShape,
                                    color = if (isActive) RojPurple else keyBg,
                                    border = if (isActive) null else BorderStroke(0.75.dp, borderColor),
                                    onClick = { emojiCatIndex = idx },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isActive) Color.White else keyFg,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        val emojis = GlobalEmojiCategories.getOrElse(emojiCatIndex) { GlobalEmojiCategories.first() }.second
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(8),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp),
                            contentPadding = PaddingValues(2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = emojis,
                                key = { it },
                                contentType = { "emoji_cell" }
                            ) { emoji ->
                                val onEmojiClick = remember(emoji, onKeyPress) { { onKeyPress(emoji) } }
                                Box(
                                    modifier = Modifier
                                        .height(38.dp)
                                        .clip(KeyShape)
                                        .background(keyBg)
                                        .clickable(onClick = onEmojiClick),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 19.sp, textAlign = TextAlign.Center)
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
                            keyBorder = keyBorder,
                            keyLip = keyLip,
                            keyFg = keyFg,
                            subtleFg = subtleFg,
                            actionIcon = actionIcon,
                            onToggleSymbols = { panelMode = KbPanelMode.QWERTY },
                            onSpace = { onKeyPress(" ") },
                            onDot = { onKeyPress(".") },
                            onBackspace = onBackspacePress,
                            onSymbolQuick = { onKeyPress("✦") },
                            onPrimaryAction = onPrimaryAction
                        )
                    }

                    KbPanelMode.QWERTY, KbPanelMode.SYMBOLS_1, KbPanelMode.SYMBOLS_2 -> {
                        val (row1, row2, row3) = transformedRows

                        AnimatedVisibility(
                            visible = showNumberRow && panelMode == KbPanelMode.QWERTY,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                            ) {
                                KeyRowDigits.forEach { d ->
                                    TactileKey(
                                        label = d,
                                        bg = keyBg,
                                        pressedBg = keyPressedBg,
                                        lip = keyLip,
                                        border = keyBorder,
                                        fg = keyFg,
                                        heightDp = 32,
                                        fontSizeSp = 14.5f,
                                        showPreviewPopup = true,
                                        modifier = Modifier.weight(1f),
                                        onPress = onKeyPress
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                        ) {
                            row1.forEach { out ->
                                TactileKey(
                                    label = out,
                                    bg = keyBg,
                                    pressedBg = keyPressedBg,
                                    lip = keyLip,
                                    border = keyBorder,
                                    fg = keyFg,
                                    heightDp = 38,
                                    fontSizeSp = 17f,
                                    showPreviewPopup = true,
                                    modifier = Modifier.weight(1f),
                                    onPress = onKeyPress
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (isSymbols) 0.dp else 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                        ) {
                            row2.forEach { out ->
                                TactileKey(
                                    label = out,
                                    bg = keyBg,
                                    pressedBg = keyPressedBg,
                                    lip = keyLip,
                                    border = keyBorder,
                                    fg = keyFg,
                                    heightDp = 38,
                                    fontSizeSp = 17f,
                                    showPreviewPopup = true,
                                    modifier = Modifier.weight(1f),
                                    onPress = onKeyPress
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(3.5.dp)
                        ) {
                            if (isSymbols) {
                                FastActionKey(
                                    label = if (panelMode == KbPanelMode.SYMBOLS_1) "=\\<" else "123",
                                    bg = specialBg,
                                    border = keyBorder,
                                    fg = keyFg,
                                    modifier = Modifier.weight(1.48f)
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    panelMode = if (panelMode == KbPanelMode.SYMBOLS_1) KbPanelMode.SYMBOLS_2 else KbPanelMode.SYMBOLS_1
                                }
                            } else {
                                val shiftBg = when (shiftLevel) {
                                    2 -> RojPurple
                                    1 -> softTint(RojPurple, RojPurpleSoft)
                                    else -> specialBg
                                }
                                val shiftFg = when (shiftLevel) {
                                    2 -> Color.White
                                    1 -> RojPurple
                                    else -> keyFg
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1.48f)
                                        .height(38.dp)
                                        .background(keyLip, KeyShape)
                                        .padding(bottom = 2.dp)
                                        .clip(KeyShape)
                                        .background(shiftBg)
                                        .border(0.75.dp, if (shiftLevel > 0) RojPurple else keyBorder, KeyShape)
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            shiftLevel = (shiftLevel + 1) % 3
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            imageVector = AppIcons.KeyboardCapslock,
                                            contentDescription = if (shiftLevel == 2) "Caps Lock" else "Shift",
                                            tint = shiftFg,
                                            modifier = Modifier.size(19.dp)
                                        )
                                        if (shiftLevel == 2) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                            )
                                        }
                                    }
                                }
                            }

                            row3.forEach { out ->
                                TactileKey(
                                    label = out,
                                    bg = keyBg,
                                    pressedBg = keyPressedBg,
                                    lip = keyLip,
                                    border = keyBorder,
                                    fg = keyFg,
                                    heightDp = 38,
                                    fontSizeSp = 17f,
                                    showPreviewPopup = true,
                                    modifier = Modifier.weight(1f),
                                    onPress = onKeyPress
                                )
                            }

                            RepeatableBackspaceKey(
                                bg = specialBg,
                                lip = keyLip,
                                border = keyBorder,
                                fg = keyFg,
                                modifier = Modifier
                                    .weight(1.48f)
                                    .height(38.dp)
                                    .testTag("global_kb_backspace"),
                                onBackspace = onBackspacePress
                            )
                        }

                        BottomKbRow(
                            leftLabel = if (isSymbols) "ABC" else "?123",
                            spaceLabel = if (activeStyle == UnicodeFontStyle.NORMAL) "English" else activeStyle.label,
                            rightLabel = ".",
                            isEmojiMode = false,
                            specialBg = specialBg,
                            keyBg = keyBg,
                            keyBorder = keyBorder,
                            keyLip = keyLip,
                            keyFg = keyFg,
                            subtleFg = subtleFg,
                            actionIcon = actionIcon,
                            onToggleSymbols = {
                                panelMode = if (isSymbols) KbPanelMode.QWERTY else KbPanelMode.SYMBOLS_1
                            },
                            onSpace = { onKeyPress(" ") },
                            onDot = { onKeyPress(".") },
                            onBackspace = onBackspacePress,
                            onSymbolQuick = { onKeyPress(",") },
                            onPrimaryAction = onPrimaryAction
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
    keyBorder: Color,
    keyLip: Color,
    keyFg: Color,
    subtleFg: Color,
    actionIcon: ImageVector,
    onToggleSymbols: () -> Unit,
    onSpace: () -> Unit,
    onDot: () -> Unit,
    onBackspace: () -> Unit,
    onSymbolQuick: () -> Unit,
    onPrimaryAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.5.dp)
    ) {
        FastActionKey(leftLabel, specialBg, keyBorder, keyFg, Modifier.weight(1.45f), onToggleSymbols)
        Box(
            modifier = Modifier
                .weight(0.95f)
                .height(38.dp)
                .background(keyLip, KeyShape)
                .padding(bottom = 2.dp)
                .clip(KeyShape)
                .background(keyBg)
                .border(0.75.dp, keyBorder, KeyShape)
                .clickable(onClick = onSymbolQuick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isEmojiMode) "✦" else ",",
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                color = if (isEmojiMode) RojPurple else keyFg,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .weight(3.8f)
                .height(38.dp)
                .background(keyLip, KeyShape)
                .padding(bottom = 2.dp)
                .clip(KeyShape)
                .background(keyBg)
                .border(0.75.dp, keyBorder, KeyShape)
                .clickable(onClick = onSpace)
                .testTag("global_kb_space"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = spaceLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                color = subtleFg,
                maxLines = 1
            )
        }
        if (isEmojiMode) {
            RepeatableBackspaceKey(
                bg = specialBg,
                lip = keyLip,
                border = keyBorder,
                fg = keyFg,
                modifier = Modifier
                    .weight(1.1f)
                    .height(38.dp),
                onBackspace = onBackspace
            )
        } else {
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .height(38.dp)
                    .background(keyLip, KeyShape)
                    .padding(bottom = 2.dp)
                    .clip(KeyShape)
                    .background(keyBg)
                    .border(0.75.dp, keyBorder, KeyShape)
                    .clickable(onClick = onDot),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = rightLabel,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = keyFg,
                    maxLines = 1
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1.5f)
                .height(38.dp)
                .clip(KeyShape)
                .background(ActionButtonBrush)
                .clickable(onClick = onPrimaryAction)
                .testTag("global_kb_action"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = actionIcon,
                contentDescription = "Action",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun NumericKeypadLayout(
    keyBg: Color,
    keyPressedBg: Color,
    keyLip: Color,
    keyBorder: Color,
    specialBg: Color,
    keyFg: Color,
    actionIcon: ImageVector,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onAction: () -> Unit
) {
    val rows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { d ->
                    TactileKey(
                        label = d,
                        bg = keyBg,
                        pressedBg = keyPressedBg,
                        lip = keyLip,
                        border = keyBorder,
                        fg = keyFg,
                        modifier = Modifier.weight(1f),
                        heightDp = 39,
                        fontSizeSp = 18f,
                        onPress = onDigit
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            TactileKey(".", keyBg, keyPressedBg, keyLip, keyBorder, keyFg, Modifier.weight(1f), heightDp = 39, fontSizeSp = 18f, onPress = onDigit)
            TactileKey("0", keyBg, keyPressedBg, keyLip, keyBorder, keyFg, Modifier.weight(1f), heightDp = 39, fontSizeSp = 18f, onPress = onDigit)
            RepeatableBackspaceKey(
                bg = specialBg,
                lip = keyLip,
                border = keyBorder,
                fg = keyFg,
                modifier = Modifier
                    .weight(1f)
                    .height(39.dp),
                onBackspace = onBackspace
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(39.dp)
                    .clip(KeyShape)
                    .background(ActionButtonBrush)
                    .clickable(onClick = onAction),
                contentAlignment = Alignment.Center
            ) {
                Icon(actionIcon, contentDescription = "Done", tint = Color.White, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun ToolbarChip(
    label: String,
    active: Boolean,
    bg: Color,
    borderColor: Color,
    fg: Color,
    leadingIcon: ImageVector? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = PillKeyShape,
        color = if (active) RojPurple else bg,
        border = if (active) null else BorderStroke(0.75.dp, borderColor),
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(28.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 9.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (active) Color.White else fg,
                    modifier = Modifier.size(13.dp)
                )
            }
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
private fun ToolbarIconChip(
    icon: ImageVector,
    contentDescription: String,
    bg: Color,
    borderColor: Color,
    fg: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = PillKeyShape,
        color = bg,
        border = BorderStroke(0.75.dp, borderColor),
        onClick = onClick,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(width = 32.dp, height = 28.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TactileKey(
    label: String,
    bg: Color,
    pressedBg: Color,
    lip: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    heightDp: Int = 46,
    fontSizeSp: Float = 18.5f,
    showPreviewPopup: Boolean = false,
    onPress: (String) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressedState = interaction.collectIsPressedAsState()
    val density = LocalDensity.current
    val halfLipPx = remember(density) { with(density) { 1.dp.toPx() } }
    val popupOffsetPx = remember(density, heightDp) { with(density) { (heightDp + 18).dp.roundToPx() } }

    Box(
        modifier = modifier
            .height(heightDp.dp)
            .drawWithCache {
                val r = 10.dp.toPx()
                val cr = CornerRadius(r, r)
                val lipPx = 2.dp.toPx()
                val faceSize = Size(size.width, (size.height - lipPx).coerceAtLeast(0f))
                onDrawBehind {
                    val isDown = pressedState.value
                    drawRoundRect(color = lip, cornerRadius = cr)
                    drawRoundRect(
                        color = if (isDown) pressedBg else bg,
                        topLeft = Offset(0f, if (isDown) lipPx else 0f),
                        size = faceSize,
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = border,
                        topLeft = Offset(0f, if (isDown) lipPx else 0f),
                        size = faceSize,
                        cornerRadius = cr,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx() * 0.65f)
                    )
                }
            }
            .clickable(interactionSource = interaction, indication = null) { onPress(label) },
        contentAlignment = Alignment.Center
    ) {
        if (showPreviewPopup && pressedState.value) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -popupOffsetPx),
                properties = PopupProperties(focusable = false, clippingEnabled = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RojPurple,
                    shadowElevation = 0.dp,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Box(
                        modifier = Modifier
                            .width(46.dp)
                            .height(50.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Text(
            text = label,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                translationY = if (pressedState.value) halfLipPx else -halfLipPx
            }
        )
    }
}

@Composable
private fun FastActionKey(
    label: String,
    bg: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(KeyShape)
            .background(bg)
            .border(0.75.dp, border, KeyShape)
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

@Composable
private fun RepeatableBackspaceKey(
    bg: Color,
    lip: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onBackspace: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val currentBackspace by rememberUpdatedState(onBackspace)
    val isPressedState = remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val halfLipPx = remember(density) { with(density) { 1.dp.toPx() } }
    val pressedTint = remember { RojPurple.copy(alpha = 0.25f) }

    Box(
        modifier = modifier
            .drawWithCache {
                val r = 10.dp.toPx()
                val cr = CornerRadius(r, r)
                val lipPx = 2.dp.toPx()
                val faceSize = Size(size.width, (size.height - lipPx).coerceAtLeast(0f))
                onDrawBehind {
                    val isDown = isPressedState.value
                    drawRoundRect(color = lip, cornerRadius = cr)
                    drawRoundRect(
                        color = if (isDown) pressedTint else bg,
                        topLeft = Offset(0f, if (isDown) lipPx else 0f),
                        size = faceSize,
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = border,
                        topLeft = Offset(0f, if (isDown) lipPx else 0f),
                        size = faceSize,
                        cornerRadius = cr,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx() * 0.65f)
                    )
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressedState.value = true
                    currentBackspace()
                    val repeatJob = scope.launch {
                        delay(360L)
                        while (isPressedState.value) {
                            currentBackspace()
                            delay(55L)
                        }
                    }
                    waitForUpOrCancellation()
                    isPressedState.value = false
                    repeatJob.cancel()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.Backspace,
            contentDescription = "Backspace",
            tint = fg,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    translationY = if (isPressedState.value) halfLipPx else -halfLipPx
                }
        )
    }
}
