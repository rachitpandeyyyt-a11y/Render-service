package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiChatHelpers
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.softTint
import org.json.JSONObject

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class BulletList(val items: List<String>) : MdBlock
    data class OrderedList(val items: List<Pair<Int, String>>) : MdBlock
    data class CodeBlock(val language: String, val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun MarkdownMessageContent(
    markdown: String,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }
    val isDark = LocalIsDarkTheme.current
    val inlineCodeBg = if (isDark) Color(0xFF1E293B) else Color(0xFFE0ECFF)
    val inlineCodeFg = if (isDark) Color(0xFF93C5FD) else Color(0xFF1E40AF)
    val linkColor = if (isDark) Color(0xFF93C5FD) else BuildxBlue

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, lineHeight = 23.sp)
                        3 -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, lineHeight = 21.sp)
                        else -> MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
                    }
                    MdRichText(
                        raw = block.text,
                        style = headingStyle,
                        textColor = textColor,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor
                    )
                }

                is MdBlock.Paragraph -> {
                    MdRichText(
                        raw = block.text,
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                        textColor = textColor,
                        inlineCodeBg = inlineCodeBg,
                        inlineCodeFg = inlineCodeFg,
                        linkColor = linkColor
                    )
                }

                is MdBlock.BulletList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "•",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = BuildxBlue,
                                    modifier = Modifier.padding(start = 2.dp, end = 8.dp)
                                )
                                MdRichText(
                                    raw = item,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                    textColor = textColor,
                                    inlineCodeBg = inlineCodeBg,
                                    inlineCodeFg = inlineCodeFg,
                                    linkColor = linkColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MdBlock.OrderedList -> {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        block.items.forEach { (num, item) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "$num.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = BuildxBlue,
                                    modifier = Modifier.padding(end = 8.dp)
                                )
                                MdRichText(
                                    raw = item,
                                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                    textColor = textColor,
                                    inlineCodeBg = inlineCodeBg,
                                    inlineCodeFg = inlineCodeFg,
                                    linkColor = linkColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is MdBlock.CodeBlock -> {
                    if (block.language.equals("buildx_app", ignoreCase = true)) {
                        BuildxSpecCompactBanner(rawJson = block.code)
                    } else {
                        val siblingAssets = remember(markdown) {
                            AiChatHelpers.parseBuildxAppSpec(markdown)?.toExtraAssetsMap().orEmpty()
                        }
                        MarkdownCodeCard(
                            language = block.language,
                            code = block.code,
                            extraAssets = siblingAssets
                        )
                    }
                }

                is MdBlock.Quote -> {
                    Surface(
                        shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp, topStart = 4.dp, bottomStart = 4.dp),
                        color = softTint(BuildxBlue, BuildxBlueSoft),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(BuildxBlue)
                            )
                            MdRichText(
                                raw = block.text,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic,
                                    lineHeight = 20.sp
                                ),
                                textColor = textColor,
                                inlineCodeBg = inlineCodeBg,
                                inlineCodeFg = inlineCodeFg,
                                linkColor = linkColor,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                is MdBlock.Table -> {
                    MarkdownTableCard(headers = block.headers, rows = block.rows, textColor = textColor)
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 1.dp,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BuildxSpecCompactBanner(rawJson: String) {
    val parsed = remember(rawJson) {
        runCatching {
            val obj = JSONObject(rawJson.trim())
            val name = obj.optString("appName", "").trim()
            val pkg = obj.optString("packageName", "").trim()
            name to pkg
        }.getOrDefault("" to "")
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = softTint(BuildxEmerald, Color(0xFFE6FAF3)),
        border = BorderStroke(1.dp, BuildxEmerald.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = AppIcons.AndroidApk,
                contentDescription = "Buildx package spec",
                tint = BuildxEmerald,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = if (parsed.first.isNotBlank()) {
                    "App Manifest Configured: ${parsed.first}" + if (parsed.second.isNotBlank()) " (${parsed.second})" else ""
                } else {
                    "Preparing Buildx App Manifest..."
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = BuildxEmerald
            )
        }
    }
}

@Composable
private fun MarkdownCodeCard(
    language: String,
    code: String,
    extraAssets: Map<String, ByteArray> = emptyMap()
) {
    val context = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    var showHtmlPreview by remember(code) { mutableStateOf(false) }
    val isPreviewableHtml = remember(language, code) {
        AiChatHelpers.isHtmlPreviewable(language, code)
    }

    if (showHtmlPreview) {
        HtmlPreviewDialog(
            htmlCode = code,
            extraAssets = extraAssets,
            onDismiss = { showHtmlPreview = false }
        )
    }

    val codeBg = Color(0xFF0D1117)
    val headerBg = Color(0xFF161B22)
    val lineCount = remember(code) { if (code.isEmpty()) 0 else code.count { it == '\n' } + 1 }
    val langLabel = when {
        isPreviewableHtml -> "APP UI"
        language.isNotBlank() -> language.uppercase()
        else -> "MODULE"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = codeBg,
        border = BorderStroke(1.dp, Color(0xFF28303D)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "$langLabel • $lineCount ${if (lineCount == 1) "line" else "lines"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp
                    ),
                    color = Color(0xFF9CA3AF),
                    modifier = Modifier.padding(start = 2.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isPreviewableHtml) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF0E7C5B),
                            onClick = { showHtmlPreview = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("code_preview_html_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Run app preview",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Preview",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF21262D),
                        onClick = {
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, code)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share code"))
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "Share",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (copied) Color(0xFF193C2B) else Color(0xFF1E293B),
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Code", code))
                            copied = true
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                                contentDescription = "Copy code",
                                tint = if (copied) Color(0xFF4ADE80) else Color(0xFFE2E8F0),
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copied) "Copied" else "Copy",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = if (copied) Color(0xFF4ADE80) else Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                Text(
                    text = code,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = Color(0xFFF1F5F9)
                    )
                )
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    textColor: Color
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .background(softTint(BuildxBlue, BuildxBlueSoft))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                for (i in 0 until colCount) {
                    Text(
                        text = headers.getOrElse(i) { "" },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = BuildxBlue,
                        modifier = Modifier
                            .width(105.dp)
                            .padding(end = 8.dp)
                    )
                }
            }
            rows.forEachIndexed { rIdx, row ->
                if (rIdx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    for (i in 0 until colCount) {
                        Text(
                            text = row.getOrElse(i) { "" },
                            style = MaterialTheme.typography.bodySmall,
                            color = textColor,
                            modifier = Modifier
                                .width(105.dp)
                                .padding(end = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun MdRichText(
    raw: String,
    style: TextStyle,
    textColor: Color,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val annotated = remember(raw, inlineCodeBg, inlineCodeFg, linkColor) {
        parseInlineMarkdown(raw, inlineCodeBg, inlineCodeFg, linkColor)
    }
    val hasLinks = remember(annotated) {
        annotated.getStringAnnotations(tag = "URL", start = 0, end = annotated.length).isNotEmpty()
    }
    if (!hasLinks) {
        Text(
            text = annotated,
            style = style,
            color = textColor,
            modifier = modifier
        )
    } else {
        ClickableText(
            text = annotated,
            style = style.copy(color = textColor),
            modifier = modifier,
            onClick = { offset ->
                annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                    .firstOrNull()
                    ?.let { ann ->
                        val url = ann.item
                        if (url.startsWith("https://") || url.startsWith("http://")) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    }
            }
        )
    }
}

private fun parseInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeFg: Color,
    linkColor: Color
): AnnotatedString {
    val inlineRegex = Regex(
        """(`[^`]+`|\*\*\*[^*]+\*\*\*|\*\*[^*]+\*\*|__[^_]+__|~~[^~]+~~|\*[^*\n]+\*|\[[^\]\n]+\]\(https?://[^)\s]+\))"""
    )
    return buildAnnotatedString {
        var idx = 0
        for (match in inlineRegex.findAll(text)) {
            if (match.range.first > idx) {
                append(text.substring(idx, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("`") && token.endsWith("`") && token.length >= 2 -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFamily,
                            background = inlineCodeBg,
                            color = inlineCodeFg,
                            fontSize = 12.5.sp
                        )
                    ) {
                        append(" ${token.substring(1, token.length - 1)} ")
                    }
                }
                token.startsWith("***") && token.endsWith("***") && token.length >= 6 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                        append(token.substring(3, token.length - 3))
                    }
                }
                (token.startsWith("**") && token.endsWith("**") || token.startsWith("__") && token.endsWith("__")) && token.length >= 4 -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("~~") && token.endsWith("~~") && token.length >= 4 -> {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        append(token.substring(2, token.length - 2))
                    }
                }
                token.startsWith("*") && token.endsWith("*") && token.length >= 2 -> {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(token.substring(1, token.length - 1))
                    }
                }
                token.startsWith("[") -> {
                    val splitIdx = token.indexOf("](")
                    if (splitIdx > 1 && token.endsWith(")")) {
                        val label = token.substring(1, splitIdx)
                        val url = token.substring(splitIdx + 2, token.length - 1)
                        pushStringAnnotation(tag = "URL", annotation = url)
                        withStyle(
                            SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(label)
                        }
                        pop()
                    } else {
                        append(token)
                    }
                }
                else -> append(token)
            }
            idx = match.range.last + 1
        }
        if (idx < text.length) {
            append(text.substring(idx))
        }
    }
}

private fun parseMarkdownBlocks(raw: String): List<MdBlock> {
    val lines = raw.replace("\r\n", "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith("```")) {
                i++
            }
            out.add(MdBlock.CodeBlock(language = lang, code = codeLines.joinToString("\n")))
            continue
        }

        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            out.add(MdBlock.Divider)
            i++
            continue
        }

        val headingMatch = Regex("""^(#{1,4})\s+(.+)$""").matchEntire(trimmed)
        if (headingMatch != null) {
            out.add(MdBlock.Heading(headingMatch.groupValues[1].length, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        if (trimmed.startsWith("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1])) {
            val headers = splitTableRow(trimmed)
            i += 2
            val tableRows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().startsWith("|")) {
                tableRows.add(splitTableRow(lines[i].trim()))
                i++
            }
            out.add(MdBlock.Table(headers = headers, rows = tableRows))
            continue
        }

        if (trimmed.startsWith(">")) {
            val qLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                qLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            out.add(MdBlock.Quote(qLines.joinToString("\n")))
            continue
        }

        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val t = lines[i].trim()
                when {
                    t.startsWith("- ") -> items.add(t.drop(2).trim())
                    t.startsWith("* ") -> items.add(t.drop(2).trim())
                    t.startsWith("• ") -> items.add(t.drop(2).trim())
                    else -> break
                }
                i++
            }
            out.add(MdBlock.BulletList(items))
            continue
        }

        val orderedMatch = Regex("""^(\d+)\.\s+(.+)$""").matchEntire(trimmed)
        if (orderedMatch != null) {
            val items = mutableListOf<Pair<Int, String>>()
            while (i < lines.size) {
                val m = Regex("""^(\d+)\.\s+(.+)$""").matchEntire(lines[i].trim()) ?: break
                items.add((m.groupValues[1].toIntOrNull() ?: (items.size + 1)) to m.groupValues[2].trim())
                i++
            }
            out.add(MdBlock.OrderedList(items))
            continue
        }

        val para = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i]
            val t = cur.trim()
            if (t.isEmpty() ||
                t.startsWith("```") ||
                t.startsWith("#") ||
                t.startsWith(">") ||
                t.startsWith("- ") ||
                t.startsWith("* ") ||
                t.startsWith("• ") ||
                t == "---" ||
                t == "***" ||
                Regex("""^\d+\.\s+.+$""").matches(t) ||
                (t.startsWith("|") && i + 1 < lines.size && isTableSeparatorLine(lines[i + 1]))
            ) {
                break
            }
            para.add(cur.trimEnd())
            i++
        }
        if (para.isNotEmpty()) {
            out.add(MdBlock.Paragraph(para.joinToString("\n")))
        } else {
            i++
        }
    }

    return out
}

private fun isTableSeparatorLine(line: String): Boolean {
    val t = line.trim()
    return t.startsWith("|") && t.contains("---") && t.all { it == '|' || it == '-' || it == ':' || it == ' ' }
}

private fun splitTableRow(line: String): List<String> =
    line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
