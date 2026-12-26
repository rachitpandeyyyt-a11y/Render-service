package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class WebSource(
    val index: Int,
    val title: String,
    val url: String,
    val domain: String,
    val snippet: String = "",
    val publishedAt: String = "",
    val isNews: Boolean = false
)

enum class WebSearchPreference(val label: String) {
    AUTO("Auto"),
    ALWAYS_ON("Always On"),
    OFF("Off")
}

data class WebSearchBundle(
    val query: String,
    val isNewsQuery: Boolean,
    val sources: List<WebSource>,
    val contextBlock: String
)

object WebSearchDetector {
    private val newsKeywordsRegex = Regex(
        """\b(news|headline|headlines|breaking|khabar|khabrein|taaza|taza|samachar|update|updates|happening|trending|viral|election|budget|parliament|cricket|ipl|match|score|scores|world\s+cup|tournament|sensex|nifty|stock|share\s+price|bitcoin|crypto|gold\s+rate|silver\s+rate|weather|mausam|temperature|forecast|release\s+date|launched|launch|announced|winner|won|result|results)\b""",
        RegexOption.IGNORE_CASE
    )

    private val liveTimeKeywordsRegex = Regex(
        """\b(today|today's|tonight|yesterday|this\s+week|this\s+month|this\s+year|right\s+now|currently|current|latest|recent|recently|live|aaj|abhi|kal|hal\s+hi|new|newest|2025|2026|2027|who\s+is\s+the\s+(president|pm|prime\s+minister|ceo|chief\s+minister|cm|captain|governor|winner|champion)|kaun\s+hai|kya\s+chal\s+raha|price\s+of|rate\s+of|net\s+worth|standings|points\s+table)\b""",
        RegexOption.IGNORE_CASE
    )

    private val genericNewsOnlyRegex = Regex(
        """^(?:(?:today(?:'?s)?|latest|breaking|top|aaj(?:\s+ki)?|taaza|taza|current|world|india)\s+)*(?:news|headlines|khabar|khabrein|samachar|updates?)(?:\s+(?:batao|do|de|please|pls|bhai|bro|in\s+hindi|in\s+english|in\s+hinglish|today|kya\s+hai))*\s*[?!.]*$""",
        RegexOption.IGNORE_CASE
    )

    private val conversationalNoiseRegex = Regex(
        """\b(batao|bataye|bata|samjhao|kya\s+hai|kya\s+hua|kaun\s+hai|konsa|kaunsa|please|pls|bhai|bro|hey|hi|rojkit|can\s+you|tell\s+me|give\s+me|show\s+me|search\s+for|search\s+the\s+web\s+for|look\s+up|find\s+out|verify\s+with\s+web)\b""",
        RegexOption.IGNORE_CASE
    )

    private val followUpReferenceRegex = Regex(
        """\b(previous\s+answer|above\s+answer|verify|source|sources|fact\s+check|is\s+this\s+true)\b""",
        RegexOption.IGNORE_CASE
    )

    fun isNewsQuery(prompt: String): Boolean =
        newsKeywordsRegex.containsMatchIn(prompt) || genericNewsOnlyRegex.matches(prompt.trim())

    fun isGenericHeadlinesRequest(prompt: String): Boolean =
        genericNewsOnlyRegex.matches(prompt.trim())

    fun shouldAutoSearch(prompt: String, mode: AiChatMode): Boolean {
        val clean = prompt.trim()
        if (clean.length < 4) return false
        if (mode == AiChatMode.WEB_SEARCH) return true
        // Coding / writing tasks generally shouldn't trigger search unless live info is explicitly requested.
        if (mode == AiChatMode.CODER || mode == AiChatMode.WRITER) {
            return newsKeywordsRegex.containsMatchIn(clean) && !AiChatHelpers.isCodingRequest(clean)
        }
        if (AiChatHelpers.isCodingRequest(clean) && !isNewsQuery(clean)) return false
        return newsKeywordsRegex.containsMatchIn(clean) || liveTimeKeywordsRegex.containsMatchIn(clean)
    }

