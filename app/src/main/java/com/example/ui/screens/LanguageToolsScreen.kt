package com.example.ui.screens

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ApiResult
import com.example.data.DictionaryEntry
import com.example.data.LanguageOption
import com.example.data.TranslationResult
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg
import com.example.ui.theme.RojPurple
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguageToolsScreen(
    initialTab: Int,
    languages: List<LanguageOption>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTranslate: suspend (String, String, String) -> ApiResult<TranslationResult>,
    onLookupWord: suspend (String) -> ApiResult<DictionaryEntry>
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    // Live Translator State
    var sourceText by remember { mutableStateOf("") }
    var sourceLang by remember { mutableStateOf(languages.firstOrNull { it.code == "en" } ?: languages.first()) }
    var targetLang by remember { mutableStateOf(languages.firstOrNull { it.code == "hi" } ?: languages.last()) }
    var translating by remember { mutableStateOf(false) }
    var translationResult by remember { mutableStateOf<TranslationResult?>(null) }
    var translationError by remember { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

    // Live Dictionary State
    var wordQuery by remember { mutableStateOf("") }
    var lookingUp by remember { mutableStateOf(false) }
    var dictEntry by remember { mutableStateOf<DictionaryEntry?>(null) }
    var dictError by remember { mutableStateOf<String?>(null) }

    // Offline TextToSpeech
    var ttsText by remember { mutableStateOf("") }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var speechPitch by remember { mutableFloatStateOf(1.0f) }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.US
                ttsReady = true
            }
        }
        instance
    }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
            mediaPlayer?.release()
        }
    }

    fun speakOut(text: String, localeCode: String = "en") {
        if (!ttsReady || text.isBlank()) return
        val locale = when (localeCode) {
            "hi" -> Locale("hi", "IN")
            "es" -> Locale("es", "ES")
            "fr" -> Locale.FRANCE
            "de" -> Locale.GERMANY
            "ja" -> Locale.JAPAN
            "ko" -> Locale.KOREA
            "it" -> Locale.ITALY
            "pt" -> Locale("pt", "BR")
            "ar" -> Locale("ar")
            "ru" -> Locale("ru", "RU")
            "zh-CN" -> Locale.SIMPLIFIED_CHINESE
            else -> Locale.US
        }
        tts.language = locale
        tts.setSpeechRate(speechRate)
        tts.setPitch(speechPitch)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rojkit_tts")
    }

    fun playAudioUrl(url: String, fallbackWord: String) {
        scope.launch {
            try {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(url)
                    setOnPreparedListener { it.start() }
                    setOnErrorListener { _, _, _ ->
                        speakOut(fallbackWord)
                        true
                    }
                    prepareAsync()
                }
            } catch (_: Exception) {
                speakOut(fallbackWord)
            }
        }
    }

    fun performLookup(word: String) {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return
        wordQuery = trimmed
        lookingUp = true
        dictError = null
        scope.launch {
            when (val res = onLookupWord(trimmed)) {
                is ApiResult.Success -> {
                    dictEntry = res.data
                    dictError = null
                }
                is ApiResult.Error -> {
                    dictEntry = null
                    dictError = res.message
                }
            }
            lookingUp = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
    ) {
        ToolSuiteTopBar(
            title = "Language Tools",
            subtitle = "Live Translator, Dictionary & Speech",
            accentColor = CatSkyFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatSkyFg,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            listOf("Translator", "Dictionary", "Speech").forEachIndexed { idx, lbl ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(lbl, style = MaterialTheme.typography.titleSmall) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                // Live Online Translator (MyMemory API)
                0 -> {
                    item {
                        RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Language Swap Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = CatSkyBg,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = sourceLang.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = CatSkyFg,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = RojPurple.copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .padding(horizontal = 10.dp)
                                            .size(44.dp),
                                        onClick = {
                                            val tmp = sourceLang
                                            sourceLang = targetLang
                                            targetLang = tmp
                                            translationResult = null
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Rounded.SwapHoriz, contentDescription = "Swap languages", tint = RojPurple)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = CatSkyBg,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = targetLang.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = CatSkyFg,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        )
                                    }
                                }

                                Text("Source Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(languages) { lang ->
                                        FilterChip(
                                            selected = sourceLang.code == lang.code,
                                            onClick = { sourceLang = lang },
                                            label = { Text(lang.name) },
                                            shape = RoundedCornerShape(50),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CatSkyFg,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }

                                Text("Target Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(languages) { lang ->
                                        FilterChip(
                                            selected = targetLang.code == lang.code,
                                            onClick = { targetLang = lang },
                                            label = { Text(lang.name) },
                                            shape = RoundedCornerShape(50),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = RojPurple,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = sourceText,
                                    onValueChange = { sourceText = it; copiedFeedback = false },
                                    label = { Text("Enter text in ${sourceLang.name}") },
                                    placeholder = { Text("Type a word or sentence...") },
                                    minLines = 3,
                                    shape = RoundedCornerShape(16.dp),
                                    trailingIcon = {
                                        if (sourceText.isNotEmpty()) {
                                            IconButton(onClick = { sourceText = ""; translationResult = null; translationError = null }) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CatSkyFg,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = CatSkyFg, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Live MyMemory API", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${sourceText.length} chars", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                GradientPillButton(
                                    text = if (translating) "Translating..." else "Translate Now",
                                    leadingIcon = Icons.Rounded.Translate,
                                    enabled = sourceText.isNotBlank() && !translating,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        translating = true
                                        translationError = null
                                        copiedFeedback = false
                                        scope.launch {
                                            when (val res = onTranslate(sourceText, sourceLang.code, targetLang.code)) {
                                                is ApiResult.Success -> {
                                                    translationResult = res.data
                                                    translationError = null
                                                }
                                                is ApiResult.Error -> {
                                                    translationResult = null
                                                    translationError = res.message
                                                }
                                            }
                                            translating = false
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (translating) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CatSkyFg, modifier = Modifier.size(32.dp))
                            }
                        }
                    }

                    translationError?.let { err ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CatRedBg,
                                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = CatRedFg, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }

                    translationResult?.let { res ->
                        item {
                            RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp, containerColor = CatSkyBg) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            "${targetLang.name} Translation",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = CatSkyFg
                                        )
                                        if (res.matchQuality > 0) {
                                            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.8f)) {
                                                Text(
                                                    "${res.matchQuality}% match",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CatSkyFg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        res.translatedText,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF1A153A)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString(res.translatedText))
                                            copiedFeedback = true
                                        }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy translation", tint = CatSkyFg)
                                        }
                                        IconButton(onClick = { speakOut(res.translatedText, res.targetLang) }) {
                                            Icon(Icons.Rounded.VolumeUp, contentDescription = "Listen", tint = CatSkyFg)
                                        }
                                        if (copiedFeedback) {
                                            Text(
                                                "Copied!",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CatSkyFg,
                                                modifier = Modifier.align(Alignment.CenterVertically)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Online Dictionary (Free Dictionary API)
                1 -> {
                    item {
                        RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(
                                    value = wordQuery,
                                    onValueChange = { wordQuery = it },
                                    label = { Text("Search English word") },
                                    placeholder = { Text("e.g. eloquent, serendipity, focus") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    trailingIcon = {
                                        if (wordQuery.isNotEmpty()) {
                                            IconButton(onClick = { wordQuery = ""; dictEntry = null; dictError = null }) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Clear")
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Wifi, contentDescription = null, tint = CatSkyFg, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Live Free Dictionary API", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                GradientPillButton(
                                    text = if (lookingUp) "Searching..." else "Search Meaning",
                                    leadingIcon = Icons.Rounded.MenuBook,
                                    enabled = wordQuery.isNotBlank() && !lookingUp,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { performLookup(wordQuery) }
                                )
                            }
                        }
                    }

                    if (lookingUp) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CatSkyFg, modifier = Modifier.size(32.dp))
                            }
                        }
                    }

                    dictError?.let { err ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CatRedBg,
                                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = CatRedFg, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }

                    dictEntry?.let { entry ->
                        item {
                            RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.word, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                                            if (entry.phonetic.isNotBlank()) {
                                                Text(entry.phonetic, style = MaterialTheme.typography.bodyMedium, color = CatSkyFg)
                                            }
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = CatSkyBg,
                                            modifier = Modifier.size(48.dp),
                                            onClick = {
                                                if (entry.audioUrl != null) playAudioUrl(entry.audioUrl, entry.word)
                                                else speakOut(entry.word)
                                            }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.VolumeUp, contentDescription = "Pronounce word", tint = CatSkyFg)
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                    entry.definitions.forEachIndexed { idx, def ->
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (def.partOfSpeech.isNotBlank()) {
                                                Surface(shape = RoundedCornerShape(50), color = CatSkyBg) {
                                                    Text(
                                                        def.partOfSpeech,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        color = CatSkyFg,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            Text("${idx + 1}. ${def.definition}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                            def.example?.let { ex ->
                                                Text(
                                                    "\"$ex\"",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (idx < entry.definitions.lastIndex) {
                                            Spacer(Modifier.height(4.dp))
                                        }
                                    }

                                    AnimatedVisibility(visible = entry.synonyms.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                            Text("Synonyms (tap to look up)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                entry.synonyms.forEach { syn ->
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = CatSkyBg,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(50))
                                                            .clickable { performLookup(syn) }
                                                    ) {
                                                        Text(
                                                            syn,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = CatSkyFg,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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

                // Real Offline Text-to-Speech
                2 -> {
                    item {
                        RojCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Offline Text-to-Speech", style = MaterialTheme.typography.titleLarge)
                                OutlinedTextField(
                                    value = ttsText,
                                    onValueChange = { ttsText = it },
                                    label = { Text("Text to speak aloud") },
                                    placeholder = { Text("Type anything to hear it spoken...") },
                                    minLines = 3,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Speed: %.1fx".format(speechRate), style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = speechRate,
                                    onValueChange = { speechRate = it },
                                    valueRange = 0.5f..2.0f,
                                    colors = SliderDefaults.colors(thumbColor = CatSkyFg, activeTrackColor = CatSkyFg)
                                )
                                Text("Pitch: %.1f".format(speechPitch), style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = speechPitch,
                                    onValueChange = { speechPitch = it },
                                    valueRange = 0.6f..1.6f,
                                    colors = SliderDefaults.colors(thumbColor = CatSkyFg, activeTrackColor = CatSkyFg)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    GradientPillButton(
                                        text = if (ttsReady) "Speak Aloud" else "Loading Voice...",
                                        leadingIcon = Icons.Rounded.RecordVoiceOver,
                                        enabled = ttsReady && ttsText.isNotBlank(),
                                        modifier = Modifier.weight(1f),
                                        onClick = { speakOut(ttsText) }
                                    )
                                    OutlinedButton(onClick = { tts.stop() }, shape = RoundedCornerShape(50), modifier = Modifier.height(50.dp)) {
                                        Icon(Icons.Rounded.Stop, contentDescription = "Stop")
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
