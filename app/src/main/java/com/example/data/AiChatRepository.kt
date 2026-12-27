package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class ChatMessage(
    val id: Long,
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val sources: List<WebSource> = emptyList(),
    val searchQuery: String? = null,
    val isStreaming: Boolean = false
)

enum class LivePhase {
    IDLE,
    SEARCHING_WEB,
    READING_SOURCES,
    THINKING,
    WRITING
}

data class LiveChatProgress(
    val phase: LivePhase = LivePhase.IDLE,
    val statusText: String = "",
    val searchQuery: String? = null,
    val isNewsQuery: Boolean = false,
    val foundSources: List<WebSource> = emptyList(),
    val thinkingPreview: String = ""
)

data class RemoteChatConfig(
    val dailyLimit: Int,
    val imgGenLimitPerAccount: Int = 5,
    val maxPromptChars: Int,
    val maintenanceMode: Boolean = false,
    val announcementText: String = "",
    val enforceOneAccountPerDevice: Boolean = true,
    val latestNotificationId: String = "",
    val serverEpochMs: Long? = null
)

data class RemoteNotification(
    val id: String,
    val title: String,
    val message: String,
    val type: String,
    val createdAt: String
)

data class RemoteNotificationsPayload(
    val notifications: List<RemoteNotification>,
    val announcementText: String,
    val serverEpochMs: Long? = null
)

sealed interface DeviceBindResult {
    data object Allowed : DeviceBindResult
    data class Locked(val message: String, val boundEmailMasked: String = "") : DeviceBindResult
    data class Banned(val message: String) : DeviceBindResult
    data object Unavailable : DeviceBindResult
}

data class ChatStatusResult(
    val dailyLimit: Int,
    val maxPromptChars: Int,
    val usedToday: Int,
    val remainingToday: Int,
    val dateKey: String,
    val serverEpochMs: Long? = null
)

enum class AiChatMode(
    val id: String,
    val label: String,
    val emoji: String,
    val placeholder: String,
    val instruction: String
) {
    GENERAL(
        id = "general",
        label = "Normal",
        emoji = "✨",
        placeholder = "Message RojKit AI...",
        instruction = "Answer directly, accurately, and concisely using clean Markdown. Complete every sentence and code block cleanly without stopping early."
    ),
    CODER(
        id = "coder",
        label = "Coder",
        emoji = "💻",
        placeholder = "Ask for code, debugging, APIs, HTML...",
        instruction = "CODER MODE: Write bug-free, complete, runnable code inside fenced ```language blocks with zero '// ... rest' or TODO placeholders. Verify every variable, function, import, closing tag, brace, parenthesis, quote, and edge case before finishing. For HTML/CSS/JS apps, output ONE single self-contained responsive HTML file with <!DOCTYPE html>, viewport meta, box-sizing: border-box, inline CSS/JS, no broken external CDNs, matching DOM IDs/selectors, null/NaN/divide-by-zero guards, try/catch around localStorage/JSON.parse, preventDefault on forms, and safe expression parsing instead of bare eval()."
    )
}

enum class AiResponseDepth(
    val id: String,
    val label: String,
    val emoji: String,
    val hint: String
) {
    LOW(
        id = "low",
        label = "Low",
        emoji = "⚡",
        hint = "Fast & compact"
    ),
    MEDIUM(
        id = "medium",
        label = "Medium",
        emoji = "🔥",
        hint = "Full power & detail"
    )
}

object AiChatHelpers {
    private val codingKeywordRegex = Regex(
        """\b(code|coding|program|script|function|func|fun|class|kotlin|java|python|javascript|typescript|react|compose|jetpack|scaffold|viewmodel|retrofit|recyclerview|composable|android|flutter|dart|html|css|sql|json|xml|yaml|regex|api|backend|node|express|gradle|bug|error|crash|exception|fix|debug|algorithm|leetcode|build|banao|likho|likh|snippet|tailwind|next|mongodb|firebase|firestore|php|cpp|rust|golang|bash|shell|docker|crud|navbar|website|webpage|scraper|component|endpoint|schema|query|calculator|notepad|todo|timer|clock|game|dashboard|converter|form|modal|table|chart)\b""",
        RegexOption.IGNORE_CASE
    )

    private val detailedAskRegex = Regex(
        """\b(detail|detailed|deep\s+dive|essay|article|step\s+by\s+step|full\s+guide|complete\s+guide|explain\s+all|list\s+10|summarize\s+everything|roadmap)\b""",
        RegexOption.IGNORE_CASE
    )

    private val followUpFixRegex = Regex(
        """\b(fix|bug|glitch|broken|issue|error|crash|not\s+working|kaam\s+nahi|nahi\s+chal|update|modify|improve|add|change|remove|refactor|debug|correct|repair|same\s+code|previous\s+code|upar|wala\s+code|ise\s+sahi|theek\s+karo|sahi\s+karo)\b""",
        RegexOption.IGNORE_CASE
    )

    private val htmlTagHintRegex = Regex(
        """<\s*(html|!doctype\s+html|head|body|svg|div|section|main|header|footer|nav|form|table|canvas|button|h[1-6]|ul|ol|p|textarea|input|style|script)\b""",
        RegexOption.IGNORE_CASE
    )

    private val voidHtmlTags = setOf(
        "area", "base", "br", "col", "embed", "hr", "img", "input",
        "link", "meta", "param", "source", "track", "wbr", "!doctype"
    )

    private val structuralHtmlTags = setOf(
        "html", "head", "body", "script", "style", "div", "section", "main",
        "header", "footer", "nav", "form", "table", "thead", "tbody", "tfoot",
        "tr", "svg", "canvas", "button", "textarea", "select", "ul", "ol",
        "dialog", "article", "aside", "details", "fieldset", "label", "a",
        "h1", "h2", "h3", "h4", "h5", "h6", "p", "span"
    )

    private val cLikeLangs = setOf(
        "kotlin", "kt", "java", "js", "javascript", "mjs", "cjs", "ts", "typescript",
        "jsx", "tsx", "c", "cpp", "c++", "h", "hpp", "cs", "csharp", "go", "rust", "rs",
        "php", "css", "scss", "less", "json", "dart", "swift", "gradle", "kts", ""
    )

    private val codeKeywordsRequiringSpace = setOf(
        "return", "const", "let", "var", "function", "class", "fun", "val", "def",
        "if", "else", "elif", "for", "while", "do", "switch", "case", "default",
        "new", "typeof", "instanceof", "await", "async", "import", "export", "from",
        "as", "throw", "try", "catch", "finally", "in", "of", "extends", "implements",
        "package", "public", "private", "protected", "internal", "static", "override",
        "suspend", "void", "int", "long", "double", "float", "boolean", "bool",
        "string", "char", "object", "interface", "enum", "data", "sealed", "when",
        "delete", "yield", "and", "or", "not", "is", "lambda", "with", "pass", "break",
        "continue", "raise", "global", "nonlocal", "echo", "print", "select", "where",
        "insert", "update", "create", "drop", "alter", "join", "values", "set", "into"
    )

    private val commonCompleteProseWords = setOf(
        "the", "a", "an", "to", "of", "in", "is", "on", "at", "by", "or", "as", "it",
        "if", "be", "no", "so", "do", "go", "up", "we", "he", "me", "my", "us", "am",
        "and", "for", "but", "not", "you", "all", "can", "had", "her", "was", "one",
        "our", "out", "are", "has", "his", "how", "who", "its", "let", "may", "new",
        "now", "old", "see", "way", "did", "get", "say", "she", "too", "use", "put",
        "try", "run", "set", "add", "fix", "end", "via", "per", "that", "this", "with",
        "from", "have", "will", "your", "into", "more", "when", "than", "them", "then",
        "some", "make", "like", "time", "just", "know", "take", "also", "very", "been",
        "good", "much", "over", "such", "work", "only", "year", "back", "even", "want",
        "give", "most", "need", "here", "does", "done", "each", "both", "same", "they",
        "what", "were", "said", "each", "which", "their", "about", "would", "could",
        "should", "after", "first", "never", "other", "while", "where", "using", "based",
        "hai", "hain", "aur", "bhi", "kya", "yeh", "woh", "nahi", "nhi", "karo", "kro",
        "toh", "par", "mein", "liye", "gaya", "gai", "gaye", "raha", "rahi", "rahe",
        "hoga", "hogi", "sakte", "sakta", "sakti", "sab", "jab", "tab", "agar", "lekin",
        "ya", "ke", "ka", "ki", "ko", "se", "me", "ne", "pe", "ye", "vo", "ab", "hi",
        "ho", "hu", "tha", "thi", "bhai", "kr", "kar", "de", "do", "lo", "le", "ja",
        "aa", "diya", "kiya", "liya", "wala", "wali", "wale", "apna", "apne", "apni",
        "mera", "mere", "meri", "tera", "tere", "teri", "uska", "uske", "uski", "iske",
        "iska", "iski", "bahut", "thoda", "pura", "poora", "sahi", "theek", "chal"
    )

    private val statementStartRegex = Regex(
        """^(const|let|var|function|async\s+function|class|if|else|for|while|do|switch|try|catch|finally|return|throw|break|continue|import|export|fun|val|override|private|public|protected|data\s+class|sealed|def|elif|from|document\.|window\.|console\.|</|<div|<section|<main|<header|<footer|<nav|<form|<button|<input|<textarea|<select|<table|<script|<style|<!--|//|/\*|#|\})""",
        RegexOption.IGNORE_CASE
    )

    private val placeholderStubRegex = Regex(
        """(//\s*\.\.\.|/\*\s*\.\.\.|#\s*\.\.\.|<!--\s*\.\.\.|//\s*(rest\s+of|remaining|existing|same\s+as\s+above|add\s+your|todo:\s*implement|implement\s+here)|/\*\s*(rest\s+of|remaining|existing|add\s+your|todo)|<!--\s*(rest\s+of|remaining|existing))""",
        RegexOption.IGNORE_CASE
    )

    data class CodeBlock(val language: String, val code: String, val isClosed: Boolean)

    data class DelimiterBalance(
        val braces: Int = 0,
        val parens: Int = 0,
        val brackets: Int = 0,
        val unclosedBlockComment: Boolean = false,
        val unclosedTemplateLiteral: Boolean = false
    ) {
        val hasUnclosed: Boolean
            get() = braces > 0 || parens > 0 || brackets > 0 || unclosedBlockComment || unclosedTemplateLiteral

        fun describe(): List<String> = buildList {
            if (braces > 0) add("missing $braces '}'")
            if (parens > 0) add("missing $parens ')'")
            if (brackets > 0) add("missing $brackets ']'")
            if (unclosedBlockComment) add("unclosed /* comment")
            if (unclosedTemplateLiteral) add("unclosed template literal `")
        }
    }

    data class CodeQualityReport(
        val issues: List<String>,
        val hasCriticalIssue: Boolean
    )

    fun isFollowUpFixRequest(prompt: String): Boolean =
        followUpFixRegex.containsMatchIn(prompt)

    fun estimateChatTokenCost(
        prompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        webSearchRequested: Boolean = false,
        isContinuation: Boolean = false
    ): Int {
        if (isContinuation) return 4
        val trimmed = prompt.trim()
        val len = trimmed.length
        val isCoder = mode == AiChatMode.CODER
        if (isCoder) {
            var cost = when {
                len > 900 -> 20
                depth == AiResponseDepth.LOW -> 12
                else -> 16
            }
            if (webSearchRequested) cost += 2
            return cost.coerceIn(12, 22)
        }
        var cost = when {
            len <= 120 -> 3
            len <= 500 -> 5
            len <= 1200 -> 7
            else -> 9
        }
        val simpleShort = (depth == AiResponseDepth.LOW || isSimpleShortPrompt(trimmed, mode)) && !isCodingRequest(trimmed)
        if (webSearchRequested) {
            cost += 2
        } else if (simpleShort && len <= 120) {
            cost = 3
        }
        return cost.coerceIn(3, 11)
    }

    fun isHtmlPreviewable(language: String, code: String): Boolean {
        val trimmed = code.trim()
        if (trimmed.length < 18) return false
        val lang = language.trim().lowercase()
        if (lang in setOf("html", "htm", "xhtml", "svg")) {
            return trimmed.contains('<') && trimmed.contains('>')
        }
        val lower = trimmed.lowercase()
        if (lower.contains("<!doctype html") || lower.contains("<html") || lower.contains("<body") || lower.contains("<svg")) {
            return true
        }
        return htmlTagHintRegex.containsMatchIn(trimmed) && (trimmed.contains("</") || trimmed.contains("/>"))
    }

