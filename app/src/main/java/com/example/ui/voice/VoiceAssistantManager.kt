package com.example.ui.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.example.data.AiChatHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

/**
 * Represents a selectable voice option in Nova AI.
 * Combines curated accent/style presets (guaranteed on every Android phone)
 * with any real installed on-device English/Hindi TTS voices.
 */
data class NovaVoiceOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val localeTag: String,
    val pitch: Float = 1.0f,
    val isSystemVoice: Boolean = false
)

/**
 * Manages on-device Android SpeechRecognizer (STT) and TextToSpeech (TTS)
 * with customizable accents/voices, speech speed, Read Aloud, Auto Voice,
 * and hands-free Voice Mode.
 */
class VoiceAssistantManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeech: Triple<String, Long?, (() -> Unit)?>? = null
    private var currentUtteranceDone: (() -> Unit)? = null
    private var deviceVoiceMap: Map<String, Voice> = emptyMap()

    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onPartialTranscript: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<Long?>(null)
    val speakingMessageId: StateFlow<Long?> = _speakingMessageId.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _availableVoices = MutableStateFlow(PRESET_VOICES)
    val availableVoices: StateFlow<List<NovaVoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceId = MutableStateFlow("auto")
    val selectedVoiceId: StateFlow<String> = _selectedVoiceId.asStateFlow()

    private val _speechRate = MutableStateFlow(1.03f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    init {
        runCatching {
            tts = TextToSpeech(appContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = tts ?: return
            loadInstalledVoices(engine)
            applyVoiceInternal(engine, _selectedVoiceId.value, _speechRate.value)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post {
                        _isSpeaking.value = true
                        _rmsLevel.value = 0.55f
                    }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        val cb = currentUtteranceDone
                        currentUtteranceDone = null
                        _isSpeaking.value = false
                        _speakingMessageId.value = null
                        _rmsLevel.value = 0f
                        cb?.invoke()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        currentUtteranceDone = null
                        _isSpeaking.value = false
                        _speakingMessageId.value = null
                        _rmsLevel.value = 0f
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        currentUtteranceDone = null
                        _isSpeaking.value = false
                        _speakingMessageId.value = null
                        _rmsLevel.value = 0f
                    }
                }
            })
            ttsReady = true
            val pending = pendingSpeech
            pendingSpeech = null
            if (pending != null) {
                speak(pending.first, pending.second, pending.third)
            }
        }
    }

    private fun loadInstalledVoices(engine: TextToSpeech) {
        val discovered = runCatching {
            engine.voices.orEmpty()
                .filter { v ->
                    val lang = v.locale?.language?.lowercase(Locale.US).orEmpty()
                    lang == "en" || lang == "hi"
                }
                .sortedWith(
                    compareBy<Voice>(
                        { if (it.locale?.country.equals("IN", ignoreCase = true)) 0 else 1 },
                        { if (it.locale?.language.equals("en", ignoreCase = true)) 0 else 1 },
                        { if (it.isNetworkConnectionRequired) 1 else 0 },
                        { it.name }
                    )
                )
                .take(12)
        }.getOrDefault(emptyList())

        val map = mutableMapOf<String, Voice>()
        val extraOptions = discovered.mapIndexed { idx, voice ->
            val id = "voice:${voice.name}"
            map[id] = voice
            val loc = voice.locale ?: Locale.US
            val regionLabel = when (loc.toLanguageTag().lowercase(Locale.US)) {
                "en-in" -> "English (India)"
                "hi-in" -> "Hindi (India)"
                "en-us" -> "English (US)"
                "en-gb" -> "English (UK)"
                "en-au" -> "English (Australia)"
                else -> loc.displayName.ifBlank { loc.toLanguageTag() }
            }
            val lowerName = voice.name.lowercase(Locale.US)
            val styleTag = when {
                lowerName.contains("female") || lowerName.contains("sfg") || lowerName.contains("hia") || lowerName.contains("ene") -> "Soft"
                lowerName.contains("male") || lowerName.contains("hie") || lowerName.contains("hid") || lowerName.contains("iob") -> "Deep"
                else -> "Voice ${idx + 1}"
            }
            val qualityTag = if (voice.isNetworkConnectionRequired) "HD" else "On-device"
            NovaVoiceOption(
                id = id,
                label = "$regionLabel • $styleTag",
                subtitle = "$qualityTag (${voice.name.take(24)})",
                localeTag = loc.toLanguageTag(),
                pitch = 1.0f,
                isSystemVoice = true
            )
        }
        deviceVoiceMap = map
        _availableVoices.value = PRESET_VOICES + extraOptions
    }

    fun applyVoiceSettings(voiceId: String, rate: Float) {
        val cleanId = voiceId.trim().ifEmpty { "auto" }
        val cleanRate = rate.coerceIn(0.75f, 1.5f)
        _selectedVoiceId.value = cleanId
        _speechRate.value = cleanRate
        mainHandler.post {
            val engine = tts ?: return@post
            if (ttsReady) {
                applyVoiceInternal(engine, cleanId, cleanRate)
            }
        }
    }

    fun previewVoice(voiceId: String, rate: Float) {
        applyVoiceSettings(voiceId, rate)
        val option = findOption(voiceId)
        val sample = if (option.localeTag.startsWith("hi", ignoreCase = true)) {
            "Namaste! Main Nova AI hoon. Aap mujhse Hindi ya Hinglish mein baat kar sakte hain."
        } else {
            "Hi! I'm Nova AI, your voice assistant. Ask me anything whenever you're ready."
        }
        speak(sample, messageId = null, onDone = null)
    }

    fun currentVoiceLabel(): String = findOption(_selectedVoiceId.value).label

    private fun findOption(voiceId: String): NovaVoiceOption =
        _availableVoices.value.firstOrNull { it.id == voiceId } ?: PRESET_VOICES.first()

    private fun applyVoiceInternal(engine: TextToSpeech, voiceId: String, rate: Float) {
        val option = findOption(voiceId)
        val directVoice = deviceVoiceMap[voiceId]
        if (directVoice != null) {
            runCatching { engine.voice = directVoice }
        } else {
            val targetLocale = when (option.localeTag) {
                "auto" -> {
                    val def = Locale.getDefault()
                    if (def.language == "hi" || def.country == "IN") Locale.forLanguageTag("en-IN") else def
                }
                else -> Locale.forLanguageTag(option.localeTag)
            }
            val langRes = engine.setLanguage(targetLocale)
            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
        }
        engine.setSpeechRate(rate.coerceIn(0.75f, 1.5f))
        engine.setPitch(option.pitch.coerceIn(0.75f, 1.35f))
    }

    fun startListening(
        onPartial: (String) -> Unit = {},
        onFinal: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        mainHandler.post {
            stopSpeaking()
            _voiceError.value = null
            _partialText.value = ""
            onPartialTranscript = onPartial
            onFinalTranscript = onFinal
            onErrorCallback = onError

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                val msg = "Speech recognition is not available on this device."
                _voiceError.value = msg
                _isListening.value = false
                onError(msg)
                return@post
            }

            try {
                destroyRecognizerLocked()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                        _voiceError.value = null
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _rmsLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _rmsLevel.value = 0.08f
                    }

                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                            SpeechRecognizer.ERROR_CLIENT -> "Voice cancelled"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
                            SpeechRecognizer.ERROR_NETWORK,
                            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during voice input"
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try speaking again"
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice service busy — try again"
                            SpeechRecognizer.ERROR_SERVER -> "Speech server error"
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
                            else -> "Voice input error"
                        }
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        _voiceError.value = if (error == SpeechRecognizer.ERROR_CLIENT) null else msg
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            onErrorCallback?.invoke(msg)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _rmsLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        _partialText.value = ""
                        if (text.isNotEmpty()) {
                            onFinalTranscript?.invoke(text)
                        } else {
                            val msg = "Didn't catch that — try speaking again"
                            _voiceError.value = msg
                            onErrorCallback?.invoke(msg)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            _partialText.value = text
                            onPartialTranscript?.invoke(text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })

                val selectedTag = findOption(_selectedVoiceId.value).localeTag
                val sttLang = if (selectedTag == "auto") Locale.getDefault().toLanguageTag() else selectedTag
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, sttLang)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                }
                _isListening.value = true
                recognizer.startListening(intent)
            } catch (e: Exception) {
                val msg = e.message ?: "Unable to start microphone"
                _isListening.value = false
                _rmsLevel.value = 0f
                _voiceError.value = msg
                onError(msg)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            _isListening.value = false
            _rmsLevel.value = 0f
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    fun cancelListening() {
        mainHandler.post {
            _isListening.value = false
            _rmsLevel.value = 0f
            _partialText.value = ""
            onFinalTranscript = null
            onPartialTranscript = null
            destroyRecognizerLocked()
        }
    }

    fun speak(
        rawText: String,
        messageId: Long? = null,
        onDone: (() -> Unit)? = null
    ) {
        val speakable = AiChatHelpers.stripMarkdownForSpeech(rawText)
        if (speakable.isBlank()) {
            onDone?.invoke()
            return
        }
        mainHandler.post {
            stopListening()
            if (!ttsReady) {
                pendingSpeech = Triple(rawText, messageId, onDone)
                return@post
            }
            val engine = tts ?: run {
                onDone?.invoke()
                return@post
            }
            applyVoiceInternal(engine, _selectedVoiceId.value, _speechRate.value)
            runCatching { engine.stop() }
            currentUtteranceDone = onDone
            _speakingMessageId.value = messageId
            _isSpeaking.value = true
            _rmsLevel.value = 0.5f

            val chunks = chunkForTts(speakable, 3200)
            chunks.forEachIndexed { idx, chunk ->
                val queueMode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                val id = if (idx == chunks.lastIndex) "nova_${UUID.randomUUID()}" else "nova_mid_$idx"
                engine.speak(chunk, queueMode, null, id)
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            pendingSpeech = null
            currentUtteranceDone = null
            runCatching { tts?.stop() }
            _isSpeaking.value = false
            _speakingMessageId.value = null
            _rmsLevel.value = 0f
        }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        mainHandler.post {
            pendingSpeech = null
            currentUtteranceDone = null
            destroyRecognizerLocked()
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
            tts = null
            ttsReady = false
        }
    }

    private fun destroyRecognizerLocked() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    private fun chunkForTts(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            var end = (idx + maxChars).coerceAtMost(text.length)
            if (end < text.length) {
                val sentenceBreak = text.lastIndexOf('.', end)
                val spaceBreak = text.lastIndexOf(' ', end)
                end = when {
                    sentenceBreak > idx + maxChars / 2 -> sentenceBreak + 1
                    spaceBreak > idx + maxChars / 2 -> spaceBreak
                    else -> end
                }
            }
            out.add(text.substring(idx, end).trim())
            idx = end
        }
        return out.filter { it.isNotEmpty() }
    }

    companion object {
        val PRESET_VOICES = listOf(
            NovaVoiceOption(
                id = "auto",
                label = "Auto (Smart Default)",
                subtitle = "Adapts to your phone's best natural voice",
                localeTag = "auto",
                pitch = 1.0f
            ),
            NovaVoiceOption(
                id = "preset:en-IN-warm",
                label = "Anjali • English (India)",
                subtitle = "Warm, clear Indian English tone",
                localeTag = "en-IN",
                pitch = 1.12f
            ),
            NovaVoiceOption(
                id = "preset:en-IN-deep",
                label = "Aarav • English (India)",
                subtitle = "Calm, balanced Indian English tone",
                localeTag = "en-IN",
                pitch = 0.88f
            ),
            NovaVoiceOption(
                id = "preset:hi-IN-warm",
                label = "Priya • Hindi & Hinglish",
                subtitle = "Natural Hindi pronunciation & warm pace",
                localeTag = "hi-IN",
                pitch = 1.10f
            ),
            NovaVoiceOption(
                id = "preset:hi-IN-deep",
                label = "Kabir • Hindi & Hinglish",
                subtitle = "Steady, grounded Hindi voice style",
                localeTag = "hi-IN",
                pitch = 0.88f
            ),
            NovaVoiceOption(
                id = "preset:en-US-nova",
                label = "Nova • English (US)",
                subtitle = "Crisp global English voice",
                localeTag = "en-US",
                pitch = 1.02f
            ),
            NovaVoiceOption(
                id = "preset:en-GB-nova",
                label = "British • English (UK)",
                subtitle = "Polished UK English accent",
                localeTag = "en-GB",
                pitch = 1.0f
            )
        )
    }
}
