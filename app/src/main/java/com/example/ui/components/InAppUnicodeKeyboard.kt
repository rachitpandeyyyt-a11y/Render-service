package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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

enum class UnicodeFontStyle(val label: String, val preview: String) {
    NORMAL("Normal", "Abc"),
    BOLD("Bold", "𝐀𝐛𝐜"),
    ITALIC("Italic", "𝐴𝑏𝑐"),
    BOLD_ITALIC("Bold Italic", "𝑨𝒃𝒄"),
    SCRIPT("Script", "𝒜𝒷𝒸"),
    FRAKTUR("Gothic", "𝔄𝔟𝔠"),
    MONOSPACE("Mono", "𝙰𝚋𝚌"),
    CIRCLED("Circled", "Ⓐⓑⓒ"),
    WIDE("Wide", "Ａｂｃ"),
    SMALL_CAPS("Small", "ᴀʙᴄ"),
    STRIKE("Strike", "A̶b̶c̶")
}

object UnicodeTextTransformer {
    private val smallCapsMap = mapOf(
        'a' to "ᴀ", 'b' to "ʙ", 'c' to "ᴄ", 'd' to "ᴅ", 'e' to "ᴇ", 'f' to "ғ",
        'g' to "ɢ", 'h' to "ʜ", 'i' to "ɪ", 'j' to "ᴊ", 'k' to "ᴋ", 'l' to "ʟ",
        'm' to "ᴍ", 'n' to "ɴ", 'o' to "ᴏ", 'p' to "ᴘ", 'q' to "ǫ", 'r' to "ʀ",
        's' to "s", 't' to "ᴛ", 'u' to "ᴜ", 'v' to "ᴠ", 'w' to "ᴡ", 'x' to "x",
        'y' to "ʏ", 'z' to "ᴢ"
    )

    private val italicExceptions = mapOf('h' to 0x210E)
    private val scriptUpperExceptions = mapOf(
        'B' to 0x212C, 'E' to 0x2130, 'F' to 0x2131, 'H' to 0x210B,
        'I' to 0x2110, 'L' to 0x2112, 'M' to 0x2133, 'R' to 0x211B
    )
    private val scriptLowerExceptions = mapOf('e' to 0x212F, 'g' to 0x210A, 'o' to 0x2134)
    private val frakturExceptions = mapOf(
        'C' to 0x212D, 'H' to 0x210C, 'I' to 0x2111, 'R' to 0x211C, 'Z' to 0x2128
    )

    fun transformChar(ch: Char, style: UnicodeFontStyle): String = when (style) {
        UnicodeFontStyle.NORMAL -> ch.toString()
        UnicodeFontStyle.BOLD -> mapMathBlock(ch, 0x1D400, 0x1D41A, 0x1D7CE)
        UnicodeFontStyle.ITALIC -> {
            italicExceptions[ch]?.let { String(Character.toChars(it)) }
                ?: mapMathBlock(ch, 0x1D434, 0x1D44E, null)
        }
        UnicodeFontStyle.BOLD_ITALIC -> mapMathBlock(ch, 0x1D468, 0x1D482, null)
        UnicodeFontStyle.SCRIPT -> when (ch) {
            in 'A'..'Z' -> {
                val cp = scriptUpperExceptions[ch] ?: (0x1D49C + (ch - 'A'))
                String(Character.toChars(cp))
            }
            in 'a'..'z' -> {
                val cp = scriptLowerExceptions[ch] ?: (0x1D4B6 + (ch - 'a'))
                String(Character.toChars(cp))
            }
            else -> ch.toString()
        }
        UnicodeFontStyle.FRAKTUR -> when (ch) {
            in 'A'..'Z' -> {
                val cp = frakturExceptions[ch] ?: (0x1D504 + (ch - 'A'))
                String(Character.toChars(cp))
            }
            in 'a'..'z' -> String(Character.toChars(0x1D51E + (ch - 'a')))
            else -> ch.toString()
        }
        UnicodeFontStyle.MONOSPACE -> mapMathBlock(ch, 0x1D670, 0x1D68A, 0x1D7F6)
        UnicodeFontStyle.CIRCLED -> when (ch) {
            in 'A'..'Z' -> String(Character.toChars(0x24B6 + (ch - 'A')))
            in 'a'..'z' -> String(Character.toChars(0x24D0 + (ch - 'a')))
            in '1'..'9' -> String(Character.toChars(0x2460 + (ch - '1')))
            '0' -> "⓪"
            else -> ch.toString()
        }
        UnicodeFontStyle.WIDE -> when (ch) {
            in '!'..'~' -> String(Character.toChars(0xFEE0 + ch.code))
            ' ' -> "\u3000"
            else -> ch.toString()
        }
        UnicodeFontStyle.SMALL_CAPS -> smallCapsMap[ch.lowercaseChar()] ?: ch.toString()
        UnicodeFontStyle.STRIKE -> if (ch == '\n' || ch == ' ') ch.toString() else "$ch\u0336"
    }

    fun transformString(text: String, style: UnicodeFontStyle): String =
        buildString { text.forEach { append(transformChar(it, style)) } }

