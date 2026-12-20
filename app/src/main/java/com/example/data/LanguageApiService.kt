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
    val matchQuality: Int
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
    val definitions: List<DictionaryDefinition>,
    val synonyms: List<String>
)

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Error(val message: String) : ApiResult<Nothing>
}

/**
 * Real online utility API client (no API key required):
 * - Translation: MyMemory Translated API (https://api.mymemory.translated.net)
 * - Dictionary: Free Dictionary API (https://api.dictionaryapi.dev)
 */
class LanguageApiService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val supportedLanguages: List<LanguageOption> = listOf(
        LanguageOption("English", "en"),
        LanguageOption("Hindi", "hi"),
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
        if (sourceCode == targetCode) {
            return@withContext ApiResult.Success(
                TranslationResult(trimmed, sourceCode, targetCode, 100)
            )
        }
        try {
            val encodedText = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encodedText&langpair=$sourceCode|$targetCode"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Error("Translation service error (HTTP ${response.code}).")
                }
                val json = JSONObject(body)
                val status = json.optInt("responseStatus", 200)
                val dataObj = json.optJSONObject("responseData")
                val translated = dataObj?.optString("translatedText").orEmpty()
                if (status != 200 || translated.isBlank()) {
                    val details = json.optString("responseDetails").ifBlank { "Could not translate text." }
                    return@withContext ApiResult.Error(details)
                }
                val match = (dataObj?.optDouble("match", 0.0)?.times(100))?.toInt() ?: 0
                ApiResult.Success(
                    TranslationResult(
                        translatedText = translated,
                        sourceLang = sourceCode,
                        targetLang = targetCode,
                        matchQuality = match.coerceIn(0, 100)
                    )
                )
            }
        } catch (_: IOException) {
            ApiResult.Error("No internet connection. Please check your network and try again.")
        } catch (e: Exception) {
            ApiResult.Error(e.localizedMessage ?: "Translation failed.")
        }
    }

    suspend fun lookupWord(word: String): ApiResult<DictionaryEntry> = withContext(Dispatchers.IO) {
        val clean = word.trim().lowercase()
        if (clean.isEmpty()) {
            return@withContext ApiResult.Error("Please enter a word to search.")
        }
        try {
            val encodedWord = URLEncoder.encode(clean, "UTF-8")
            val url = "https://api.dictionaryapi.dev/api/v2/entries/en/$encodedWord"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    return@withContext ApiResult.Error("No definition found for \"$clean\".")
                }
                if (!response.isSuccessful) {
                    return@withContext ApiResult.Error("Dictionary error (HTTP ${response.code}).")
                }
                val array = JSONArray(body)
                if (array.length() == 0) {
                    return@withContext ApiResult.Error("No definition found for \"$clean\".")
                }
                val first = array.getJSONObject(0)
                val displayWord = first.optString("word", clean)
                    .replaceFirstChar { it.uppercase() }
                var phonetic = first.optString("phonetic", "")
                var audioUrl: String? = null
                val phonetics = first.optJSONArray("phonetics")
                if (phonetics != null) {
                    for (i in 0 until phonetics.length()) {
                        val p = phonetics.optJSONObject(i) ?: continue
                        if (phonetic.isBlank()) {
                            phonetic = p.optString("text", "")
                        }
                        val audio = p.optString("audio", "")
                        if (audioUrl == null && audio.startsWith("http")) {
                            audioUrl = audio
                        }
                    }
                }
                val defs = mutableListOf<DictionaryDefinition>()
                val synonymsSet = linkedSetOf<String>()
                val meanings = first.optJSONArray("meanings")
                if (meanings != null) {
                    for (m in 0 until meanings.length()) {
                        val meaning = meanings.optJSONObject(m) ?: continue
                        val pos = meaning.optString("partOfSpeech", "")
                        val synArr = meaning.optJSONArray("synonyms")
                        if (synArr != null) {
                            for (s in 0 until minOf(synArr.length(), 8)) {
                                synonymsSet.add(synArr.getString(s))
                            }
                        }
                        val defArr = meaning.optJSONArray("definitions")
                        if (defArr != null) {
                            for (d in 0 until minOf(defArr.length(), 2)) {
                                val defObj = defArr.optJSONObject(d) ?: continue
                                val text = defObj.optString("definition", "")
                                val example = defObj.optString("example", "").takeIf { it.isNotBlank() }
                                if (text.isNotBlank()) {
                                    defs.add(DictionaryDefinition(pos, text, example))
                                }
                                val dSyns = defObj.optJSONArray("synonyms")
                                if (dSyns != null) {
                                    for (s in 0 until minOf(dSyns.length(), 4)) {
                                        synonymsSet.add(dSyns.getString(s))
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
                        definitions = defs.take(6),
                        synonyms = synonymsSet.take(10)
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
