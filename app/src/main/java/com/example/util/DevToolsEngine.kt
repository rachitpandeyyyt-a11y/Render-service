package com.example.util

import com.example.data.SharedHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import org.w3c.dom.Document
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import java.util.Locale
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

data class ApiHeaderPair(
    val key: String,
    val value: String,
    val enabled: Boolean = true
)

data class ApiTestResponse(
    val ok: Boolean,
    val statusCode: Int,
    val statusText: String,
    val elapsedMs: Long,
    val sizeBytes: Long,
    val rawBody: String,
    val prettyBody: String,
    val detectedFormat: String,
    val headers: List<Pair<String, String>>,
    val errorMessage: String? = null
)

data class CodeFormatResult(
    val ok: Boolean,
    val detectedType: String,
    val output: String,
    val statsLabel: String = "",
    val errorMessage: String? = null
)

object DevToolsEngine {

    private const val MAX_DISPLAY_CHARS = 200_000

    suspend fun executeHttpRequest(
        method: String,
        rawUrl: String,
        headers: List<ApiHeaderPair>,
        bodyText: String,
        contentType: String = "application/json"
    ): ApiTestResponse = withContext(Dispatchers.IO) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return@withContext ApiTestResponse(
                ok = false, statusCode = 0, statusText = "Invalid URL",
                elapsedMs = 0L, sizeBytes = 0L, rawBody = "", prettyBody = "",
                detectedFormat = "TEXT", headers = emptyList(),
                errorMessage = "Please enter a valid http:// or https:// endpoint URL."
            )
        }
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "https://$trimmed"

        val parsedUrl = normalized.toHttpUrlOrNull()
            ?: return@withContext ApiTestResponse(
                ok = false, statusCode = 0, statusText = "Invalid URL",
                elapsedMs = 0L, sizeBytes = 0L, rawBody = "", prettyBody = "",
                detectedFormat = "TEXT", headers = emptyList(),
                errorMessage = "Malformed URL: check scheme, host, and query syntax."
            )

        val upperMethod = method.uppercase(Locale.US)
        val mediaType = contentType.trim().ifEmpty { "application/json" }.toMediaTypeOrNull()
        val requestBody = when (upperMethod) {
            "POST", "PUT", "PATCH" -> bodyText.toRequestBody(mediaType)
            "DELETE" -> if (bodyText.isNotBlank()) bodyText.toRequestBody(mediaType) else ByteArray(0).toRequestBody(null)
            else -> null
        }

        val reqBuilder = Request.Builder().url(parsedUrl)
        var hasContentTypeHeader = false
        headers.filter { it.enabled && it.key.isNotBlank() }.forEach { h ->
            val k = h.key.trim()
            if (k.equals("Content-Type", ignoreCase = true)) hasContentTypeHeader = true
            runCatching { reqBuilder.addHeader(k, h.value.trim()) }
        }
        if (requestBody != null && !hasContentTypeHeader && contentType.isNotBlank()) {
            reqBuilder.header("Content-Type", contentType.trim())
        }
        reqBuilder.method(upperMethod, requestBody)

        val startNs = System.nanoTime()
        try {
            val client = SharedHttpClient.withTimeouts(connectSec = 15, readSec = 25, writeSec = 15)
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val fullText = String(bytes, Charsets.UTF_8)
                val truncated = if (fullText.length > MAX_DISPLAY_CHARS) {
                    fullText.take(MAX_DISPLAY_CHARS) + "\n\n... [truncated ${fullText.length - MAX_DISPLAY_CHARS} chars]"
                } else {
                    fullText
                }
                val respHeaders = (0 until resp.headers.size).map { idx ->
                    resp.headers.name(idx) to resp.headers.value(idx)
                }
                val (pretty, fmt) = prettifyResponsePayload(truncated, resp.header("Content-Type").orEmpty())
                ApiTestResponse(
                    ok = resp.isSuccessful,
                    statusCode = resp.code,
                    statusText = resp.message.ifBlank { if (resp.isSuccessful) "OK" else "HTTP ${resp.code}" },
                    elapsedMs = elapsedMs,
                    sizeBytes = bytes.size.toLong(),
                    rawBody = truncated,
                    prettyBody = pretty,
                    detectedFormat = fmt,
                    headers = respHeaders
                )
            }
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            ApiTestResponse(
                ok = false,
                statusCode = 0,
                statusText = "Network Error",
                elapsedMs = elapsedMs,
                sizeBytes = 0L,
                rawBody = "",
                prettyBody = "",
                detectedFormat = "TEXT",
                headers = emptyList(),
                errorMessage = e.message ?: "Request failed. Check connection or host."
            )
        }
    }

    private fun prettifyResponsePayload(body: String, contentType: String): Pair<String, String> {
        val t = body.trim()
        if (t.isEmpty()) return "(empty body)" to "EMPTY"
        if (t.startsWith("{") || t.startsWith("[") || contentType.contains("json", ignoreCase = true)) {
            val formatted = formatJson(t, indentSpaces = 2)
            if (formatted.ok) return formatted.output to "JSON"
        }
        if (t.startsWith("<") || contentType.contains("xml", ignoreCase = true)) {
            val formatted = formatXml(t, indentSpaces = 2)
            if (formatted.ok) return formatted.output to "XML"
        }
        return body to "TEXT"
    }

    fun formatJson(input: String, indentSpaces: Int = 2): CodeFormatResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return CodeFormatResult(false, "JSON", "", errorMessage = "Enter JSON text to format or validate.")
        }
        return try {
            val parsed = parseStrictJsonRoot(trimmed)
            val pretty = when (parsed) {
                is JSONObject -> parsed.toString(indentSpaces)
                is JSONArray -> parsed.toString(indentSpaces)
                else -> throw JSONException("Root value must be a JSON object {...} or array [...].")
            }
            val lines = pretty.count { it == '\n' } + 1
            val stats = when (parsed) {
                is JSONObject -> "Valid JSON Object • ${parsed.length()} root keys • $lines lines"
                is JSONArray -> "Valid JSON Array • ${parsed.length()} items • $lines lines"
                else -> "Valid JSON"
            }
            CodeFormatResult(true, "JSON", pretty, stats)
        } catch (e: JSONException) {
            CodeFormatResult(false, "JSON", "", errorMessage = e.message ?: "Invalid JSON syntax.")
        }
    }

    fun minifyJson(input: String): CodeFormatResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return CodeFormatResult(false, "JSON", "", errorMessage = "Enter JSON text to minify.")
        }
        return try {
            val parsed = parseStrictJsonRoot(trimmed)
            val compact = when (parsed) {
                is JSONObject -> parsed.toString()
                is JSONArray -> parsed.toString()
                else -> throw JSONException("Root value must be a JSON object {...} or array [...].")
            }
            CodeFormatResult(true, "JSON", compact, "Minified JSON • ${compact.length} chars")
        } catch (e: JSONException) {
            CodeFormatResult(false, "JSON", "", errorMessage = e.message ?: "Invalid JSON syntax.")
        }
    }

    private fun parseStrictJsonRoot(trimmed: String): Any {
        val tokener = JSONTokener(trimmed)
        val value = tokener.nextValue()
        if (value !is JSONObject && value !is JSONArray) {
            throw JSONException("Root JSON must start with '{' or '['.")
        }
        while (tokener.more()) {
            val c = tokener.nextClean()
            if (c != '\u0000') {
                throw JSONException("Unexpected trailing character '$c' after root JSON value.")
            }
        }
        return value
    }

    fun formatXml(input: String, indentSpaces: Int = 2): CodeFormatResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return CodeFormatResult(false, "XML", "", errorMessage = "Enter XML text to format or validate.")
        }
        return try {
            val doc = parseSafeXml(trimmed)
            stripBlankTextNodes(doc.documentElement)
            val hasDeclaration = trimmed.startsWith("<?xml", ignoreCase = true)
            val out = transformXml(doc, indent = true, indentSpaces = indentSpaces, includeDeclaration = hasDeclaration)
            val rootTag = doc.documentElement?.nodeName ?: "root"
            val lines = out.count { it == '\n' } + 1
            CodeFormatResult(true, "XML", out, "Valid XML <$rootTag> • $lines lines")
        } catch (e: Exception) {
            CodeFormatResult(false, "XML", "", errorMessage = e.message ?: "Invalid XML syntax.")
        }
    }

    fun minifyXml(input: String): CodeFormatResult {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) {
            return CodeFormatResult(false, "XML", "", errorMessage = "Enter XML text to minify.")
        }
        return try {
            val doc = parseSafeXml(trimmed)
            stripBlankTextNodes(doc.documentElement)
            val hasDeclaration = trimmed.startsWith("<?xml", ignoreCase = true)
            val out = transformXml(doc, indent = false, indentSpaces = 0, includeDeclaration = hasDeclaration)
                .replace(Regex(">\\s+<"), "><")
                .trim()
            CodeFormatResult(true, "XML", out, "Minified XML • ${out.length} chars")
        } catch (e: Exception) {
            CodeFormatResult(false, "XML", "", errorMessage = e.message ?: "Invalid XML syntax.")
        }
    }

    fun autoFormat(input: String, indentSpaces: Int = 2, minify: Boolean = false): CodeFormatResult {
        val t = input.trim()
        return when {
            t.startsWith("{") || t.startsWith("[") -> if (minify) minifyJson(t) else formatJson(t, indentSpaces)
            t.startsWith("<") -> if (minify) minifyXml(t) else formatXml(t, indentSpaces)
            else -> {
                val j = if (minify) minifyJson(t) else formatJson(t, indentSpaces)
                if (j.ok) j else if (minify) minifyXml(t) else formatXml(t, indentSpaces)
            }
        }
    }

    private fun parseSafeXml(xml: String): Document {
        val dbf = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val builder = dbf.newDocumentBuilder()
        builder.setErrorHandler(null)
        return builder.parse(InputSource(StringReader(xml)))
    }

    private fun stripBlankTextNodes(node: Node?) {
        if (node == null) return
        val children = node.childNodes
        for (i in children.length - 1 downTo 0) {
            val child = children.item(i)
            if (child.nodeType == Node.TEXT_NODE && child.nodeValue?.isBlank() == true) {
                node.removeChild(child)
            } else if (child.hasChildNodes()) {
                stripBlankTextNodes(child)
            }
        }
    }

    private fun transformXml(
        doc: Document,
        indent: Boolean,
        indentSpaces: Int,
        includeDeclaration: Boolean
    ): String {
        val tf = TransformerFactory.newInstance()
        runCatching { tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
        if (indent) {
            runCatching { tf.setAttribute("indent-number", indentSpaces) }
        }
        val transformer = tf.newTransformer().apply {
            setOutputProperty(OutputKeys.ENCODING, "UTF-8")
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, if (includeDeclaration) "no" else "yes")
            setOutputProperty(OutputKeys.INDENT, if (indent) "yes" else "no")
            if (indent) {
                runCatching { setOutputProperty("{http://xml.apache.org/xslt}indent-amount", indentSpaces.toString()) }
            }
        }
        val writer = StringWriter()
        transformer.transform(DOMSource(doc), StreamResult(writer))
        return writer.toString().trim()
    }
}
