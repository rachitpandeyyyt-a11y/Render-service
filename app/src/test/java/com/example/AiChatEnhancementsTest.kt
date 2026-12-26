package com.example

import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.WebSearchDetector
import com.example.data.WebSearchService
import com.example.data.WebSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiChatEnhancementsTest {

    @Test
    fun hasUnclosedCodeFence_detectsUnclosedAndClosedBlocksAccurately() {
        val unclosed = """
            Here is the helper:
            ```kotlin
            fun greet(name: String) {
                println("Hello
        """.trimIndent()
        assertTrue(AiChatHelpers.hasUnclosedCodeFence(unclosed))

        val closed = """
            Here is the helper:
            ```kotlin
            fun greet(name: String) {
                println("Hello, " + name)
            }
            ```
            Done!
        """.trimIndent()
        assertFalse(AiChatHelpers.hasUnclosedCodeFence(closed))
    }

    @Test
    fun looksIncompleteReply_flagsTruncatedSignalsButNotCompleteAnswers() {
        assertTrue(AiChatHelpers.looksIncompleteReply("```python\nprint(1)", null, false))
        assertTrue(AiChatHelpers.looksIncompleteReply("Short text.", finishReason = "length"))
        assertTrue(AiChatHelpers.looksIncompleteReply("Short text.", serverTruncated = true))
        assertFalse(AiChatHelpers.looksIncompleteReply("Here is a concise complete answer."))
    }

    @Test
    fun stitchContinuation_removesOverlapAndRedundantFence() {
        val partial = """
            ```kotlin
            fun add(a: Int, b: Int): Int {
                return a + b
        """.trimIndent()
        val continuation = """
            ```kotlin
                return a + b
            }
            ```
        """.trimIndent()

        val merged = AiChatHelpers.stitchContinuation(partial, continuation)
        assertFalse(AiChatHelpers.hasUnclosedCodeFence(merged))
        assertEquals(1, merged.split("return a + b").size - 1)
        assertTrue(merged.trimEnd().endsWith("```"))
    }

    @Test
    fun aiChatModes_coverCodingAndMaintainRojKitBranding() {
        assertTrue(AiChatHelpers.isCodingRequest("Write a Kotlin compose screen"))
        assertFalse(AiChatHelpers.isCodingRequest("Good morning, plan my day"))

        val forbidden = listOf("chatgpt", "openai", "gemini", "claude", "deepseek", "qwen", "llama", "mistral")
        for (mode in AiChatMode.entries) {
            val combined = "${mode.label} ${mode.placeholder} ${mode.instruction}".lowercase()
            for (term in forbidden) {
                assertFalse("Mode ${mode.id} must not expose $term", combined.contains(term))
            }
        }
    }

    @Test
    fun webSearchDetector_recognizesNewsAndLiveQueriesAndBuildsCleanQuery() {
        assertTrue(WebSearchDetector.shouldAutoSearch("Aaj ki taaza khabar batao", AiChatMode.GENERAL))
        assertTrue(WebSearchDetector.shouldAutoSearch("Today's top India news", AiChatMode.GENERAL))
        assertTrue(WebSearchDetector.shouldAutoSearch("Write a Kotlin loop", AiChatMode.WEB_SEARCH))
        assertFalse(WebSearchDetector.shouldAutoSearch("Write a Kotlin loop", AiChatMode.CODER))

        assertEquals(
            "India world top breaking news headlines today",
            WebSearchDetector.buildSearchQuery("Aaj ki taaza khabar batao")
        )
        val topicQuery = WebSearchDetector.buildSearchQuery("Bro ISRO chandrayaan update batao")
        assertTrue(topicQuery.contains("ISRO chandrayaan update", ignoreCase = true))
    }

    @Test
    fun webSearchParsers_parseNewsRssAndDuckDuckGoHtmlCleanly() {
        val sampleRss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel>
              <item>
                <title>ISRO announces next lunar mission - The Hindu</title>
                <link>https://news.google.com/rss/articles/sample1</link>
                <pubDate>Fri, 25 Dec 2026 08:00:00 GMT</pubDate>
                <description>&lt;a href="https://example.com"&gt;Details on launch timeline&lt;/a&gt;</description>
                <source url="https://www.thehindu.com">The Hindu</source>
              </item>
            </channel></rss>
        """.trimIndent()
        val news = WebSearchService.parseGoogleNewsRssXml(sampleRss, limit = 5)
        assertEquals(1, news.size)
        assertEquals("ISRO announces next lunar mission", news[0].title)
        assertEquals("The Hindu", news[0].domain)
        assertTrue(news[0].isNews)

        val ddgHtml = """
            <div class="result">
              <a rel="nofollow" class="result__a" href="//duckduckgo.com/l/?uddg=https%3A%2F%2Fwww.reuters.com%2Fworld%2Ftest&rut=abc">World Tech <b>Report</b></a>
              <a class="result__snippet">Global markets rally on AI growth.</a>
            </div>
        """.trimIndent()
        val web = WebSearchService.parseDuckDuckGoHtml(ddgHtml, limit = 5)
        assertEquals(1, web.size)
        assertEquals("https://www.reuters.com/world/test", web[0].url)
        assertEquals("reuters.com", web[0].domain)
        assertEquals("World Tech Report", web[0].title)
        assertFalse(web[0].isNews)

        val block = WebSearchService.formatContextBlock(
            query = "world tech news",
            isNews = true,
            sources = listOf(WebSource(1, news[0].title, news[0].url, news[0].domain, "Launch soon", "1h ago", true)),
            epochMs = 1_766_656_000_000L
        )
        assertTrue(block.contains("[1] ISRO announces next lunar mission"))
        assertTrue(block.contains("Cite source numbers inline like [1], [2]"))
    }
}