    private fun mapMathBlock(ch: Char, upperStart: Int, lowerStart: Int, digitStart: Int?): String = when {
        ch in 'A'..'Z' -> String(Character.toChars(upperStart + (ch - 'A')))
        ch in 'a'..'z' -> String(Character.toChars(lowerStart + (ch - 'a')))
        digitStart != null && ch in '0'..'9' -> String(Character.toChars(digitStart + (ch - '0')))
        else -> ch.toString()
    }
}

private val EmojiCategories: List<Pair<String, List<String>>> = listOf(
    "🔥 Popular" to listOf(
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

private val QwertyRow1 = listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p")
private val QwertyRow2 = listOf("a", "s", "d", "f", "g", "h", "j", "k", "l")
private val QwertyRow3 = listOf("z", "x", "c", "v", "b", "n", "m")
private val NumRow1 = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
private val NumRow2 = listOf("@", "#", "₹", "$", "_", "&", "-", "+", "(", ")")
private val NumRow3 = listOf("*", "\"", "'", ":", ";", "!", "?", "~", "•")
private val Sym2Row1 = listOf("€", "£", "¥", "÷", "×", "√", "π", "^", "°", "=")
private val Sym2Row2 = listOf("{", "}", "[", "]", "<", ">", "\\", "|", "%", "✓")
private val Sym2Row3 = listOf("©", "®", "™", "★", "☆", "♡", "♪", "—", "…")
private val KeyShape10 = RoundedCornerShape(10.dp)

/**
 * Custom self-contained in-app Unicode + Emoji Keyboard.
 * Never opens the Android system IME; emits ready-to-copy Unicode glyphs & emojis directly.
 */
@Composable
fun InAppUnicodeKeyboard(
    selectedStyle: UnicodeFontStyle,
    onSelectStyle: (UnicodeFontStyle) -> Unit,
    onInsert: (String) -> Unit,
    onBackspace: () -> Unit,
    onNewLine: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    var showEmojiPanel by remember { mutableStateOf(false) }
    var isShifted by remember { mutableStateOf(false) }
    var showNumbers by remember { mutableStateOf(false) }
    var showSymbolsPage2 by remember { mutableStateOf(false) }
    var emojiCatIndex by remember { mutableIntStateOf(0) }

    val panelBg = if (isDark) Color(0xFF100E1C) else Color(0xFFECEAF5)
    val keyBg = if (isDark) Color(0xFF26223C) else Color.White
    val keyBorder = if (isDark) Color(0xFF39325A) else Color(0xFFDAD5EB)
    val specialKeyBg = if (isDark) Color(0xFF1E1A31) else Color(0xFFD7D1EA)
    val keyFg = if (isDark) Color(0xFFF8F7FF) else Color(0xFF17132E)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("in_app_unicode_keyboard"),
        shape = RoundedCornerShape(22.dp),
        color = panelBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Mode Strip: Unicode Font Styles OR Emoji Categories
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (showEmojiPanel) RojPurple else specialKeyBg,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showEmojiPanel = !showEmojiPanel
                    },
                    modifier = Modifier.testTag("unicode_kb_emoji_toggle")
                ) {
                    Text(
                        text = if (showEmojiPanel) "ABC" else "😀 Emoji",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (showEmojiPanel) Color.White else keyFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }

                if (!showEmojiPanel) {
                    UnicodeFontStyle.entries.forEach { style ->
                        val active = style == selectedStyle
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) RojPurple else keyBg,
                            border = BorderStroke(
                                1.dp,
                                if (active) RojPurple else MaterialTheme.colorScheme.outlineVariant
                            ),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStyle(style)
                            }
                        ) {
                            Text(
                                text = style.preview,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (active) Color.White else keyFg,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                } else {
                    EmojiCategories.forEachIndexed { idx, (label, _) ->
                        val active = idx == emojiCatIndex
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) RojPurple else keyBg,
                            onClick = { emojiCatIndex = idx }
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) Color.White else keyFg,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (showEmojiPanel) {
                val items = EmojiCategories.getOrElse(emojiCatIndex) { EmojiCategories.first() }.second
                LazyVerticalGrid(
                    columns = GridCells.Fixed(8),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp),
                    contentPadding = PaddingValues(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(items, key = { it }, contentType = { "unicode_emoji" }) { glyph ->
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(keyBg.copy(alpha = 0.72f))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onInsert(glyph)
                                }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = glyph, fontSize = 20.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            } else {
                val (row1, row2, row3) = remember(showNumbers, showSymbolsPage2, isShifted, selectedStyle) {
                    val r1 = when {
                        showNumbers && showSymbolsPage2 -> Sym2Row1
                        showNumbers -> NumRow1
                        else -> QwertyRow1
                    }
                    val r2 = when {
                        showNumbers && showSymbolsPage2 -> Sym2Row2
                        showNumbers -> NumRow2
                        else -> QwertyRow2
                    }
                    val r3 = when {
                        showNumbers && showSymbolsPage2 -> Sym2Row3
                        showNumbers -> NumRow3
                        else -> QwertyRow3
                    }
                    fun mapRow(list: List<String>): List<String> = list.map { raw ->
                        val ch = if (!showNumbers && isShifted) raw.uppercase() else raw
                        if (showNumbers) ch else UnicodeTextTransformer.transformChar(ch[0], selectedStyle)
                    }
                    Triple(mapRow(r1), mapRow(r2), mapRow(r3))
                }
                val pressKey = remember(onInsert, haptics) {
                    { ch: String ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onInsert(ch)
                        if (isShifted && !showNumbers) isShifted = false
                    }
                }

                // Row 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row1.forEach { output ->
                        KbKey(
                            label = output,
                            bg = keyBg,
                            border = keyBorder,
                            fg = keyFg,
                            modifier = Modifier.weight(1f),
                            onClick = { pressKey(output) }
                        )
                    }
                }

                // Row 2
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (showNumbers) 0.dp else 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    row2.forEach { output ->
                        KbKey(
                            label = output,
                            bg = keyBg,
                            border = keyBorder,
                            fg = keyFg,
                            modifier = Modifier.weight(1f),
                            onClick = { pressKey(output) }
                        )
                    }
                }

                // Row 3: Shift + Keys + Repeatable Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (showNumbers) {
                        KbActionKey(
                            label = if (showSymbolsPage2) "2/2" else "1/2",
                            bg = specialKeyBg,
                            border = keyBorder,
                            fg = keyFg,
                            modifier = Modifier.weight(1.4f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showSymbolsPage2 = !showSymbolsPage2
                            }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isShifted) softTint(RojPurple, RojPurpleSoft) else specialKeyBg,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isShifted = !isShifted
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.KeyboardCapslock,
                                    contentDescription = "Shift",
                                    tint = if (isShifted) RojPurple else keyFg,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    row3.forEach { output ->
                        KbKey(
                            label = output,
                            bg = keyBg,
                            border = keyBorder,
                            fg = keyFg,
                            modifier = Modifier.weight(1f),
                            onClick = { pressKey(output) }
                        )
                    }
                    val backScope = rememberCoroutineScope()
                    val backHandler by rememberUpdatedState(onBackspace)
                    var backPressed by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (backPressed) RojPurple.copy(alpha = 0.25f) else specialKeyBg)
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    backPressed = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    backHandler()
                                    val job = backScope.launch {
                                        delay(360L)
                                        while (backPressed) {
                                            backHandler()
                                            delay(55L)
                                        }
                                    }
                                    waitForUpOrCancellation()
                                    backPressed = false
                                    job.cancel()
                                }
                            }
                            .testTag("unicode_kb_backspace"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Backspace,
                            contentDescription = "Backspace",
                            tint = keyFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Bottom Row (always visible): ?123 | ✦ | Space | . | Enter / Backspace
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                KbActionKey(
                    label = if (showNumbers) "ABC" else "?123",
                    bg = specialKeyBg,
                    border = keyBorder,
                    fg = keyFg,
                    modifier = Modifier.weight(1.4f),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showEmojiPanel = false
                        showNumbers = !showNumbers
                        if (!showNumbers) showSymbolsPage2 = false
                    }
                )
                KbKey(
                    label = "✦",
                    bg = keyBg,
                    border = keyBorder,
                    fg = RojPurple,
                    modifier = Modifier.weight(0.9f),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onInsert("✦")
                    }
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = keyBg,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onInsert(" ")
                    },
                    modifier = Modifier
                        .weight(3.8f)
                        .height(48.dp)
                        .testTag("unicode_kb_space")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "${selectedStyle.label} • Space",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (showEmojiPanel) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = specialKeyBg,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBackspace()
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(AppIcons.Backspace, contentDescription = "Backspace", tint = keyFg, modifier = Modifier.size(19.dp))
                        }
                    }
                } else {
                    KbKey(
                        label = ".",
                        bg = keyBg,
                        border = keyBorder,
                        fg = keyFg,
                        modifier = Modifier.weight(0.9f),
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onInsert(".")
                        }
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RojPurple,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNewLine()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.KeyboardReturn,
                            contentDescription = "New Line",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KbKey(
    label: String,
    bg: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(KeyShape10)
            .background(bg)
            .border(0.75.dp, border, KeyShape10)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun KbActionKey(
    label: String,
    bg: Color,
    border: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(KeyShape10)
            .background(bg)
            .border(0.75.dp, border, KeyShape10)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Helper to delete the last Unicode code point or grapheme cleanly (handles surrogate pairs,
 * combining strikethroughs, and emoji sequences without leaving broken ? glyphs).
 */
fun dropLastUnicodeCluster(text: String): String {
    if (text.isEmpty()) return text
    var end = text.length
    // Remove combining marks attached to the last base char (e.g. strikethrough U+0336)
    while (end > 0 && text[end - 1].code in 0x0300..0x036F) {
        end--
    }
    if (end <= 0) return ""
    // Handle variation selector U+FE0F
    if (text[end - 1] == '\uFE0F' && end > 1) {
        end--
    }
    val lastCodePoint = Character.codePointBefore(text, end)
    end -= Character.charCount(lastCodePoint)
    return text.substring(0, end.coerceAtLeast(0))
}
