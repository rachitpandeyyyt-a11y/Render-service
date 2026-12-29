package com.example.data

import java.util.Locale

object AiChatHelpers {
    private val codingKeywordRegex = Regex(
        """\b(code|coding|script|html|css|js|javascript|typescript|python|kotlin|java|c\+\+|sql|json|api|bug|debug|error|crash|refactor|algorithm|function|class|regex|react|compose|android|app|website|webpage|component|calculator|game|dashboard)\b""",
        RegexOption.IGNORE_CASE
    )

    private val detailedAskRegex = Regex(
        """\b(detail|detailed|deep\s+dive|essay|article|step\s+by\s+step|full\s+guide|complete\s+guide|explain\s+all|roadmap)\b""",
        RegexOption.IGNORE_CASE
    )

    private val followUpFixRegex = Regex(
        """\b(fix|bug|glitch|broken|issue|error|crash|not\s+working|kaam\s+nahi|nahi\s+chal|update|modify|improve|add|change|remove|refactor|debug|correct|repair|same\s+code|previous\s+code|theek\s+karo|sahi\s+karo)\b""",
        RegexOption.IGNORE_CASE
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
        "continue", "raise", "global", "nonlocal", "echo", "print", "select", "where"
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
        "hai", "hain", "aur", "bhi", "kya", "yeh", "woh", "nahi", "nhi", "karo", "kro",
        "toh", "par", "mein", "liye", "gaya", "gai", "gaye", "raha", "rahi", "rahe",
        "bhai", "kr", "kar", "de", "do", "lo", "le", "nova"
    )

    private val statementStartRegex = Regex(
        """^(const|let|var|function|async\s+function|class|if|else|for|while|do|switch|try|catch|finally|return|throw|break|continue|import|export|fun|val|override|private|public|protected|data\s+class|sealed|def|elif|from|document\.|window\.|console\.|</|<div|<section|<main|<header|<footer|<nav|<form|<button|<input|<textarea|<select|<table|<script|<style|<!--|//|/\*|#|\})""",
        RegexOption.IGNORE_CASE
    )

    private val hiddenAppSpecBlockRegex = Regex(
        """```buildx_app\b[\s\S]*?(?:```|$)""",
        RegexOption.IGNORE_CASE
    )