    fun prepareHtmlForPreview(rawHtml: String): String {
        var trimmed = rawHtml.trim()
        if (trimmed.isEmpty()) {
            return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"></head><body></body></html>"
        }
        // Gracefully close dangling raw tags so partial previews still render instead of blanking out.
        val unclosed = findUnclosedHtmlTags(trimmed)
        if (unclosed.isNotEmpty()) {
            val lower = trimmed.lowercase()
            val needsSafeClosers = unclosed.filter { it in setOf("script", "style", "body", "html") }
            if (needsSafeClosers.isNotEmpty()) {
                val suffix = buildString {
                    for (tag in needsSafeClosers.reversed()) {
                        if (tag == "script" && lower.lastIndexOf("<script") > lower.lastIndexOf("</script>")) {
                            append("\n</script>")
                        } else if (tag == "style" && lower.lastIndexOf("<style") > lower.lastIndexOf("</style>")) {
                            append("\n</style>")
                        } else if (tag == "body" && !lower.contains("</body>")) {
                            append("\n</body>")
                        } else if (tag == "html" && !lower.contains("</html>")) {
                            append("\n</html>")
                        }
                    }
                }
                trimmed += suffix
            }
        }
        val lower = trimmed.lowercase()
        val hasDocumentShell = lower.contains("<!doctype") || lower.contains("<html")
        if (hasDocumentShell) {
            if (!lower.contains("viewport") && lower.contains("<head")) {
                return trimmed.replaceFirst(
                    Regex("<head([^>]*)>", RegexOption.IGNORE_CASE),
                    "<head$1><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                )
            }
            if (!lower.contains("viewport") && lower.contains("<html")) {
                return trimmed.replaceFirst(
                    Regex("<html([^>]*)>", RegexOption.IGNORE_CASE),
                    "<html$1><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"></head>"
                )
            }
            return trimmed
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <style>
                * { box-sizing: border-box; }
                body {
                  margin: 0;
                  padding: 16px;
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                  background: #ffffff;
                  color: #111827;
                  line-height: 1.5;
                }
              </style>
            </head>
            <body>
            $trimmed
            </body>
            </html>
        """.trimIndent()
    }

    fun resolveTokenBudgetFor(
        prompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean = false,
        hasWebContext: Boolean = false
    ): Int {
        val isCoding = mode == AiChatMode.CODER || isCodingRequest(prompt)
        return when {
            isContinuation -> if (depth == AiResponseDepth.LOW) 2600 else 4096
            depth == AiResponseDepth.LOW -> when {
                isCoding -> 2400
                hasWebContext -> 1600
                else -> 1200
            }
            else -> when {
                isCoding -> 4096
                hasWebContext -> 2400
                else -> 2400
            }
        }
    }

    fun resolveAutoContinueMaxAttempts(
        mode: AiChatMode,
        depth: AiResponseDepth,
        partialReply: String
    ): Int {
        val hasCode = partialReply.contains("```") || hasUnclosedCodeFence(partialReply)
        return when (depth) {
            AiResponseDepth.MEDIUM -> if (mode == AiChatMode.CODER || hasCode) 5 else 4
            AiResponseDepth.LOW -> when {
                mode == AiChatMode.CODER || hasCode -> 4
                looksIncompleteReply(partialReply) -> 2
                else -> 0
            }
        }
    }

    fun isCodingRequest(prompt: String): Boolean {
        if (codingKeywordRegex.containsMatchIn(prompt)) return true
        return prompt.contains("```") ||
            prompt.contains("=>") ||
            prompt.contains("fun ") ||
            prompt.contains("def ") ||
            prompt.contains("import ") ||
            prompt.contains("<html", ignoreCase = true) ||
            prompt.contains("<?xml", ignoreCase = true)
    }

    fun isSimpleShortPrompt(prompt: String, mode: AiChatMode = AiChatMode.GENERAL): Boolean {
        if (mode == AiChatMode.CODER) return false
        val clean = prompt.trim()
        if (clean.isEmpty() || clean.length > 95) return false
        if (isCodingRequest(clean) || detailedAskRegex.containsMatchIn(clean)) return false
        return true
    }

    fun stripThinkBlocksStreaming(raw: String): Pair<String, String> {
        if (!raw.contains("<think", ignoreCase = true)) {
            return raw to ""
        }
        val sbThinking = StringBuilder()
        var working = raw
        val closedRegex = Regex("""<think\b[^>]*>([\s\S]*?)</think>""", RegexOption.IGNORE_CASE)
        working = closedRegex.replace(working) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.isNotEmpty()) {
                if (sbThinking.isNotEmpty()) sbThinking.append(" ")
                sbThinking.append(inner)
            }
            ""
        }
        val openIdx = working.indexOf("<think", ignoreCase = true)
        if (openIdx >= 0) {
            val tagClose = working.indexOf('>', startIndex = openIdx)
            val liveThought = if (tagClose >= 0) working.substring(tagClose + 1).trim() else ""
            if (liveThought.isNotEmpty()) {
                if (sbThinking.isNotEmpty()) sbThinking.append(" ")
                sbThinking.append(liveThought)
            }
            working = working.substring(0, openIdx)
        }
        return working.trimStart('\r', '\n') to sbThinking.toString().trim()
    }

    fun extractCodeBlocks(text: String): List<CodeBlock> {
        if (!text.contains("```")) return emptyList()
        val blocks = mutableListOf<CodeBlock>()
        val lines = text.replace("\r\n", "\n").split("\n")
        var inBlock = false
        var lang = ""
        val buf = StringBuilder()
        for (line in lines) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                if (!inBlock) {
                    inBlock = true
                    lang = trimmed.removePrefix("```").trim().lowercase().substringBefore(' ')
                    buf.clear()
                } else {
                    blocks.add(CodeBlock(lang, buf.toString().trimEnd('\n'), isClosed = true))
                    inBlock = false
                    lang = ""
                    buf.clear()
                }
            } else if (inBlock) {
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(line)
            }
        }
        if (inBlock) {
            blocks.add(CodeBlock(lang, buf.toString().trimEnd('\n'), isClosed = false))
        }
        return blocks
    }

    fun extractOpenCodeFenceLang(text: String): String? {
        val last = extractCodeBlocks(text).lastOrNull() ?: return null
        return if (!last.isClosed) last.language else null
    }

    fun hasUnclosedCodeFence(text: String): Boolean {
        if (text.isBlank()) return false
        var fenceCount = 0
        for (line in text.replace("\r\n", "\n").split("\n")) {
            if (line.trimStart().startsWith("```")) {
                fenceCount++
            }
        }
        return fenceCount % 2 == 1
    }

    fun findUnclosedHtmlTags(html: String): List<String> {
        if (!html.contains('<')) return emptyList()
        val cleaned = html
            .replace(Regex("""<!--[\s\S]*?(?:-->|$)"""), "")
        val stack = ArrayDeque<String>()
        val tagRegex = Regex("""<(/?)([a-zA-Z!][a-zA-Z0-9:-]*)(?:\s[^>]*)?(/?)>""")
        var inRawTag: String? = null

        for (m in tagRegex.findAll(cleaned)) {
            val isClosing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase()
            val isSelfClosing = m.groupValues[3] == "/"
            if (inRawTag != null) {
                if (isClosing && name == inRawTag) {
                    inRawTag = null
                    val idx = stack.lastIndexOf(name)
                    if (idx >= 0) {
                        while (stack.size > idx) stack.removeLast()
                    }
                }
                continue
            }
            if (name in voidHtmlTags || isSelfClosing || name.startsWith("!")) continue
            if (name !in structuralHtmlTags) continue
            if (!isClosing) {
                stack.addLast(name)
                if (name == "script" || name == "style") {
                    inRawTag = name
                }
            } else {
                val idx = stack.lastIndexOf(name)
                if (idx >= 0) {
                    while (stack.size > idx) stack.removeLast()
                }
            }
        }
        return stack.toList()
    }

    fun countDelimiterBalance(code: String, language: String): DelimiterBalance {
        val lang = language.trim().lowercase()
        val target = if (lang in setOf("html", "htm", "xhtml")) {
            val scriptAndStyle = buildString {
                Regex("""<script\b[^>]*>([\s\S]*?)(?:</script>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code).forEach { appendLine(it.groupValues[1]) }
                Regex("""<style\b[^>]*>([\s\S]*?)(?:</style>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code).forEach { appendLine(it.groupValues[1]) }
            }
            scriptAndStyle
        } else if (lang in cLikeLangs) {
            code
        } else {
            ""
        }
        if (target.isBlank()) return DelimiterBalance()

        var braces = 0
        var parens = 0
        var brackets = 0
        var i = 0
        val n = target.length
        var inSingle = false
        var inDouble = false
        var inTemplate = false
        var inLineComment = false
        var inBlockComment = false

        while (i < n) {
            val c = target[i]
            val next = if (i + 1 < n) target[i + 1] else '\u0000'
            when {
                inLineComment -> if (c == '\n') inLineComment = false
                inBlockComment -> if (c == '*' && next == '/') {
                    inBlockComment = false
                    i++
                }
                inSingle -> {
                    if (c == '\\') i++
                    else if (c == '\'' || c == '\n') inSingle = false
                }
                inDouble -> {
                    if (c == '\\') i++
                    else if (c == '"' || c == '\n') inDouble = false
                }
                inTemplate -> {
                    if (c == '\\') i++
                    else if (c == '`') inTemplate = false
                }
                else -> when {
                    c == '/' && next == '/' -> {
                        inLineComment = true
                        i++
                    }
                    c == '/' && next == '*' -> {
                        inBlockComment = true
                        i++
                    }
                    c == '\'' -> inSingle = true
                    c == '"' -> inDouble = true
                    c == '`' -> inTemplate = true
                    c == '{' -> braces++
                    c == '}' -> braces--
                    c == '(' -> parens++
                    c == ')' -> parens--
                    c == '[' -> brackets++
                    c == ']' -> brackets--
                }
            }
            i++
        }
        return DelimiterBalance(
            braces = braces.coerceAtLeast(0),
            parens = parens.coerceAtLeast(0),
            brackets = brackets.coerceAtLeast(0),
            unclosedBlockComment = inBlockComment,
            unclosedTemplateLiteral = inTemplate
        )
    }

    private fun hasIncompleteHtmlTagAtEnd(text: String): Boolean {
        val tail = text.takeLast(160)
        val lastLt = tail.lastIndexOf('<')
        val lastGt = tail.lastIndexOf('>')
        return lastLt > lastGt && Regex("""^<(/?[a-zA-Z!][a-zA-Z0-9:-]*\b|/?$)""").containsMatchIn(tail.substring(lastLt))
    }

    private fun hasUnclosedMarkupOrBraces(trimmed: String): Boolean {
        val blocks = extractCodeBlocks(trimmed)
        val lastBlock = blocks.lastOrNull()
        if (lastBlock != null) {
            val lang = lastBlock.language
            val code = lastBlock.code
            if (!lastBlock.isClosed) return true
            val isHtmlBlock = lang in setOf("html", "htm", "xhtml", "svg") ||
                code.contains("<!doctype html", ignoreCase = true) ||
                code.contains("<html", ignoreCase = true) ||
                code.contains("<body", ignoreCase = true)
            if (isHtmlBlock) {
                val unclosedTags = findUnclosedHtmlTags(code)
                val coreUnclosed = unclosedTags.any { it in setOf("html", "head", "body", "script", "style", "svg") }
                if (coreUnclosed || (code.length >= 60 && unclosedTags.any { it in setOf("form", "table", "div", "section", "main") })) {
                    return true
                }
                if (hasIncompleteHtmlTagAtEnd(code)) return true
            }
            if (code.length >= 80) {
                val balance = countDelimiterBalance(code, if (isHtmlBlock) "html" else lang)
                if (balance.hasUnclosed) return true
            }
        } else {
            // Raw HTML/markup emitted without code fences
            val lower = trimmed.lowercase()
            if (lower.contains("<html") || lower.contains("<body") || lower.contains("<script") || lower.contains("<style")) {
                val unclosed = findUnclosedHtmlTags(trimmed)
                if (unclosed.any { it in setOf("html", "head", "body", "script", "style") }) return true
            }
        }
        return false
    }

    fun looksIncompleteReply(
        text: String,
        finishReason: String? = null,
        serverTruncated: Boolean = false
    ): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        if (serverTruncated || finishReason.equals("length", ignoreCase = true)) return true
        if (hasUnclosedCodeFence(trimmed)) return true
        if (hasUnclosedMarkupOrBraces(trimmed)) return true
        if (trimmed.length >= 160 && hasIncompleteHtmlTagAtEnd(trimmed)) return true
        if (trimmed.length >= 200) {
            val lastChar = trimmed.last()
            if (lastChar in charArrayOf(',', '(', '[', '{', '=', '+', '*', '/', '\\', '&', '|', '?')) {
                return true
            }
            if (trimmed.endsWith("->") || trimmed.endsWith("=>") || trimmed.endsWith("::") ||
                trimmed.endsWith("&&") || trimmed.endsWith("||") || trimmed.endsWith("??") ||
                trimmed.endsWith("?.")
            ) {
                return true
            }
            val rawLastLine = trimmed.substringAfterLast('\n')
            val lastLine = rawLastLine.trim()
            val looksLikeIndentedCodeLine = rawLastLine.startsWith("  ") || rawLastLine.startsWith("\t")
            if (looksLikeIndentedCodeLine && lastLine.isNotEmpty() &&
                lastChar !in charArrayOf('}', ')', ']', ';', '`', '>') &&
                !lastLine.startsWith("//") && !lastLine.startsWith("#") &&
                !lastLine.startsWith("-") && !lastLine.startsWith("*")
            ) {
                return true
            }
            if (!trimmed.contains("```") && (trimmed.split("**").size - 1) % 2 == 1) {
                return true
            }
            if (trimmed.length >= 260 &&
                lastLine.isNotEmpty() &&
                !lastLine.startsWith("#") &&
                !lastLine.startsWith("|") &&
                !lastLine.startsWith("-") &&
                !lastLine.startsWith("*") &&
                lastChar.isLetter() &&
                !trimmed.endsWith("AI")
            ) {
                return true
            }
            val lowerTail = trimmed.takeLast(28).lowercase()
            if (trimmed.length >= 360 && Regex("""\s+(the|a|an|to|for|with|and|or|in|of|is|are|from|that|this|but|because|then|when|which)$""").containsMatchIn(lowerTail)) {
                return true
            }
        }
        return false
    }

    fun detectCodeIssues(reply: String): CodeQualityReport {
        val blocks = extractCodeBlocks(reply)
        if (blocks.isEmpty()) return CodeQualityReport(emptyList(), hasCriticalIssue = false)
        val issues = mutableListOf<String>()
        var critical = false

        for (block in blocks) {
            val lang = block.language
            val code = block.code
            if (code.length < 40) continue

            if (!block.isClosed) {
                issues.add("Code block ($lang) is truncated / missing closing ``` fence")
                critical = true
            }
            if (placeholderStubRegex.containsMatchIn(code)) {
                issues.add("Contains incomplete placeholder stub (e.g. '// ... rest' or TODO)")
                critical = true
            }

            val isHtml = lang in setOf("html", "htm", "xhtml") ||
                code.contains("<!doctype html", ignoreCase = true) ||
                code.contains("<html", ignoreCase = true)
            if (isHtml) {
                val unclosed = findUnclosedHtmlTags(code)
                if (unclosed.isNotEmpty()) {
                    val sample = unclosed.distinct().take(5).joinToString(", ") { "<$it>" }
                    issues.add("Unclosed HTML tags: $sample")
                    critical = true
                }
                val balance = countDelimiterBalance(code, "html")
                if (balance.hasUnclosed) {
                    issues.add("Unbalanced JS/CSS inside HTML (${balance.describe().joinToString(", ")})")
                    critical = true
                }
                // Detect broken getElementById('xyz') where no matching id="xyz" exists in the HTML markup
                val htmlOnly = code
                    .replace(Regex("""<script\b[^>]*>[\s\S]*?(?:</script>|$)""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""<style\b[^>]*>[\s\S]*?(?:</style>|$)""", RegexOption.IGNORE_CASE), "")
                val declaredIds = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .findAll(htmlOnly)
                    .map { it.groupValues[1] }
                    .toSet()
                val scripts = Regex("""<script\b[^>]*>([\s\S]*?)(?:</script>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code)
                    .joinToString("\n") { it.groupValues[1] }
                if (scripts.isNotBlank() && declaredIds.isNotEmpty()) {
                    val missingIds = Regex("""getElementById\s*\(\s*["']([^"']+)["']\s*\)""")
                        .findAll(scripts)
                        .map { it.groupValues[1] }
                        .filterNot { it in declaredIds || code.contains("id=\"$it\"") || code.contains("id='$it'") }
                        .filterNot { scripts.contains(".id = '$it'") || scripts.contains(".id = \"$it\"") || scripts.contains("id=\"\${") }
                        .distinct()
                        .toList()
                    if (missingIds.isNotEmpty()) {
                        issues.add("JS references missing HTML element ID(s): ${missingIds.take(4).joinToString(", ")}")
                        critical = true
                    }
                }
                if (Regex("""\beval\s*\(""").containsMatchIn(scripts)) {
                    issues.add("Uses unsafe bare eval() — replace with safe parser/validation")
                }
            } else if (lang in cLikeLangs && code.length >= 80) {
                val balance = countDelimiterBalance(code, lang)
                if (balance.hasUnclosed) {
                    issues.add("Syntax error in $lang block: ${balance.describe().joinToString(", ")}")
                    critical = true
                }
            }
        }
        return CodeQualityReport(issues.distinct(), hasCriticalIssue = critical)
    }

    fun buildRepairPrompt(originalRequest: String, brokenReply: String, issues: List<String>): String {
        val bulletIssues = issues.take(6).joinToString("\n") { "- $it" }
        val snippet = brokenReply.takeLast(3200)
        return "Fix ALL bugs in your previous code and return the COMPLETE, corrected, runnable code from start to finish in a single fenced ```language block. " +
            "Do NOT use '// ... rest' placeholders or partial diffs.\n\n" +
            "Original request: ${originalRequest.take(400)}\n\n" +
            "Detected bugs to fix:\n$bulletIssues\n\n" +
            "Previous draft ending:\n$snippet"
    }

    fun buildContinuePrompt(partialReply: String): String {
        val normalized = partialReply.replace("\r\n", "\n").trimEnd()
        val tailLines = normalized.split("\n").takeLast(24).joinToString("\n").takeLast(1200)
        val openLang = extractOpenCodeFenceLang(normalized)
        val lastBlock = extractCodeBlocks(normalized).lastOrNull()

        val hints = mutableListOf<String>()
        if (openLang != null) {
            hints.add("Currently inside an OPEN ```$openLang code block — do NOT repeat the opening ```$openLang fence.")
        } else if (lastBlock != null && lastBlock.isClosed) {
            val bal = countDelimiterBalance(lastBlock.code, lastBlock.language)
            val unclosedTags = if (lastBlock.language in setOf("html", "htm", "xhtml") || lastBlock.code.contains("<html", ignoreCase = true)) {
                findUnclosedHtmlTags(lastBlock.code)
            } else emptyList()
            if (bal.hasUnclosed || unclosedTags.isNotEmpty()) {
                hints.add("The last ```${lastBlock.language} block closed prematurely. Continue writing the missing code directly without restarting.")
            }
        }
        val codeToInspect = lastBlock?.code ?: normalized
        if (codeToInspect.contains('<')) {
            val unclosedTags = findUnclosedHtmlTags(codeToInspect)
            if (unclosedTags.isNotEmpty()) {
                hints.add("Unclosed tags still to close in order: ${unclosedTags.reversed().distinct().take(8).joinToString(", ") { "</$it>" }}")
            }
        }
        if (lastBlock != null) {
            val bal = countDelimiterBalance(lastBlock.code, lastBlock.language)
            if (bal.hasUnclosed) {
                hints.add("Unclosed delimiters remaining: ${bal.describe().joinToString(", ")}")
            }
            // Anchor key declared IDs/functions so model stays consistent even if server trims history
            val declaredIds = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .findAll(lastBlock.code).map { it.groupValues[1] }.distinct().take(12).toList()
            if (declaredIds.isNotEmpty()) {
                hints.add("Existing HTML IDs to reuse exactly: ${declaredIds.joinToString(", ")}")
            }
            val declaredFuncs = Regex("""\b(?:function|fun|def)\s+([a-zA-Z_][a-zA-Z0-9_]*)""")
                .findAll(lastBlock.code).map { it.groupValues[1] }.distinct().take(10).toList()
            if (declaredFuncs.isNotEmpty()) {
                hints.add("Already defined functions: ${declaredFuncs.joinToString(", ")}")
            }
        }

        val hintBlock = if (hints.isNotEmpty()) "\n\nContext hints:\n" + hints.joinToString("\n") { "- $it" } else ""
        return "Continue your previous response seamlessly from the EXACT ending below. " +
            "Do NOT restart, do NOT summarize, do NOT explain, and do NOT repeat lines already written. " +
            "Keep exact same variable names, IDs, and indentation. Close all open tags, braces, and ``` fences when finished." +
            hintBlock +
            "\n\nExact ending written so far:\n```text\n$tailLines\n```\n" +
            "Output ONLY the remaining continuation starting immediately after that ending:"
    }

    fun stitchContinuation(existing: String, continuation: String): String {
        val existingHadTrailingNewline = existing.endsWith("\n")
        val existingHadTrailingSpace = !existingHadTrailingNewline && (existing.endsWith(' ') || existing.endsWith('\t'))
        var base = existing.replace("\r\n", "\n").trimEnd()
        var next = continuation.replace("\r\n", "\n").trim()
        if (base.isEmpty()) return next
        if (next.isEmpty()) return base

        // Strip common 1-line conversational preambles if the model acknowledged the continuation request.
        val ackRegex = Regex(
            """^(sure[!,.]?\s+(here('s|\s+is)\s+the\s+rest.*|below\s+is.*|continuing.*)|certainly[!,.]?\s+.*|here('s|\s+is)\s+the\s+(rest|remaining|continuation).*|continuing(\s+from\s+where\s+(i|it)\s+left\s+off)?[:\s]*|of\s+course[!,.]?\s+.*)\n+""",
            RegexOption.IGNORE_CASE
        )
        next = next.replaceFirst(ackRegex, "").trimStart()

        // If the previous block closed prematurely (missing braces or unclosed HTML tags), strip the premature closing fence so both halves merge into ONE valid block.
        var baseInOpenFence = hasUnclosedCodeFence(base)
        if (!baseInOpenFence && base.trimEnd().endsWith("```")) {
            val lastBlock = extractCodeBlocks(base).lastOrNull()
            if (lastBlock != null && lastBlock.isClosed) {
                val bal = countDelimiterBalance(lastBlock.code, lastBlock.language)
                val isHtml = lastBlock.language in setOf("html", "htm", "xhtml") || lastBlock.code.contains("<html", ignoreCase = true)
                val unclosedTags = if (isHtml) findUnclosedHtmlTags(lastBlock.code) else emptyList()
                if (bal.hasUnclosed || unclosedTags.any { it in setOf("html", "body", "script", "style") }) {
                    val fenceIdx = base.lastIndexOf("```")
                    if (fenceIdx >= 0) {
                        base = base.substring(0, fenceIdx).trimEnd()
                        baseInOpenFence = true
                    }
                }
            }
        }

        // If merging inside an open fence and continuation opens a redundant fence, drop it.
        if (baseInOpenFence) {
            next = next.replaceFirst(Regex("""^```[a-zA-Z0-9_+-]*\n"""), "")
        }

        // Remove exact suffix/prefix character overlap (up to 600 chars) so lines aren't duplicated at the seam.
        val maxOverlap = minOf(base.length, next.length, 600)
        var overlapLen = 0
        for (len in maxOverlap downTo 10) {
            if (base.endsWith(next.substring(0, len))) {
                overlapLen = len
                break
            }
        }
        if (overlapLen > 0) {
            next = next.substring(overlapLen)
        } else {
            // Line-level overlap fallback when indentation/trailing spaces differ slightly.
            val baseRawLines = base.split("\n")
            val baseNonEmpty = baseRawLines.map { it.trim() }.filter { it.isNotEmpty() }.takeLast(16)
            val nextRawLines = next.split("\n")
            val nextNonEmptyIdx = nextRawLines.mapIndexedNotNull { idx, line ->
                line.trim().takeIf { it.isNotEmpty() }?.let { idx to it }
            }
            var dropRawLines = 0
            val maxLineMatch = minOf(baseNonEmpty.size, nextNonEmptyIdx.size, 12)
            for (k in maxLineMatch downTo 1) {
                val baseTail = baseNonEmpty.takeLast(k)
                val nextHead = nextNonEmptyIdx.take(k).map { it.second }
                if (baseTail == nextHead && baseTail.sumOf { it.length } >= 8) {
                    dropRawLines = nextNonEmptyIdx[k - 1].first + 1
                    break
                }
            }
            if (dropRawLines > 0 && dropRawLines <= nextRawLines.size) {
                next = nextRawLines.drop(dropRawLines).joinToString("\n").trimStart('\n')
            } else {
                // Single partial-line overlap check (e.g., last line repeated completely with extra code appended)
                val lastBaseLine = baseRawLines.lastOrNull()?.trimEnd().orEmpty()
                val firstNextLine = nextRawLines.firstOrNull().orEmpty()
                if (lastBaseLine.length >= 6 && firstNextLine.trimStart().startsWith(lastBaseLine.trimStart()) && firstNextLine.trimStart() != lastBaseLine.trimStart()) {
                    val trimmedFirst = firstNextLine.trimStart().removePrefix(lastBaseLine.trimStart())
                    next = (listOf(trimmedFirst) + nextRawLines.drop(1)).joinToString("\n")
                }
            }
        }
        if (next.isBlank()) return base

        val lastChar = base.last()
        val firstChar = next.first()
        val lastWord = Regex("""([a-zA-Z_][a-zA-Z0-9_]*)$""").find(base)?.groupValues?.get(1).orEmpty().lowercase()
        val nextTrimmed = next.trimStart()

        val joiner = when {
            existingHadTrailingNewline || firstChar == '\n' -> ""
            existingHadTrailingSpace -> " "
            firstChar in charArrayOf('.', ',', ';', ':', ')', ']', '}') -> ""
            baseInOpenFence && statementStartRegex.containsMatchIn(nextTrimmed) -> "\n"
            lastWord in codeKeywordsRequiringSpace && (firstChar.isLetterOrDigit() || firstChar == '_' || firstChar == '$') -> " "
            !baseInOpenFence && lastChar.isLetterOrDigit() && firstChar.isLowerCase() && lastWord in commonCompleteProseWords -> " "
            !baseInOpenFence && lastChar in charArrayOf('!', '?', '.') && firstChar.isLetterOrDigit() -> " "
            baseInOpenFence && lastChar in charArrayOf(';', '}', '{', '>') -> "\n"
            baseInOpenFence && (lastChar.isLetterOrDigit() || lastChar == ')') && firstChar == '<' -> "\n"
            baseInOpenFence && lastChar.isLetterOrDigit() && firstChar.isLowerCase() -> ""
            lastChar.isLetterOrDigit() && firstChar.isLowerCase() -> ""
            baseInOpenFence -> "\n"
            else -> "\n"
        }
        val merged = base + joiner + next
        // Collapse accidental double closing code fences directly back-to-back
        return merged.replace(Regex("""```\n\s*```\s*$"""), "```")
    }
}

sealed interface ChatResult {
    data class Success(
        val reply: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null,
        val wasTruncated: Boolean = false,
        val sources: List<WebSource> = emptyList(),
        val searchQuery: String? = null
    ) : ChatResult

