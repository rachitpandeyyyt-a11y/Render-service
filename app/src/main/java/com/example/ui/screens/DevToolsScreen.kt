package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatIndigoBg
import com.example.ui.theme.CatIndigoFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import com.example.util.ApiHeaderPair
import com.example.util.ApiTestResponse
import com.example.util.CodeFormatResult
import com.example.util.DevToolsEngine
import kotlinx.coroutines.launch

@Composable
fun DevToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Dev & API",
            subtitle = if (selectedTab == 0) "Mini HTTP API Client • Live" else "JSON & XML Formatter • Offline",
            accentColor = CatIndigoFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatIndigoFg
        ) {
            listOf("Mini API Tester", "JSON / XML").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.testTag("dev_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> MiniApiTesterTab()
            else -> JsonXmlFormatterTab()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MiniApiTesterTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val methods = listOf("GET", "POST", "PUT", "PATCH", "DELETE")
    var method by remember { mutableStateOf("GET") }
    var urlInput by remember { mutableStateOf("https://jsonplaceholder.typicode.com/todos/1") }
    var bodyInput by remember { mutableStateOf("{\n  \"title\": \"RojKit Test\",\n  \"completed\": false\n}") }
    var contentType by remember { mutableStateOf("application/json") }
    val headers = remember { mutableStateListOf(ApiHeaderPair("Accept", "application/json", true)) }
    var isSending by remember { mutableStateOf(false) }
    var response by remember { mutableStateOf<ApiTestResponse?>(null) }
    var showRespHeaders by remember { mutableStateOf(false) }
    var showPretty by remember { mutableStateOf(true) }
    var statusNotice by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("HTTP Request", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        methods.forEach { m ->
                            FilterChip(
                                selected = method == m,
                                onClick = { method = m },
                                label = { Text(m, fontWeight = FontWeight.Bold) },
                                modifier = Modifier.testTag("api_method_$m")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Endpoint URL") },
                        placeholder = { Text("https://api.example.com/v1/items") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_url_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AssistPresetChip("Sample GET") {
                            method = "GET"
                            urlInput = "https://jsonplaceholder.typicode.com/todos/1"
                        }
                        AssistPresetChip("Sample POST") {
                            method = "POST"
                            urlInput = "https://jsonplaceholder.typicode.com/posts"
                            bodyInput = "{\n  \"title\": \"Hello RojKit\",\n  \"body\": \"API Test\",\n  \"userId\": 1\n}"
                        }
                        AssistPresetChip("My IP") {
                            method = "GET"
                            urlInput = "https://api.ipify.org?format=json"
                        }
                    }
                }
            }
        }

        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Headers (${headers.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { headers.add(ApiHeaderPair("", "", true)) }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Header")
                        }
                    }
                    headers.forEachIndexed { idx, pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = pair.key,
                                onValueChange = { headers[idx] = pair.copy(key = it) },
                                label = { Text("Key") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = pair.value,
                                onValueChange = { headers[idx] = pair.copy(value = it) },
                                label = { Text("Value") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f)
                            )
                            IconButton(onClick = { headers.removeAt(idx) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Remove header")
                            }
                        }
                    }
                    if (method in listOf("POST", "PUT", "PATCH", "DELETE")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Request Body ($contentType)", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = {
                                val res = DevToolsEngine.autoFormat(bodyInput)
                                if (res.ok) bodyInput = res.output
                            }) {
                                Text("Format")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("application/json", "text/plain", "application/xml").forEach { ct ->
                                FilterChip(
                                    selected = contentType == ct,
                                    onClick = { contentType = ct },
                                    label = { Text(ct.substringAfter("/").uppercase()) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = bodyInput,
                            onValueChange = { bodyInput = it },
                            label = { Text("Payload") },
                            minLines = 4,
                            maxLines = 9,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    GradientPillButton(
                        text = if (isSending) "Sending Request..." else "Send $method Request",
                        leadingIcon = Icons.Rounded.PlayArrow,
                        enabled = !isSending,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_send_button"),
                        onClick = {
                            scope.launch {
                                isSending = true
                                statusNotice = ""
                                response = DevToolsEngine.executeHttpRequest(
                                    method = method,
                                    rawUrl = urlInput,
                                    headers = headers.toList(),
                                    bodyText = bodyInput,
                                    contentType = contentType
                                )
                                isSending = false
                            }
                        }
                    )
                }
            }
        }

        if (isSending) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Connecting to endpoint...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        response?.let { resp ->
            item {
                val (badgeFg, badgeBg) = when {
                    resp.statusCode in 200..299 -> CatGreenFg to CatGreenBg
                    resp.statusCode in 300..499 -> CatOrangeFg to CatOrangeBg
                    else -> CatRedFg to CatRedBg
                }
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(shape = RoundedCornerShape(50), color = softTint(badgeFg, badgeBg)) {
                                Text(
                                    text = if (resp.statusCode > 0) "${resp.statusCode} ${resp.statusText}" else resp.statusText,
                                    color = badgeFg,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                "${resp.elapsedMs} ms • ${formatByteLabel(resp.sizeBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (!resp.errorMessage.isNullOrBlank()) {
                            Text(
                                resp.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = CatRedFg
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = showPretty && !showRespHeaders,
                                    onClick = { showPretty = true; showRespHeaders = false },
                                    label = { Text("Pretty (${resp.detectedFormat})") }
                                )
                                FilterChip(
                                    selected = !showPretty && !showRespHeaders,
                                    onClick = { showPretty = false; showRespHeaders = false },
                                    label = { Text("Raw") }
                                )
                                FilterChip(
                                    selected = showRespHeaders,
                                    onClick = { showRespHeaders = !showRespHeaders },
                                    label = { Text("Headers (${resp.headers.size})") }
                                )
                            }

                            val displayed = if (showRespHeaders) {
                                resp.headers.joinToString("\n") { "${it.first}: ${it.second}" }.ifBlank { "(none)" }
                            } else if (showPretty) {
                                resp.prettyBody
                            } else {
                                resp.rawBody
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = displayed,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(displayed))
                                        statusNotice = "Response copied!"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = { FileShareHelper.shareText(context, displayed, "Share API Response") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            if (statusNotice.isNotEmpty()) {
                                Text(statusNotice, style = MaterialTheme.typography.bodySmall, color = CatGreenFg)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JsonXmlFormatterTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var mode by remember { mutableStateOf("AUTO") } // AUTO, JSON, XML
    var indentSpaces by remember { mutableIntStateOf(2) }
    var rawInput by remember {
        mutableStateOf("{\"app\":\"RojKit\",\"tools\":[\"API\",\"JSON\",\"XML\",\"Vault\"],\"offline\":true}")
    }
    var result by remember { mutableStateOf<CodeFormatResult?>(null) }
    var notice by remember { mutableStateOf("") }

    fun runFormat(minify: Boolean) {
        notice = ""
        result = when (mode) {
            "JSON" -> if (minify) DevToolsEngine.minifyJson(rawInput) else DevToolsEngine.formatJson(rawInput, indentSpaces)
            "XML" -> if (minify) DevToolsEngine.minifyXml(rawInput) else DevToolsEngine.formatXml(rawInput, indentSpaces)
            else -> DevToolsEngine.autoFormat(rawInput, indentSpaces, minify)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("JSON & XML Workbench", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = {
                            val clip = clipboard.getText()?.text
                            if (!clip.isNullOrBlank()) rawInput = clip
                        }) {
                            Icon(AppIcons.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste")
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AUTO", "JSON", "XML").forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m) }
                            )
                        }
                        FilterChip(
                            selected = indentSpaces == 2,
                            onClick = { indentSpaces = 2 },
                            label = { Text("2 Spaces") }
                        )
                        FilterChip(
                            selected = indentSpaces == 4,
                            onClick = { indentSpaces = 4 },
                            label = { Text("4 Spaces") }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssistPresetChip("Sample JSON") {
                            mode = "JSON"
                            rawInput = "{\"user\":{\"name\":\"Aarav\",\"plan\":\"Pro\"},\"tags\":[\"fast\",\"offline\"],\"active\":true}"
                        }
                        AssistPresetChip("Sample XML") {
                            mode = "XML"
                            rawInput = "<rojkit version=\"1.6\"><tool name=\"API\" offline=\"false\"/><tool name=\"Vault\" encrypted=\"AES-GCM\"/></rojkit>"
                        }
                    }

                    OutlinedTextField(
                        value = rawInput,
                        onValueChange = { rawInput = it },
                        label = { Text("Paste JSON or XML here") },
                        minLines = 5,
                        maxLines = 10,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("json_xml_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GradientPillButton(
                            text = "Beautify & Validate",
                            leadingIcon = AppIcons.Code,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("format_beautify_button"),
                            onClick = { runFormat(minify = false) }
                        )
                        Button(
                            onClick = { runFormat(minify = true) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                                .testTag("format_minify_button")
                        ) {
                            Text("Minify", maxLines = 1)
                        }
                    }
                }
            }
        }

        result?.let { res ->
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(if (res.ok) CatGreenFg else CatRedFg, if (res.ok) CatGreenBg else CatRedBg)
                        ) {
                            Text(
                                text = if (res.ok) res.statsLabel else "Syntax Error (${res.detectedType})",
                                color = if (res.ok) CatGreenFg else CatRedFg,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }

                        if (!res.ok) {
                            Text(res.errorMessage ?: "Invalid syntax.", color = CatRedFg, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = res.output,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(12.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(res.output))
                                        notice = "Formatted ${res.detectedType} copied!"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy Output")
                                }
                                OutlinedButton(
                                    onClick = { FileShareHelper.shareText(context, res.output, "Share ${res.detectedType}") },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                            if (notice.isNotEmpty()) {
                                Text(notice, style = MaterialTheme.typography.bodySmall, color = CatGreenFg)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistPresetChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = softTint(CatIndigoFg, CatIndigoBg)
    ) {
        Text(
            text = label,
            color = CatIndigoFg,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

private fun formatByteLabel(bytes: Long): String = when {
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
}
