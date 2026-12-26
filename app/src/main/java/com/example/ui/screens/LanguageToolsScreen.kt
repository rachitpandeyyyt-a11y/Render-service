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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApiResult
import com.example.data.DictionaryEntry
import com.example.data.LanguageOption
import com.example.data.TranslationResult
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.RojIconActionButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatSkyBg
import com.example.ui.theme.CatSkyFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import kotlinx.coroutines.launch
import java.util.Locale
import com.example.ui.theme.AppIcons

private val QuickPhrases = listOf(
    "Hello, how are you?",
    "Thank you very much",
    "Where is the nearest station?",
    "Have a great day!"
)

private val TtsLanguageOptions = listOf(
    LanguageOption("English", "en"),
    LanguageOption("Hindi", "hi"),
    LanguageOption("Bengali", "bn"),
    LanguageOption("Marathi", "mr"),
    LanguageOption("Tamil", "ta"),
    LanguageOption("Spanish", "es"),
    LanguageOption("French", "fr"),
    LanguageOption("German", "de")
)

private fun localeForCode(code: String): Locale = when (code) {
    "hi" -> Locale("hi", "IN")
    "bn" -> Locale("bn", "IN")
    "mr" -> Locale("mr", "IN")
    "ta" -> Locale("ta", "IN")
    "te" -> Locale("te", "IN")
    "gu" -> Locale("gu", "IN")
    "pa" -> Locale("pa", "IN")
    "ur" -> Locale("ur", "IN")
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
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    // Target languages exclude "Auto Detect"
    val targetLanguages = remember(languages) { languages.filter { it.code != "auto" } }

    // Live Translator State
    var sourceText by remember { mutableStateOf("") }
    var sourceLang by remember { mutableStateOf(languages.firstOrNull { it.code == "en" } ?: languages.first()) }
    var targetLang by remember { mutableStateOf(targetLanguages.firstOrNull { it.code == "hi" } ?: targetLanguages.first()) }
    var translating by remember { mutableStateOf(false) }
    var translateReqId by remember { mutableIntStateOf(0) }
    var translationResult by remember { mutableStateOf<TranslationResult?>(null) }
    var translationError by remember { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }

    // Live Dictionary State
    var wordQuery by remember { mutableStateOf("") }
    var lookingUp by remember { mutableStateOf(false) }
    var lookupReqId by remember { mutableIntStateOf(0) }
    var dictEntry by remember { mutableStateOf<DictionaryEntry?>(null) }
    var dictError by remember { mutableStateOf<String?>(null) }
    var recentWords by remember { mutableStateOf<List<String>>(emptyList()) }
    var copiedWord by remember { mutableStateOf(false) }

    // Offline TextToSpeech
    var ttsText by remember { mutableStateOf("") }
    var ttsLang by remember { mutableStateOf(TtsLanguageOptions.first()) }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var speechPitch by remember { mutableFloatStateOf(1.0f) }
    var ttsReady by remember { mutableStateOf(false) }
    var ttsNote by remember { mutableStateOf<String?>(null) }
    val tts: TextToSpeech? = remember {
        try {
            var instance: TextToSpeech? = null
            instance = TextToSpeech(context) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    try { instance?.language = Locale.US } catch (_: Exception) {}
                    ttsReady = true
                }
            }
            instance
        } catch (_: Exception) {
            ttsNote = "Text-to-speech engine is unavailable on this device."
            null
        }
    }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            try { tts?.stop() } catch (_: Exception) {}
            try { tts?.shutdown() } catch (_: Exception) {}
            try { mediaPlayer?.release() } catch (_: Exception) {}
            mediaPlayer = null
        }
    }

    fun speakOut(text: String, localeCode: String = "en") {
        val engine = tts ?: return
        if (!ttsReady || text.isBlank()) return
        val locale = localeForCode(localeCode)
        val avail = try { engine.setLanguage(locale) } catch (_: Exception) { TextToSpeech.LANG_MISSING_DATA }
        if (avail == TextToSpeech.LANG_MISSING_DATA || avail == TextToSpeech.LANG_NOT_SUPPORTED) {
            ttsNote = "Voice pack for this language isn't installed on this device; speaking with default voice."
            try { engine.language = Locale.US } catch (_: Exception) {}
        } else {
            ttsNote = null
        }
        try {
            engine.setSpeechRate(speechRate)
            engine.setPitch(speechPitch)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rojkit_tts")
        } catch (_: Exception) {
            ttsNote = "Could not start speech playback."
        }
    }

    fun playAudioUrl(url: String, fallbackWord: String) {
        try {
            mediaPlayer?.release()
            mediaPlayer = null
        } catch (_: Exception) {
            mediaPlayer = null
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(url)
                setOnPreparedListener { it.start() }
                setOnCompletionListener { player ->
                    try { player.release() } catch (_: Exception) {}
                    if (mediaPlayer === player) mediaPlayer = null
                }
                setOnErrorListener { player, _, _ ->
                    try { player.release() } catch (_: Exception) {}
                    if (mediaPlayer === player) mediaPlayer = null
                    scope.launch { speakOut(fallbackWord) }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            speakOut(fallbackWord)
        }
    }

    fun performTranslate(textToTranslate: String = sourceText) {
        val clean = textToTranslate.trim()
        if (clean.isEmpty()) return
        keyboard?.hide()
        sourceText = textToTranslate
        val myId = ++translateReqId
        translating = true
        translationError = null
        copiedFeedback = false
        scope.launch {
            val res = onTranslate(clean, sourceLang.code, targetLang.code)
            if (myId != translateReqId) return@launch
            when (res) {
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

    fun performLookup(word: String) {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return
        keyboard?.hide()
        wordQuery = trimmed
        copiedWord = false
        val myId = ++lookupReqId
        lookingUp = true
        dictError = null
        scope.launch {
            val res = onLookupWord(trimmed)
            if (myId != lookupReqId) return@launch
            when (res) {
                is ApiResult.Success -> {
                    dictEntry = res.data
                    dictError = null
                    val display = res.data.word
                    recentWords = (listOf(display) + recentWords.filterNot { it.equals(display, ignoreCase = true) }).take(6)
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
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Language Tools",
            subtitle = "Translator, Smart Dictionary & Speech",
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
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(lbl, style = MaterialTheme.typography.titleSmall) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item(key = "translator_input_card") {
                        RojCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Language Swap Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = softTint(CatSkyFg, CatSkyBg),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = sourceLang.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = CatSkyFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = RojPurple.copy(alpha = 0.12f),
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp)
                                            .size(48.dp)
                                            .testTag("translate_swap_button"),
                                        onClick = {
                                            val prevSource = sourceLang
                                            val prevTarget = targetLang
                                            val newSource = prevTarget
                                            val newTarget = if (prevSource.code == "auto") {
                                                targetLanguages.firstOrNull { it.code == "en" && it.code != newSource.code }
                                                    ?: targetLanguages.first()
                                            } else prevSource
                                            sourceLang = newSource
                                            targetLang = newTarget
                                            translationError = null
                                            copiedFeedback = false
                                            translationResult?.let { prev ->
                                                sourceText = prev.translatedText
                                                translationResult = null
                                            }
                                        }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(AppIcons.SwapHoriz, contentDescription = "Swap languages", tint = RojPurple)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = RojPurple.copy(alpha = 0.12f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = targetLang.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = RojPurple,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                        )
                                    }
                                }

                                Text("From", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(languages, key = { "src_${it.code}" }) { lang ->
                                        FilterChip(
                                            selected = sourceLang.code == lang.code,
                                            onClick = {
                                                if (lang.code != "auto" && lang.code == targetLang.code) {
                                                    val oldSrc = sourceLang
                                                    sourceLang = lang
                                                    if (oldSrc.code != "auto") targetLang = oldSrc
                                                } else {
                                                    sourceLang = lang
                                                }
                                                translationError = null
                                            },
                                            label = { Text(lang.name) },
                                            shape = RoundedCornerShape(50),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CatSkyFg,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }

                                Text("To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(targetLanguages, key = { "tgt_${it.code}" }) { lang ->
                                        FilterChip(
                                            selected = targetLang.code == lang.code,
                                            onClick = {
                                                if (sourceLang.code != "auto" && lang.code == sourceLang.code) {
                                                    val oldTgt = targetLang
                                                    targetLang = lang
                                                    sourceLang = oldTgt
                                                } else {
                                                    targetLang = lang
                                                }
                                                translationError = null
                                            },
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
                                    label = {
                                        Text(
                                            if (sourceLang.code == "auto") "Enter text (auto-detect)"
                                            else "Enter text in ${sourceLang.name}"
                                        )
                                    },
                                    placeholder = { Text("Type a word or sentence...") },
                                    minLines = 3,
                                    maxLines = 6,
                                    shape = RoundedCornerShape(18.dp),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { performTranslate() }),
                                    trailingIcon = {
                                        if (sourceText.isNotEmpty()) {
                                            IconButton(onClick = {
                                                sourceText = ""
                                                translationResult = null
                                                translationError = null
                                                copiedFeedback = false
                                            }) {
                                                Icon(Icons.Rounded.Clear, contentDescription = "Clear text")
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CatSkyFg,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("translate_input")
                                )

                                // Quick phrase chips
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(QuickPhrases, key = { it }) { phrase ->
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(50))
                                                .clickable { performTranslate(phrase) }
                                        ) {
                                            Text(
                                                phrase,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(AppIcons.Wifi, contentDescription = null, tint = CatSkyFg, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Live online translation", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text("${sourceText.length} chars", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                GradientPillButton(
                                    text = if (translating) "Translating..." else "Translate Now",
                                    leadingIcon = AppIcons.Translate,
                                    enabled = sourceText.isNotBlank() && !translating,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("translate_submit_button"),
                                    onClick = { performTranslate() }
                                )
                            }
                        }
                    }

                    if (translating) {
                        item(key = "translate_loading") {
                            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = CatSkyFg, modifier = Modifier.size(32.dp))
                            }
                        }
                    }

                    translationError?.let { err ->
                        item(key = "translate_error") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = softTint(CatRedFg, CatRedBg),
                                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(err, style = MaterialTheme.typography.bodyMedium, color = CatRedFg, modifier = Modifier.padding(14.dp))
                            }
                        }
                    }

                    translationResult?.let { res ->
                        item(key = "translate_result") {
                            val targetLabel = targetLanguages.firstOrNull { it.code == res.targetLang }?.name ?: targetLang.name
                            val detectedName = if (sourceLang.code == "auto" && res.detectedSourceLang != "auto") {
                                targetLanguages.firstOrNull { it.code == res.detectedSourceLang }?.name
                            } else null

                            RojCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, containerColor = softTint(CatSkyFg, CatSkyBg)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            if (detectedName != null) "$detectedName → $targetLabel" else "$targetLabel Translation",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                            color = CatSkyFg,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (res.matchQuality > 0) {
                                            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                                                Text(
                                                    "${res.matchQuality}% accuracy",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CatSkyFg,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        res.translatedText,
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString(res.translatedText))
                                            copiedFeedback = true
                                        }) {
                                            Icon(
                                                if (copiedFeedback) Icons.Rounded.Check else AppIcons.ContentCopy,
                                                contentDescription = "Copy translation",
                                                tint = if (copiedFeedback) CatGreenFg else CatSkyFg
                                            )
                                        }
                                        IconButton(onClick = { speakOut(res.translatedText, res.targetLang) }) {
                                            Icon(AppIcons.VolumeUp, contentDescription = "Listen", tint = CatSkyFg)
                                        }
                                        if (copiedFeedback) {
                                            Text(
                                                "Copied!",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = CatGreenFg
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    dictionaryTabItems(
                        wordQuery = wordQuery,
                        lookingUp = lookingUp,
                        dictEntry = dictEntry,
                        dictError = dictError,
                        recentWords = recentWords,
                        copiedWord = copiedWord,
                        onQueryChange = { wordQuery = it; copiedWord = false },
                        onClear = {
                            wordQuery = ""
                            dictEntry = null
                            dictError = null
                            copiedWord = false
                        },
                        onSearch = { performLookup(it) },
                        onPronounce = { entry ->
                            if (entry.audioUrl != null) playAudioUrl(entry.audioUrl, entry.word)
                            else speakOut(entry.word, "en")
                        },
                        onCopyWord = { entry ->
                            val firstDef = entry.definitions.firstOrNull()?.definition.orEmpty()
                            val textToCopy = if (firstDef.isNotBlank()) "${entry.word}: $firstDef" else entry.word
                            clipboard.setText(AnnotatedString(textToCopy))
                            copiedWord = true
                        },
                        onTranslateWord = { word ->
                            sourceLang = languages.firstOrNull { it.code == "en" } ?: languages.first()
                            targetLang = targetLanguages.firstOrNull { it.code == "hi" } ?: targetLanguages.first()
                            selectedTab = 0
                            performTranslate(word)
                        }
                    )
                }

                2 -> {
                    item(key = "tts_card") {
                        RojCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Offline Text-to-Speech", style = MaterialTheme.typography.titleLarge)
                                Text("Voice Language", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(TtsLanguageOptions, key = { it.code }) { lang ->
                                        FilterChip(
                                            selected = ttsLang.code == lang.code,
                                            onClick = { ttsLang = lang; ttsNote = null },
                                            label = { Text(lang.name) },
                                            shape = RoundedCornerShape(50),
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CatSkyFg,
                                                selectedLabelColor = Color.White
                                            )
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = ttsText,
                                    onValueChange = { ttsText = it },
                                    label = { Text("Text to speak aloud") },
                                    placeholder = { Text("Type anything to hear it spoken...") },
                                    minLines = 3,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("Speed: %.1fx".format(Locale.US, speechRate), style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = speechRate,
                                    onValueChange = { speechRate = it },
                                    valueRange = 0.5f..2.0f,
                                    colors = SliderDefaults.colors(thumbColor = CatSkyFg, activeTrackColor = CatSkyFg)
                                )
                                Text("Pitch: %.1f".format(Locale.US, speechPitch), style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = speechPitch,
                                    onValueChange = { speechPitch = it },
                                    valueRange = 0.6f..1.6f,
                                    colors = SliderDefaults.colors(thumbColor = CatSkyFg, activeTrackColor = CatSkyFg)
                                )
                                AnimatedVisibility(visible = ttsNote != null) {
                                    ttsNote?.let { note ->
                                        Text(note, style = MaterialTheme.typography.bodySmall, color = CatRedFg)
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    GradientPillButton(
                                        text = if (ttsReady) "Speak Aloud" else "Loading Voice...",
                                        leadingIcon = AppIcons.RecordVoiceOver,
                                        enabled = ttsReady && ttsText.isNotBlank(),
                                        modifier = Modifier.weight(1f),
                                        onClick = { speakOut(ttsText, ttsLang.code) }
                                    )
                                    RojIconActionButton(
                                        icon = AppIcons.Stop,
                                        contentDescription = "Stop",
                                        accentColor = CatRedFg,
                                        onClick = { try { tts?.stop() } catch (_: Exception) {} }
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
