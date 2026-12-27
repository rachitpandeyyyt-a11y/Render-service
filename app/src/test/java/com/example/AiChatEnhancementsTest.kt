package com.example

import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiResponseDepth
import com.example.data.ReadAloudService
import com.example.data.ReadAloudVoice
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
        assertTrue(AiChatHelpers.looksIncompleteReply("```html\n<html><body><div>Hello\n```"))
        assertFalse(AiChatHelpers.looksIncompleteReply("Here is a concise complete answer."))
        assertFalse(
            AiChatHelpers.looksIncompleteReply(
                "Everything is configured cleanly and tested end to end for your app today, let me know if you need any updates"
            )
        )
        // Ensure a normal 700+ char Hinglish/English paragraph ending cleanly is NOT flagged as incomplete
        val longCompleteReply = List(12) {
            "Bhai sab kuch sahi chal raha hai aur speed bhi fast ho gayi hai, test $it done!"
        }.joinToString(" ")
        assertFalse(AiChatHelpers.looksIncompleteReply(longCompleteReply))
    }

    @Test
    fun isSimpleShortPrompt_and_stripThinkBlocksStreaming_behaveAccurately() {
        assertTrue(AiChatHelpers.isSimpleShortPrompt("Hi bro kaise ho?", AiChatMode.GENERAL))
        assertTrue(AiChatHelpers.isSimpleShortPrompt("Capital of Japan?", AiChatMode.GENERAL))
        assertFalse(AiChatHelpers.isSimpleShortPrompt("Hi bro", AiChatMode.CODER))
        assertFalse(AiChatHelpers.isSimpleShortPrompt("Write a Kotlin REST API", AiChatMode.GENERAL))

        val unclosedStream = "<think>Checking basic arithmetic first"
        val (vis1, thought1) = AiChatHelpers.stripThinkBlocksStreaming(unclosedStream)
        assertEquals("", vis1)
        assertEquals("Checking basic arithmetic first", thought1)

        val mixedStream = "<think>Quick thought.</think>\n2 + 2 = **4**"
        val (vis2, thought2) = AiChatHelpers.stripThinkBlocksStreaming(mixedStream)
        assertEquals("2 + 2 = **4**", vis2)
        assertEquals("Quick thought.", thought2)
    }

    @Test
    fun stitchContinuation_removesOverlapAndRedundantFence() {
        val partial = """
            ```kotlin
            fun add(a: Int, b: Int): Int {
                return a + b
        """.trimIndent()
        val continuation = """
            Certainly! Here is the rest:
            ```kotlin
                return a + b
            }
            ```
        """.trimIndent()

        val merged = AiChatHelpers.stitchContinuation(partial, continuation)
        assertFalse(AiChatHelpers.hasUnclosedCodeFence(merged))
        assertEquals(1, merged.split("return a + b").size - 1)
        assertTrue(merged.trimEnd().endsWith("```"))

        val continuePrompt = AiChatHelpers.buildContinuePrompt(partial)
        assertTrue(continuePrompt.contains("return a + b"))
    }

    @Test
    fun aiChatModes_coverOnlyNormalAndCoderWithRojKitBranding() {
        assertEquals(2, AiChatMode.entries.size)
        assertEquals("Normal", AiChatMode.GENERAL.label)
        assertEquals("Coder", AiChatMode.CODER.label)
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
        assertTrue(WebSearchDetector.shouldAutoSearch("Write a Kotlin loop", AiChatMode.GENERAL, forceSearch = true))
        assertFalse(WebSearchDetector.shouldAutoSearch("Write a Kotlin loop", AiChatMode.CODER))

        assertEquals(
            "India world top breaking news headlines today",
            WebSearchDetector.buildSearchQuery("Aaj ki taaza khabar batao")
        )
        val topicQuery = WebSearchDetector.buildSearchQuery("Bro ISRO chandrayaan update batao")
        assertTrue(topicQuery.contains("ISRO chandrayaan update", ignoreCase = true))
    }

    @Test
    fun readAloudService_cleansMarkdownAndSelectsBilingualVoice() {
        val md = "### Breaking News [1]\n**India** launched a satellite! See `orbit()` and [details](https://example.com).\n```kotlin\nprintln(1)\n```"
        val clean = ReadAloudService.cleanTextForSpeech(md)
        assertFalse(clean.contains("**"))
        assertFalse(clean.contains("[1]"))
        assertFalse(clean.contains("https://"))
        assertTrue(clean.contains("Breaking News"))
        assertTrue(clean.contains("Code snippet included"))

        assertEquals("Aditi", ReadAloudService.resolvePollySpeaker("Aaj ki taaza khabar kya hai bhai", ReadAloudVoice.AUTO))
        assertEquals("Joanna", ReadAloudService.resolvePollySpeaker("Today's financial market summary.", ReadAloudVoice.AUTO))
        assertEquals("Matthew", ReadAloudService.resolvePollySpeaker("Aaj ki khabar", ReadAloudVoice.MATTHEW))

        val longSentence = List(25) { "This is sentence number $it about AI voice playback." }.joinToString(" ")
        val chunks = ReadAloudService.splitIntoSpeechChunks(longSentence, maxChunkChars = 250)
        assertTrue(chunks.size >= 4)
        assertTrue(chunks.all { it.length <= 250 })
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
        assertTrue(block.contains("Cite [1],[2] inline"))
    }

    @Test
    fun responseDepth_and_htmlPreviewHelpers_behaveAccurately() {
        assertEquals(2, AiResponseDepth.entries.size)
        assertEquals("Low", AiResponseDepth.LOW.label)
        assertEquals("Medium", AiResponseDepth.MEDIUM.label)

        // Low mode stays concise yet generous enough to avoid cutting; Medium gives full 4096 headroom
        assertEquals(900, AiChatHelpers.resolveTokenBudgetFor("Hello", AiChatMode.GENERAL, AiResponseDepth.LOW))
        assertEquals(2200, AiChatHelpers.resolveTokenBudgetFor("Build a notepad", AiChatMode.CODER, AiResponseDepth.LOW))
        assertEquals(2560, AiChatHelpers.resolveTokenBudgetFor("Explain Clean Architecture", AiChatMode.GENERAL, AiResponseDepth.MEDIUM))
        assertEquals(4096, AiChatHelpers.resolveTokenBudgetFor("Build a calculator", AiChatMode.CODER, AiResponseDepth.MEDIUM))
        assertEquals(4096, AiChatHelpers.resolveTokenBudgetFor("Continue", AiChatMode.GENERAL, AiResponseDepth.LOW, isContinuation = true))

        assertEquals(0, AiChatHelpers.resolveAutoContinueMaxAttempts(AiChatMode.GENERAL, AiResponseDepth.LOW, "Done."))
        assertEquals(2, AiChatHelpers.resolveAutoContinueMaxAttempts(AiChatMode.GENERAL, AiResponseDepth.LOW, "A".repeat(380) + " and"))
        assertEquals(4, AiChatHelpers.resolveAutoContinueMaxAttempts(AiChatMode.GENERAL, AiResponseDepth.LOW, "```python\nprint(1)"))
        assertEquals(4, AiChatHelpers.resolveAutoContinueMaxAttempts(AiChatMode.CODER, AiResponseDepth.LOW, "```html\n<div>Hi"))
        assertEquals(6, AiChatHelpers.resolveAutoContinueMaxAttempts(AiChatMode.CODER, AiResponseDepth.MEDIUM, "```html\n<div>Hi"))

        assertTrue(AiChatHelpers.isHtmlPreviewable("html", "<div class='box'>Hello</div>"))
        assertTrue(AiChatHelpers.isHtmlPreviewable("", "<!DOCTYPE html><html><body><h1>Hi</h1></body></html>"))
        assertTrue(AiChatHelpers.isHtmlPreviewable("svg", "<svg viewBox='0 0 10 10'><circle cx='5' cy='5' r='4'/></svg>"))
        assertFalse(AiChatHelpers.isHtmlPreviewable("kotlin", "fun main() { println(\"Hi\") }"))
        assertFalse(AiChatHelpers.isHtmlPreviewable("html", "<b>x</b>"))

        val wrappedFragment = AiChatHelpers.prepareHtmlForPreview("<button>Tap</button>")
        assertTrue(wrappedFragment.contains("<!DOCTYPE html>"))
        assertTrue(wrappedFragment.contains("name=\"viewport\""))
        assertTrue(wrappedFragment.contains("<button>Tap</button>"))

        val fullDoc = "<!DOCTYPE html><html><head><title>App</title></head><body>Hi</body></html>"
        val preppedFullDoc = AiChatHelpers.prepareHtmlForPreview(fullDoc)
        assertTrue(preppedFullDoc.contains("name=\"viewport\""))
        assertTrue(preppedFullDoc.contains("<title>App</title>"))

        val partialHtmlDoc = "<!DOCTYPE html><html><body><script>const x = 1;"
        val safePartial = AiChatHelpers.prepareHtmlForPreview(partialHtmlDoc)
        assertTrue(safePartial.contains("</script>"))
        assertTrue(safePartial.contains("</body>"))
        assertTrue(safePartial.contains("</html>"))
    }

    @Test
    fun stitchContinuation_neverCorruptsKeywordOrProseSeams() {
        // Must NEVER glue return + result into returnresult
        val codePartial = """
            ```javascript
            function double(n) {
              return
        """.trimIndent()
        val codeNext = "n * 2;\n}\n```"
        val mergedCode = AiChatHelpers.stitchContinuation(codePartial, codeNext)
        assertTrue("Expected space between return and n * 2, got:\n$mergedCode", mergedCode.contains("return n * 2;"))
        assertFalse(mergedCode.contains("returnn"))

        // Must NEVER glue prose words into canenable
        val prosePartial = "Battery lasts 12 hours and you can"
        val proseNext = "enable dark mode to save more."
        val mergedProse = AiChatHelpers.stitchContinuation(prosePartial, proseNext)
        assertTrue("Expected space between can and enable, got: $mergedProse", mergedProse.contains("can enable"))

        // Must cleanly merge prematurely closed code block with missing brace
        val brokenClosed = """
            ```javascript
            function calculator(a, b, op) {
              if (op === '+') return a + b;
              if (op === '-') return a - b;
            ```
        """.trimIndent()
        val fixNext = "```javascript\n  return 0;\n}\n```"
        val fixedMerged = AiChatHelpers.stitchContinuation(brokenClosed, fixNext)
        assertFalse(AiChatHelpers.looksIncompleteReply(fixedMerged))
        assertEquals(1, AiChatHelpers.extractCodeBlocks(fixedMerged).size)
    }

    @Test
    fun detectCodeIssues_catchesBrokenDomIdsUnclosedTagsAndStubs() {
        val buggyHtml = """
            ```html
            <!DOCTYPE html>
            <html><body>
              <button id="btnAdd">Add</button>
              <div id="output"></div>
              <script>
                // ... rest of setup
                const el = document.getElementById('missingBox');
                const val = eval('2+2');
              </script>
            </body></html>
            ```
        """.trimIndent()
        val report = AiChatHelpers.detectCodeIssues(buggyHtml)
        assertTrue(report.hasCriticalIssue)
        assertTrue(report.issues.any { it.contains("placeholder", ignoreCase = true) })
        assertTrue(report.issues.any { it.contains("missingBox") })
        assertTrue(report.issues.any { it.contains("eval") })

        // Single missing closing brace must be caught!
        val singleMissingBrace = """
            ```kotlin
            fun computeTotal(items: List<Int>): Int {
                var sum = 0
                for (item in items) {
                    sum += item
                return sum
            }
            ```
        """.trimIndent()
        assertTrue(AiChatHelpers.looksIncompleteReply(singleMissingBrace))
        assertTrue(AiChatHelpers.detectCodeIssues(singleMissingBrace).hasCriticalIssue)

        val cleanHtml = """
            ```html
            <!DOCTYPE html>
            <html><head><meta name="viewport" content="width=device-width, initial-scale=1.0"></head>
            <body>
              <button id="incBtn">+</button>
              <span id="count">0</span>
              <script>
                let n = 0;
                const btn = document.getElementById('incBtn');
                const out = document.getElementById('count');
                if (btn && out) {
                  btn.addEventListener('click', () => { n += 1; out.textContent = String(n); });
                }
              </script>
            </body></html>
            ```
        """.trimIndent()
        val cleanReport = AiChatHelpers.detectCodeIssues(cleanHtml)
        assertFalse(cleanReport.hasCriticalIssue)
        assertTrue(cleanReport.issues.isEmpty())
        assertFalse(AiChatHelpers.looksIncompleteReply(cleanHtml))

        val prompt = AiChatHelpers.buildContinuePrompt(
            """
            ```html
            <!DOCTYPE html><html><body><div id="display">0</div><script>
            function calc() {
            """.trimIndent()
        )
        assertTrue(prompt.contains("</script>"))
        assertTrue(prompt.contains("display"))
        assertTrue(prompt.contains("calc"))
    }
}
