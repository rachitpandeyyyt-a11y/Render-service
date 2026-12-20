package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LanguageOption(
    val name: String,
    val code: String
)

data class TranslationResult(
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val detectedSourceLang: String = sourceLang,
    val matchQuality: Int = 98
)

data class DictionaryDefinition(
    val partOfSpeech: String,
    val definition: String,
    val example: String?
)

data class DictionaryEntry(
    val word: String,
    val phonetic: String,
    val audioUrl: String?,
    val origin: String? = null,
    val definitions: List<DictionaryDefinition>,
    val synonyms: List<String>,
    val antonyms: List<String> = emptyList()
)

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(val message: String) : ApiResult<Nothing>
}

/**
 * Direct-only online language API client (never routes through Render, zero API keys in APK):
 * - Translation: Public Google Translate endpoint -> filtered MyMemory fallback
 * - Dictionary: Free Dictionary API (https://api.dictionaryapi.dev)
 */
class LanguageApiService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(14, TimeUnit.SECONDS)
        .build()

    val supportedLanguages: List<LanguageOption> = listOf(
        LanguageOption("Auto Detect", "auto"),
        LanguageOption("English", "en"),
        LanguageOption("Hindi", "hi"),
        LanguageOption("Bengali", "bn"),
        LanguageOption("Marathi", "mr"),
        LanguageOption("Tamil", "ta"),
        LanguageOption("Telugu", "te"),
        LanguageOption("Gujarati", "gu"),
        LanguageOption("Punjabi", "pa"),
        LanguageOption("Urdu", "ur"),
        LanguageOption("Spanish", "es"),
        LanguageOption("French", "fr"),
        LanguageOption("German", "de"),
        LanguageOption("Arabic", "ar"),
        LanguageOption("Japanese", "ja"),
        LanguageOption("Korean", "ko"),
        LanguageOption("Portuguese", "pt"),
        LanguageOption("Italian", "it"),
        LanguageOption("Russian", "ru"),
        LanguageOption("Chinese", "zh-CN")
    )

    suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String
    ): ApiResult<TranslationResult> = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return@withContext ApiResult.Error("Please enter text to translate.")
        }
        val cleanTarget = if (targetCode == "auto") "en" else targetCode
        if (sourceCode != "auto" && sourceCode == cleanTarget) {
            return@withContext ApiResult.Success(
                TranslationResult(trimmed, sourceCode, cleanTarget, sourceCode, 100)
            )
        }

        var hadNetworkError = false

        // 1. Primary: Public fast neural translation endpoint (direct, no Render hop)
        try {
            val result = translateViaPublicEndpoint(trimmed, sourceCode, cleanTarget)
            if (result != null) return@withContext ApiResult.Success(result)
        } catch (_: IOException) {
            hadNetworkError = true
        } catch (_: Exception) {
            // Fall through to secondary engine
        }

        // 2. Fallback: Filtered MyMemory public API (direct, skips poisoned Public Web entries)
        if (sourceCode != "auto") {
            try {
                val result = translateViaMyMemoryFiltered(trimmed, sourceCode, cleanTarget)
                if (result != null) return@withContext ApiResult.Success(result)
            } catch (_: IOException) {
                hadNetworkError = true
            } catch (_: Exception) {
                // Handled below
            }
        }

        if (hadNetworkError) {
            ApiResult.Error("Could not reach translation service. Check your internet and try again.")
        } else {
            ApiResult.Error("Translation service is busy right now. Please try again in a moment.")
        }
    }

    private fun translateViaPublicEndpoint(
        text: String,
        sourceCode: String,
        targetCode: String
    ): TranslationResult? {
        val encoded = URLEncoder.encode(text.take(1500), "UTF-8")
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sourceCode&tl=$targetCode&dt=t&q=$encoded"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) RojKit/1.0")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.string().orEmpty().trim()
            if (body.isEmpty() || body.startsWith("<")) return null
            val root = JSONArray(body)
            val segments = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                if (piece.isNotEmpty()) sb.append(piece)
            }
            val translated = sb.toString().trim()
            if (translated.isEmpty()) return null
            val detected = root.optString(2, sourceCode).ifBlank { sourceCode }
            return TranslationResult(
                translatedText = translated,
                sourceLang = sourceCode,
                targetLang = targetCode,
                detectedSourceLang = detected,
                matchQuality = 99
            )
        }
    }

    private fun translateViaMyMemoryFiltered(
        text: String,
        sourceCode: String,
        targetCode: String
    ): TranslationResult? {
        val encoded = URLEncoder.encode(text.take(500), "UTF-8")
        val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$sourceCode|$targetCode&mt=1"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            val body = res.body?.string().orEmpty()
            val json = JSONObject(body)
            val status = json.optInt("responseStatus", 200)
            if (status != 200) return null

            val matches = json.optJSONArray("matches")
            var bestText = ""
            var bestScore = -1.0
            var bestQuality = 0

            if (matches != null) {
                for (i in 0 until matches.length()) {
                    val m = matches.optJSONObject(i) ?: continue
                    val candidate = m.optString("translation", "").trim()
                    if (candidate.isEmpty()) continue
                    if (isSuspiciousTranslation(text, candidate)) continue

                    val createdBy = m.optString("created-by", "")
                    val isPublicWeb = createdBy.equals("Public Web", ignoreCase = true)
                    val isMachine = createdBy.equals("MT!", ignoreCase = true)
                    val matchVal = m.optDouble("match", 0.0)
                    val qualityVal = m.optString("quality", "0").toDoubleOrNull() ?: 0.0

                    // Heavily deprioritize unverified "Public Web" crowd entries that can be poisoned
                    val trustBonus = when {
                        isMachine -> 1.0
                        createdBy.contains("Corpora", ignoreCase = true) -> 0.7
                        isPublicWeb -> -0.5
                        else -> 0.4
                    }
                    val score = matchVal + trustBonus + (qualityVal / 500.0)
                    if (score > bestScore) {
                        bestScore = score
                        bestText = candidate
                        bestQuality = (matchVal * 100).toInt().coerceIn(50, 99)
                    }
                }
            }

            if (bestText.isEmpty()) {
                val dataObj = json.optJSONObject("responseData")
                val fallback = dataObj?.optString("translatedText", "").orEmpty().trim()
                if (fallback.isNotEmpty() && !isSuspiciousTranslation(text, fallback)) {
                    bestText = fallback
                    bestQuality = ((dataObj?.optDouble("match", 0.7) ?: 0.7) * 100).toInt().coerceIn(50, 95)
                }
            }
            if (bestText.isEmpty()) return null
            return TranslationResult(
                translatedText = bestText,
                sourceLang = sourceCode,
                targetLang = targetCode,
                detectedSourceLang = sourceCode,
                matchQuality = bestQuality
            )
        }
    }

    private fun isSuspiciousTranslation(source: String, candidate: String): Boolean {
        val lower = candidate.lowercase()
        if (lower.contains("mymemory warning") || lower.contains("invalid language pair")) return true
        if (lower.contains("हिंदी अर्थ") && !source.lowercase().contains("meaning")) return true
        if (lower == "प्यार वह जगह है जहाँ आप इसे पाते हैं" && !source.lowercase().contains("love")) return true
        return false
    }

    suspend fun lookupWord(word: String): ApiResult<DictionaryEntry> = withContext(Dispatchers.IO) {
        val clean = word.trim().lowercase().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) {
            return@withContext ApiResult.Error("Please enter a word to search.")
        }
        try {
            // Path segment requires %20 rather than + for multi-word dictionary terms
            val encodedWord = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$encodedWord"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    return@withContext ApiResult.Error("No definition found for \"$clean\". Try checking the spelling.")
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Error("Dictionary error (HTTP ${response.code}). Please try again.")
                }
                val array = JSONArray(body)
                if (array.length() == 0) {
                    return@withContext ApiResult.Error("No definition found for \"$clean\".")
                }
                val first = array.getJSONObject(0)
                val displayWord = first.optString("word", clean)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                var phonetic = first.optString("phonetic", "").trim()
                val origin = first.optString("origin", "").trim().takeIf { it.isNotBlank() }
                var audioUrl: String? = null

                val phonetics = first.optJSONArray("phonetics")
                if (phonetics != null) {
                    for (i in 0 until phonetics.length()) {
                        val p = phonetics.optJSONObject(i) ?: continue
                        if (phonetic.isBlank()) {
                            phonetic = p.optString("text", "").trim()
                        }
                        val rawAudio = p.optString("audio", "").trim()
                        val normalizedAudio = when {
                            rawAudio.startsWith("https://") -> rawAudio
                            rawAudio.startsWith("http://") -> rawAudio.replaceFirst("http://", "https://")
                            rawAudio.startsWith("//") -> "https:$rawAudio"
                            else -> ""
                        }
                        if (audioUrl == null && normalizedAudio.isNotEmpty()) {
                            audioUrl = normalizedAudio
                        }
                    }
                }

                val defs = mutableListOf<DictionaryDefinition>()
                val synonymsSet = linkedSetOf<String>()
                val antonymsSet = linkedSetOf<String>()
                val meanings = first.optJSONArray("meanings")
                if (meanings != null) {
                    for (m in 0 until meanings.length()) {
                        val meaning = meanings.optJSONObject(m) ?: continue
                        val pos = meaning.optString("partOfSpeech", "").trim()
                        val synArr = meaning.optJSONArray("synonyms")
                        if (synArr != null) {
                            for (s in 0 until minOf(synArr.length(), 10)) {
                                synArr.optString(s).trim().takeIf { it.isNotBlank() }?.let(synonymsSet::add)
                            }
                        }
                        val antArr = meaning.optJSONArray("antonyms")
                        if (antArr != null) {
                            for (a in 0 until minOf(antArr.length(), 8)) {
                                antArr.optString(a).trim().takeIf { it.isNotBlank() }?.let(antonymsSet::add)
                            }
                        }
                        val defArr = meaning.optJSONArray("definitions")
                        if (defArr != null) {
                            for (d in 0 until minOf(defArr.length(), 3)) {
                                val defObj = defArr.optJSONObject(d) ?: continue
                                val text = defObj.optString("definition", "").trim()
                                val example = defObj.optString("example", "").trim().takeIf { it.isNotBlank() }
                                if (text.isNotBlank()) {
                                    defs.add(DictionaryDefinition(pos, text, example))
                                }
                                val dSyns = defObj.optJSONArray("synonyms")
                                if (dSyns != null) {
                                    for (s in 0 until minOf(dSyns.length(), 5)) {
                                        dSyns.optString(s).trim().takeIf { it.isNotBlank() }?.let(synonymsSet::add)
                                    }
                                }
                                val dAnts = defObj.optJSONArray("antonyms")
                                if (dAnts != null) {
                                    for (a in 0 until minOf(dAnts.length(), 4)) {
                                        dAnts.optString(a).trim().takeIf { it.isNotBlank() }?.let(antonymsSet::add)
                                    }
                                }
                            }
                        }
                    }
                }
                if (defs.isEmpty()) {
                    return@withContext ApiResult.Error("No definitions returned for \"$clean\".")
                }
                ApiResult.Success(
                    DictionaryEntry(
                        word = displayWord,
                        phonetic = phonetic,
                        audioUrl = audioUrl,
                        origin = origin,
                        definitions = defs.take(8),
                        synonyms = synonymsSet.take(12),
                        antonyms = antonymsSet.take(10)
                    )
                )
            }
        } catch (_: IOException) {
            ApiResult.Error("No internet connection. Please check your network and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Dictionary lookup failed.")
        }
    }
}
