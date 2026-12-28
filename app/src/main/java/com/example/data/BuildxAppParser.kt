package com.example.data

import com.example.util.ApkBinaryPatcher
import java.util.Locale

object AiChatHelpers {
    private val codingKeywordRegex = Regex(
        """\b(app|apk|build|create|make|banao|bana|template|code|coding|html|css|js|javascript|calculator|notepad|todo|timer|clock|camera|scanner|qr|recorder|audio|mic|location|map|gps|expense|budget|quiz|game|dashboard|converter|form|weather|music|player|gallery|chat|fitness|bmi|compass|flashlight|notes|calendar)\b""",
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
        "php", "css", "scss", "less", "json", "dart", "swift", "gradle", "kts", "buildx_app", ""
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
        "hai", "hain", "aur", "bhi", "kya", "yeh", "woh", "nahi", "nhi", "karo", "kro",
        "toh", "par", "mein", "liye", "gaya", "gai", "gaye", "raha", "rahi", "rahe",
        "bhai", "kr", "kar", "de", "do", "lo", "le", "app", "apk", "buildx"
    )

    private val statementStartRegex = Regex(
        """^(const|let|var|function|async\s+function|class|if|else|for|while|do|switch|try|catch|finally|return|throw|break|continue|import|export|fun|val|override|private|public|protected|data\s+class|sealed|def|elif|from|document\.|window\.|console\.|</|<div|<section|<main|<header|<footer|<nav|<form|<button|<input|<textarea|<select|<table|<script|<style|<!--|//|/\*|#|\})""",
        RegexOption.IGNORE_CASE
    )

    private val placeholderStubRegex = Regex(
        """(//\s*\.\.\.|/\*\s*\.\.\.|#\s*\.\.\.|<!--\s*\.\.\.|//\s*(rest\s+of|remaining|existing|same\s+as\s+above|add\s+your|todo:\s*implement|implement\s+here)|/\*\s*(rest\s+of|remaining|existing|add\s+your|todo)|<!--\s*(rest\s+of|remaining|existing))""",
        RegexOption.IGNORE_CASE
    )

    data class CodeBlock(
        val language: String,
        val code: String,
        val isClosed: Boolean,
        val filename: String? = null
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
        isContinuation: Boolean = false
    ): Int {
        if (isContinuation) return 4
        val trimmed = prompt.trim()
        val len = trimmed.length
        if (mode == AiChatMode.CODER) {
            return when {
                len > 900 -> 20
                depth == AiResponseDepth.LOW -> 12
                else -> 16
            }.coerceIn(12, 22)
        }
        val cost = when {
            len <= 120 -> 3
            len <= 500 -> 5
            len <= 1200 -> 7
            else -> 9
        }
        val simpleShort = (depth == AiResponseDepth.LOW || isSimpleShortPrompt(trimmed, mode)) && !isCodingRequest(trimmed)
        return if (simpleShort && len <= 120) 3 else cost.coerceIn(3, 11)
    }

    fun isHtmlPreviewable(language: String, code: String): Boolean {
        val trimmed = code.trim()
        if (trimmed.length < 18) return false
        val lang = language.trim().lowercase(Locale.US)
        if (lang in setOf("html", "htm", "xhtml", "svg")) {
            return trimmed.contains('<') && trimmed.contains('>')
        }
        val lower = trimmed.lowercase(Locale.US)
        if (lower.contains("<!doctype html") || lower.contains("<html") || lower.contains("<body") || lower.contains("<svg")) {
            return true
        }
        return htmlTagHintRegex.containsMatchIn(trimmed) && (trimmed.contains("</") || trimmed.contains("/>"))
    }

