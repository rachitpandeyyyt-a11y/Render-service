package com.example.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import kotlin.coroutines.resume

enum class ReadAloudVoice(
    val id: String,
    val label: String,
    val badge: String,
    val pollySpeaker: String?
) {
    AUTO("auto", "Auto Voice", "Smart", null),
    JOANNA("joanna", "Joanna", "Warm US", "Joanna"),
    MATTHEW("matthew", "Matthew", "Clear US", "Matthew"),
    ADITI("aditi", "Aditi", "Indian EN/HI", "Aditi"),
    BRIAN("brian", "Brian", "British UK", "Brian")
}

data class ReadAloudUiState(
    val activeMessageId: Long? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val voice: ReadAloudVoice = ReadAloudVoice.AUTO,
    val errorMessage: String? = null
)

/**
 * Keyless cloud neural Read Aloud engine for RojKit AI replies.
 * Uses free keyless Amazon Polly MP3 synthesis (ttsmp3) with automatic failover
 * to SoundOfText & Google Translate MP3 voices — never Android's robotic prebuilt TTS.
 */
class ReadAloudService(private val appContext: Context) {
    private val tag = "RojKitReadAloud"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 8, readSec = 14, writeSec = 8)
    }

    private val _state = MutableStateFlow(ReadAloudUiState())
    val state: StateFlow<ReadAloudUiState> = _state.asStateFlow()

    private var activeJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null

    fun cycleVoice() {
        val all = ReadAloudVoice.entries
        val next = all[(all.indexOf(_state.value.voice) + 1) % all.size]
        _state.value = _state.value.copy(voice = next, errorMessage = null)
    }

    fun dismissError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun stop() {
        activeJob?.cancel()
        activeJob = null
        releasePlayer()
        _state.value = _state.value.copy(
            activeMessageId = null,
            isLoading = false,
            isPlaying = false
        )
    }

    fun toggleReadAloud(messageId: Long, markdownText: String) {
        val current = _state.value
        if (current.activeMessageId == messageId && (current.isLoading || current.isPlaying)) {
            stop()
            return
        }
        stop()

        val cleaned = cleanTextForSpeech(markdownText)
        if (cleaned.isBlank()) {
            _state.value = _state.value.copy(errorMessage = "Nothing readable in this message.")
            return
        }
        val chunks = splitIntoSpeechChunks(cleaned, maxChunkChars = 420)
        if (chunks.isEmpty()) return

        val chosenVoice = _state.value.voice
        _state.value = _state.value.copy(
            activeMessageId = messageId,
            isLoading = true,
            isPlaying = false,
            errorMessage = null
        )

        activeJob = scope.launch {
            val cacheDir = File(appContext.cacheDir, "tts_cache").apply { mkdirs() }
            cleanupOldCache(cacheDir)
            try {
                var nextChunkDeferred = async(Dispatchers.IO) {
                    synthesizeChunkWithFailover(chunks.first(), chosenVoice, cacheDir, 0)
                }

                for (idx in chunks.indices) {
                    if (!isActive) break
                    val audioFile = nextChunkDeferred.await()

                    // Start pre-fetching the next chunk in parallel while this chunk plays!
                    if (idx + 1 < chunks.size && isActive) {
                        nextChunkDeferred = async(Dispatchers.IO) {
                            synthesizeChunkWithFailover(chunks[idx + 1], chosenVoice, cacheDir, idx + 1)
                        }
                    }

                    if (audioFile == null || !audioFile.exists() || audioFile.length() < 128L) {
                        throw IllegalStateException("Voice server busy right now. Try again.")
                    }

                    _state.value = _state.value.copy(
                        activeMessageId = messageId,
                        isLoading = false,
                        isPlaying = true
                    )
                    playAudioFile(audioFile)
                    runCatching { audioFile.delete() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(tag, "Read aloud failed: ${e.message}")
                _state.value = _state.value.copy(
                    errorMessage = e.message ?: "Could not load voice audio right now."
                )
            } finally {
                releasePlayer()
                _state.value = _state.value.copy(
                    activeMessageId = null,
                    isLoading = false,
                    isPlaying = false
                )
            }
        }
    }

    private suspend fun synthesizeChunkWithFailover(
        chunk: String,
        voice: ReadAloudVoice,
        cacheDir: File,
        chunkIdx: Int
    ): File? = withContext(Dispatchers.IO) {
        val speaker = resolvePollySpeaker(chunk, voice)
        val outFile = File(cacheDir, "tts_${System.currentTimeMillis()}_$chunkIdx.mp3")

        // 1. Primary: Keyless Natural Polly Voice (ttsmp3)
        if (tryFetchTtsMp3(chunk, speaker, outFile)) {
            return@withContext outFile
        }

        // 2. Fallback A: Keyless SoundOfText
        val gVoice = resolveGoogleVoiceTag(chunk, voice)
        if (tryFetchSoundOfText(chunk.take(200), gVoice, outFile)) {
            return@withContext outFile
        }

        // 3. Fallback B: Keyless Translate MP3 Stream (short sub-chunks if needed)
        val langShort = gVoice.substringBefore("-").ifBlank { "en" }
        if (tryFetchTranslateTts(chunk.take(195), if (gVoice.equals("en-IN", true)) "en-IN" else langShort, outFile)) {
            return@withContext outFile
        }
        null
    }

    private fun tryFetchTtsMp3(text: String, speaker: String, dest: File): Boolean {
        return try {
            val form = FormBody.Builder()
                .add("msg", text)
                .add("lang", speaker)
                .add("source", "ttsmp3")
                .build()
            val req = Request.Builder()
                .url("https://ttsmp3.com/makemp3_new.php")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Origin", "https://ttsmp3.com")
                .header("Referer", "https://ttsmp3.com/")
                .post(form)
                .build()
            val mp3Url = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val err = json.optInt("Error", 1)
                val u = json.optString("URL").trim()
                if (err != 0 || !u.startsWith("https://")) return false
                u
            }
            downloadBinaryToFile(mp3Url, dest, referer = "https://ttsmp3.com/")
        } catch (e: Exception) {
            Log.w(tag, "ttsmp3 attempt failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun tryFetchSoundOfText(text: String, voiceCode: String, dest: File): Boolean {
        return try {
            val payload = JSONObject().apply {
                put("engine", "Google")
                put("data", JSONObject().apply {
                    put("text", text)
                    put("voice", voiceCode)
                })
            }
            val postReq = Request.Builder()
                .url("https://api.soundoftext.com/sounds")
                .header("Content-Type", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            val id = client.newCall(postReq).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val json = JSONObject(resp.body?.string().orEmpty())
                if (!json.optBoolean("success", false)) return false
                json.optString("id").trim()
            }
            if (id.isBlank()) return false

            for (attempt in 0 until 6) {
                Thread.sleep(if (attempt == 0) 350L else 550L)
                val getReq = Request.Builder()
                    .url("https://api.soundoftext.com/sounds/$id")
                    .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
                    .get()
                    .build()
                val location = client.newCall(getReq).execute().use { resp ->
                    if (!resp.isSuccessful) "" else {
                        val j = JSONObject(resp.body?.string().orEmpty())
                        if (j.optString("status") == "Done") j.optString("location").trim() else ""
                    }
                }
                if (location.startsWith("https://")) {
                    return downloadBinaryToFile(location, dest)
                }
            }
            false
        } catch (e: Exception) {
            Log.w(tag, "soundoftext attempt failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun tryFetchTranslateTts(text: String, tl: String, dest: File): Boolean {
        return try {
            val encoded = URLEncoder.encode(text, "UTF-8")
            val url = "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=$tl&q=$encoded"
            downloadBinaryToFile(url, dest)
        } catch (e: Exception) {
            Log.w(tag, "translate_tts attempt failed: ${e.javaClass.simpleName}")
            false
        }
    }

    private fun downloadBinaryToFile(url: String, dest: File, referer: String? = null): Boolean {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile)")
            .get()
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) return false
            val bytes = resp.body?.bytes() ?: return false
            if (bytes.size < 128) return false
            dest.writeBytes(bytes)
            return true
        }
    }

    private suspend fun playAudioFile(file: File) = suspendCancellableCoroutine<Unit> { cont ->
        releasePlayer()
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setDataSource(file.absolutePath)
            setOnCompletionListener {
                if (cont.isActive) cont.resume(Unit)
            }
            setOnErrorListener { _, what, extra ->
                if (cont.isActive) {
                    cont.resumeWith(Result.failure(IllegalStateException("Audio playback error ($what/$extra)")))
                }
                true
            }
        }
        mediaPlayer = player
        cont.invokeOnCancellation {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            if (mediaPlayer === player) mediaPlayer = null
        }
        try {
            player.prepare()
            player.start()
        } catch (e: Exception) {
            if (cont.isActive) cont.resumeWith(Result.failure(e))
        }
    }

    private fun releasePlayer() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    private fun cleanupOldCache(dir: File) {
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        dir.listFiles()?.forEach { f ->
            if (f.lastModified() < cutoff) runCatching { f.delete() }
        }
    }

    companion object {
        private val devanagariRegex = Regex("""[\u0900-\u097F]""")
        private val hinglishIndicatorRegex = Regex(
            """\b(kya|hai|hain|kaise|kaisa|aaj|khabar|samachar|batao|samjhao|chahiye|nahi|nhi|hoga|karo|krte|mein|me|aur|bhai|dost|accha|bahut|thoda|wala|vali)\b""",
            RegexOption.IGNORE_CASE
        )
        private val codeFenceRegex = Regex("""```[\s\S]*?```""")
        private val inlineCodeRegex = Regex("""`([^`]+)`""")
        private val markdownLinkRegex = Regex("""\[([^\]]+)]\(([^)]+)\)""")
        private val citationRegex = Regex("""\[\d+]""")
        private val urlRegex = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

        internal fun hasHindiOrHinglish(text: String): Boolean =
            devanagariRegex.containsMatchIn(text) || hinglishIndicatorRegex.findAll(text).count() >= 2

        internal fun resolvePollySpeaker(text: String, voice: ReadAloudVoice): String {
            voice.pollySpeaker?.let { return it }
            return if (hasHindiOrHinglish(text)) "Aditi" else "Joanna"
        }

        internal fun resolveGoogleVoiceTag(text: String, voice: ReadAloudVoice): String {
            return when {
                devanagariRegex.containsMatchIn(text) -> "hi-IN"
                voice == ReadAloudVoice.ADITI || hasHindiOrHinglish(text) -> "en-IN"
                voice == ReadAloudVoice.BRIAN -> "en-GB"
                else -> "en-US"
            }
        }

        internal fun cleanTextForSpeech(markdown: String): String {
            if (markdown.isBlank()) return ""
            var s = markdown
                .replace(codeFenceRegex, ". Code snippet included. ")
                .replace(inlineCodeRegex, "$1")
                .replace(markdownLinkRegex, "$1")
                .replace(citationRegex, "")
                .replace(urlRegex, "")
                .replace(Regex("""^[#>*\-•\s]+""", RegexOption.MULTILINE), "")
                .replace("**", "")
                .replace("__", "")
                .replace("~~", "")
                .replace("|", ", ")
            // Keep letters, digits, Devanagari, basic punctuation & spaces (drop emoji clutter for clean voice)
            s = s.replace(Regex("""[^\p{L}\p{N}\u0900-\u097F.,!?;:'"()\-/\n\s]"""), " ")
            return s.replace(Regex("""\s+"""), " ").trim()
        }

        internal fun splitIntoSpeechChunks(cleanText: String, maxChunkChars: Int = 420): List<String> {
            val clean = cleanText.trim()
            if (clean.isEmpty()) return emptyList()
            if (clean.length <= maxChunkChars) return listOf(clean)

            val sentences = clean.split(Regex("""(?<=[.!?।])\s+"""))
            val out = mutableListOf<String>()
            val current = StringBuilder()

            fun flush() {
                val txt = current.toString().trim()
                if (txt.isNotEmpty()) out += txt
                current.setLength(0)
            }

            for (rawSentence in sentences) {
                val sentence = rawSentence.trim()
                if (sentence.isEmpty()) continue
                if (sentence.length > maxChunkChars) {
                    flush()
                    var remaining = sentence
                    while (remaining.length > maxChunkChars) {
                        val cut = remaining.lastIndexOf(' ', maxChunkChars).let {
                            if (it > maxChunkChars / 2) it else maxChunkChars
                        }
                        out += remaining.substring(0, cut).trim()
                        remaining = remaining.substring(cut).trim()
                    }
                    if (remaining.isNotEmpty()) current.append(remaining)
                } else if (current.length + sentence.length + 1 > maxChunkChars) {
                    flush()
                    current.append(sentence)
                } else {
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(sentence)
                }
            }
            flush()
            return out
        }
    }
}
