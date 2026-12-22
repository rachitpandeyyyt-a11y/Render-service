package com.example.ui.screens

import android.util.Base64
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ToolCategoryId
import com.example.ui.components.FileShareHelper
import com.example.ui.components.InAppUnicodeKeyboard
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.components.UnicodeFontStyle
import com.example.ui.components.UnicodeTextTransformer
import com.example.ui.components.dropLastUnicodeCluster
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.ceil

@Composable
fun TextStudioScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    val tabs = listOf("Unicode KB", "Bio Maker", "Case & Stats", "List & Diff", "Morse & Code")
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .then(if (selectedTab != 0) Modifier.imePadding() else Modifier)
    ) {
        ToolSuiteTopBar(
            title = ToolCategoryId.CREATOR.title,
            subtitle = "5 Offline Tools • Custom Keyboard",
            accentColor = CatPurpleFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = Color.Transparent,
            divider = {}
        ) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = {
                        selectedTab = idx
                        // Always dismiss system IME when switching to the in-app Unicode keyboard
                        if (idx == 0) {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                        }
                    },
                    text = {
                        Text(
                            text = label,
                            maxLines = 1,
                            fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when (selectedTab) {
            0 -> UnicodeKeyboardTab()
            1 -> StylishBioTab()
            2 -> CaseAndStatsTab()
            3 -> ListAndDiffTab()
            4 -> MorseAndCodeTab()
        }
    }
}

/**
 * Uses a custom non-IME composer box so tapping it NEVER opens the Android system keyboard.
 * Everywhere else in the app keeps the normal system keyboard like WhatsApp.
 */
@Composable
private fun UnicodeKeyboardTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    var text by remember { mutableStateOf("𝐇𝐞𝐥𝐥𝐨 𝐑𝐨𝐣𝐊𝐢𝐭 ✨") }
    var selectedStyle by remember { mutableStateOf(UnicodeFontStyle.BOLD) }
    var copied by remember { mutableStateOf(false) }

    val blinkTransition = rememberInfiniteTransition(label = "caret")
    val caretAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "caret_alpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Custom composer (no system IME ever attaches to this!)
        RojCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            cornerRadius = 22.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                    }
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(RojPurple, RojPurpleSoft)
                    ) {
                        Text(
                            text = "IN-APP KEYBOARD ONLY • ${selectedStyle.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = RojPurple,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "${text.codePointCount(0, text.length)} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, RojPurple.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                        .testTag("unicode_composer_box")
                ) {
                    if (text.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(22.dp)
                                    .alpha(caretAlpha)
                                    .background(RojPurple)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Tap keys below to type stylish Unicode & emojis...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    } else {
                        Text(
                            text = text + if (caretAlpha > 0.45f) "▏" else " ",
                            style = MaterialTheme.typography.titleLarge.copy(lineHeight = 28.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            text = ""
                            copied = false
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Clear")
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text.orEmpty()
                            if (pasted.isNotEmpty()) {
                                text += UnicodeTextTransformer.transformString(pasted, selectedStyle)
                                copied = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text("Paste")
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = RojPurple,
                        onClick = {
                            if (text.isNotEmpty()) {
                                clipboard.setText(AnnotatedString(text))
                                copied = true
                            }
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .height(48.dp)
                            .testTag("unicode_copy_button")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                contentDescription = "Copy Unicode text",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            if (text.isNotEmpty()) FileShareHelper.shareText(context, text, "Share Unicode text")
                        }
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share text", tint = RojPurple)
                    }
                }
            }
        }

        InAppUnicodeKeyboard(
            selectedStyle = selectedStyle,
            onSelectStyle = { style ->
                selectedStyle = style
                copied = false
            },
            onInsert = { token ->
                text += token
                copied = false
            },
            onBackspace = {
                text = dropLastUnicodeCluster(text)
                copied = false
            },
            onNewLine = {
                text += "\n"
                copied = false
            },
            modifier = Modifier.padding(bottom = 8.dp)
        )
    }
}

