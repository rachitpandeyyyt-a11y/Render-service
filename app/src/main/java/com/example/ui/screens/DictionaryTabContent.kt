package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.DictionaryEntry
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.ui.theme.AppIcons
import java.util.Locale

private val QuickExploreWords = listOf(
    "Eloquent",
    "Serendipity",
    "Resilient",
    "Focus",
    "Ephemeral",
    "Candid"
)

@Composable
private fun posColors(pos: String): Pair<Color, Color> {
    return when (pos.lowercase()) {
        "noun" -> softTint(CatSkyFg, CatSkyBg) to CatSkyFg
        "verb" -> softTint(CatGreenFg, CatGreenBg) to CatGreenFg
        "adjective" -> softTint(CatPurpleFg, CatPurpleBg) to CatPurpleFg
        "adverb" -> softTint(CatOrangeFg, CatOrangeBg) to CatOrangeFg
        "interjection", "pronoun", "preposition" -> softTint(CatRedFg, CatRedBg) to CatRedFg
        else -> softTint(CatSkyFg, CatSkyBg) to CatSkyFg
    }
}

@OptIn(ExperimentalLayoutApi::class)
fun LazyListScope.dictionaryTabItems(
    wordQuery: String,
    lookingUp: Boolean,
    dictEntry: DictionaryEntry?,
    dictError: String?,
    recentWords: List<String>,
    copiedWord: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSearch: (String) -> Unit,
    onPronounce: (DictionaryEntry) -> Unit,
    onCopyWord: (DictionaryEntry) -> Unit,
    onTranslateWord: (String) -> Unit
) {
    item(key = "dict_search_card") {
        RojCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(CatSkyFg, RojPurple))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            AppIcons.MenuBook,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            "Smart Dictionary",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Meanings, phonetics, examples & synonyms",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = wordQuery,
                    onValueChange = onQueryChange,
                    label = { Text("Search any English word") },
                    placeholder = { Text("e.g. eloquent, resilient, idea") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = CatSkyFg)
                    },
                    trailingIcon = {
                        if (wordQuery.isNotEmpty()) {
                            IconButton(onClick = onClear, modifier = Modifier.testTag("dict_clear_button")) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { if (wordQuery.isNotBlank()) onSearch(wordQuery) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CatSkyFg,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dict_search_input")
                )

                GradientPillButton(
                    text = if (lookingUp) "Searching..." else "Search Meaning",
                    leadingIcon = Icons.Rounded.Search,
                    enabled = wordQuery.isNotBlank() && !lookingUp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dict_search_button"),
                    onClick = { onSearch(wordQuery) }
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Quick explore",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(QuickExploreWords, key = { it }) { sample ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = softTint(CatSkyFg, CatSkyBg.copy(alpha = 0.7f)),
                                border = BorderStroke(1.dp, CatSkyFg.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable { onSearch(sample) }
                            ) {
                                Text(
                                    sample,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = CatSkyFg,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = recentWords.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                AppIcons.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "Recent",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(recentWords, key = { "recent_$it" }) { w ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(50))
                                        .clickable { onSearch(w) }
                                ) {
                                    Text(
                                        w,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (lookingUp) {
        item(key = "dict_loading") {
            RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = CatSkyFg, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Looking up definition...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    dictError?.let { err ->
        item(key = "dict_error") {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = softTint(CatRedFg, CatRedBg),
                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = CatRedFg,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }

    if (!lookingUp && dictError == null && dictEntry == null) {
        item(key = "dict_empty") {
            EmptyDictionaryState()
        }
    }

    dictEntry?.let { entry ->
        item(key = "dict_result_${entry.word}") {
            AnimatedContent(
                targetState = entry,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "dict_entry_transition"
            ) { current ->
                DictionaryResultCard(
                    entry = current,
                    copiedWord = copiedWord,
                    onPronounce = { onPronounce(current) },
                    onCopyWord = { onCopyWord(current) },
                    onTranslateWord = { onTranslateWord(current.word) },
                    onLookupRelated = onSearch
                )
            }
        }
    }
}

@Composable
private fun EmptyDictionaryState() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(softTint(CatSkyFg, CatSkyBg)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    AppIcons.AutoStories,
                    contentDescription = null,
                    tint = CatSkyFg,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                "Discover any word",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Type a word above or tap a quick explore chip to see pronunciation, examples, synonyms & antonyms.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DictionaryResultCard(
    entry: DictionaryEntry,
    copiedWord: Boolean,
    onPronounce: () -> Unit,
    onCopyWord: () -> Unit,
    onTranslateWord: () -> Unit,
    onLookupRelated: (String) -> Unit
) {
    val grouped = remember(entry.definitions) {
        entry.definitions.groupBy { it.partOfSpeech.ifBlank { "meaning" } }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Editorial Word Hero Banner
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, CatSkyFg.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                softTint(CatSkyFg, CatSkyBg.copy(alpha = 0.85f)),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            entry.word,
                            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (entry.phonetic.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                border = BorderStroke(1.dp, CatSkyFg.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    entry.phonetic,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                                    color = CatSkyFg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = onCopyWord,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                                .testTag("dict_copy_button")
                        ) {
                            Icon(
                                if (copiedWord) Icons.Rounded.Check else AppIcons.ContentCopy,
                                contentDescription = "Copy word and meaning",
                                tint = if (copiedWord) CatGreenFg else CatSkyFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onPronounce,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(CatSkyFg)
                                .testTag("dict_pronounce_button")
                        ) {
                            Icon(
                                AppIcons.VolumeUp,
                                contentDescription = "Pronounce word",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Quick action: jump straight to Hindi translation
                Surface(
                    shape = RoundedCornerShape(50),
                    color = RojPurple.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, RojPurple.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { onTranslateWord() }
                        .testTag("dict_translate_shortcut")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            AppIcons.Translate,
                            contentDescription = null,
                            tint = RojPurple,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Translate to Hindi",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = RojPurple
                        )
                    }
                }

                entry.origin?.let { origin ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "WORD ORIGIN",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                origin,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Grouped Meanings by Part of Speech
        grouped.forEach { (pos, defs) ->
            val (bg, fg) = posColors(pos)
            RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(shape = RoundedCornerShape(50), color = bg) {
                            Text(
                                pos.replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = fg,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            "${defs.size} ${if (defs.size == 1) "meaning" else "meanings"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    defs.forEachIndexed { idx, def ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    String.format(Locale.US, "%02d", idx + 1),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = fg
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    def.definition,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                def.example?.let { ex ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(IntrinsicSize.Min)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .fillMaxHeight()
                                                .background(fg)
                                        )
                                        Text(
                                            "\"$ex\"",
                                            style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Synonyms & Antonyms Interactive Chips
        AnimatedVisibility(visible = entry.synonyms.isNotEmpty() || entry.antonyms.isNotEmpty()) {
            RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (entry.synonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Synonyms (tap to explore)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = CatGreenFg
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                entry.synonyms.forEach { syn ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = softTint(CatGreenFg, CatGreenBg),
                                        border = BorderStroke(1.dp, CatGreenFg.copy(alpha = 0.2f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable { onLookupRelated(syn) }
                                    ) {
                                        Text(
                                            syn,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = CatGreenFg,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (entry.antonyms.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Antonyms (tap to explore)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = CatRedFg
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                entry.antonyms.forEach { ant ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = softTint(CatRedFg, CatRedBg),
                                        border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.2f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(50))
                                            .clickable { onLookupRelated(ant) }
                                    ) {
                                        Text(
                                            ant,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = CatRedFg,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