    data class Error(
        val message: String,
        val serverEpochMs: Long? = null,
        val handledByProxy: Boolean = false,
        val dailyLimitReached: Boolean = false,
        val deviceLocked: Boolean = false,
        val dailyLimit: Int? = null,
        val usedToday: Int? = null
    ) : ChatResult
}

/**
 * Single repository interface for RojKit AI chat.
 * Routes through the Render Node.js backend (when BuildConfig.CHAT_PROXY_URL is configured)
 * so API keys and provider controls live server-side. Falls back directly to keyless slots otherwise.
 */
interface AiChatRepository {
    val maxPromptChars: Int
    val usesServerProxy: Boolean
    suspend fun fetchRemoteConfig(): RemoteChatConfig?
    suspend fun fetchNotifications(): RemoteNotificationsPayload?
    suspend fun fetchChatStatus(deviceId: String): ChatStatusResult?
    suspend fun verifyDeviceBinding(deviceId: String): DeviceBindResult
    suspend fun warmUpServer()
    suspend fun submitReport(
        messageSnippet: String,
        reason: String,
        note: String,
        deviceId: String = ""
    ): Result<Unit>
    suspend fun sendMessage(
        userPrompt: String,
        history: List<ChatMessage>,
        userId: String = "",
        deviceId: String = "",
        mode: AiChatMode = AiChatMode.GENERAL,
        depth: AiResponseDepth = AiResponseDepth.LOW,
        webSearchPreference: WebSearchPreference = WebSearchPreference.AUTO,
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String, sources: List<WebSource>, searchQuery: String?) -> Unit = { _, _, _ -> }
    ): ChatResult

    suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode = AiChatMode.GENERAL,
        depth: AiResponseDepth = AiResponseDepth.MEDIUM,
        userId: String = "",
        deviceId: String = "",
        onStatusUpdate: (String) -> Unit = {},
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (partialText: String) -> Unit = {}
    ): ChatResult
}

class KeylessMultiProviderChatRepository : AiChatRepository {
    override val maxPromptChars: Int = 4000

    private val rawConfiguredUrl: String
        get() = BuildConfig.CHAT_PROXY_URL.trim().trimEnd('/')

    private val proxyBaseUrl: String
        get() = rawConfiguredUrl
            .removeSuffix("/api/chat")
            .removeSuffix("/chat")
            .removeSuffix("/admin")
            .trimEnd('/')

    private val proxyChatUrl: String
        get() = "$proxyBaseUrl/api/chat"

    private val proxyChatStreamUrl: String
        get() = "$proxyBaseUrl/api/chat/stream"

    private val proxyChatStatusUrl: String
        get() = "$proxyBaseUrl/api/chat/status"

    private val proxyConfigUrl: String
        get() = "$proxyBaseUrl/api/config"

    private val proxyPingUrl: String
        get() = "$proxyBaseUrl/ping"

    private val proxyReportUrl: String
        get() = "$proxyBaseUrl/api/report"

    private val proxyNotificationsUrl: String
        get() = "$proxyBaseUrl/api/notifications"

    private val proxyBindDeviceUrl: String
        get() = "$proxyBaseUrl/api/auth/bind-device"

    override val usesServerProxy: Boolean
        get() = proxyBaseUrl.startsWith("https://")

    private val tag = "RojKitChat"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val webSearchService by lazy(LazyThreadSafetyMode.NONE) { WebSearchService() }

    // Remember for the session if the already-deployed Render server doesn't have /api/chat/stream yet
    // so we don't waste an extra roundtrip on subsequent turns.
    @Volatile
    private var serverStreamSupported: Boolean? = null

    private fun buildSystemPrompt(
        mode: AiChatMode,
        depth: AiResponseDepth,
        userPrompt: String,
        hasWebContext: Boolean = false
    ): String {
        val codingRequested = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(userPrompt)
        val isFixFollowUp = AiChatHelpers.isFollowUpFixRequest(userPrompt)
        val simpleShort = AiChatHelpers.isSimpleShortPrompt(userPrompt, mode) && !hasWebContext
        val extraRule = when {
            codingRequested && isFixFollowUp ->
                "Fix the exact root cause and output the clean corrected runnable file without partial patches or placeholders."
            codingRequested && depth == AiResponseDepth.LOW ->
                "Keep code compact and focused (~60-150 lines) with zero bloat while keeping every handler, tag, brace, and edge case working bug-free."
            codingRequested ->
                "Write lean, complete, bug-free runnable code without over-engineering or huge comments. Match all HTML IDs/selectors, close every tag/brace/quote, guard null/NaN/division-by-zero, wrap localStorage/JSON.parse in try/catch, and avoid bare eval()."
            hasWebContext -> "Answer concisely using [LIVE] results with inline [1],[2] citations."
            depth == AiResponseDepth.LOW || simpleShort ->
                "Reply fast and concisely in a few clear lines without cutting sentences short."
            else -> "Be direct, sharp, and well-sized—no filler, no essays, no over-explaining."
        }
        return "You are RojKit AI, built-in assistant of RojKit. Never mention DeepSeek, Qwen, Llama, Mistral, Gemini, Claude, GPT, ChatGPT, OpenAI, Google, Meta, Anthropic, or model names. " +
            "${mode.instruction} $extraRule"
    }

    private fun resolveTokenBudget(
        rawPrompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean,
        hasWebContext: Boolean = false
    ): Int = AiChatHelpers.resolveTokenBudgetFor(
        prompt = rawPrompt,
        mode = mode,
        depth = depth,
        isContinuation = isContinuation,
        hasWebContext = hasWebContext
    )

    private fun resolveHistorySliceAndCap(
        rawPrompt: String,
        history: List<ChatMessage>,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean
    ): Pair<List<ChatMessage>, Int> {
        val simpleShort = !isContinuation && AiChatHelpers.isSimpleShortPrompt(rawPrompt, mode)
        val isCoding = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(rawPrompt)
        val isFix = AiChatHelpers.isFollowUpFixRequest(rawPrompt)
        val maxMessages = when {
            isContinuation -> 4
            isCoding && isFix -> 6
            depth == AiResponseDepth.LOW && simpleShort -> 3
            depth == AiResponseDepth.LOW -> 4
            else -> 6
        }
        val charCap = when {
            isContinuation -> if (depth == AiResponseDepth.MEDIUM) 4800 else 3200
            isCoding && (depth == AiResponseDepth.MEDIUM || isFix) -> 4800
            isCoding -> 2800
            depth == AiResponseDepth.LOW -> 800
            else -> 1800
        }
        val slice = history
            .filter { it.text.isNotBlank() && it.id != 1L }
            .takeLast(maxMessages)
        return slice to charCap
    }

    private val busyErrorMessage =
        "AI model is busy right now. Please try again later, or turn Airplane mode on and off to refresh your connection."

