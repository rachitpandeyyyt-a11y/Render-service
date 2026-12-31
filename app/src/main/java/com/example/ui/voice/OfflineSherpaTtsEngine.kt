package com.example.ui.voice

import android.content.Context
import android.content.res.AssetManager
import android.util.Log
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream

/**
 * Bundled offline neural TTS engine powered by Sherpa-ONNX + Piper VITS INT8 models
 * shipped directly inside app/src/main/assets/anaya_tts/ (zero external downloads needed).
 *
 * Models included:
 *  - hi_priyamvada (~18 MB): Natural Hindi / Hinglish female neural voice
 *  - en_amy (~18 MB): Warm English female neural voice
 */
class OfflineSherpaTtsEngine(context: Context) {

    private val appContext = context.applicationContext
    private val lock = Any()
    private val engines = mutableMapOf<String, OfflineTts>()
    private val failedModels = mutableSetOf<String>()

    @Volatile
    private var espeakDirReady: File? = null

    fun isAvailableFor(voiceId: String): Boolean {
        val modelKey = resolveModelKey(voiceId, sampleText = "")
        return !failedModels.contains(modelKey)
    }

    /**
     * Synthesizes [text] into a temporary PCM WAV file on disk.
     * Must be called from a background thread (Dispatchers.IO).
     */
    fun synthesizeToWav(
        text: String,
        voiceId: String,
        speed: Float = 1.0f
    ): File? {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return null
        val modelKey = resolveModelKey(voiceId, cleanText)
        if (failedModels.contains(modelKey)) return null

        return synchronized(lock) {
            try {
                val tts = getOrLoadEngine(modelKey) ?: return@synchronized null
                val safeSpeed = speed.coerceIn(0.75f, 1.45f)
                val audio = tts.generate(text = cleanText, sid = 0, speed = safeSpeed)
                if (audio.samples.isEmpty()) return@synchronized null

                val outDir = File(appContext.cacheDir, "tts_cache").apply { mkdirs() }
                val outFile = File(outDir, "anaya_offline_${System.currentTimeMillis()}.wav")
                val saved = audio.save(outFile.absolutePath)
                if (saved && outFile.exists() && outFile.length() > 256L) {
                    outFile
                } else {
                    outFile.delete()
                    null
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Offline synthesis failed for $modelKey: ${t.message}", t)
                null
            }
        }
    }

    fun release() {
        synchronized(lock) {
            engines.values.forEach { tts ->
                runCatching { tts.release() }
            }
            engines.clear()
        }
    }

    private fun resolveModelKey(voiceId: String, sampleText: String): String {
        return when (voiceId.trim().lowercase()) {
            VOICE_OFFLINE_AMY, "amy", "joanna", "matthew", "brian", "en-in-hd" -> MODEL_EN_AMY
            VOICE_OFFLINE_PRIYAMVADA, "aditi", "raveena", "hindi-hd" -> {
                if (sampleText.isNotEmpty() && !containsDevanagari(sampleText) && looksPureEnglish(sampleText)) {
                    // Use Hindi voice for Hinglish words too, or English Amy for crisp pure English.
                    MODEL_EN_AMY
                } else {
                    MODEL_HI_PRIYAMVADA
                }
            }
            else -> MODEL_HI_PRIYAMVADA
        }
    }

    private fun containsDevanagari(text: String): Boolean =
        text.any { ch -> ch in '\u0900'..'\u097F' }

    private fun looksPureEnglish(text: String): Boolean {
        val lower = text.lowercase()
        val hinglishHints = listOf(
            " hai", " hoon", " hu ", " kaise", " kaisi", " kya ", " mera", " meri",
            " tum ", " aap ", " jaan", " dost", " yaar", " accha", " achha", " nahi",
            " nhi", " kar ", " karo", " karna", " batao", " suno", " main ", " mein ",
            " bhai", " bahut", " bohot", " pyaar", " dil ", " khush", " theek"
        )
        val padded = " $lower "
        return hinglishHints.none { padded.contains(it) }
    }

    private fun getOrLoadEngine(modelKey: String): OfflineTts? {
        engines[modelKey]?.let { return it }
        if (failedModels.contains(modelKey)) return null

        val espeakDir = ensureEspeakDataCopied() ?: run {
            failedModels.add(modelKey)
            return null
        }

        val assetFolder = "anaya_tts/$modelKey"
        val assetModelPath = "$assetFolder/model.onnx"
        val assetTokensPath = "$assetFolder/tokens.txt"

        // Fast path: load model & tokens directly from APK assets, espeak-ng-data from filesDir
        val fromAssets = runCatching {
            val vitsConfig = OfflineTtsVitsModelConfig(
                model = assetModelPath,
                tokens = assetTokensPath,
                dataDir = espeakDir.absolutePath,
                noiseScale = 0.667f,
                noiseScaleW = 0.8f,
                lengthScale = 1.0f
            )
            val modelConfig = OfflineTtsModelConfig(
                vits = vitsConfig,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
            val ttsConfig = OfflineTtsConfig(
                model = modelConfig,
                maxNumSentences = 2,
                silenceScale = 0.25f
            )
            OfflineTts(assetManager = appContext.assets, config = ttsConfig)
        }.onFailure {
            Log.w(TAG, "Asset-direct load failed for $modelKey, retrying via copied file: ${it.message}")
        }.getOrNull()

        if (fromAssets != null) {
            engines[modelKey] = fromAssets
            return fromAssets
        }

        // Fallback path: copy model.onnx & tokens.txt once into filesDir and load with assetManager=null
        val fromDisk = runCatching {
            val localDir = File(appContext.filesDir, assetFolder).apply { mkdirs() }
            val localModel = File(localDir, "model.onnx")
            val localTokens = File(localDir, "tokens.txt")
            copyAssetIfMissing(appContext.assets, assetModelPath, localModel)
            copyAssetIfMissing(appContext.assets, assetTokensPath, localTokens)

            val vitsConfig = OfflineTtsVitsModelConfig(
                model = localModel.absolutePath,
                tokens = localTokens.absolutePath,
                dataDir = espeakDir.absolutePath,
                noiseScale = 0.667f,
                noiseScaleW = 0.8f,
                lengthScale = 1.0f
            )
            val modelConfig = OfflineTtsModelConfig(
                vits = vitsConfig,
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
            val ttsConfig = OfflineTtsConfig(
                model = modelConfig,
                maxNumSentences = 2,
                silenceScale = 0.25f
            )
            OfflineTts(assetManager = null, config = ttsConfig)
        }.onFailure {
            Log.e(TAG, "Disk load failed for $modelKey: ${it.message}", it)
        }.getOrNull()

        return if (fromDisk != null) {
            engines[modelKey] = fromDisk
            fromDisk
        } else {
            failedModels.add(modelKey)
            null
        }
    }

    private fun ensureEspeakDataCopied(): File? {
        espeakDirReady?.let { if (it.exists() && File(it, "phondata").exists()) return it }
        return runCatching {
            val targetDir = File(appContext.filesDir, "anaya_tts/espeak-ng-data")
            val sentinel = File(targetDir, "phondata")
            if (!sentinel.exists()) {
                copyAssetDirectory(appContext.assets, "anaya_tts/espeak-ng-data", targetDir)
            }
            espeakDirReady = targetDir
            targetDir
        }.onFailure {
            Log.e(TAG, "Failed to unpack espeak-ng-data: ${it.message}", it)
        }.getOrNull()
    }

    private fun copyAssetDirectory(assets: AssetManager, assetPath: String, destDir: File) {
        val entries = assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            copyAssetIfMissing(assets, assetPath, destDir)
            return
        }
        destDir.mkdirs()
        for (entry in entries) {
            val childAsset = "$assetPath/$entry"
            val childDest = File(destDir, entry)
            val subEntries = assets.list(childAsset).orEmpty()
            if (subEntries.isEmpty()) {
                copyAssetIfMissing(assets, childAsset, childDest)
            } else {
                copyAssetDirectory(assets, childAsset, childDest)
            }
        }
    }

    private fun copyAssetIfMissing(assets: AssetManager, assetPath: String, destFile: File) {
        if (destFile.exists() && destFile.length() > 0L) return
        destFile.parentFile?.mkdirs()
        assets.open(assetPath).use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
    }

    companion object {
        private const val TAG = "OfflineSherpaTts"
        const val VOICE_OFFLINE_PRIYAMVADA = "offline_priyamvada"
        const val VOICE_OFFLINE_AMY = "offline_amy"
        private const val MODEL_HI_PRIYAMVADA = "hi_priyamvada"
        private const val MODEL_EN_AMY = "en_amy"
    }
}
