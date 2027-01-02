package com.example.ui.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.BuildConfig
import com.example.data.AiChatHelpers
import com.example.data.SharedHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Represents a studio Online Neural Voice served via the Ai Api Hub backend (/api/tts).
 * Falls back to on-device TTS only if the device is offline or the online proxy is unreachable.
 */
data class NovaVoiceOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val localeTag: String,
    val pitch: Float = 1.0f,
    val isOnline: Boolean = true,
    val genderTag: String = "Female"
)

class VoiceAssistantManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ttsBaseUrl = BuildConfig.CHAT_PROXY_URL.trimEnd('/')
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val ttsClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 15, readSec = 35, writeSec = 10)
    }

    private var mediaPlayer: MediaPlayer? = null
    private var fetchJob: Job? = null
    private var activeTempFile: File? = null
    private val offlineNeuralEngine by lazy(LazyThreadSafetyMode.NONE) {
        OfflineSherpaTtsEngine(appContext)
    }

    // Emergency last-resort fallback only if Sherpa-ONNX fails
    private var fallbackTts: TextToSpeech? = null
    private var fallbackReady = false
    private var currentDoneCallback: (() -> Unit)? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onPartialTranscript: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isLoadingVoice = MutableStateFlow(false)
    val isLoadingVoice: StateFlow<Boolean> = _isLoadingVoice.asStateFlow()

    private val _speakingMessageId = MutableStateFlow<Long?>(null)
    val speakingMessageId: StateFlow<Long?> = _speakingMessageId.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _availableVoices = MutableStateFlow(ONLINE_VOICES)
    val availableVoices: StateFlow<List<NovaVoiceOption>> = _availableVoices.asStateFlow()

    private val _selectedVoiceId = MutableStateFlow(OfflineSherpaTtsEngine.VOICE_OFFLINE_PRIYAMVADA)
    val selectedVoiceId: StateFlow<String> = _selectedVoiceId.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    init {
        runCatching {
            fallbackTts = TextToSpeech(appContext, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val engine = fallbackTts ?: return
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post {
                        _isLoadingVoice.value = false
                        _isSpeaking.value = true
                        _rmsLevel.value = 0.55f
                    }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        finishSpeaking()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { finishSpeaking(invokeCallback = false) }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post { finishSpeaking(invokeCallback = false) }
                }
            })
            fallbackReady = true
        }
    }

    fun applyVoiceSettings(voiceId: String, rate: Float) {
        val clean = voiceId.trim().lowercase(Locale.US)
        val matched = ONLINE_VOICES.firstOrNull { it.id == clean } ?: ONLINE_VOICES.first()
        _selectedVoiceId.value = matched.id
        _speechRate.value = rate.coerceIn(0.75f, 1.5f)
    }

    fun previewVoice(voiceId: String, rate: Float) {
        applyVoiceSettings(voiceId, rate)
        val option = findOption(voiceId)
        val sample = when {
            option.id == OfflineSherpaTtsEngine.VOICE_OFFLINE_PRIYAMVADA ->
                "Namaste! Main Anaya AI hoon, aapki smart voice assistant. Ab main bina internet ke bhi madad kar sakti hoon."
            option.id == OfflineSherpaTtsEngine.VOICE_OFFLINE_AMY ->
                "Hello! I'm Anaya AI, your smart assistant. You're hearing my built-in offline neural voice."
            option.localeTag.startsWith("hi", ignoreCase = true) || option.id == "aditi" ->
                "Namaste! Main Anaya AI hoon. Aap online HD voice sun rahe hain."
            else ->
                "Hi! I'm Anaya AI. You're listening to my online studio voice."
        }
        speak(sample, messageId = null, onDone = null)
    }

    fun currentVoiceLabel(): String = findOption(_selectedVoiceId.value).label

    private fun findOption(voiceId: String): NovaVoiceOption =
        _availableVoices.value.firstOrNull { it.id.equals(voiceId, ignoreCase = true) } ?: ONLINE_VOICES.first()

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

                val sttLang = findOption(_selectedVoiceId.value).localeTag.ifBlank { "en-IN" }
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

    /**
     * Plays speech using the online HD neural voice endpoint (/api/tts).
     * Automatically falls back to on-device TTS only if the server is unreachable.
     */
    fun speak(
        rawText: String,
        messageId: Long? = null,
        onDone: (() -> Unit)? = null
    ) {
        val speakable = AiChatHelpers.stripMarkdownForSpeech(rawText).take(900)
        if (speakable.isBlank()) {
            onDone?.invoke()
            return
        }
        val voiceOption = findOption(_selectedVoiceId.value)
        val rate = _speechRate.value.coerceIn(0.75f, 1.5f)

        mainHandler.post {
            stopListening()
            stopSpeakingInternal()
            currentDoneCallback = onDone
            _speakingMessageId.value = messageId
            _isLoadingVoice.value = true
            _isSpeaking.value = true
            _rmsLevel.value = 0.25f

            fetchJob = scope.launch {
                val audioFile = if (!voiceOption.isOnline) {
                    offlineNeuralEngine.synthesizeToWav(
                        text = speakable,
                        voiceId = voiceOption.id,
                        speed = rate
                    )
                } else {
                    fetchOnlineVoiceMp3(speakable, voiceOption)
                        ?: offlineNeuralEngine.synthesizeToWav(
                            text = speakable,
                            voiceId = voiceOption.id,
                            speed = rate
                        )
                }
                withContext(Dispatchers.Main) {
                    if (audioFile != null && audioFile.exists() && audioFile.length() > 200L) {
                        // Offline WAV already has speed baked in; pass 1.0f for WAV or user rate for MP3
                        val playbackRate = if (audioFile.extension.equals("wav", ignoreCase = true)) 1.0f else rate
                        playMp3File(audioFile, playbackRate, messageId, onDone)
                    } else {
                        // Last-resort Android system TTS fallback only if bundled engine fails
                        speakOfflineFallback(speakable, voiceOption, rate, messageId, onDone)
                    }
                }
            }
        }
    }

    private fun fetchOnlineVoiceMp3(text: String, option: NovaVoiceOption): File? {
        // Primary: Ai Api Hub HD Neural voice endpoint (/api/tts) with 1 retry for cold starts
        for (attempt in 1..2) {
            val fromBackend = runCatching {
                val payload = JSONObject()
                    .put("text", text)
                    .put("voice", option.id)
                val req = Request.Builder()
                    .url("$ttsBaseUrl/api/tts")
                    .header("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                ttsClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use null
                    val bytes = res.body?.bytes() ?: return@use null
                    if (bytes.size < 250) return@use null
                    writeTempMp3(bytes)
                }
            }.getOrNull()
            if (fromBackend != null) return fromBackend
            if (attempt == 1) {
                runCatching { Thread.sleep(400L) }
            }
        }
        return null
    }

    private fun writeTempMp3(bytes: ByteArray): File {
        val dir = File(appContext.cacheDir, "tts_cache").apply { mkdirs() }
        val file = File(dir, "tts_${System.currentTimeMillis()}.mp3")
        file.writeBytes(bytes)
        return file
    }

    private fun playMp3File(file: File, rate: Float, messageId: Long?, onDone: (() -> Unit)?) {
        runCatching {
            activeTempFile?.delete()
            activeTempFile = file
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { player ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        runCatching {
                            player.playbackParams = PlaybackParams().setSpeed(rate.coerceIn(0.75f, 1.5f))
                        }
                    }
                    _isLoadingVoice.value = false
                    _isSpeaking.value = true
                    _speakingMessageId.value = messageId
                    _rmsLevel.value = 0.65f
                    player.start()
                }
                setOnCompletionListener {
                    mainHandler.post { finishSpeaking(invokeCallback = true) }
                }
                setOnErrorListener { _, _, _ ->
                    mainHandler.post { finishSpeaking(invokeCallback = false) }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            speakOfflineFallback("", ONLINE_VOICES.first(), rate, messageId, onDone)
        }
    }

    private fun speakOfflineFallback(
        speakable: String,
        option: NovaVoiceOption,
        rate: Float,
        messageId: Long?,
        onDone: (() -> Unit)?
    ) {
        if (speakable.isBlank() || !fallbackReady) {
            finishSpeaking(invokeCallback = true)
            return
        }
        val engine = fallbackTts ?: run {
            finishSpeaking(invokeCallback = true)
            return
        }
        val locale = Locale.forLanguageTag(option.localeTag.ifBlank { "en-IN" })
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(Locale.US)
        }
        engine.setSpeechRate(rate)
        engine.setPitch(option.pitch)
        _isLoadingVoice.value = false
        _speakingMessageId.value = messageId
        _isSpeaking.value = true
        currentDoneCallback = onDone
        engine.speak(speakable.take(3000), TextToSpeech.QUEUE_FLUSH, null, "hub_${UUID.randomUUID()}")
    }

    private fun finishSpeaking(invokeCallback: Boolean = true) {
        val cb = currentDoneCallback
        currentDoneCallback = null
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        activeTempFile?.delete()
        activeTempFile = null
        _isLoadingVoice.value = false
        _isSpeaking.value = false
        _speakingMessageId.value = null
        _rmsLevel.value = 0f
        if (invokeCallback) cb?.invoke()
    }

    private fun stopSpeakingInternal() {
        fetchJob?.cancel()
        fetchJob = null
        currentDoneCallback = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        activeTempFile?.delete()
        activeTempFile = null
        runCatching { fallbackTts?.stop() }
        _isLoadingVoice.value = false
        _isSpeaking.value = false
        _speakingMessageId.value = null
        _rmsLevel.value = 0f
    }

    fun stopSpeaking() {
        mainHandler.post { stopSpeakingInternal() }
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        scope.cancel()
        mainHandler.post {
            stopSpeakingInternal()
            destroyRecognizerLocked()
            runCatching {
                fallbackTts?.stop()
                fallbackTts?.shutdown()
            }
            fallbackTts = null
            fallbackReady = false
        }
        offlineNeuralEngine.release()
    }

    private fun destroyRecognizerLocked() {
        runCatching { speechRecognizer?.cancel() }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
    }

    companion object {
        val ONLINE_VOICES = listOf(
            NovaVoiceOption(
                id = OfflineSherpaTtsEngine.VOICE_OFFLINE_PRIYAMVADA,
                label = "Anaya Hindi • Built-in Offline",
                subtitle = "Bundled neural female voice (~18MB in APK) • Zero internet",
                localeTag = "hi-IN",
                isOnline = false,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = OfflineSherpaTtsEngine.VOICE_OFFLINE_AMY,
                label = "Anaya English • Built-in Offline",
                subtitle = "Bundled warm neural voice (~18MB in APK) • Zero internet",
                localeTag = "en-US",
                isOnline = false,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = "aditi",
                label = "Aditi • Online HD",
                subtitle = "Natural Hindi & Indian English studio voice",
                localeTag = "en-IN",
                isOnline = true,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = "raveena",
                label = "Raveena • Indian HD",
                subtitle = "Warm, crisp Indian English neural voice",
                localeTag = "en-IN",
                isOnline = true,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = "hindi-hd",
                label = "Madhur HD • Hindi Male",
                subtitle = "Rich, natural Hindi male neural voice",
                localeTag = "hi-IN",
                isOnline = true,
                genderTag = "Male"
            ),
            NovaVoiceOption(
                id = "en-in-hd",
                label = "Prabhat HD • Indian Male",
                subtitle = "Clear Indian English male narrator",
                localeTag = "en-IN",
                isOnline = true,
                genderTag = "Male"
            ),
            NovaVoiceOption(
                id = "joanna",
                label = "Joanna • US Studio",
                subtitle = "Expressive American female studio voice",
                localeTag = "en-US",
                isOnline = true,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = "matthew",
                label = "Matthew • US Clear",
                subtitle = "Confident American male online voice",
                localeTag = "en-US",
                isOnline = true,
                genderTag = "Male"
            ),
            NovaVoiceOption(
                id = "amy",
                label = "Amy • UK Studio",
                subtitle = "Polished British female online voice",
                localeTag = "en-GB",
                isOnline = true,
                genderTag = "Female"
            ),
            NovaVoiceOption(
                id = "brian",
                label = "Brian • UK Smooth",
                subtitle = "Rich British male online voice",
                localeTag = "en-GB",
                isOnline = true,
                genderTag = "Male"
            )
        )
    }
}