@Composable
private fun StylishBioTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var name by remember { mutableStateOf("RojKit Creator") }
    var tagline by remember { mutableStateOf("Dream • Build • Inspire") }
    var copiedIdx by remember { mutableIntStateOf(-1) }

    val templates = remember(name, tagline) {
        val n = name.ifBlank { "Your Name" }
        val t = tagline.ifBlank { "Creator" }
        listOf(
            "Royal Frame" to "꧁༒☬ ${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.BOLD)} ☬༒꧂\n✦ ${UnicodeTextTransformer.transformString(t, UnicodeFontStyle.SMALL_CAPS)} ✦",
            "Minimal Luxury" to "『 ${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.SCRIPT)} 』\n— $t ✨",
            "Sparkle Bio" to "★·.·´¯`·.·★ ${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.BOLD_ITALIC)} ★·.·´¯`·.·★\n💫 $t 💫",
            "Bubble Vibe" to "${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.CIRCLED)}\n✿ $t ✿",
            "Wide Aesthetic" to "${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.WIDE)}\n「 $t 」",
            "Mono Tech" to "// ${UnicodeTextTransformer.transformString(n, UnicodeFontStyle.MONOSPACE)}\n> $t 🚀"
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { if (it.length <= 40) name = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = tagline,
                        onValueChange = { if (it.length <= 80) tagline = it },
                        label = { Text("Bio / Tagline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        items(templates.size) { idx ->
            val (label, value) = templates[idx]
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = RojPurple, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(value))
                        copiedIdx = idx
                    }) {
                        Icon(
                            if (copiedIdx == idx) Icons.Rounded.Check else AppIcons.ContentCopy,
                            contentDescription = "Copy bio",
                            tint = if (copiedIdx == idx) Color(0xFF22C55E) else RojPurple
                        )
                    }
                    IconButton(onClick = { FileShareHelper.shareText(context, value, "Share Bio") }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share bio", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CaseAndStatsTab() {
    val clipboard = LocalClipboardManager.current
    var input by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }

    val words = remember(input) {
        input.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.size
    }
    val chars = input.length
    val charsNoSpace = input.count { !it.isWhitespace() }
    val sentences = remember(input) {
        input.split(Regex("[.!?]+")).count { it.trim().isNotEmpty() }
    }
    val lines = if (input.isEmpty()) 0 else input.lines().size
    val readMin = if (words == 0) 0 else ceil(words / 200.0).toInt()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it; copied = false },
            label = { Text("Enter or paste text") },
            minLines = 5,
            maxLines = 9,
            modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStatPill("Words", "$words", Modifier.weight(1f))
            MiniStatPill("Chars", "$chars", Modifier.weight(1f))
            MiniStatPill("No Space", "$charsNoSpace", Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStatPill("Lines", "$lines", Modifier.weight(1f))
            MiniStatPill("Sentences", "$sentences", Modifier.weight(1f))
            MiniStatPill("Read Time", "${readMin}m", Modifier.weight(1f))
        }

        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Quick Transforms", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                val actions = listOf<Pair<String, () -> Unit>>(
                    "UPPER" to { input = input.uppercase() },
                    "lower" to { input = input.lowercase() },
                    "Title Case" to {
                        input = input.lowercase().split(" ").joinToString(" ") { w ->
                            w.replaceFirstChar { it.uppercase() }
                        }
                    },
                    "camelCase" to {
                        val parts = input.trim().split(Regex("[\\s_-]+")).filter { it.isNotEmpty() }
                        input = parts.mapIndexed { i, p ->
                            if (i == 0) p.lowercase() else p.lowercase().replaceFirstChar { it.uppercase() }
                        }.joinToString("")
                    },
                    "Reverse" to { input = input.reversed() },
                    "Clean Spaces" to { input = input.trim().replace(Regex("[ \t]+"), " ") }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    actions.forEach { (label, fn) ->
                        FilterChip(
                            selected = false,
                            onClick = { fn(); copied = false },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = softTint(CatPurpleFg, CatPurpleBg),
                                labelColor = CatPurpleFg
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { input = ""; copied = false }, modifier = Modifier.weight(1f)) {
                        Text("Clear")
                    }
                    OutlinedButton(
                        onClick = {
                            if (input.isNotEmpty()) {
                                clipboard.setText(AnnotatedString(input))
                                copied = true
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (copied) "Copied ✓" else "Copy Result")
                    }
                }
            }
        }
    }
}