    private val identityRules: List<Pair<Regex, String>> = listOf(
        Regex("""\bI\s+(am|'m)\s+(a\s+|an\s+)?(nova\s*ai|buildx\s*ai|rojkit\s*ai|deep\s*v\d+(\s*(flash|pro|lite|mini))?|deepseek[-\s]?[\w.]*|chatgpt|gpt[-\s]?[\w.-]*|openai'?s?\s+[\w.-]+|llama[-\s]?[\w.]*|mistral[-\s]?[\w.]*|qwen[-\s]?[\w.]*|gemini[-\s]?[\w.]*|claude[-\s]?[\w.]*|gemma[-\s]?[\w.]*|nemotron[-\s]?[\w.]*|phi[-\s]?\d[\w.-]*)\b""", RegexOption.IGNORE_CASE) to "I am Ai Api Hub",
        Regex("""\b(developed|created|trained|built|made|powered)\s+by\s+(OpenAI|Meta|Mistral(\s+AI)?|Alibaba|Google|Anthropic|DeepSeek|Pollinations|OpenRouter|OVH(cloud)?|Kilo|Cloudflare|Buildx|RojKit|Nova(\s*AI)?)\b""", RegexOption.IGNORE_CASE) to "built for Ai Api Hub",
        Regex("""\bNova\s*AI\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bBuildx\s*AI\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bRojKit\s*AI\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bBuildx\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bRojKit\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bdeep\s*v\d+(\s*(flash|pro|lite|mini))?\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bdeepseek[-\s]?[\w.]*\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bChatGPT\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\bOpenAI\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\b(qwen|llama|mistral|gemini|claude|gemma|nemotron)[-\s]?[\d.]+[\w.-]*\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub",
        Regex("""\b(pollinations|openrouter|apisfreellm|opencode|ovhcloud|cloudflare)\b""", RegexOption.IGNORE_CASE) to "Ai Api Hub"
    )

    data class CodeBlock(
        val language: String,
        val code: String,
        val isClosed: Boolean
    )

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

    /** Removes any stray ```buildx_app metadata blocks the live backend may emit. */
    fun stripBuildxAppBlocks(text: String): String {
        if (!text.contains("buildx_app", ignoreCase = true)) return text
        return hiddenAppSpecBlockRegex.replace(text, "").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    /** Rebrands backend replies to Ai Api Hub client-side. */
    fun enforceNovaIdentity(raw: String, userPrompt: String = ""): String {
        val trimmedPrompt = userPrompt.trim().lowercase(Locale.US)
        val asksIdentity = trimmedPrompt.matches(
            Regex("""^(who\s+are\s+you|what\s+is\s+your\s+name|which\s+model(\s+are\s+you)?|tum\s+kaun\s+ho|aap\s+kaun\s+ho|tera\s+naam\s+kya\s+hai|tumhara\s+naam\s+kya\s+hai)[?.!\s]*$""")
        )
        if (asksIdentity && raw.isBlank()) {
            return "Main Ai Api Hub (model: ai-api-hub) hoon — smart chat, ai-api-hub-image generator, online HD voices aur developer API keys ke saath!"
        }
        val withoutSpec = stripBuildxAppBlocks(raw)
        if (withoutSpec.isBlank()) return ""
        var cleaned = withoutSpec
        for ((pattern, replacement) in identityRules) {
            cleaned = pattern.replace(cleaned, replacement)
        }
        cleaned = cleaned
            .replace(Regex("""\bAi Api Hub(\s+Ai Api Hub)+\b""", RegexOption.IGNORE_CASE), "Ai Api Hub")
            .replace(Regex("""\bAi Api Hub\s+App\s+Studio\b""", RegexOption.IGNORE_CASE), "Ai Api Hub")
            .trim()
        return cleaned
    }

    /** Converts Markdown reply text into natural, pleasant spoken text for Android TTS. */
    fun stripMarkdownForSpeech(raw: String): String {
        if (raw.isBlank()) return ""
        var text = stripBuildxAppBlocks(raw)
        text = stripThinkBlocksStreaming(text).first
        // Replace fenced code blocks with a brief spoken cue
        text = Regex("""```[a-zA-Z0-9_+-]*[\s\S]*?(?:```|$)""").replace(text, " I have included the code on your screen. ")
        // Remove markdown links [label](url) -> label
        text = Regex("""\[([^\]]+)]\([^)]+\)""").replace(text, "$1")
        // Remove images ![alt](url)
        text = Regex("""!\[[^\]]*]\([^)]+\)""").replace(text, "")
        // Strip inline code backticks
        text = text.replace("`", "")
        // Strip heading hashes, blockquotes, horizontal rules, list markers
        text = text.replace(Regex("""(?m)^\s{0,3}#{1,6}\s+"""), "")
        text = text.replace(Regex("""(?m)^\s*>\s?"""), "")
        text = text.replace(Regex("""(?m)^\s*[-*+]\s+"""), "")
        text = text.replace(Regex("""(?m)^\s*([-*_])\1{2,}\s*$"""), " ")
        // Strip bold/italic/strikethrough markers
        text = text.replace(Regex("""[*_~]{1,3}"""), "")
        // Remove table pipe symbols
        text = text.replace(Regex("""\|"""), ", ")
        // Collapse whitespace
        return text.replace(Regex("""\s+"""), " ").trim()
    }

    fun isFollowUpFixRequest(prompt: String): Boolean =
        followUpFixRegex.containsMatchIn(prompt)

    fun estimateChatTokenCost(
        prompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean = false
    ): Int {
        if (isContinuation) return 4
        val trimmed = prompt.trim()
        val len = trimmed.length
        if (mode == AiChatMode.CODER) {
            return when {
                len > 900 -> 18
                depth == AiResponseDepth.LOW -> 10
                else -> 14
            }.coerceIn(10, 20)
        }
        val cost = when {
            len <= 120 -> 3
            len <= 500 -> 5
            len <= 1200 -> 7
            else -> 9
        }
        val simpleShort = (depth == AiResponseDepth.LOW || isSimpleShortPrompt(trimmed, mode)) && !isCodingRequest(trimmed)
        return if (simpleShort && len <= 120) 3 else cost.coerceIn(3, 10)
    }

    fun resolveTokenBudgetFor(
        prompt: String,
        mode: AiChatMode,
        depth: AiResponseDepth,
        isContinuation: Boolean = false
    ): Int {
        val isCoding = mode == AiChatMode.CODER || isCodingRequest(prompt)
        return when {
            isContinuation -> 4096
            depth == AiResponseDepth.LOW -> if (isCoding) 3072 else 1500
            else -> if (isCoding) 6144 else 3200
        }
    }

    fun resolveAutoContinueMaxAttempts(
        mode: AiChatMode,
        depth: AiResponseDepth,
        partialReply: String
    ): Int {
        val hasCode = partialReply.contains("```") || hasUnclosedCodeFence(partialReply)
        return when (depth) {
            AiResponseDepth.MEDIUM -> if (mode == AiChatMode.CODER || hasCode) 4 else 3
            AiResponseDepth.LOW -> when {
                mode == AiChatMode.CODER || hasCode -> 3
                looksIncompleteReply(partialReply) -> 1
                else -> 0
            }
        }
    }

    fun isCodingRequest(prompt: String): Boolean =
        codingKeywordRegex.containsMatchIn(prompt) || prompt.contains("```")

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
                    lang = trimmed.removePrefix("```").trim()
                        .split(Regex("\\s+")).firstOrNull().orEmpty().lowercase(Locale.US)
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

    fun hasUnclosedCodeFence(text: String): Boolean {
        if (text.isBlank()) return false
        var fenceCount = 0
        for (line in text.replace("\r\n", "\n").split("\n")) {
            if (line.trimStart().startsWith("```")) fenceCount++
        }
        return fenceCount % 2 == 1
    }

    fun countDelimiterBalance(code: String, language: String): DelimiterBalance {
        val lang = language.trim().lowercase(Locale.US)
        if (lang !in cLikeLangs || code.isBlank()) return DelimiterBalance()
        var braces = 0
        var parens = 0
        var brackets = 0
        var i = 0
        val n = code.length
        var inSingle = false
        var inDouble = false
        var inTemplate = false
        var inLineComment = false
        var inBlockComment = false
        while (i < n) {
            val c = code[i]
            val next = if (i + 1 < n) code[i + 1] else '\u0000'
            when {
                inLineComment -> if (c == '\n') inLineComment = false
                inBlockComment -> if (c == '*' && next == '/') { inBlockComment = false; i++ }
                inSingle -> if (c == '\\') i++ else if (c == '\'' || c == '\n') inSingle = false
                inDouble -> if (c == '\\') i++ else if (c == '"' || c == '\n') inDouble = false
                inTemplate -> if (c == '\\') i++ else if (c == '`') inTemplate = false
                else -> when {
                    c == '/' && next == '/' -> { inLineComment = true; i++ }
                    c == '/' && next == '*' -> { inBlockComment = true; i++ }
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

    fun looksIncompleteReply(
        text: String,
        finishReason: String? = null,
        serverTruncated: Boolean = false
    ): Boolean {
        val trimmed = text.trimEnd()
        if (trimmed.isEmpty()) return false
        if (serverTruncated || finishReason.equals("length", ignoreCase = true)) return true
        if (hasUnclosedCodeFence(trimmed)) return true
        val lastBlock = extractCodeBlocks(trimmed).lastOrNull()
        if (lastBlock != null && lastBlock.code.length >= 80) {
            if (!lastBlock.isClosed || countDelimiterBalance(lastBlock.code, lastBlock.language).hasUnclosed) {
                return true
            }
        }
        if (trimmed.length >= 220) {
            val lastChar = trimmed.last()
            if (lastChar in charArrayOf(',', '(', '[', '{', '=', '+', '*', '/', '\\', '&', '|', '?')) return true
            if (!trimmed.contains("```") && (trimmed.split("**").size - 1) % 2 == 1) return true
        }
        return false
    }

    fun buildContinuePrompt(partialReply: String): String {
        val normalized = partialReply.replace("\r\n", "\n").trimEnd()
        val tailLines = normalized.split("\n").takeLast(20).joinToString("\n").takeLast(1000)
        val openLang = extractCodeBlocks(normalized).lastOrNull()?.takeIf { !it.isClosed }?.language
        val hint = if (openLang != null) {
            "\nNote: Currently inside an OPEN ```$openLang block — do NOT repeat the opening fence."
        } else ""
        return "Continue your previous response seamlessly from the EXACT ending below. " +
            "Do NOT restart, summarize, or repeat lines already written.$hint\n\n" +
            "Exact ending so far:\n```text\n$tailLines\n```\n" +
            "Output ONLY the remaining continuation:"
    }

    fun stitchContinuation(existing: String, continuation: String): String {
        val existingHadTrailingNewline = existing.endsWith("\n")
        val existingHadTrailingSpace = !existingHadTrailingNewline && (existing.endsWith(' ') || existing.endsWith('\t'))
        val base = existing.replace("\r\n", "\n").trimEnd()
        var next = continuation.replace("\r\n", "\n").trim()
        if (base.isEmpty()) return next
        if (next.isEmpty()) return base

        val ackRegex = Regex(
            """^(sure[!,.]?\s+(here('s|\s+is)\s+the\s+rest.*|below\s+is.*|continuing.*)|certainly[!,.]?\s+.*|here('s|\s+is)\s+the\s+(rest|remaining|continuation).*|continuing(\s+from\s+where\s+(i|it)\s+left\s+off)?[:\s]*|of\s+course[!,.]?\s+.*)\n+""",
            RegexOption.IGNORE_CASE
        )
        next = next.replaceFirst(ackRegex, "").trimStart()
        val baseInOpenFence = hasUnclosedCodeFence(base)
        if (baseInOpenFence) {
            next = next.replaceFirst(Regex("""^```[a-zA-Z0-9_+-]*\n"""), "")
        }

        val maxOverlap = minOf(base.length, next.length, 400)
        var overlapLen = 0
        for (len in maxOverlap downTo 10) {
            if (base.endsWith(next.substring(0, len))) {
                overlapLen = len
                break
            }
        }
        if (overlapLen > 0) {
            next = next.substring(overlapLen)
        }
        if (next.isBlank()) return base

        val lastChar = base.last()
        val firstChar = next.first()
        val lastWord = Regex("""([a-zA-Z_][a-zA-Z0-9_]*)$""").find(base)?.groupValues?.get(1).orEmpty().lowercase(Locale.US)
        val joiner = when {
            existingHadTrailingNewline || firstChar == '\n' -> ""
            existingHadTrailingSpace -> " "
            firstChar in charArrayOf('.', ',', ';', ':', ')', ']', '}') -> ""
            baseInOpenFence && statementStartRegex.containsMatchIn(next.trimStart()) -> "\n"
            lastWord in codeKeywordsRequiringSpace && (firstChar.isLetterOrDigit() || firstChar == '_' || firstChar == '$') -> " "
            !baseInOpenFence && lastChar.isLetterOrDigit() && firstChar.isLowerCase() && lastWord in commonCompleteProseWords -> " "
            !baseInOpenFence && lastChar in charArrayOf('!', '?', '.') && firstChar.isLetterOrDigit() -> " "
            baseInOpenFence && lastChar in charArrayOf(';', '}', '{', '>') -> "\n"
            lastChar.isLetterOrDigit() && firstChar.isLowerCase() -> ""
            else -> "\n"
        }
        return (base + joiner + next).replace(Regex("""```\n\s*```\s*$"""), "```")
    }
}