    fun prepareHtmlForPreview(
        rawHtml: String,
        extraAssets: Map<String, ByteArray> = emptyMap()
    ): String {
        var trimmed = rawHtml.trim()
        if (trimmed.isEmpty()) {
            val baseEmpty = "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"></head><body></body></html>"
            return attachExtraAssets(baseEmpty, extraAssets)
        }
        val unclosed = findUnclosedHtmlTags(trimmed)
        if (unclosed.isNotEmpty()) {
            val lower = trimmed.lowercase(Locale.US)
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
        val lower = trimmed.lowercase(Locale.US)
        val hasDocumentShell = lower.contains("<!doctype") || lower.contains("<html")
        val normalized = if (hasDocumentShell) {
            if (!lower.contains("viewport") && lower.contains("<head")) {
                trimmed.replaceFirst(
                    Regex("<head([^>]*)>", RegexOption.IGNORE_CASE),
                    "<head$1><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">"
                )
            } else if (!lower.contains("viewport") && lower.contains("<html")) {
                trimmed.replaceFirst(
                    Regex("<html([^>]*)>", RegexOption.IGNORE_CASE),
                    "<html$1><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"></head>"
                )
            } else {
                trimmed
            }
        } else {
            """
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
        return attachExtraAssets(normalized, extraAssets)
    }

    private fun attachExtraAssets(
        html: String,
        extraAssets: Map<String, ByteArray>
    ): String {
        if (extraAssets.isEmpty()) return html
        var doc = html
        var lower = doc.lowercase(Locale.US)
        val origin = "https://app.buildx.local/"
        val headExtras = StringBuilder()
        val bodyExtras = StringBuilder()

        extraAssets.keys
            .map { it.replace('\\', '/').trim().trimStart('/') }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
            .forEach { rel ->
                val relLower = rel.lowercase(Locale.US)
                if (relLower == "index.html" || relLower == "index.htm") return@forEach
                val fileNameOnly = relLower.substringAfterLast('/')
                val alreadyReferenced = lower.contains(relLower) || lower.contains(fileNameOnly)
                if (alreadyReferenced) return@forEach
                if (relLower.endsWith(".css")) {
                    headExtras.append("<link rel=\"stylesheet\" href=\"").append(origin).append(rel).append("\">\n")
                } else if (relLower.endsWith(".js") || relLower.endsWith(".mjs")) {
                    bodyExtras.append("<script src=\"").append(origin).append(rel).append("\"></script>\n")
                }
            }

        if (headExtras.isNotEmpty()) {
            val headClose = lower.indexOf("</head>")
            doc = if (headClose >= 0) {
                doc.substring(0, headClose) + headExtras.toString() + doc.substring(headClose)
            } else {
                headExtras.toString() + doc
            }
            lower = doc.lowercase(Locale.US)
        }
        if (bodyExtras.isNotEmpty()) {
            val bodyClose = lower.lastIndexOf("</body>")
            doc = if (bodyClose >= 0) {
                doc.substring(0, bodyClose) + bodyExtras.toString() + doc.substring(bodyClose)
            } else {
                doc + "\n" + bodyExtras.toString()
            }
        }
        return doc
    }

    /**
     * Parses ```buildx_app JSON metadata, fenced HTML block, and backend templateMatch
     * into an actionable Buildx APK specification.
     */
    fun parseBuildxAppSpec(
        replyText: String,
        templateMatch: TemplateMatchInfo? = null,
        availableTemplates: List<TemplateSummary> = emptyList()
    ): ParsedBuildxAppSpec? {
        val blocks = extractCodeBlocks(replyText)
        val buildxJsonBlock = blocks.lastOrNull { it.language == "buildx_app" && it.isClosed }
            ?: blocks.lastOrNull {
                it.language == "json" && it.isClosed &&
                    (it.code.contains("\"appName\"", ignoreCase = true) || it.code.contains("\"packageName\"", ignoreCase = true))
            }

        var jsonAppName = ""
        var jsonPackageName = ""
        var jsonVersionName = ""
        var jsonThemeColor = ""
        var jsonTemplateId = ""
        var jsonTemplateName = ""
        var jsonOrientation = ""
        var jsonFullscreen: Boolean? = null
        var jsonSplashEnabled: Boolean? = null
        var jsonSplashSubtitle = ""
        val jsonPermissions = mutableListOf<String>()

        if (buildxJsonBlock != null) {
            runCatching {
                val rawJson = buildxJsonBlock.code.trim()
                fun str(vararg keys: String): String {
                    for (k in keys) {
                        val pattern = Regex(""""${Regex.escape(k)}"\s*:\s*"((?:\\.|[^"\\])*)"""")
                        val m = pattern.find(rawJson) ?: continue
                        val decoded = unescapeJsonString(m.groupValues[1]).trim()
                        if (decoded.isNotEmpty()) return decoded
                    }
                    return ""
                }
                fun boolOrNull(key: String): Boolean? {
                    val m = Regex(""""${Regex.escape(key)}"\s*:\s*(true|false)""", RegexOption.IGNORE_CASE).find(rawJson)
                    return m?.groupValues?.getOrNull(1)?.lowercase(Locale.US)?.toBooleanStrictOrNull()
                }
                jsonAppName = str("appName")
                jsonPackageName = str("packageName")
                jsonVersionName = str("versionName")
                jsonThemeColor = str("themeColor", "themeColorHex")
                jsonTemplateId = str("matchedTemplateId", "templateId")
                jsonTemplateName = str("matchedTemplateName", "templateName")
                jsonOrientation = str("orientation")
                jsonFullscreen = boolOrNull("fullscreen")
                jsonSplashEnabled = boolOrNull("splashEnabled")
                jsonSplashSubtitle = str("splashSubtitle")
                val permMatch = Regex(""""permissions"\s*:\s*\[([\s\S]*?)\]""").find(rawJson)
                if (permMatch != null) {
                    val itemRegex = Regex(""""((?:\\.|[^"\\])*)"""")
                    for (item in itemRegex.findAll(permMatch.groupValues[1])) {
                        val p = unescapeJsonString(item.groupValues[1]).trim()
                        if (p.isNotEmpty()) jsonPermissions.add(p)
                    }
                }
            }
        }

        val htmlBlockEntry = blocks.lastOrNull {
            isHtmlPreviewable(it.language, it.code) && (it.isClosed || it.code.length >= 160)
        }
        val htmlBlock = htmlBlockEntry?.code?.trim()

        val extraFiles = linkedMapOf<String, String>()
        var cssFallbackCount = 0
        var jsFallbackCount = 0
        for (block in blocks) {
            if (block === buildxJsonBlock || block === htmlBlockEntry) continue
            val lang = block.language.lowercase(Locale.US)
            if (lang == "buildx_app" || (!block.isClosed && block.code.length < 40)) continue
            val explicitName = sanitizeRelativeModuleName(block.filename)
            val inferredName = when {
                explicitName != null -> explicitName
                lang in setOf("css", "scss") -> {
                    cssFallbackCount++
                    if (cssFallbackCount == 1) "style.css" else "style_$cssFallbackCount.css"
                }
                lang in setOf("js", "javascript", "mjs") -> {
                    jsFallbackCount++
                    if (jsFallbackCount == 1) "app.js" else "app_$jsFallbackCount.js"
                }
                lang == "svg" -> "icon.svg"
                lang == "json" && block.code.contains("\"appName\"", ignoreCase = true) -> null
                else -> null
            } ?: continue
            if (inferredName.equals("index.html", ignoreCase = true)) continue
            if (block.code.isNotBlank()) {
                extraFiles[inferredName] = block.code.trim()
            }
        }

        val hasTemplateMatch = templateMatch != null && templateMatch.matched && templateMatch.templateId.isNotBlank()
        val resolvedTemplateId = jsonTemplateId.ifBlank {
            if (hasTemplateMatch) templateMatch.templateId else ""
        }
        val matchedCatalogTemplate = availableTemplates.firstOrNull {
            (resolvedTemplateId.isNotBlank() && (it.id.equals(resolvedTemplateId, ignoreCase = true) || it.slug.equals(resolvedTemplateId, ignoreCase = true))) ||
                (jsonTemplateName.isNotBlank() && (it.name.equals(jsonTemplateName, ignoreCase = true) || it.slug.equals(jsonTemplateName, ignoreCase = true)))
        }
        val finalTemplateId = resolvedTemplateId.ifBlank { matchedCatalogTemplate?.id.orEmpty() }
        val finalTemplateName = jsonTemplateName.ifBlank {
            templateMatch?.templateName.orEmpty().ifBlank { matchedCatalogTemplate?.name.orEmpty() }
        }

        if (buildxJsonBlock == null && htmlBlock == null && finalTemplateId.isBlank()) {
            return null
        }

        val htmlTitleFallback = htmlBlock?.let { extractHtmlTitle(it) }.orEmpty()
        val rawName = jsonAppName
            .ifBlank { templateMatch?.suggestedAppName.orEmpty() }
            .ifBlank { finalTemplateName }
            .ifBlank { htmlTitleFallback }
            .ifBlank { "My Buildx App" }
            .take(30)

        val rawPkg = jsonPackageName
            .ifBlank { templateMatch?.suggestedPackageName.orEmpty() }
        val cleanPkg = ApkBinaryPatcher.sanitizePackageName(rawPkg, rawName)

        val cleanVersion = jsonVersionName.ifBlank { "1.0.0" }.take(20)
        val cleanTheme = if (Regex("^#[0-9a-fA-F]{6}$").matches(jsonThemeColor)) {
            jsonThemeColor.uppercase(Locale.US)
        } else {
            "#2563EB"
        }
        val cleanOrientation = when (jsonOrientation.lowercase(Locale.US)) {
            "landscape" -> "landscape"
            "auto" -> "auto"
            else -> "portrait"
        }

        val allSourceText = buildString {
            if (!htmlBlock.isNullOrBlank()) appendLine(htmlBlock)
            extraFiles.values.forEach { appendLine(it) }
        }

        val mergedPerms = ApkBinaryPatcher.normalizePermissions(
            buildList {
                addAll(jsonPermissions)
                if (templateMatch != null) addAll(templateMatch.permissions)
                if (matchedCatalogTemplate != null) addAll(matchedCatalogTemplate.permissions)
                addAll(ApkBinaryPatcher.detectPermissionsFromHtml(allSourceText.ifBlank { null }))
            }
        )

        return ParsedBuildxAppSpec(
            appName = rawName,
            packageName = cleanPkg,
            versionName = cleanVersion,
            themeColorHex = cleanTheme,
            matchedTemplateId = finalTemplateId.ifBlank { null },
            matchedTemplateName = finalTemplateName.ifBlank { null },
            permissions = mergedPerms,
            inlineHtml = htmlBlock,
            extraFiles = extraFiles,
            orientation = cleanOrientation,
            fullscreen = jsonFullscreen ?: false,
            splashEnabled = jsonSplashEnabled ?: true,
            splashSubtitle = jsonSplashSubtitle.ifBlank { "Powered by Buildx" }
        )
    }

    private fun sanitizeRelativeModuleName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val norm = raw.replace('\\', '/').trim().trimStart('/')
        val parts = norm.split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        if (parts.isEmpty()) return null
        val joined = parts.joinToString("/")
        return if (joined.length <= 80) joined else null
    }

    private fun unescapeJsonString(raw: String): String {
        if (!raw.contains('\\')) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    '"', '\\', '/' -> { out.append(next); i += 2 }
                    'n' -> { out.append('\n'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    't' -> { out.append('\t'); i += 2 }
                    'u' -> if (i + 5 < raw.length) {
                        val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                        if (code != null) { out.append(code.toChar()); i += 6 }
                        else { out.append(ch); i++ }
                    } else { out.append(ch); i++ }
                    else -> { out.append(next); i += 2 }
                }
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString()
    }

    private fun extractHtmlTitle(html: String): String {
        val m = Regex("""<title[^>]*>([^<]{1,40})</title>""", RegexOption.IGNORE_CASE).find(html)
        return m?.groupValues?.getOrNull(1)?.trim().orEmpty()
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
            depth == AiResponseDepth.LOW -> if (isCoding) 4096 else 1800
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
            prompt.contains("<html", ignoreCase = true) ||
            prompt.contains("package ", ignoreCase = true)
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
        var headerFilename: String? = null
        val buf = StringBuilder()
        for (line in lines) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```")) {
                if (!inBlock) {
                    inBlock = true
                    val header = trimmed.removePrefix("```").trim()
                    val tokens = header.split(Regex("\\s+")).filter { it.isNotBlank() }
                    val firstTok = tokens.firstOrNull().orEmpty().lowercase(Locale.US)
                    if (firstTok.contains('.') && tokens.size == 1) {
                        headerFilename = sanitizeRelativeModuleName(tokens.first())
                        lang = firstTok.substringAfterLast('.')
                    } else {
                        lang = firstTok
                        val fileTok = tokens.drop(1).firstOrNull { tok ->
                            tok.contains('.') || tok.startsWith("file=", ignoreCase = true)
                        }
                        headerFilename = sanitizeRelativeModuleName(
                            fileTok?.substringAfter('=', fileTok)?.trim('"', '\'', ':')
                        )
                    }
                    buf.clear()
                } else {
                    val codeStr = buf.toString().trimEnd('\n')
                    val resolvedName = headerFilename ?: extractFilenameComment(codeStr)
                    blocks.add(CodeBlock(lang, codeStr, isClosed = true, filename = resolvedName))
                    inBlock = false
                    lang = ""
                    headerFilename = null
                    buf.clear()
                }
            } else if (inBlock) {
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(line)
            }
        }
        if (inBlock) {
            val codeStr = buf.toString().trimEnd('\n')
            val resolvedName = headerFilename ?: extractFilenameComment(codeStr)
            blocks.add(CodeBlock(lang, codeStr, isClosed = false, filename = resolvedName))
        }
        return blocks
    }

    private fun extractFilenameComment(code: String): String? {
        val firstLine = code.lineSequence().firstOrNull()?.trim().orEmpty()
        val m = Regex("""^(?://|/\*|<!--)\s*(?:file(?:name)?\s*[:=]\s*)?([A-Za-z0-9_./-]+\.[A-Za-z0-9]+)\s*(?:\*/|-->)?$""", RegexOption.IGNORE_CASE)
            .find(firstLine)
        return sanitizeRelativeModuleName(m?.groupValues?.getOrNull(1))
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
        val cleaned = html.replace(Regex("""<!--[\s\S]*?(?:-->|$)"""), "")
        val stack = ArrayDeque<String>()
        val tagRegex = Regex("""<(/?)([a-zA-Z!][a-zA-Z0-9:-]*)(?:\s[^>]*)?(/?)>""")
        var inRawTag: String? = null

        for (m in tagRegex.findAll(cleaned)) {
            val isClosing = m.groupValues[1] == "/"
            val name = m.groupValues[2].lowercase(Locale.US)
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
        val lang = language.trim().lowercase(Locale.US)
        val target = if (lang in setOf("html", "htm", "xhtml")) {
            buildString {
                Regex("""<script\b[^>]*>([\s\S]*?)(?:</script>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code).forEach { appendLine(it.groupValues[1]) }
                Regex("""<style\b[^>]*>([\s\S]*?)(?:</style>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code).forEach { appendLine(it.groupValues[1]) }
            }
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
            val lower = trimmed.lowercase(Locale.US)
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
            if (code.length < 40 || lang == "buildx_app") continue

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
                val htmlOnly = code
                    .replace(Regex("""<script\b[^>]*>[\s\S]*?(?:</script>|$)""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""<style\b[^>]*>[\s\S]*?(?:</style>|$)""", RegexOption.IGNORE_CASE), "")
                val declaredIds = Regex("""\bid\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .findAll(htmlOnly).map { it.groupValues[1] }.toSet()
                val scripts = Regex("""<script\b[^>]*>([\s\S]*?)(?:</script>|$)""", RegexOption.IGNORE_CASE)
                    .findAll(code).joinToString("\n") { it.groupValues[1] }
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

        val ackRegex = Regex(
            """^(sure[!,.]?\s+(here('s|\s+is)\s+the\s+rest.*|below\s+is.*|continuing.*)|certainly[!,.]?\s+.*|here('s|\s+is)\s+the\s+(rest|remaining|continuation).*|continuing(\s+from\s+where\s+(i|it)\s+left\s+off)?[:\s]*|of\s+course[!,.]?\s+.*)\n+""",
            RegexOption.IGNORE_CASE
        )
        next = next.replaceFirst(ackRegex, "").trimStart()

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

        if (baseInOpenFence) {
            next = next.replaceFirst(Regex("""^```[a-zA-Z0-9_+-]*\n"""), "")
        }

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
        val lastWord = Regex("""([a-zA-Z_][a-zA-Z0-9_]*)$""").find(base)?.groupValues?.get(1).orEmpty().lowercase(Locale.US)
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
            else -> "\n"
        }
        return (base + joiner + next).replace(Regex("""```\n\s*```\s*$"""), "```")
    }
}