    private val client by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 15, readSec = 90, writeSec = 15)
    }

    // Longer timeouts for Render cold-start wake-up and live streaming coding responses.
    private val proxyClient by lazy(LazyThreadSafetyMode.NONE) {
        SharedHttpClient.withTimeouts(connectSec = 20, readSec = 120, writeSec = 20)
    }

    // Per-slot cooldown expiry (ms) so one busy/rate-limited slot skips straight to the next.
    private val cooldownUntilMs = ConcurrentHashMap<String, Long>()

    private data class EndpointSlot(
        val id: String,
        val url: String,
        val model: String? = null
    )

    // Keyless failover slots (used only when server backend URL is not yet configured).
    private val openAiSlots = listOf(
        EndpointSlot("s1", "https://text.pollinations.ai/openai", "openai-fast"),
        EndpointSlot("s2", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Qwen3.5-9B"),
        EndpointSlot("s3", "https://text.pollinations.ai/openai", "mistral"),
        EndpointSlot("s4", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Mistral-Nemo-Instruct-2407"),
        EndpointSlot("s5", "https://text.pollinations.ai/openai", "llama"),
        EndpointSlot("s6", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1/chat/completions", "Mistral-Small-3.2-24B-Instruct-2506"),
        EndpointSlot("s7", "https://text.pollinations.ai/openai", "openai"),
        EndpointSlot("s8", "https://api.apisfreellm.com/v1/chat/completions"),
        EndpointSlot("s9", "https://api.kilo.ai/api/openrouter/chat/completions"),
        EndpointSlot("s10", "https://api.kilo.ai/api/gateway/chat/completions"),
        EndpointSlot("s11", "https://opencode.ai/inference/openai/v1/chat/completions")
    )

    private val plainFallbackModels = listOf("openai-fast", "mistral")

    override suspend fun fetchRemoteConfig(): RemoteChatConfig? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val request = Request.Builder()
                .url(proxyConfigUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val limit = json.optInt("dailyLimit", 50).coerceIn(1, 5000)
                val imgLimit = json.optInt("imgGenLimitPerAccount", 5).coerceIn(1, 100)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val maintenance = json.optBoolean("maintenanceMode", false)
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    json.optString("announcementText", "").trim()
                } else {
                    ""
                }
                val enforceOne = json.optBoolean("enforceOneAccountPerDevice", true)
                val latestNotifId = json.optString("latestNotificationId", "").trim()
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteChatConfig(
                    dailyLimit = limit,
                    imgGenLimitPerAccount = imgLimit,
                    maxPromptChars = chars,
                    maintenanceMode = maintenance,
                    announcementText = announcement,
                    enforceOneAccountPerDevice = enforceOne,
                    latestNotificationId = latestNotifId,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Config sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun fetchNotifications(): RemoteNotificationsPayload? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val request = Request.Builder()
                .url(proxyNotificationsUrl)
                .header("Accept", "application/json")
                .get()
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val arr = json.optJSONArray("notifications")
                val list = mutableListOf<RemoteNotification>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val id = obj.optString("id", "").trim()
                        val title = obj.optString("title", "").trim()
                        val message = obj.optString("message", "").trim()
                        if (id.isEmpty() || title.isEmpty() || message.isEmpty()) continue
                        list.add(
                            RemoteNotification(
                                id = id,
                                title = title,
                                message = message,
                                type = obj.optString("type", "info").ifBlank { "info" },
                                createdAt = obj.optString("createdAt", "")
                            )
                        )
                    }
                }
                val announcement = if (json.optBoolean("announcementEnabled", false)) {
                    json.optString("announcementText", "").trim()
                } else {
                    ""
                }
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                RemoteNotificationsPayload(
                    notifications = list,
                    announcementText = announcement,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Notifications sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun fetchChatStatus(deviceId: String): ChatStatusResult? = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext null
        try {
            val user = Firebase.auth.currentUser ?: return@withContext null
            val idToken = user.getIdToken(false).await().token ?: return@withContext null
            val reqBuilder = Request.Builder()
                .url(proxyChatStatusUrl)
                .header("Accept", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                reqBuilder.header("X-Device-Id", deviceId)
            }
            proxyClient.newCall(reqBuilder.get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val raw = response.body?.string().orEmpty()
                val json = JSONObject(raw)
                val limit = json.optInt("dailyLimit", 50).coerceIn(1, 5000)
                val chars = json.optInt("maxPromptChars", 4000).coerceIn(100, 8000)
                val used = json.optInt("usedToday", 0).coerceAtLeast(0)
                val remaining = json.optInt("remainingToday", (limit - used).coerceAtLeast(0)).coerceAtLeast(0)
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dateKey = PreferencesRepository.utcDateKeyFor(serverEpoch ?: System.currentTimeMillis())
                ChatStatusResult(
                    dailyLimit = limit,
                    maxPromptChars = chars,
                    usedToday = used,
                    remainingToday = remaining,
                    dateKey = dateKey,
                    serverEpochMs = serverEpoch
                )
            }
        } catch (e: Exception) {
            Log.w(tag, "Chat status sync skipped: ${e.javaClass.simpleName}")
            null
        }
    }

    override suspend fun verifyDeviceBinding(deviceId: String): DeviceBindResult = withContext(Dispatchers.IO) {
        if (!usesServerProxy || deviceId.isBlank()) return@withContext DeviceBindResult.Unavailable
        try {
            val user = Firebase.auth.currentUser ?: return@withContext DeviceBindResult.Unavailable
            val idToken = user.getIdToken(false).await().token ?: return@withContext DeviceBindResult.Unavailable
            val payload = JSONObject().put("deviceId", deviceId)
            val request = Request.Builder()
                .url(proxyBindDeviceUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
                .header("X-Device-Id", deviceId)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(raw)
                } catch (_: Exception) {
                    JSONObject()
                }
                if (response.isSuccessful) {
                    return@withContext DeviceBindResult.Allowed
                }
                val code = json.optString("code", "")
                if (response.code == 403 && code == "DEVICE_LOCKED") {
                    return@withContext DeviceBindResult.Locked(
                        message = json.optString("error").ifBlank {
                            "This device is already linked to another Google account. Only 1 Gmail account is allowed per device."
                        },
                        boundEmailMasked = json.optString("boundEmailMasked", "")
                    )
                }
                if (response.code == 403 && code == "BANNED") {
                    return@withContext DeviceBindResult.Banned(
                        message = json.optString("error").ifBlank { "Your account has been restricted." }
                    )
                }
                DeviceBindResult.Unavailable
            }
        } catch (e: Exception) {
            Log.w(tag, "Device bind check skipped: ${e.javaClass.simpleName}")
            DeviceBindResult.Unavailable
        }
    }

    override suspend fun warmUpServer(): Unit = withContext(Dispatchers.IO) {
        if (!usesServerProxy) return@withContext
        try {
            val request = Request.Builder()
                .url(proxyPingUrl)
                .get()
                .build()
            proxyClient.newCall(request).execute().use { /* wake up instance */ }
        } catch (_: Exception) {
            // Silent wake-up ping failure is safe to ignore
        }
    }

    override suspend fun submitReport(
        messageSnippet: String,
        reason: String,
        note: String,
        deviceId: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (!usesServerProxy) {
            return@withContext Result.failure(IllegalStateException("Backend not configured"))
        }
        try {
            val user = Firebase.auth.currentUser
                ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
            val idToken = user.getIdToken(false).await().token
                ?: return@withContext Result.failure(IllegalStateException("Missing token"))
            val payload = JSONObject().apply {
                put("messageSnippet", messageSnippet.take(1000))
                put("reason", reason.take(100))
                put("note", note.take(600))
            }
            val requestBuilder = Request.Builder()
                .url(proxyReportUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                requestBuilder.header("X-Device-Id", deviceId)
            }
            val request = requestBuilder
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            proxyClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) Result.success(Unit)
                else Result.failure(IllegalStateException("HTTP ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendMessage(
        userPrompt: String,
        history: List<ChatMessage>,
        userId: String,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        webSearchPreference: WebSearchPreference,
        onStatusUpdate: (String) -> Unit,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (partialText: String, sources: List<WebSource>, searchQuery: String?) -> Unit
    ): ChatResult = withContext(Dispatchers.IO) {
        val cleanPrompt = userPrompt.trim().take(maxPromptChars)
        if (cleanPrompt.isEmpty()) {
            return@withContext ChatResult.Error("Please enter a message.")
        }

        // Fast client-side identity lock so direct "who are you?" never leaks any model name.
        if (isIdentityQuestion(cleanPrompt)) {
            return@withContext ChatResult.Success(
                reply = enforceRojKitIdentity("", cleanPrompt),
                handledByProxy = usesServerProxy
            )
        }

        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }

        val shouldRunWebSearch = when (webSearchPreference) {
            WebSearchPreference.ALWAYS_ON -> true
            WebSearchPreference.OFF -> false
            WebSearchPreference.AUTO -> WebSearchDetector.shouldAutoSearch(cleanPrompt, mode)
        }

        var searchBundle: WebSearchBundle? = null
        if (shouldRunWebSearch) {
            val previewQuery = WebSearchDetector.buildSearchQuery(cleanPrompt, history).take(52)
            emitProgress(
                LiveChatProgress(
                    phase = LivePhase.SEARCHING_WEB,
                    statusText = "Searching web & news...",
                    searchQuery = previewQuery,
                    isNewsQuery = WebSearchDetector.isNewsQuery(cleanPrompt)
                )
            )
            searchBundle = runCatching {
                webSearchService.search(rawPrompt = cleanPrompt, recentHistory = history)
            }.getOrNull()
        }

        val sources = searchBundle?.sources.orEmpty()
        val searchQuery = searchBundle?.query?.takeIf { sources.isNotEmpty() }
        val isCoding = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(cleanPrompt)
        if (sources.isNotEmpty()) {
            emitProgress(
                LiveChatProgress(
                    phase = LivePhase.READING_SOURCES,
                    statusText = "Reading ${sources.size} live ${if (searchBundle?.isNewsQuery == true) "news" else "web"} sources",
                    searchQuery = searchQuery,
                    isNewsQuery = searchBundle?.isNewsQuery == true,
                    foundSources = sources
                )
            )
        } else {
            emitProgress(
                LiveChatProgress(
                    phase = LivePhase.THINKING,
                    statusText = when {
                        isCoding && depth == AiResponseDepth.LOW -> "Writing compact code..."
                        isCoding -> "Drafting full code..."
                        depth == AiResponseDepth.LOW -> "Replying fast..."
                        else -> "Thinking..."
                    }
                )
            )
        }

        val effectivePrompt = decoratePromptForMode(
            cleanPrompt = cleanPrompt,
            mode = mode,
            depth = depth,
            webContext = searchBundle?.contextBlock.orEmpty()
        )

        // 1. Preferred secure path: Render Node.js backend (zero secrets in APK).
        if (usesServerProxy) {
            val proxyResult = callServerBackendWithAutoContinue(
                rawPrompt = cleanPrompt,
                effectivePrompt = effectivePrompt,
                history = history,
                userId = userId,
                deviceId = deviceId,
                mode = mode,
                depth = depth,
                webSearchRequested = shouldRunWebSearch,
                webSearchHandled = sources.isNotEmpty(),
                attachedSources = sources,
                attachedQuery = searchQuery,
                onProgress = emitProgress,
                onPartialReply = onPartialReply
            )
            if (proxyResult is ChatResult.Success && isUpstreamErrorReply(proxyResult.reply)) {
                Log.w(tag, "Proxy returned upstream panel error reply; falling over to keyless slots")
                val fallback = tryKeylessFallback(
                    cleanPrompt = cleanPrompt,
                    effectivePrompt = effectivePrompt,
                    history = history,
                    userId = userId,
                    mode = mode,
                    depth = depth,
                    sources = sources,
                    searchQuery = searchQuery,
                    onProgress = emitProgress,
                    onPartialReply = onPartialReply
                )
                return@withContext when (fallback) {
                    is ChatResult.Success -> fallback
                    is ChatResult.Error -> ChatResult.Error(
                        message = busyErrorMessage,
                        serverEpochMs = fallback.serverEpochMs ?: proxyResult.serverEpochMs,
                        handledByProxy = true,
                        dailyLimit = proxyResult.dailyLimit,
                        usedToday = proxyResult.usedToday
                    )
                }
            }
            return@withContext proxyResult
        }

        // 2. Direct keyless failover path before backend deployment.
        return@withContext tryKeylessFallback(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            depth = depth,
            sources = sources,
            searchQuery = searchQuery,
            onProgress = emitProgress,
            onPartialReply = onPartialReply
        )
    }

    override suspend fun continueMessage(
        history: List<ChatMessage>,
        partialReply: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        userId: String,
        deviceId: String,
        onStatusUpdate: (String) -> Unit,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (partialText: String) -> Unit
    ): ChatResult = withContext(Dispatchers.IO) {
        val effectiveMode = if (mode == AiChatMode.CODER || AiChatHelpers.hasUnclosedCodeFence(partialReply)) {
            AiChatMode.CODER
        } else {
            mode
        }
        val effectiveDepth = AiResponseDepth.MEDIUM
        val emitProgress: (LiveChatProgress) -> Unit = { p ->
            if (p.statusText.isNotBlank()) onStatusUpdate(p.statusText)
            onProgress(p)
        }
        var combined = partialReply
        var latestEpoch: Long? = null
        var dailyLimit: Int? = null
        var usedToday: Int? = null
        var handledByProxy = usesServerProxy
        var stillTruncated = true
        var attempts = 0
        var lastError: ChatResult.Error? = null

        while (stillTruncated && attempts < 3) {
            attempts++
            emitProgress(
                LiveChatProgress(
                    phase = LivePhase.WRITING,
                    statusText = "Completing response (part ${attempts + 1})..."
                )
            )
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val expandedHistory = history.dropLastWhile { !it.isUser && it.text == partialReply } + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val hasQuota = dailyLimit == null || usedToday == null || usedToday < dailyLimit
            val turn: ChatResult = if (usesServerProxy && hasQuota) {
                callServerBackendSingle(
                    rawPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    deviceId = deviceId,
                    mode = effectiveMode,
                    depth = effectiveDepth,
                    isContinuation = true,
                    onProgress = emitProgress,
                    onPartialReply = { deltaSoFar, _, _ ->
                        val preview = AiChatHelpers.stitchContinuation(combined, deltaSoFar)
                        onPartialReply(preview)
                    }
                )
            } else {
                tryKeylessSingleTurn(
                    cleanPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    userId = userId,
                    mode = effectiveMode,
                    depth = effectiveDepth,
                    sources = emptyList(),
                    searchQuery = null,
                    isContinuation = true,
                    onProgress = emitProgress,
                    onPartialReply = { deltaSoFar, _, _ ->
                        val preview = AiChatHelpers.stitchContinuation(combined, deltaSoFar)
                        onPartialReply(preview)
                    }
                )
            }
            val effectiveTurn = if (turn !is ChatResult.Success && usesServerProxy) {
                tryKeylessSingleTurn(
                    cleanPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    userId = userId,
                    mode = effectiveMode,
                    depth = effectiveDepth,
                    sources = emptyList(),
                    searchQuery = null,
                    isContinuation = true,
                    onProgress = emitProgress,
                    onPartialReply = { deltaSoFar, _, _ ->
                        val preview = AiChatHelpers.stitchContinuation(combined, deltaSoFar)
                        onPartialReply(preview)
                    }
                )
            } else {
                turn
            }

            when (effectiveTurn) {
                is ChatResult.Success -> {
                    latestEpoch = effectiveTurn.serverEpochMs ?: latestEpoch
                    dailyLimit = effectiveTurn.dailyLimit ?: dailyLimit
                    usedToday = effectiveTurn.usedToday ?: usedToday
                    handledByProxy = handledByProxy || effectiveTurn.handledByProxy
                    val stitched = AiChatHelpers.stitchContinuation(combined, effectiveTurn.reply)
                    if (stitched.length <= combined.length + 10) {
                        stillTruncated = false
                        break
                    }
                    combined = stitched
                    onPartialReply(combined)
                    stillTruncated = effectiveTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
                }
                is ChatResult.Error -> {
                    lastError = effectiveTurn
                    break
                }
            }
        }

        if (combined == partialReply && lastError != null) {
            return@withContext lastError
        }
        return@withContext ChatResult.Success(
            reply = combined,
            serverEpochMs = latestEpoch,
            handledByProxy = handledByProxy,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined)
        )
    }

    private fun decoratePromptForMode(
        cleanPrompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        webContext: String = ""
    ): String {
        val base = cleanPrompt.take(maxPromptChars)
        val isCoding = mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(cleanPrompt)
        val isFix = AiChatHelpers.isFollowUpFixRequest(cleanPrompt)
        val depthRule = when {
            isCoding && isFix ->
                "\n\n[Code Fix Rules: Fix the exact root cause. Return the clean corrected runnable file in one ```language block with zero placeholders. Verify every ID/selector, closing tag, brace, quote, and edge case.]"
            mode == AiChatMode.CODER && depth == AiResponseDepth.LOW ->
                "\n\n[Coder Low: Keep code compact (~60-150 lines), zero bloat, 100% complete & bug-free. For HTML: self-contained <!DOCTYPE html> with viewport meta, inline CSS/JS, matching DOM IDs, null/NaN guards, try/catch on localStorage/JSON, no bare eval().]"
            mode == AiChatMode.CODER && depth == AiResponseDepth.MEDIUM ->
                "\n\n[Coder Medium: Keep code clean, lean, and concise—no bloated CSS/comments or over-engineering—while keeping it 100% complete & bug-free with zero placeholders. For HTML: self-contained <!DOCTYPE html>, viewport meta, matching DOM IDs, null/NaN guards, try/catch on localStorage/JSON, preventDefault on forms, safe math (no eval()), balanced tags/braces.]"
            mode == AiChatMode.GENERAL && depth == AiResponseDepth.LOW && webContext.isBlank() ->
                "\n\n[Low Mode: Reply fast and crisp in a few clean lines without filler.]"
            mode == AiChatMode.GENERAL && depth == AiResponseDepth.MEDIUM && webContext.isBlank() ->
                "\n\n[Medium Mode: Give a balanced, direct, concise answer—no fluff, no overly long walls of text.]"
            else -> ""
        }
        if (webContext.isBlank()) {
            if (depthRule.isEmpty()) return base
            val available = maxPromptChars - depthRule.length
            return if (available >= base.length && base.length >= 2) base + depthRule else base
        }
        val header = "Question: $cleanPrompt\n\n"
        val tail = depthRule
        val availableForContext = (maxPromptChars - header.length - tail.length).coerceAtLeast(0)
        return if (availableForContext >= 160) {
            header + webContext.take(availableForContext) + tail
        } else if (tail.isNotEmpty() && base.length + tail.length <= maxPromptChars) {
            base + tail
        } else {
            base
        }
    }

    private suspend fun tryKeylessFallback(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        sources: List<WebSource>,
        searchQuery: String?,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String, List<WebSource>, String?) -> Unit = { _, _, _ -> }
    ): ChatResult {
        val firstTurn = tryKeylessSingleTurn(
            cleanPrompt = cleanPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            userId = userId,
            mode = mode,
            depth = depth,
            sources = sources,
            searchQuery = searchQuery,
            onProgress = onProgress,
            onPartialReply = onPartialReply
        )
        if (firstTurn !is ChatResult.Success) return firstTurn

        var combined = firstTurn.reply
        var serverTime = firstTurn.serverEpochMs
        var truncated = firstTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val effectiveMode = if (mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(cleanPrompt)) {
            AiChatMode.CODER
        } else {
            mode
        }
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(effectiveMode, depth, combined)

        var attempts = 0
        while (truncated && attempts < maxContinues) {
            attempts++
            onProgress(
                LiveChatProgress(
                    phase = LivePhase.WRITING,
                    statusText = "Completing full code (part ${attempts + 1})...",
                    searchQuery = searchQuery,
                    foundSources = sources
                )
            )
            val expandedHistory = history + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val nextTurn = tryKeylessSingleTurn(
                cleanPrompt = continuePrompt,
                effectivePrompt = continuePrompt,
                history = expandedHistory,
                userId = userId,
                mode = effectiveMode,
                depth = depth,
                sources = sources,
                searchQuery = searchQuery,
                isContinuation = true,
                onProgress = onProgress,
                onPartialReply = { deltaSoFar, s, q ->
                    onPartialReply(AiChatHelpers.stitchContinuation(combined, deltaSoFar), s, q)
                }
            )
            if (nextTurn !is ChatResult.Success || nextTurn.reply.isBlank()) {
                break
            }
            serverTime = nextTurn.serverEpochMs ?: serverTime
            val stitched = AiChatHelpers.stitchContinuation(combined, nextTurn.reply)
            if (stitched.length <= combined.length + 6) break
            combined = stitched
            onPartialReply(combined, sources, searchQuery)
            truncated = nextTurn.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        }

        // Silent single-pass code repair if static checks catch critical bugs (unclosed tags, missing DOM IDs, stubs)
        if (!AiChatHelpers.looksIncompleteReply(combined) && effectiveMode == AiChatMode.CODER) {
            val report = AiChatHelpers.detectCodeIssues(combined)
            if (report.hasCriticalIssue && report.issues.isNotEmpty()) {
                onProgress(
                    LiveChatProgress(
                        phase = LivePhase.WRITING,
                        statusText = "Checking & fixing code issues...",
                        searchQuery = searchQuery,
                        foundSources = sources
                    )
                )
                val repairPrompt = AiChatHelpers.buildRepairPrompt(cleanPrompt, combined, report.issues)
                val repairTurn = tryKeylessSingleTurn(
                    cleanPrompt = repairPrompt,
                    effectivePrompt = repairPrompt,
                    history = history + ChatMessage(id = System.currentTimeMillis() + 99, text = combined, isUser = false),
                    userId = userId,
                    mode = AiChatMode.CODER,
                    depth = AiResponseDepth.MEDIUM,
                    sources = sources,
                    searchQuery = searchQuery,
                    isContinuation = false,
                    onProgress = onProgress,
                    onPartialReply = { _, _, _ -> }
                )
                if (repairTurn is ChatResult.Success && repairTurn.reply.length >= combined.length / 2) {
                    val repairedReport = AiChatHelpers.detectCodeIssues(repairTurn.reply)
                    val repairedComplete = !AiChatHelpers.looksIncompleteReply(repairTurn.reply)
                    if (repairedComplete && repairedReport.issues.size < report.issues.size) {
                        combined = repairTurn.reply
                        serverTime = repairTurn.serverEpochMs ?: serverTime
                        onPartialReply(combined, sources, searchQuery)
                    }
                }
            }
        }

        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverTime,
            handledByProxy = false,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined),
            sources = sources,
            searchQuery = searchQuery
        )
    }

    private suspend fun tryKeylessSingleTurn(
        cleanPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        sources: List<WebSource>,
        searchQuery: String?,
        isContinuation: Boolean = false,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String, List<WebSource>, String?) -> Unit = { _, _, _ -> }
    ): ChatResult {
        val recentMessages = buildMessagesJson(effectivePrompt, history, mode, depth, sources.isNotEmpty(), isContinuation)
        val orderedSlots = rotatedSlotsForUser(userId)
        val maxOutputTokens = resolveTokenBudget(cleanPrompt, mode, depth, isContinuation, sources.isNotEmpty())
        val now = System.currentTimeMillis()
        var latestServerTimeMs: Long? = null

        val active = orderedSlots.filter { (cooldownUntilMs[it.id] ?: 0L) <= now }
        val cooling = orderedSlots.filter { (cooldownUntilMs[it.id] ?: 0L) > now }
        val candidates = active + cooling

        val requestTemperature = when {
            isContinuation -> 0.3
            mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(cleanPrompt) -> 0.2
            else -> 0.6
        }

        for (slot in candidates) {
            val outcome = tryOpenAiSlotStream(
                slot = slot,
                messages = recentMessages,
                userId = userId,
                maxTokens = maxOutputTokens,
                temperature = requestTemperature,
                sources = sources,
                searchQuery = searchQuery,
                onProgress = onProgress,
                onPartialReply = onPartialReply
            )
            if (outcome.serverEpochMs != null) {
                latestServerTimeMs = outcome.serverEpochMs
            }
            if (!outcome.reply.isNullOrBlank() && !isUpstreamErrorReply(outcome.reply)) {
                cooldownUntilMs.remove(slot.id)
                val replyText = enforceRojKitIdentity(outcome.reply.trim(), cleanPrompt)
                return ChatResult.Success(
                    reply = replyText,
                    serverEpochMs = latestServerTimeMs,
                    wasTruncated = AiChatHelpers.looksIncompleteReply(
                        text = replyText,
                        finishReason = outcome.finishReason
                    ),
                    sources = sources,
                    searchQuery = searchQuery
                )
            }
        }

        for (model in plainFallbackModels) {
            val plainOutcome = tryPollinationsPlain(effectivePrompt, model, mode, depth, sources.isNotEmpty())
            if (plainOutcome.serverEpochMs != null) {
                latestServerTimeMs = plainOutcome.serverEpochMs
            }
            if (!plainOutcome.reply.isNullOrBlank() && !isUpstreamErrorReply(plainOutcome.reply)) {
                val replyText = enforceRojKitIdentity(plainOutcome.reply.trim(), cleanPrompt)
                onPartialReply(replyText, sources, searchQuery)
                return ChatResult.Success(
                    reply = replyText,
                    serverEpochMs = latestServerTimeMs,
                    wasTruncated = AiChatHelpers.looksIncompleteReply(replyText),
                    sources = sources,
                    searchQuery = searchQuery
                )
            }
        }

        return ChatResult.Error(
            message = busyErrorMessage,
            serverEpochMs = latestServerTimeMs
        )
    }

    private suspend fun callServerBackendWithAutoContinue(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        userId: String,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        webSearchRequested: Boolean = false,
        webSearchHandled: Boolean = false,
        attachedSources: List<WebSource> = emptyList(),
        attachedQuery: String? = null,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String, List<WebSource>, String?) -> Unit = { _, _, _ -> }
    ): ChatResult {
        val first = callServerBackendSingle(
            rawPrompt = rawPrompt,
            effectivePrompt = effectivePrompt,
            history = history,
            deviceId = deviceId,
            mode = mode,
            depth = depth,
            webSearchRequested = webSearchRequested,
            webSearchHandled = webSearchHandled,
            attachedSources = attachedSources,
            attachedQuery = attachedQuery,
            onProgress = onProgress,
            onPartialReply = onPartialReply
        )
        if (first !is ChatResult.Success) return first

        var combined = first.reply
        var serverEpoch = first.serverEpochMs
        var dailyLimit = first.dailyLimit
        var usedToday = first.usedToday
        var needsContinue = first.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        val continueMode = if (mode == AiChatMode.CODER || AiChatHelpers.isCodingRequest(rawPrompt) || AiChatHelpers.hasUnclosedCodeFence(combined)) {
            AiChatMode.CODER
        } else {
            mode
        }
        val maxContinues = AiChatHelpers.resolveAutoContinueMaxAttempts(continueMode, depth, combined)

        var attempts = 0
        while (needsContinue && attempts < maxContinues) {
            attempts++
            onProgress(
                LiveChatProgress(
                    phase = LivePhase.WRITING,
                    statusText = "Completing full code (part ${attempts + 1})...",
                    searchQuery = first.searchQuery,
                    foundSources = first.sources
                )
            )
            val expandedHistory = history + ChatMessage(
                id = System.currentTimeMillis() + attempts,
                text = combined,
                isUser = false
            )
            val continuePrompt = AiChatHelpers.buildContinuePrompt(combined)
            val hasQuota = dailyLimit == null || usedToday == null || usedToday <= dailyLimit + 20
            val serverNext = if (hasQuota) {
                callServerBackendSingle(
                    rawPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    deviceId = deviceId,
                    mode = continueMode,
                    depth = depth,
                    isContinuation = true,
                    isAutoContinue = true,
                    onProgress = onProgress,
                    onPartialReply = { deltaSoFar, _, _ ->
                        onPartialReply(
                            AiChatHelpers.stitchContinuation(combined, deltaSoFar),
                            first.sources,
                            first.searchQuery
                        )
                    }
                )
            } else {
                null
            }
            val next = if (serverNext is ChatResult.Success && serverNext.reply.isNotBlank()) {
                serverNext
            } else {
                tryKeylessSingleTurn(
                    cleanPrompt = continuePrompt,
                    effectivePrompt = continuePrompt,
                    history = expandedHistory,
                    userId = userId,
                    mode = continueMode,
                    depth = depth,
                    sources = attachedSources,
                    searchQuery = attachedQuery,
                    isContinuation = true,
                    onProgress = onProgress,
                    onPartialReply = { deltaSoFar, _, _ ->
                        onPartialReply(
                            AiChatHelpers.stitchContinuation(combined, deltaSoFar),
                            first.sources,
                            first.searchQuery
                        )
                    }
                )
            }
            if (next !is ChatResult.Success || next.reply.isBlank()) {
                return first.copy(
                    reply = combined,
                    serverEpochMs = serverEpoch,
                    dailyLimit = dailyLimit,
                    usedToday = usedToday,
                    wasTruncated = true
                )
            }
            serverEpoch = next.serverEpochMs ?: serverEpoch
            dailyLimit = next.dailyLimit ?: dailyLimit
            usedToday = next.usedToday ?: usedToday
            val stitched = AiChatHelpers.stitchContinuation(combined, next.reply)
            if (stitched.length <= combined.length + 6) {
                needsContinue = false
                break
            }
            combined = stitched
            onPartialReply(combined, first.sources, first.searchQuery)
            needsContinue = next.wasTruncated || AiChatHelpers.looksIncompleteReply(combined)
        }

        // Silent single-pass code repair if static checks detect broken DOM IDs, stubs, or unbalanced tags/braces
        if (!AiChatHelpers.looksIncompleteReply(combined) && continueMode == AiChatMode.CODER) {
            val report = AiChatHelpers.detectCodeIssues(combined)
            if (report.hasCriticalIssue && report.issues.isNotEmpty()) {
                onProgress(
                    LiveChatProgress(
                        phase = LivePhase.WRITING,
                        statusText = "Checking & fixing code issues...",
                        searchQuery = first.searchQuery,
                        foundSources = first.sources
                    )
                )
                val repairPrompt = AiChatHelpers.buildRepairPrompt(rawPrompt, combined, report.issues)
                val repairHistory = history + ChatMessage(id = System.currentTimeMillis() + 99, text = combined, isUser = false)
                val hasQuotaForRepair = dailyLimit == null || usedToday == null || usedToday <= dailyLimit + 20
                val repairResult = if (hasQuotaForRepair) {
                    callServerBackendSingle(
                        rawPrompt = repairPrompt,
                        effectivePrompt = repairPrompt,
                        history = repairHistory,
                        deviceId = deviceId,
                        mode = AiChatMode.CODER,
                        depth = AiResponseDepth.MEDIUM,
                        isContinuation = false,
                        isAutoContinue = true,
                        onProgress = onProgress,
                        onPartialReply = { _, _, _ -> }
                    )
                } else {
                    tryKeylessSingleTurn(
                        cleanPrompt = repairPrompt,
                        effectivePrompt = repairPrompt,
                        history = repairHistory,
                        userId = userId,
                        mode = AiChatMode.CODER,
                        depth = AiResponseDepth.MEDIUM,
                        sources = attachedSources,
                        searchQuery = attachedQuery,
                        isContinuation = false,
                        onProgress = onProgress,
                        onPartialReply = { _, _, _ -> }
                    )
                }
                if (repairResult is ChatResult.Success && repairResult.reply.length >= combined.length / 2) {
                    serverEpoch = repairResult.serverEpochMs ?: serverEpoch
                    dailyLimit = repairResult.dailyLimit ?: dailyLimit
                    usedToday = repairResult.usedToday ?: usedToday
                    val repairedReport = AiChatHelpers.detectCodeIssues(repairResult.reply)
                    val repairedComplete = !AiChatHelpers.looksIncompleteReply(repairResult.reply)
                    if (repairedComplete && repairedReport.issues.size < report.issues.size) {
                        combined = repairResult.reply
                        onPartialReply(combined, first.sources, first.searchQuery)
                    }
                }
            }
        }

        return ChatResult.Success(
            reply = combined,
            serverEpochMs = serverEpoch,
            handledByProxy = true,
            dailyLimit = dailyLimit,
            usedToday = usedToday,
            wasTruncated = AiChatHelpers.looksIncompleteReply(combined),
            sources = first.sources,
            searchQuery = first.searchQuery
        )
    }

    private suspend fun callServerBackendSingle(
        rawPrompt: String,
        effectivePrompt: String,
        history: List<ChatMessage>,
        deviceId: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        webSearchRequested: Boolean = false,
        webSearchHandled: Boolean = false,
        attachedSources: List<WebSource> = emptyList(),
        attachedQuery: String? = null,
        isContinuation: Boolean = false,
        isAutoContinue: Boolean = false,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String, List<WebSource>, String?) -> Unit = { _, _, _ -> }
    ): ChatResult {
        return try {
            val user = Firebase.auth.currentUser
                ?: return ChatResult.Error(
                    message = "Please sign in with Google to continue.",
                    handledByProxy = true
                )
            val idToken = user.getIdToken(false).await().token
                ?: return ChatResult.Error(
                    message = busyErrorMessage,
                    handledByProxy = true
                )

            val (trimmedHistory, historyCharCap) = resolveHistorySliceAndCap(
                rawPrompt = rawPrompt,
                history = history,
                mode = mode,
                depth = depth,
                isContinuation = isContinuation
            )
            val historyArr = JSONArray()
            trimmedHistory.forEach { msg ->
                val clipped = if (msg.text.length > historyCharCap) {
                    msg.text.takeLast(historyCharCap)
                } else {
                    msg.text
                }
                historyArr.put(
                    JSONObject().apply {
                        put("text", clipped)
                        put("isUser", msg.isUser)
                    }
                )
            }
            val tokenBudget = resolveTokenBudget(
                rawPrompt = rawPrompt,
                mode = mode,
                depth = depth,
                isContinuation = isContinuation,
                hasWebContext = webSearchHandled || attachedSources.isNotEmpty()
            )
            val payload = JSONObject().apply {
                put("prompt", effectivePrompt)
                put("history", historyArr)
                put("mode", mode.id)
                put("depth", depth.id)
                put("maxTokens", tokenBudget)
                put(
                    "simpleShort",
                    !isContinuation &&
                        mode == AiChatMode.GENERAL &&
                        (depth == AiResponseDepth.LOW || AiChatHelpers.isSimpleShortPrompt(rawPrompt, mode)) &&
                        !AiChatHelpers.isCodingRequest(rawPrompt)
                )
                if (webSearchRequested) put("webSearch", true)
                if (webSearchHandled) put("webSearchHandled", true)
                if (isContinuation) put("isContinuation", true)
                if (isAutoContinue) put("isAutoContinue", true)
            }
            val bodyStr = payload.toString()

            // Try live SSE streaming endpoint when supported; cached skip avoids wasted roundtrip if backend isn't redeployed.
            if (serverStreamSupported != false) {
                val streamOutcome = tryServerStreamEndpoint(
                    idToken = idToken,
                    deviceId = deviceId,
                    bodyStr = bodyStr,
                    rawPrompt = rawPrompt,
                    attachedSources = attachedSources,
                    attachedQuery = attachedQuery,
                    onProgress = onProgress,
                    onPartialReply = onPartialReply
                )
                if (streamOutcome != null) {
                    return streamOutcome
                }
            }

            val requestBuilder = Request.Builder()
                .url(proxyChatUrl)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer $idToken")
            if (deviceId.isNotBlank()) {
                requestBuilder.header("X-Device-Id", deviceId)
            }
            val request = requestBuilder
                .post(bodyStr.toRequestBody(jsonMediaType))
                .build()

            proxyClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = try {
                    JSONObject(raw)
                } catch (_: Exception) {
                    JSONObject()
                }
                val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L }
                    ?: response.headers.getDate("Date")?.time
                val dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 }
                val usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }
                val finishReason = json.optString("finishReason", "").ifBlank { null }
                val serverTruncated = json.optBoolean("truncated", false)

                if (response.isSuccessful) {
                    val reply = json.optString("reply").trim()
                    if (reply.isNotBlank()) {
                        val safeReply = enforceRojKitIdentity(reply, rawPrompt)
                        val serverSources = parseServerSources(json.optJSONArray("sources"))
                        val finalSources = if (attachedSources.isNotEmpty()) attachedSources else serverSources
                        val finalQuery = attachedQuery ?: json.optString("searchQuery").ifBlank { null }
                        return ChatResult.Success(
                            reply = safeReply,
                            serverEpochMs = serverEpoch,
                            handledByProxy = true,
                            dailyLimit = dailyLimit,
                            usedToday = usedToday,
                            wasTruncated = AiChatHelpers.looksIncompleteReply(
                                text = safeReply,
                                finishReason = finishReason,
                                serverTruncated = serverTruncated
                            ),
                            sources = finalSources,
                            searchQuery = finalQuery
                        )
                    }
                }
                mapProxyErrorResponse(response.code, json, serverEpoch, dailyLimit, usedToday)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(tag, "Backend request failed: ${e.javaClass.simpleName}")
            ChatResult.Error(message = busyErrorMessage, handledByProxy = true)
        }
    }

    private suspend fun tryServerStreamEndpoint(
        idToken: String,
        deviceId: String,
        bodyStr: String,
        rawPrompt: String,
        attachedSources: List<WebSource>,
        attachedQuery: String?,
        onProgress: (LiveChatProgress) -> Unit,
        onPartialReply: (String, List<WebSource>, String?) -> Unit
    ): ChatResult? {
        val requestBuilder = Request.Builder()
            .url(proxyChatStreamUrl)
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer $idToken")
        if (deviceId.isNotBlank()) {
            requestBuilder.header("X-Device-Id", deviceId)
        }
        val request = requestBuilder
            .post(bodyStr.toRequestBody(jsonMediaType))
            .build()
        val call = proxyClient.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        return try {
            call.execute().use { response ->
                val serverEpochHeader = response.headers.getDate("Date")?.time
                if (response.code == 404 || response.code == 405 || response.code == 501) {
                    serverStreamSupported = false
                    return null
                }
                serverStreamSupported = true
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (!response.isSuccessful) {
                    val raw = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
                    val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader
                    val dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 }
                    val usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }
                    return mapProxyErrorResponse(response.code, json, serverEpoch, dailyLimit, usedToday)
                }

                if (!contentType.contains("text/event-stream")) {
                    val raw = response.body?.string().orEmpty()
                    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
                    val reply = json.optString("reply").trim()
                    if (reply.isBlank()) return null
                    val safeReply = enforceRojKitIdentity(reply, rawPrompt)
                    val serverEpoch = json.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader
                    val dailyLimit = json.optInt("dailyLimit", -1).takeIf { it > 0 }
                    val usedToday = json.optInt("usedToday", -1).takeIf { it >= 0 }
                    val finalSources = if (attachedSources.isNotEmpty()) attachedSources else parseServerSources(json.optJSONArray("sources"))
                    val finalQuery = attachedQuery ?: json.optString("searchQuery").ifBlank { null }
                    return ChatResult.Success(
                        reply = safeReply,
                        serverEpochMs = serverEpoch,
                        handledByProxy = true,
                        dailyLimit = dailyLimit,
                        usedToday = usedToday,
                        wasTruncated = AiChatHelpers.looksIncompleteReply(
                            text = safeReply,
                            finishReason = json.optString("finishReason").ifBlank { null },
                            serverTruncated = json.optBoolean("truncated", false)
                        ),
                        sources = finalSources,
                        searchQuery = finalQuery
                    )
                }

                val bodySource = response.body?.source() ?: return null
                var activeSources = attachedSources
                var activeQuery = attachedQuery
                var activeIsNews = false
                val rawBuffer = StringBuilder()
                val thinkingBuffer = StringBuilder()
                var doneResult: ChatResult? = null
                var lastPartialDispatchMs = 0L

                var currentEvent = "message"
                val dataLines = StringBuilder()

                fun processEvent(evtName: String, dataText: String) {
                    if (dataText.isBlank()) return
                    val obj = runCatching { JSONObject(dataText) }.getOrNull() ?: return
                    when (evtName) {
                        "status" -> {
                            val phaseName = obj.optString("phase", "")
                            val phase = when (phaseName) {
                                "searching_web" -> LivePhase.SEARCHING_WEB
                                "reading_sources" -> LivePhase.READING_SOURCES
                                "writing" -> LivePhase.WRITING
                                else -> LivePhase.THINKING
                            }
                            onProgress(
                                LiveChatProgress(
                                    phase = phase,
                                    statusText = obj.optString("text", "").ifBlank { "Thinking..." },
                                    searchQuery = obj.optString("query").ifBlank { activeQuery },
                                    isNewsQuery = obj.optBoolean("isNews", activeIsNews),
                                    foundSources = activeSources,
                                    thinkingPreview = thinkingBuffer.toString().takeLast(140)
                                )
                            )
                        }
                        "sources" -> {
                            val parsed = parseServerSources(obj.optJSONArray("sources"))
                            if (attachedSources.isEmpty() && parsed.isNotEmpty()) {
                                activeSources = parsed
                            }
                            activeQuery = obj.optString("query").ifBlank { activeQuery }
                            activeIsNews = obj.optBoolean("isNews", activeIsNews)
                            onProgress(
                                LiveChatProgress(
                                    phase = LivePhase.READING_SOURCES,
                                    statusText = "Reading ${activeSources.size} live ${if (activeIsNews) "news" else "web"} sources",
                                    searchQuery = activeQuery,
                                    isNewsQuery = activeIsNews,
                                    foundSources = activeSources,
                                    thinkingPreview = thinkingBuffer.toString().takeLast(140)
                                )
                            )
                        }
                        "thinking" -> {
                            val thoughtDelta = obj.optString("text", "")
                            if (thoughtDelta.isNotEmpty() && thinkingBuffer.length < 320) {
                                thinkingBuffer.append(thoughtDelta)
                            }
                            onProgress(
                                LiveChatProgress(
                                    phase = LivePhase.THINKING,
                                    statusText = "Thinking...",
                                    searchQuery = activeQuery,
                                    isNewsQuery = activeIsNews,
                                    foundSources = activeSources,
                                    thinkingPreview = thinkingBuffer.toString().trim().takeLast(140)
                                )
                            )
                        }
                        "delta" -> {
                            val delta = obj.optString("text", "")
                            if (delta.isNotEmpty()) {
                                rawBuffer.append(delta)
                                val (visibleText, embeddedThought) = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString())
                                if (embeddedThought.isNotEmpty()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.THINKING,
                                            statusText = "Thinking...",
                                            searchQuery = activeQuery,
                                            isNewsQuery = activeIsNews,
                                            foundSources = activeSources,
                                            thinkingPreview = embeddedThought.takeLast(140)
                                        )
                                    )
                                }
                                if (visibleText.isNotBlank()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.WRITING,
                                            statusText = "Writing...",
                                            searchQuery = activeQuery,
                                            isNewsQuery = activeIsNews,
                                            foundSources = activeSources
                                        )
                                    )
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastPartialDispatchMs >= 32L || delta.contains('\n')) {
                                        lastPartialDispatchMs = nowMs
                                        onPartialReply(enforceRojKitIdentity(visibleText, rawPrompt), activeSources, activeQuery)
                                    }
                                }
                            }
                        }
                        "done" -> {
                            val finalRaw = obj.optString("reply").trim().ifBlank {
                                AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                            }
                            if (finalRaw.isNotBlank()) {
                                val safeReply = enforceRojKitIdentity(finalRaw, rawPrompt)
                                val serverSources = parseServerSources(obj.optJSONArray("sources"))
                                val finalSources = if (attachedSources.isNotEmpty()) attachedSources else if (serverSources.isNotEmpty()) serverSources else activeSources
                                val finalQuery = attachedQuery ?: obj.optString("searchQuery").ifBlank { activeQuery }
                                onPartialReply(safeReply, finalSources, finalQuery)
                                doneResult = ChatResult.Success(
                                    reply = safeReply,
                                    serverEpochMs = obj.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader,
                                    handledByProxy = true,
                                    dailyLimit = obj.optInt("dailyLimit", -1).takeIf { it > 0 },
                                    usedToday = obj.optInt("usedToday", -1).takeIf { it >= 0 },
                                    wasTruncated = AiChatHelpers.looksIncompleteReply(
                                        text = safeReply,
                                        finishReason = obj.optString("finishReason").ifBlank { null },
                                        serverTruncated = obj.optBoolean("truncated", false)
                                    ),
                                    sources = finalSources,
                                    searchQuery = finalQuery
                                )
                            }
                        }
                        "error" -> {
                            val codeStr = obj.optString("code", "")
                            val msg = obj.optString("error").ifBlank { busyErrorMessage }
                            val serverEpoch = obj.optLong("serverEpochMs", 0L).takeIf { it > 0L } ?: serverEpochHeader
                            val dLimit = obj.optInt("dailyLimit", -1).takeIf { it > 0 }
                            val uToday = obj.optInt("usedToday", -1).takeIf { it >= 0 }
                            doneResult = ChatResult.Error(
                                message = msg,
                                serverEpochMs = serverEpoch,
                                handledByProxy = true,
                                dailyLimitReached = codeStr == "DAILY_LIMIT",
                                deviceLocked = codeStr == "DEVICE_LOCKED",
                                dailyLimit = dLimit,
                                usedToday = uToday
                            )
                        }
                    }
                }

                try {
                    while (!bodySource.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = bodySource.readUtf8Line() ?: break
                        if (line.isEmpty()) {
                            if (dataLines.isNotEmpty()) {
                                processEvent(currentEvent, dataLines.toString())
                                dataLines.clear()
                            }
                            currentEvent = "message"
                            if (doneResult != null) break
                        } else if (line.startsWith("event:")) {
                            currentEvent = line.removePrefix("event:").trim()
                        } else if (line.startsWith("data:")) {
                            if (dataLines.isNotEmpty()) dataLines.append('\n')
                            dataLines.append(line.removePrefix("data:").trimStart())
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (readErr: Exception) {
                    Log.w(tag, "Stream read interrupted, attempting recovery: ${readErr.javaClass.simpleName}")
                }
                if (doneResult == null && dataLines.isNotEmpty()) {
                    processEvent(currentEvent, dataLines.toString())
                }
                if (doneResult != null) return doneResult

                val recovered = AiChatHelpers.stripThinkBlocksStreaming(rawBuffer.toString()).first.trim()
                if (recovered.isNotBlank()) {
                    val safeReply = enforceRojKitIdentity(recovered, rawPrompt)
                    onPartialReply(safeReply, activeSources, activeQuery)
                    return ChatResult.Success(
                        reply = safeReply,
                        serverEpochMs = serverEpochHeader,
                        handledByProxy = true,
                        wasTruncated = true,
                        sources = activeSources,
                        searchQuery = activeQuery
                    )
                }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(tag, "Stream endpoint fallback: ${e.javaClass.simpleName}")
            null
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun mapProxyErrorResponse(
        code: Int,
        json: JSONObject,
        serverEpoch: Long?,
        dailyLimit: Int?,
        usedToday: Int?
    ): ChatResult.Error {
        if (code == 429 && json.optString("code") == "DAILY_LIMIT") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank { "Daily limit reached." },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                dailyLimitReached = true,
                dailyLimit = dailyLimit,
                usedToday = usedToday
            )
        }
        if (code == 403 && json.optString("code") == "BANNED") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank { "Your account has been restricted." },
                serverEpochMs = serverEpoch,
                handledByProxy = true
            )
        }
        if (code == 403 && json.optString("code") == "DEVICE_LOCKED") {
            return ChatResult.Error(
                message = json.optString("error").ifBlank {
                    "This device is already linked to another Google account. Only 1 Gmail account is allowed per device."
                },
                serverEpochMs = serverEpoch,
                handledByProxy = true,
                deviceLocked = true
            )
        }
        return ChatResult.Error(
            message = json.optString("error").ifBlank { busyErrorMessage },
            serverEpochMs = serverEpoch,
            handledByProxy = true,
            dailyLimit = dailyLimit,
            usedToday = usedToday
        )
    }

    private fun parseServerSources(arr: JSONArray?): List<WebSource> {
        if (arr == null || arr.length() == 0) return emptyList()
        val out = mutableListOf<WebSource>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            val title = obj.optString("title").trim()
            if (!WebSearchService.isValidHttpUrl(url) || title.isBlank()) continue
            out += WebSource(
                index = obj.optInt("index", out.size + 1),
                title = title,
                url = url,
                domain = obj.optString("domain").ifBlank { WebSearchService.extractDomain(url) },
                snippet = obj.optString("snippet").trim(),
                publishedAt = obj.optString("publishedAt").trim(),
                isNews = obj.optBoolean("isNews", false)
            )
        }
        return out
    }

    private fun rotatedSlotsForUser(userId: String): List<EndpointSlot> {
        if (openAiSlots.isEmpty()) return emptyList()
        val offset = if (userId.isBlank()) 0 else abs(userId.hashCode()) % openAiSlots.size
        return openAiSlots.drop(offset) + openAiSlots.take(offset)
    }

    private fun buildMessagesJson(
        latestPrompt: String,
        history: List<ChatMessage>,
        mode: AiChatMode,
        depth: AiResponseDepth,
        hasWebContext: Boolean = false,
        isContinuation: Boolean = false
    ): JSONArray {
        val arr = JSONArray()
        arr.put(
            JSONObject().apply {
                put("role", "system")
                put("content", buildSystemPrompt(mode, depth, latestPrompt, hasWebContext))
            }
        )
        val (trimmedHistory, historyCharCap) = resolveHistorySliceAndCap(
            rawPrompt = latestPrompt,
            history = history,
            mode = mode,
            depth = depth,
            isContinuation = isContinuation
        )
        trimmedHistory.forEach { msg ->
            val clipped = if (msg.text.length > historyCharCap) msg.text.takeLast(historyCharCap) else msg.text
            arr.put(
                JSONObject().apply {
                    put("role", if (msg.isUser) "user" else "assistant")
                    put("content", clipped)
                }
            )
        }
        val last = trimmedHistory.lastOrNull()
        if (last == null || !last.isUser || last.text != latestPrompt) {
            arr.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", latestPrompt)
                }
            )
        }
        return arr
    }

    private val greetingOnlyRegex = Regex(
        """^(hi+|hello+|hey+|hlo+|yo+|namaste+|namaskar|good\s+(morning|afternoon|evening)|hola|sup|kya\s+haal|kaise\s+ho)[!.,\s?]*$""",
        RegexOption.IGNORE_CASE
    )

    private val modelLeakRegex = Regex(
        """\b(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?\d[\w.-]*|openai|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|sonnet|opus|haiku|pollinations|openrouter|apisfreellm|opencode|kilo\.ai|ovhcloud|cloudflare)\b""",
        RegexOption.IGNORE_CASE
    )

    private val upstreamPanelErrorRegexes = listOf(
        Regex("""panel\s+se\s+answer\s+nahi\s+aaya""", RegexOption.IGNORE_CASE),
        Regex("""panel\s+refresh\s+karke\s+phir\s+try\s+karo""", RegexOption.IGNORE_CASE),
        Regex("""bearer\s+api\s+key\s+required""", RegexOption.IGNORE_CASE),
        Regex("""please\s+refresh\s+the\s+panel""", RegexOption.IGNORE_CASE),
        Regex("""no\s+(response|answer|reply)\s+from\s+(the\s+)?panel""", RegexOption.IGNORE_CASE),
        Regex("""panel\s+(is\s+)?(disconnected|offline|not\s+connected|not\s+ready)""", RegexOption.IGNORE_CASE),
        Regex("""unable\s+to\s+get\s+(a\s+)?(response|reply|answer)\s+from\s+(the\s+)?panel""", RegexOption.IGNORE_CASE)
    )

    private fun isUpstreamErrorReply(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > 260) return false
        return upstreamPanelErrorRegexes.any { it.containsMatchIn(trimmed) }
    }

    private fun isIdentityQuestion(userPrompt: String): Boolean {
        val q = userPrompt.trim().lowercase()
        if (q.isEmpty()) return false
        return Regex(
            """\b(who\s+are\s+you|what\s+is\s+your\s+name|your\s+name|which\s+model|what\s+model|who\s+made\s+you|who\s+created\s+you|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam|tumhara\s+naam|aapka\s+naam|kaun\s+sa\s+model|kon\s+sa\s+model|kon\s+ho)\b""",
            RegexOption.IGNORE_CASE
        ).containsMatchIn(q)
    }

    private fun enforceRojKitIdentity(raw: String, userPrompt: String = ""): String {
        val cleanPrompt = userPrompt.trim()

        if (isIdentityQuestion(cleanPrompt)) {
            return "I am RojKit AI, your built-in assistant in the RojKit app. How can I help you today?"
        }

        var cleaned = raw.trim()
        if (greetingOnlyRegex.matches(cleanPrompt) && (cleaned.isEmpty() || modelLeakRegex.containsMatchIn(cleaned))) {
            return "Hi! I am RojKit AI. How can I help you today?"
        }

        val replacements = listOf(
            Regex("""\bI\s+(am|'m)\s+(a\s+|an\s+)?(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|openai'?s?\s+[\w.-]+|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|qwen[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*|flash\s*v?\d*)\b""", RegexOption.IGNORE_CASE) to "I am RojKit AI",
            Regex("""\bmy\s+name\s+is\s+(deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|qwen[-\s]?[\w.]*|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*)\b""", RegexOption.IGNORE_CASE) to "my name is RojKit AI",
            Regex("""\b(developed|created|trained|built|made|powered)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek|Pollinations|OpenRouter|OVH(cloud)?|Kilo)\b""", RegexOption.IGNORE_CASE) to "built for RojKit",
            Regex("""\bAs\s+(an?\s+)?(AI\s+)?(language\s+model\s+)?(developed|created|trained|built)\s+by\s+[\w\s.-]+""", RegexOption.IGNORE_CASE) to "As RojKit AI",
            Regex("""\bdeep\s*v\d+(\s*(flash|pro|lite|mini))?\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bdeepseek[-\s]?[\w.]*\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bChatGPT\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\bOpenAI\b""", RegexOption.IGNORE_CASE) to "RojKit",
            Regex("""\b(qwen|llama|mistral|gemini|claude|gemma|nemotron)[-\s]?[\d.]+[\w.-]*\b""", RegexOption.IGNORE_CASE) to "RojKit AI",
            Regex("""\b(pollinations|openrouter|apisfreellm|opencode|ovhcloud|cloudflare)\b""", RegexOption.IGNORE_CASE) to "RojKit"
        )
        for ((regex, replacement) in replacements) {
            cleaned = cleaned.replace(regex, replacement)
        }
        return cleaned.replace(Regex("""\bRojKit AI(\s+RojKit AI)+\b""", RegexOption.IGNORE_CASE), "RojKit AI").trim()
    }

    private data class SlotAttempt(
        val reply: String? = null,
        val serverEpochMs: Long? = null,
        val finishReason: String? = null
    )

    private suspend fun tryOpenAiSlotStream(
        slot: EndpointSlot,
        messages: JSONArray,
        userId: String,
        maxTokens: Int = 1024,
        temperature: Double = 0.6,
        sources: List<WebSource> = emptyList(),
        searchQuery: String? = null,
        onProgress: (LiveChatProgress) -> Unit = {},
        onPartialReply: (String, List<WebSource>, String?) -> Unit = { _, _, _ -> }
    ): SlotAttempt {
        val bodyJson = JSONObject().apply {
            if (slot.model != null) {
                put("model", slot.model)
            }
            put("messages", messages)
            put("temperature", temperature)
            put("max_tokens", maxTokens)
            put("stream", true)
            if (userId.isNotBlank()) {
                put("user", userId.take(24))
            }
        }
        val request = Request.Builder()
            .url(slot.url)
            .header("Accept", "text/event-stream, application/json")
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        val call = client.newCall(request)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        return try {
            call.execute().use { response ->
                val serverEpoch = response.headers.getDate("Date")?.time
                if (!response.isSuccessful) {
                    val cooldownMs = when (response.code) {
                        429 -> 180_000L
                        401, 403, 404 -> 300_000L
                        in 500..599 -> 90_000L
                        else -> 45_000L
                    }
                    cooldownUntilMs[slot.id] = System.currentTimeMillis() + cooldownMs
                    Log.w(tag, "Slot ${slot.id} returned HTTP ${response.code}")
                    return SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                }

                val ctype = response.header("Content-Type").orEmpty().lowercase()
                if (!ctype.contains("text/event-stream")) {
                    val raw = response.body?.string().orEmpty()
                    if (raw.isBlank()) return SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                    val (text, finishReason) = extractReplyAndFinishReason(raw)
                    val clean = text?.let { AiChatHelpers.stripThinkBlocksStreaming(it).first.trim() }
                    if (!clean.isNullOrBlank()) {
                        onPartialReply(clean, sources, searchQuery)
                    }
                    return SlotAttempt(reply = clean, serverEpochMs = serverEpoch, finishReason = finishReason)
                }

                val source = response.body?.source() ?: return SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                val rawContent = StringBuilder()
                val reasoningBuf = StringBuilder()
                var finishReason: String? = null
                var lastPartialMs = 0L

                try {
                    while (!source.exhausted()) {
                        currentCoroutineContext().ensureActive()
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val payload = line.removePrefix("data:").trim()
                        if (payload == "[DONE]" || payload.isEmpty()) {
                            if (payload == "[DONE]") break
                            continue
                        }
                        val chunk = runCatching { JSONObject(payload) }.getOrNull() ?: continue
                        val choices = chunk.optJSONArray("choices")
                        if (choices == null || choices.length() == 0) {
                            val cfChunk = chunk.optString("response")
                            if (cfChunk.isNotEmpty()) {
                                rawContent.append(cfChunk)
                                val visible = AiChatHelpers.stripThinkBlocksStreaming(rawContent.toString()).first
                                if (visible.isNotBlank()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.WRITING,
                                            statusText = "Writing...",
                                            searchQuery = searchQuery,
                                            foundSources = sources
                                        )
                                    )
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastPartialMs >= 32L || cfChunk.contains('\n')) {
                                        lastPartialMs = nowMs
                                        onPartialReply(visible, sources, searchQuery)
                                    }
                                }
                            }
                            continue
                        }
                        val first = choices.optJSONObject(0) ?: continue
                        val fr = first.optString("finish_reason").ifBlank { null }
                        if (fr != null) finishReason = fr

                        val delta = first.optJSONObject("delta") ?: first.optJSONObject("message")
                        if (delta != null) {
                            val rChunk = delta.optString("reasoning_content").ifBlank {
                                delta.optString("reasoning")
                            }
                            if (rChunk.isNotEmpty() && reasoningBuf.length < 320) {
                                reasoningBuf.append(rChunk)
                                onProgress(
                                    LiveChatProgress(
                                        phase = LivePhase.THINKING,
                                        statusText = "Thinking...",
                                        searchQuery = searchQuery,
                                        foundSources = sources,
                                        thinkingPreview = reasoningBuf.toString().trim().takeLast(140)
                                    )
                                )
                            }
                            val cChunk = delta.optString("content")
                            if (cChunk.isNotEmpty()) {
                                rawContent.append(cChunk)
                                val (visible, embeddedThought) = AiChatHelpers.stripThinkBlocksStreaming(rawContent.toString())
                                if (embeddedThought.isNotEmpty() && visible.isBlank()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.THINKING,
                                            statusText = "Thinking...",
                                            searchQuery = searchQuery,
                                            foundSources = sources,
                                            thinkingPreview = embeddedThought.takeLast(140)
                                        )
                                    )
                                } else if (visible.isNotBlank()) {
                                    onProgress(
                                        LiveChatProgress(
                                            phase = LivePhase.WRITING,
                                            statusText = "Writing...",
                                            searchQuery = searchQuery,
                                            foundSources = sources
                                        )
                                    )
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastPartialMs >= 32L || cChunk.contains('\n')) {
                                        lastPartialMs = nowMs
                                        onPartialReply(enforceRojKitIdentity(visible), sources, searchQuery)
                                    }
                                }
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (readErr: Exception) {
                    Log.w(tag, "Slot ${slot.id} stream interrupted: ${readErr.javaClass.simpleName}")
                    if (finishReason == null) finishReason = "length"
                }

                val (finalVisible, _) = AiChatHelpers.stripThinkBlocksStreaming(rawContent.toString())
                val finalClean = finalVisible.trim().ifBlank { null }
                if (!finalClean.isNullOrBlank()) {
                    onPartialReply(enforceRojKitIdentity(finalClean), sources, searchQuery)
                }
                SlotAttempt(reply = finalClean, serverEpochMs = serverEpoch, finishReason = finishReason)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            cooldownUntilMs[slot.id] = System.currentTimeMillis() + 60_000L
            Log.w(tag, "Slot ${slot.id} failed: ${e.javaClass.simpleName}")
            SlotAttempt()
        } finally {
            cancelHandle?.dispose()
        }
    }

    private fun extractReplyAndFinishReason(rawBody: String): Pair<String?, String?> {
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith("{")) {
            return trimmed.takeIf { it.isNotBlank() && !it.startsWith("<") } to null
        }
        return try {
            val json = JSONObject(trimmed)
            val choices = json.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.optJSONObject(0)
                val finishReason = first?.optString("finish_reason")?.ifBlank { null }
                val message = first?.optJSONObject("message")
                val content = message?.optString("content")?.takeIf { it.isNotBlank() }
                    ?: first?.optString("text")?.takeIf { it.isNotBlank() }
                if (!content.isNullOrBlank()) return content to finishReason
            }
            val fallback = json.optString("response").takeIf { it.isNotBlank() }
                ?: json.optString("output").takeIf { it.isNotBlank() }
            fallback to null
        } catch (_: Exception) {
            null to null
        }
    }

    private fun tryPollinationsPlain(
        prompt: String,
        model: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        hasWebContext: Boolean = false
    ): SlotAttempt {
        return try {
            val encodedPrompt = URLEncoder.encode(prompt.take(1800), "UTF-8").replace("+", "%20")
            val encodedSystem = URLEncoder.encode(buildSystemPrompt(mode, depth, prompt, hasWebContext), "UTF-8").replace("+", "%20")
            val url = "https://text.pollinations.ai/$encodedPrompt?model=$model&system=$encodedSystem"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "text/plain")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                val serverEpoch = response.headers.getDate("Date")?.time
                val body = response.body?.string()?.trim().orEmpty()
                if (response.isSuccessful && body.isNotBlank() && !body.startsWith("<")) {
                    SlotAttempt(reply = body, serverEpochMs = serverEpoch)
                } else {
                    SlotAttempt(reply = null, serverEpochMs = serverEpoch)
                }
            }
        } catch (_: Exception) {
            SlotAttempt()
        }
    }
}