@Composable
private fun ListAndDiffTab() {
    val clipboard = LocalClipboardManager.current
    var diffMode by remember { mutableStateOf(false) }
    var textA by remember { mutableStateOf("banana\napple\nbanana\ncherry\n\napple") }
    var textB by remember { mutableStateOf("apple\norange\ncherry") }

    val diffSummary = remember(textA, textB) {
        val setA = textA.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val setB = textB.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        Triple(
            setA.intersect(setB).toList(),
            setA.subtract(setB).toList(),
            setB.subtract(setA).toList()
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !diffMode,
                onClick = { diffMode = false },
                label = { Text("List Cleaner") }
            )
            FilterChip(
                selected = diffMode,
                onClick = { diffMode = true },
                label = { Text("Compare Lists") }
            )
        }

        OutlinedTextField(
            value = textA,
            onValueChange = { textA = it },
            label = { Text(if (diffMode) "List A (one item per line)" else "Your list (one item per line)") },
            minLines = 5,
            maxLines = 9,
            modifier = Modifier.fillMaxWidth()
        )

        if (!diffMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        textA = textA.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
                    },
                    label = { Text("Remove Dupes") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        textA = textA.lines().map { it.trim() }.filter { it.isNotEmpty() }.sorted().joinToString("\n")
                    },
                    label = { Text("Sort A-Z") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        textA = textA.lines().map { it.trim() }.filter { it.isNotEmpty() }.sortedDescending().joinToString("\n")
                    },
                    label = { Text("Sort Z-A") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        textA = textA.lines().filter { it.isNotBlank() }.joinToString("\n")
                    },
                    label = { Text("Drop Blanks") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        textA = textA.lines().filter { it.isNotBlank() }.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
                    },
                    label = { Text("Number Lines") }
                )
            }
            OutlinedButton(
                onClick = { clipboard.setText(AnnotatedString(textA)) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Cleaned List")
            }
        } else {
            OutlinedTextField(
                value = textB,
                onValueChange = { textB = it },
                label = { Text("List B (one item per line)") },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Common (${diffSummary.first.size}): ${diffSummary.first.joinToString(", ").ifBlank { "None" }}", color = Color(0xFF16A34A), style = MaterialTheme.typography.bodySmall)
                    Text("Only in A (${diffSummary.second.size}): ${diffSummary.second.joinToString(", ").ifBlank { "None" }}", color = Color(0xFFD97706), style = MaterialTheme.typography.bodySmall)
                    Text("Only in B (${diffSummary.third.size}): ${diffSummary.third.joinToString(", ").ifBlank { "None" }}", color = RojPurple, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private val MorseMap = mapOf(
    'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".",
    'F' to "..-.", 'G' to "--.", 'H' to "....", 'I' to "..", 'J' to ".---",
    'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'O' to "---",
    'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'S' to "...", 'T' to "-",
    'U' to "..-", 'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--",
    'Z' to "--..", '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--",
    '4' to "....-", '5' to ".....", '6' to "-....", '7' to "--...", '8' to "---..",
    '9' to "----.", ' ' to "/"
)
private val ReverseMorseMap = MorseMap.entries.associate { (k, v) -> v to k }

@Composable
private fun MorseAndCodeTab() {
    val clipboard = LocalClipboardManager.current
    val modes = listOf("Morse", "Binary", "Base64", "URL")
    var mode by remember { mutableIntStateOf(0) }
    var decodeMode by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("HELLO") }

    val output = remember(input, mode, decodeMode) {
        if (input.isEmpty()) "" else runCatching {
            when (mode) {
                0 -> if (!decodeMode) {
                    input.uppercase().mapNotNull { MorseMap[it] }.joinToString(" ")
                } else {
                    input.trim().split(Regex("\\s+")).mapNotNull { ReverseMorseMap[it] }.joinToString("")
                }
                1 -> if (!decodeMode) {
                    input.toByteArray(Charsets.UTF_8).joinToString(" ") { b ->
                        (b.toInt() and 0xFF).toString(2).padStart(8, '0')
                    }
                } else {
                    val bytes = input.trim().split(Regex("\\s+")).map { it.toInt(2).toByte() }.toByteArray()
                    String(bytes, Charsets.UTF_8)
                }
                2 -> if (!decodeMode) {
                    Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                } else {
                    String(Base64.decode(input.trim(), Base64.DEFAULT), Charsets.UTF_8)
                }
                else -> if (!decodeMode) {
                    URLEncoder.encode(input, "UTF-8")
                } else {
                    URLDecoder.decode(input, "UTF-8")
                }
            }
        }.getOrElse { "Invalid input for ${modes[mode]} decode" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            modes.forEachIndexed { idx, label ->
                FilterChip(
                    selected = mode == idx,
                    onClick = { mode = idx },
                    label = { Text(label) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !decodeMode,
                onClick = { decodeMode = false },
                label = { Text("Encode") }
            )
            FilterChip(
                selected = decodeMode,
                onClick = { decodeMode = true },
                label = { Text("Decode") }
            )
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            label = { Text(if (decodeMode) "${modes[mode]} input" else "Plain text") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth()
        )
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Result", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = RojPurple)
                    Row {
                        IconButton(onClick = {
                            input = output
                            decodeMode = !decodeMode
                        }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Swap direction", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(output)) }) {
                            Icon(AppIcons.ContentCopy, contentDescription = "Copy result", tint = RojPurple)
                        }
                    }
                }
                Text(
                    text = output.ifBlank { "Type above to convert offline" },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun MiniStatPill(label: String, value: String, modifier: Modifier = Modifier) {
    RojCard(modifier = modifier, cornerRadius = 16.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = RojPurple)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