    fun buildSearchQuery(prompt: String, recentHistory: List<ChatMessage> = emptyList()): String {
        val clean = prompt.trim()
        if (isGenericHeadlinesRequest(clean)) {
            return "India world top breaking news headlines today"
        }
        // If user tapped "Verify with Web" or asked a follow-up reference, anchor query to last user question.
        val effectiveBase = if (followUpReferenceRegex.containsMatchIn(clean) && clean.length < 70) {
            val prevUser = recentHistory.lastOrNull { it.isUser && it.text.trim() != clean }?.text.orEmpty()
            if (prevUser.isNotBlank()) prevUser else clean
        } else {
            clean
        }
        val stripped = effectiveBase
            .replace(Regex("""\[[^\]]+\]"""), " ")
            .replace(conversationalNoiseRegex, " ")
            .replace(Regex("""[?!.,;:"'()]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        val chosen = if (stripped.length >= 4) stripped else effectiveBase.replace(Regex("""\s+"""), " ").trim()
        return chosen.take(140)
    }
}

class WebSearchService {
    private val tag = "RojKitWebSearch"

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 6, readSec = 8, writeSec = 6)
    }

    suspend fun search(
        rawPrompt: String,
        recentHistory: List<ChatMessage> = emptyList(),
        serverEpochMs: Long? = null,
        maxSources: Int = 7
    ): WebSearchBundle = withContext(Dispatchers.IO) {
        val cleanPrompt = rawPrompt.trim()
        val query = WebSearchDetector.buildSearchQuery(cleanPrompt, recentHistory)
        val isNews = WebSearchDetector.isNewsQuery(cleanPrompt) || WebSearchDetector.isNewsQuery(query)
        val isHeadlines = WebSearchDetector.isGenericHeadlinesRequest(cleanPrompt)

        val collected = coroutineScope {
            val newsDeferred = async {
                withTimeoutOrNull(4500L) {
                    if (isHeadlines) {
                        fetchGoogleNewsTopHeadlines() + fetchGoogleNewsSearch("world breaking news today", limit = 4)
                    } else if (isNews) {
                        fetchGoogleNewsSearch(query, limit = 6)
                    } else {
                        fetchGoogleNewsSearch(query, limit = 3)
                    }
                }.orEmpty()
            }
            val ddgHtmlDeferred = async {
                withTimeoutOrNull(4800L) {
                    if (isHeadlines) emptyList() else fetchDuckDuckGoHtml(query, limit = 5)
                }.orEmpty()
            }
            val wikiDeferred = async {
                withTimeoutOrNull(3800L) {
                    if (isHeadlines) emptyList() else fetchWikipediaSearch(query, limit = 2)
                }.orEmpty()
            }
            val ddgInstantDeferred = async {
                withTimeoutOrNull(3500L) {
                    if (isHeadlines) emptyList() else fetchDuckDuckGoInstantAnswer(query)
                }.orEmpty()
            }

            val merged = mutableListOf<WebSource>()
            if (isNews) {
                merged += newsDeferred.await()
                merged += ddgInstantDeferred.await()
                merged += ddgHtmlDeferred.await()
                merged += wikiDeferred.await()
            } else {
                merged += ddgInstantDeferred.await()
                merged += ddgHtmlDeferred.await()
                merged += newsDeferred.await()
                merged += wikiDeferred.await()
            }
            merged
        }

        val deduped = deduplicateSources(collected, maxSources)
        val contextBlock = formatContextBlock(
            query = query,
            isNews = isNews,
            sources = deduped,
            epochMs = serverEpochMs ?: System.currentTimeMillis()
        )
        WebSearchBundle(
            query = query,
            isNewsQuery = isNews,
            sources = deduped,
            contextBlock = contextBlock
        )
    }

    private fun fetchGoogleNewsTopHeadlines(limit: Int = 6): List<WebSource> {
        val url = "https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en"
        return fetchGoogleNewsRss(url, limit)
    }

    private fun fetchGoogleNewsSearch(query: String, limit: Int = 5): List<WebSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://news.google.com/rss/search?q=$encoded&hl=en-IN&gl=IN&ceid=IN:en"
        return fetchGoogleNewsRss(url, limit)
    }

    private fun fetchGoogleNewsRss(url: String, limit: Int): List<WebSource> {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .header("Accept", "application/rss+xml, application/xml, text/xml")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val xml = resp.body?.string().orEmpty()
                if (xml.isBlank()) return emptyList()
                parseGoogleNewsRssXml(xml, limit)
            }
        } catch (e: Exception) {
            Log.w(tag, "Google News RSS failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    private fun fetchDuckDuckGoHtml(query: String, limit: Int): List<WebSource> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://html.duckduckgo.com/html/?q=$encoded"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "en-US,en;q=0.9")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val html = resp.body?.string().orEmpty()
                if (html.isBlank()) return emptyList()
                parseDuckDuckGoHtml(html, limit)
            }
        } catch (e: Exception) {
            Log.w(tag, "DDG HTML failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    private fun fetchDuckDuckGoInstantAnswer(query: String): List<WebSource> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RojKitApp/1.6")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return emptyList()
                val json = JSONObject(raw)
                val out = mutableListOf<WebSource>()
                val abstractText = json.optString("AbstractText").trim()
                val abstractUrl = json.optString("AbstractURL").trim()
                val heading = json.optString("Heading").trim()
                if (abstractText.isNotBlank() && isValidHttpUrl(abstractUrl)) {
                    out += WebSource(
                        index = 0,
                        title = heading.ifBlank { query },
                        url = abstractUrl,
                        domain = extractDomain(abstractUrl),
                        snippet = abstractText.take(260),
                        isNews = false
                    )
                }
                val answer = json.optString("Answer").trim()
                if (answer.isNotBlank() && out.isEmpty()) {
                    out += WebSource(
                        index = 0,
                        title = "$query — Quick Fact",
                        url = "https://duckduckgo.com/?q=${URLEncoder.encode(query, "UTF-8")}",
                        domain = "duckduckgo.com",
                        snippet = answer.take(240),
                        isNews = false
                    )
                }
                out
            }
        } catch (e: Exception) {
            Log.w(tag, "DDG IA failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    private fun fetchWikipediaSearch(query: String, limit: Int): List<WebSource> {
        return try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&utf8=&format=json&srlimit=$limit"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "RojKitApp/1.6 (https://rojkit.app)")
                .get()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val arr = json.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
                val out = mutableListOf<WebSource>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim()
                    if (title.isBlank()) continue
                    val snippet = stripHtml(item.optString("snippet")).take(220)
                    val articleSlug = URLEncoder.encode(title.replace(" ", "_"), "UTF-8")
                    out += WebSource(
                        index = 0,
                        title = title,
                        url = "https://en.wikipedia.org/wiki/$articleSlug",
                        domain = "en.wikipedia.org",
                        snippet = snippet,
                        isNews = false
                    )
                }
                out
            }
        } catch (e: Exception) {
            Log.w(tag, "Wikipedia search failed: ${e.javaClass.simpleName}")
            emptyList()
        }
    }

    companion object {
        private val ddgResultBlockRegex = Regex(
            """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val ddgSnippetRegex = Regex(
            """<a[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</a>|<div[^>]*class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</div>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        private val rssItemRegex = Regex("""<item\b[^>]*>(.*?)</item>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val rssTitleRegex = Regex("""<title\b[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val rssLinkRegex = Regex("""<link\b[^>]*>(.*?)</link>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val rssPubDateRegex = Regex("""<pubDate\b[^>]*>(.*?)</pubDate>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val rssDescRegex = Regex("""<description\b[^>]*>(.*?)</description>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val rssSourceRegex = Regex("""<source\b[^>]*url="([^"]*)"[^>]*>(.*?)</source>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

        internal fun parseGoogleNewsRssXml(xml: String, limit: Int = 6): List<WebSource> {
            val out = mutableListOf<WebSource>()
            for (match in rssItemRegex.findAll(xml)) {
                if (out.size >= limit) break
                val block = match.groupValues[1]
                val rawTitle = stripHtml(rssTitleRegex.find(block)?.groupValues?.get(1).orEmpty())
                val link = stripHtml(rssLinkRegex.find(block)?.groupValues?.get(1).orEmpty())
                val pubDate = stripHtml(rssPubDateRegex.find(block)?.groupValues?.get(1).orEmpty())
                val description = stripHtml(rssDescRegex.find(block)?.groupValues?.get(1).orEmpty())
                val sourceMatch = rssSourceRegex.find(block)
                val sourceUrl = sourceMatch?.groupValues?.get(1).orEmpty().trim()
                val sourceName = stripHtml(sourceMatch?.groupValues?.get(2).orEmpty())

                val cleanTitle = if (sourceName.isNotBlank() && rawTitle.endsWith(" - $sourceName")) {
                    rawTitle.removeSuffix(" - $sourceName").trim()
                } else {
                    rawTitle
                }
                val targetUrl = link.ifBlank { sourceUrl }
                if (cleanTitle.isNotBlank() && isValidHttpUrl(targetUrl)) {
                    val domainLabel = sourceName.ifBlank {
                        extractDomain(sourceUrl.ifBlank { targetUrl })
                    }
                    val cleanDesc = description
                        .removePrefix(cleanTitle)
                        .trim()
                        .take(180)
                    out += WebSource(
                        index = 0,
                        title = cleanTitle,
                        url = targetUrl,
                        domain = domainLabel,
                        snippet = cleanDesc,
                        publishedAt = formatShortPubDate(pubDate),
                        isNews = true
                    )
                }
            }
            return out
        }

        internal fun parseDuckDuckGoHtml(html: String, limit: Int = 5): List<WebSource> {
            val linkMatches = ddgResultBlockRegex.findAll(html).toList()
            val snippetMatches = ddgSnippetRegex.findAll(html).toList()
            val out = mutableListOf<WebSource>()
            for (i in linkMatches.indices) {
                if (out.size >= limit) break
                val rawHref = linkMatches[i].groupValues[1]
                val resolvedUrl = resolveDuckDuckGoUrl(rawHref)
                if (!isValidHttpUrl(resolvedUrl)) continue
                val domain = extractDomain(resolvedUrl)
                if (domain.contains("duckduckgo.com")) continue
                val title = stripHtml(linkMatches[i].groupValues[2]).trim()
                if (title.isBlank()) continue
                val rawSnippet = snippetMatches.getOrNull(i)?.let {
                    it.groupValues[1].ifBlank { it.groupValues[2] }
                }.orEmpty()
                val snippet = stripHtml(rawSnippet).trim().take(220)
                out += WebSource(
                    index = 0,
                    title = title,
                    url = resolvedUrl,
                    domain = domain,
                    snippet = snippet,
                    isNews = false
                )
            }
            return out
        }

        internal fun resolveDuckDuckGoUrl(rawHref: String): String {
            val trimmed = rawHref.trim()
            val uddgIdx = trimmed.indexOf("uddg=")
            if (uddgIdx >= 0) {
                val after = trimmed.substring(uddgIdx + 5).substringBefore("&")
                val decoded = runCatching { URLDecoder.decode(after, "UTF-8") }.getOrNull()
                if (!decoded.isNullOrBlank()) return decoded
            }
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                else -> trimmed
            }
        }

        internal fun isValidHttpUrl(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.US)
            return lower.startsWith("https://") || lower.startsWith("http://")
        }

        internal fun extractDomain(url: String): String {
            return runCatching {
                val host = URI(url).host.orEmpty().lowercase(Locale.US)
                host.removePrefix("www.")
            }.getOrDefault("").ifBlank { "web" }
        }

        internal fun stripHtml(raw: String): String {
            return raw
                .replace(Regex("""<!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL), "$1")
                .replace(Regex("""<[^>]+>"""), " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("""\s+"""), " ")
                .trim()
        }

        internal fun formatShortPubDate(raw: String): String {
            if (raw.isBlank()) return ""
            return try {
                val parser = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
                val parsed = parser.parse(raw) ?: return raw.take(16)
                val diffMin = ((System.currentTimeMillis() - parsed.time) / 60_000L).coerceAtLeast(0L)
                when {
                    diffMin < 1L -> "Just now"
                    diffMin < 60L -> "${diffMin}m ago"
                    diffMin < 1440L -> "${diffMin / 60L}h ago"
                    else -> SimpleDateFormat("dd MMM", Locale.US).format(parsed)
                }
            } catch (_: Exception) {
                raw.take(16)
            }
        }

        private fun deduplicateSources(raw: List<WebSource>, maxSources: Int): List<WebSource> {
            val seenKeys = HashSet<String>()
            val out = mutableListOf<WebSource>()
            for (item in raw) {
                if (!isValidHttpUrl(item.url) || item.title.isBlank()) continue
                val titleKey = item.title.lowercase(Locale.US).take(48)
                val urlKey = item.url.lowercase(Locale.US).substringBefore("?")
                if (!seenKeys.add(urlKey) || !seenKeys.add(titleKey)) continue
                out += item.copy(index = out.size + 1)
                if (out.size >= maxSources) break
            }
            return out
        }

        internal fun formatContextBlock(
            query: String,
            isNews: Boolean,
            sources: List<WebSource>,
            epochMs: Long
        ): String {
            val dateFmt = SimpleDateFormat("EEEE, dd MMM yyyy HH:mm 'UTC'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val dateStr = dateFmt.format(Date(epochMs))
            if (sources.isEmpty()) return ""
            val sb = StringBuilder()
            sb.append("[LIVE ${if (isNews) "NEWS & WEB" else "WEB"} SEARCH RESULTS | Date: $dateStr | Query: $query]\n")
            for (src in sources) {
                sb.append("[${src.index}] ${src.title}")
                if (src.domain.isNotBlank()) sb.append(" (${src.domain}")
                if (src.publishedAt.isNotBlank()) sb.append(", ${src.publishedAt}")
                if (src.domain.isNotBlank()) sb.append(")")
                sb.append("\n")
                if (src.snippet.isNotBlank()) {
                    sb.append("    ${src.snippet.take(170)}\n")
                }
            }
            sb.append(
                "[WEB GROUNDING INSTRUCTIONS: Answer accurately using the live search results above. " +
                    "Cite source numbers inline like [1], [2]. Do NOT claim you lack live internet or news access. " +
                    "Structure headlines or key facts cleanly with Markdown headings and bullet points.]"
            )
            return sb.toString()
        }
    }
}
