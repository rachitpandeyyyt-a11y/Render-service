package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale

data class WebAppConfig(
    val appName: String,
    val url: String,
    val packageName: String,
    val versionName: String = "1.0.0",
    val versionCode: Int = 1,
    val themeColorHex: String = "#6D5DF6",
    val statusBarDarkIcons: Boolean = false,
    val orientation: String = "portrait", // portrait | landscape | auto
    val fullscreen: Boolean = false,
    val showToolbar: Boolean = false,
    val showProgressBar: Boolean = true,
    val pullToRefresh: Boolean = true,
    val splashEnabled: Boolean = true,
    val splashSubtitle: String = "Welcome",
    val splashDurationMs: Int = 1100,
    val jsEnabled: Boolean = true,
    val domStorageEnabled: Boolean = true,
    val zoomControls: Boolean = false,
    val desktopMode: Boolean = false,
    val cacheMode: String = "default", // default | offline_first | no_cache
    val keepScreenOn: Boolean = false,
    val confirmExit: Boolean = true,
    val openExternalInBrowser: Boolean = true,
    val customUserAgent: String = "",
    val fileUploadsEnabled: Boolean = true,
    val darkModeHint: Boolean = false,
    val allowHttp: Boolean = true,
    val permissions: List<String> = emptyList()
) {
    fun toJsonBytes(): ByteArray {
        val cleanPerms = ApkBinaryPatcher.normalizePermissions(permissions)
        val sb = StringBuilder(640)
        sb.append("{\n")
        sb.append("  \"appName\": ").append(jsonStr(appName)).append(",\n")
        sb.append("  \"url\": ").append(jsonStr(normalizedUrl())).append(",\n")
        sb.append("  \"themeColor\": ").append(jsonStr(themeColorHex)).append(",\n")
        sb.append("  \"statusBarStyle\": ").append(jsonStr(if (statusBarDarkIcons) "light" else "dark")).append(",\n")
        sb.append("  \"orientation\": ").append(jsonStr(orientation)).append(",\n")
        sb.append("  \"fullscreen\": ").append(fullscreen).append(",\n")
        sb.append("  \"showToolbar\": ").append(showToolbar).append(",\n")
        sb.append("  \"showProgressBar\": ").append(showProgressBar).append(",\n")
        sb.append("  \"pullToRefresh\": ").append(pullToRefresh).append(",\n")
        sb.append("  \"splashEnabled\": ").append(splashEnabled).append(",\n")
        sb.append("  \"splashSubtitle\": ").append(jsonStr(splashSubtitle)).append(",\n")
        sb.append("  \"splashDurationMs\": ").append(splashDurationMs.coerceIn(400, 4000)).append(",\n")
        sb.append("  \"jsEnabled\": ").append(jsEnabled).append(",\n")
        sb.append("  \"domStorageEnabled\": ").append(domStorageEnabled).append(",\n")
        sb.append("  \"zoomControls\": ").append(zoomControls).append(",\n")
        sb.append("  \"desktopMode\": ").append(desktopMode).append(",\n")
        sb.append("  \"cacheMode\": ").append(jsonStr(cacheMode)).append(",\n")
        sb.append("  \"keepScreenOn\": ").append(keepScreenOn).append(",\n")
        sb.append("  \"confirmExit\": ").append(confirmExit).append(",\n")
        sb.append("  \"openExternalInBrowser\": ").append(openExternalInBrowser).append(",\n")
        sb.append("  \"customUserAgent\": ").append(jsonStr(customUserAgent)).append(",\n")
        sb.append("  \"fileUploadsEnabled\": ").append(fileUploadsEnabled).append(",\n")
        sb.append("  \"darkModeHint\": ").append(darkModeHint).append(",\n")
        sb.append("  \"permissions\": [")
        cleanPerms.forEachIndexed { idx, perm ->
            if (idx > 0) sb.append(", ")
            sb.append(jsonStr(perm))
        }
        sb.append("]\n")
        sb.append("}")
        return sb.toString().toByteArray(StandardCharsets.UTF_8)
    }

    fun normalizedUrl(): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return "https://example.com"
        return if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("file://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun jsonStr(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) {
                    out.append(String.format(Locale.US, "\\u%04x", ch.code))
                } else {
                    out.append(ch)
                }
            }
        }
        out.append('"')
        return out.toString()
    }
}

object ApkBinaryPatcher {
    const val SHELL_PACKAGE = "com.rojkit.webapp.shell000"
    const val SHELL_APP_LABEL = "RojKitWebAppNamePlaceholder"
    const val SHELL_VERSION_NAME = "1.0.0"

    private const val RES_XML_TYPE = 0x0003
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val ATTR_ANDROID_NAME_RES_ID = 0x01010003
    private const val TYPE_STRING = 0x03
    private const val UTF8_FLAG = 0x0100

    fun normalizePermissions(rawPermissions: List<String>): List<String> {
        val out = LinkedHashSet<String>()
        for (raw in rawPermissions) {
            val cleaned = raw.trim()
                .replace(Regex("[^A-Za-z0-9._]"), "")
            if (cleaned.isBlank()) continue
            val normalized = when {
                cleaned.lowercase(Locale.US).startsWith("android.permission.") -> {
                    val suffix = cleaned.substring("android.permission.".length).uppercase(Locale.US)
                    if (suffix.isBlank()) "" else "android.permission.$suffix"
                }
                '.' in cleaned -> cleaned
                else -> "android.permission.${cleaned.uppercase(Locale.US)}"
            }
            if (normalized.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) {
                out.add(normalized)
                if (out.size >= 24) break
            }
        }
        return out.toList()
    }

    fun detectPermissionsFromHtml(html: String?): List<String> {
        if (html.isNullOrBlank()) return emptyList()
        val found = LinkedHashSet<String>()
        val lower = html.lowercase(Locale.US)
        if (lower.contains("getusermedia") || lower.contains("facingmode") ||
            (lower.contains("mediadevices") && lower.contains("video"))
        ) {
            found.add("android.permission.CAMERA")
            if (lower.contains("audio:") || lower.contains("audio :")) {
                found.add("android.permission.RECORD_AUDIO")
            }
        }
        if (lower.contains("speechrecognition") || lower.contains("webkitspeechrecognition") ||
            lower.contains("mediarecorder") || lower.contains("audio: true") || lower.contains("audio:true")
        ) {
            found.add("android.permission.RECORD_AUDIO")
        }
        if (lower.contains("navigator.geolocation")) {
            found.add("android.permission.ACCESS_FINE_LOCATION")
            found.add("android.permission.ACCESS_COARSE_LOCATION")
        }
        if (lower.contains("navigator.vibrate")) {
            found.add("android.permission.VIBRATE")
        }
        if (lower.contains("http://") || lower.contains("https://") || lower.contains("fetch(") ||
            lower.contains("xmlhttprequest") || lower.contains("websocket")
        ) {
            found.add("android.permission.INTERNET")
        }
        return found.toList()
    }

    fun sanitizePackageName(raw: String, fallbackSeed: String = "webapp"): String {
        val cleaned = raw.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._]"), "")
            .replace(Regex("\\.+"), ".")
            .trim('.')
        val parts = cleaned.split('.').filter { it.isNotBlank() }.map { seg ->
            val safe = if (seg[0].isDigit()) "a$seg" else seg
            safe.take(24)
        }
        if (parts.size >= 2 && parts.all { it.matches(Regex("[a-z][a-z0-9_]*")) }) {
            return parts.joinToString(".")
        }
        val slug = fallbackSeed.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")
            .take(18)
            .ifBlank { "webapp" }
        val safeSlug = if (slug[0].isDigit()) "a$slug" else slug
        return "com.buildx.$safeSlug"
    }

    /**
     * Decodes all strings stored in a binary AXML string pool (supports both UTF-8 and UTF-16LE).
     */
    fun extractManifestStrings(rawAxml: ByteArray): List<String> {
        val buf = ByteBuffer.wrap(rawAxml).order(ByteOrder.LITTLE_ENDIAN)
        val xmlType = buf.getShort(0).toInt() and 0xFFFF
        val xmlHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(xmlType == RES_XML_TYPE) { "Invalid binary manifest header" }
        val poolOffset = xmlHeaderSize
        val poolType = buf.getShort(poolOffset).toInt() and 0xFFFF
        val poolHeaderSize = buf.getShort(poolOffset + 2).toInt() and 0xFFFF
        require(poolType == RES_STRING_POOL_TYPE) { "Manifest string pool missing" }
        val stringCount = buf.getInt(poolOffset + 8)
        val flags = buf.getInt(poolOffset + 16)
        val stringsStart = buf.getInt(poolOffset + 20)
        val isUtf8 = (flags and UTF8_FLAG) != 0
        val stringsBase = poolOffset + stringsStart
        return List(stringCount) { i ->
            val off = stringsBase + buf.getInt(poolOffset + poolHeaderSize + i * 4)
            if (isUtf8) readUtf8PoolString(rawAxml, off) else readUtf16PoolString(rawAxml, off)
        }
    }

    /**
     * Rewrites AndroidManifest.xml binary AXML string pool, dynamically injects any requested
     * <uses-permission android:name="..."/> entries before <application>, and updates key
     * manifest attributes (versionCode, screenOrientation, usesCleartextTraffic).
     */
    fun patchManifestAxml(rawAxml: ByteArray, config: WebAppConfig): ByteArray {
        val buf = ByteBuffer.wrap(rawAxml).order(ByteOrder.LITTLE_ENDIAN)
        val xmlType = buf.getShort(0).toInt() and 0xFFFF
        val xmlHeaderSize = buf.getShort(2).toInt() and 0xFFFF
        require(xmlType == RES_XML_TYPE) { "Invalid binary manifest header" }

        val poolOffset = xmlHeaderSize
        val poolType = buf.getShort(poolOffset).toInt() and 0xFFFF
        val poolHeaderSize = buf.getShort(poolOffset + 2).toInt() and 0xFFFF
        val poolSize = buf.getInt(poolOffset + 4)
        require(poolType == RES_STRING_POOL_TYPE) { "Manifest string pool missing" }

        val stringCount = buf.getInt(poolOffset + 8)
        val styleCount = buf.getInt(poolOffset + 12)
        val flags = buf.getInt(poolOffset + 16)
        val stringsStart = buf.getInt(poolOffset + 20)
        val stylesStart = buf.getInt(poolOffset + 24)
        val isUtf8 = (flags and UTF8_FLAG) != 0

        val stringsBase = poolOffset + stringsStart
        val decodedStrings = MutableList(stringCount) { i ->
            val off = stringsBase + buf.getInt(poolOffset + poolHeaderSize + i * 4)
            if (isUtf8) readUtf8PoolString(rawAxml, off) else readUtf16PoolString(rawAxml, off)
        }

        val replacements = mapOf(
            SHELL_PACKAGE to config.packageName,
            SHELL_APP_LABEL to config.appName.trim().ifBlank { "Buildx App" },
            SHELL_VERSION_NAME to config.versionName.trim().ifBlank { "1.0.0" }
        )

        val updatedStrings = decodedStrings.map { s -> replacements[s] ?: s }.toMutableList()

        val remainderStart = poolOffset + poolSize
        val origRemainder = rawAxml.copyOfRange(remainderStart, rawAxml.size)
        val remBuf = ByteBuffer.wrap(origRemainder).order(ByteOrder.LITTLE_ENDIAN)

        var nameAttrIdx = -1
        val existingPerms = HashSet<String>()
        var applicationChunkOffset = -1

        var rCursor = 0
        while (rCursor + 8 <= origRemainder.size) {
            val type = remBuf.getShort(rCursor).toInt() and 0xFFFF
            val cHeaderSize = remBuf.getShort(rCursor + 2).toInt() and 0xFFFF
            val chunkSize = remBuf.getInt(rCursor + 4)
            if (chunkSize < 8 || rCursor + chunkSize > origRemainder.size) break
            if (type == RES_XML_RESOURCE_MAP_TYPE && nameAttrIdx < 0) {
                val resCount = (chunkSize - cHeaderSize) / 4
                for (idx in 0 until resCount) {
                    val resId = remBuf.getInt(rCursor + cHeaderSize + idx * 4)
                    if (resId == ATTR_ANDROID_NAME_RES_ID) {
                        nameAttrIdx = idx
                        break
                    }
                }
            } else if (type == RES_XML_START_ELEMENT_TYPE && chunkSize >= 36) {
                val elNameIdx = remBuf.getInt(rCursor + 20)
                val elName = updatedStrings.getOrNull(elNameIdx)
                if (elName == "uses-permission") {
                    val attrStart = remBuf.getShort(rCursor + 24).toInt() and 0xFFFF
                    val attrSize = remBuf.getShort(rCursor + 26).toInt() and 0xFFFF
                    val attrCount = remBuf.getShort(rCursor + 28).toInt() and 0xFFFF
                    var attrOff = rCursor + 16 + attrStart
                    repeat(attrCount) {
                        if (attrOff + 20 <= rCursor + chunkSize) {
                            val aNameIdx = remBuf.getInt(attrOff + 4)
                            if (updatedStrings.getOrNull(aNameIdx) == "name") {
                                val valIdx = remBuf.getInt(attrOff + 16)
                                updatedStrings.getOrNull(valIdx)?.let { existingPerms.add(it) }
                            }
                        }
                        attrOff += attrSize
                    }
                } else if (elName == "application" && applicationChunkOffset < 0) {
                    applicationChunkOffset = rCursor
                }
            }
            rCursor += chunkSize
        }

        val androidNsUriIdx = updatedStrings.indexOf("http://schemas.android.com/apk/res/android")
        val permsToInject = normalizePermissions(config.permissions).filterNot { it in existingPerms }

        val updatedRemainder = if (
            permsToInject.isNotEmpty() &&
            applicationChunkOffset >= 0 &&
            nameAttrIdx >= 0 &&
            androidNsUriIdx >= 0
        ) {
            var usesPermNameIdx = updatedStrings.indexOf("uses-permission")
            if (usesPermNameIdx < 0) {
                usesPermNameIdx = updatedStrings.size
                updatedStrings.add("uses-permission")
            }

            val insertedChunks = ByteArrayOutputStream()
            for (perm in permsToInject) {
                var permStrIdx = updatedStrings.indexOf(perm)
                if (permStrIdx < 0) {
                    permStrIdx = updatedStrings.size
                    updatedStrings.add(perm)
                }
                insertedChunks.write(
                    buildUsesPermissionElementPair(
                        usesPermissionNameIdx = usesPermNameIdx,
                        androidNsUriIdx = androidNsUriIdx,
                        nameAttrIdx = nameAttrIdx,
                        permStringIdx = permStrIdx
                    )
                )
            }
            val injectedBytes = insertedChunks.toByteArray()
            ByteArray(origRemainder.size + injectedBytes.size).also { merged ->
                System.arraycopy(origRemainder, 0, merged, 0, applicationChunkOffset)
                System.arraycopy(injectedBytes, 0, merged, applicationChunkOffset, injectedBytes.size)
                System.arraycopy(
                    origRemainder,
                    applicationChunkOffset,
                    merged,
                    applicationChunkOffset + injectedBytes.size,
                    origRemainder.size - applicationChunkOffset
                )
            }
        } else {
            origRemainder
        }

        // Preserve any trailing styles payload intact
        val stylesBytes = if (styleCount > 0 && stylesStart > 0 && poolOffset + stylesStart < poolOffset + poolSize) {
            rawAxml.copyOfRange(poolOffset + stylesStart, poolOffset + poolSize)
        } else {
            ByteArray(0)
        }
        val styleOffsets = if (styleCount > 0) {
            ByteArray(styleCount * 4).also { dst ->
                System.arraycopy(rawAxml, poolOffset + poolHeaderSize + stringCount * 4, dst, 0, dst.size)
            }
        } else {
            ByteArray(0)
        }

        val newPool = buildStringPoolChunk(
            strings = updatedStrings,
            isUtf8 = isUtf8,
            flags = flags and 1.inv(),
            styleCount = styleCount,
            styleOffsets = styleOffsets,
            stylesBytes = stylesBytes
        )

        val out = ByteArray(xmlHeaderSize + newPool.size + updatedRemainder.size)
        System.arraycopy(rawAxml, 0, out, 0, xmlHeaderSize)
        System.arraycopy(newPool, 0, out, xmlHeaderSize, newPool.size)
        System.arraycopy(updatedRemainder, 0, out, xmlHeaderSize + newPool.size, updatedRemainder.size)

        val outBuf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        outBuf.putInt(4, out.size)

        // Patch typed integer/boolean XML attributes directly in the element chunks
        val orientationVal = when (config.orientation.lowercase(Locale.US)) {
            "portrait" -> 1
            "landscape" -> 0
            else -> -1
        }
        val cleartextVal = if (config.allowHttp || config.normalizedUrl().startsWith("http://", ignoreCase = true)) -1 else 0

        var cursor = xmlHeaderSize
        while (cursor + 8 <= out.size) {
            val type = outBuf.getShort(cursor).toInt() and 0xFFFF
            val chunkSize = outBuf.getInt(cursor + 4)
            if (chunkSize < 8 || cursor + chunkSize > out.size) break
            if (type == RES_XML_START_ELEMENT_TYPE && chunkSize >= 36) {
                val attrStart = outBuf.getShort(cursor + 24).toInt() and 0xFFFF
                val attrSize = outBuf.getShort(cursor + 26).toInt() and 0xFFFF
                val attrCount = outBuf.getShort(cursor + 28).toInt() and 0xFFFF
                var attrOff = cursor + 16 + attrStart
                repeat(attrCount) {
                    if (attrOff + 20 <= cursor + chunkSize) {
                        val nameIdx = outBuf.getInt(attrOff + 4)
                        val attrName = updatedStrings.getOrNull(nameIdx).orEmpty()
                        val dataType = outBuf.get(attrOff + 15).toInt() and 0xFF
                        when {
                            attrName == "versionCode" && (dataType == 0x10 || dataType == 0x11) -> {
                                outBuf.putInt(attrOff + 16, config.versionCode.coerceAtLeast(1))
                            }
                            attrName == "screenOrientation" && (dataType == 0x10 || dataType == 0x11) -> {
                                outBuf.putInt(attrOff + 16, orientationVal)
                            }
                            attrName == "usesCleartextTraffic" && dataType == 0x12 -> {
                                outBuf.putInt(attrOff + 16, cleartextVal)
                            }
                        }
                    }
                    attrOff += attrSize
                }
            }
            cursor += chunkSize
        }

        return out
    }

    private fun buildUsesPermissionElementPair(
        usesPermissionNameIdx: Int,
        androidNsUriIdx: Int,
        nameAttrIdx: Int,
        permStringIdx: Int
    ): ByteArray {
        val bb = ByteBuffer.allocate(56 + 24).order(ByteOrder.LITTLE_ENDIAN)
        // RES_XML_START_ELEMENT_TYPE (56 bytes: 16 header + 20 ext + 20 attr)
        bb.putShort(RES_XML_START_ELEMENT_TYPE.toShort())
        bb.putShort(16) // headerSize
        bb.putInt(56)   // chunkSize
        bb.putInt(0)    // lineNumber
        bb.putInt(-1)   // comment
        bb.putInt(-1)   // ns
        bb.putInt(usesPermissionNameIdx) // name
        bb.putShort(20) // attributeStart (relative to node header end at +16)
        bb.putShort(20) // attributeSize
        bb.putShort(1)  // attributeCount
        bb.putShort(0)  // idIndex
        bb.putShort(0)  // classIndex
        bb.putShort(0)  // styleIndex
        // Attribute: android:name="..."
        bb.putInt(androidNsUriIdx) // ns
        bb.putInt(nameAttrIdx)     // name
        bb.putInt(permStringIdx)   // rawValue
        bb.putShort(8)             // typedValue size
        bb.put(0.toByte())         // typedValue res0
        bb.put(TYPE_STRING.toByte()) // typedValue dataType
        bb.putInt(permStringIdx)   // typedValue data

        // RES_XML_END_ELEMENT_TYPE (24 bytes: 16 header + 8 ext)
        bb.putShort(RES_XML_END_ELEMENT_TYPE.toShort())
        bb.putShort(16)
        bb.putInt(24)
        bb.putInt(0)
        bb.putInt(-1)
        bb.putInt(-1)
        bb.putInt(usesPermissionNameIdx)
        return bb.array()
    }

    /**
     * Patches the fixed 256-byte UTF-16LE package name inside resources.arsc RES_TABLE_PACKAGE chunk.
     */
    fun patchResourcesArsc(rawArsc: ByteArray, newPackageName: String): ByteArray {
        val out = rawArsc.copyOf()
        val buf = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        if (out.size < 12) return out
        val headerSize = buf.getShort(2).toInt() and 0xFFFF
        var cursor = headerSize
        while (cursor + 268 <= out.size) {
            val type = buf.getShort(cursor).toInt() and 0xFFFF
            val chunkSize = buf.getInt(cursor + 4)
            if (chunkSize < 8 || cursor + chunkSize > out.size) break
            if (type == RES_TABLE_PACKAGE_TYPE) {
                val nameOffset = cursor + 12
                // Clear all 256 bytes (128 UTF-16LE code units)
                for (i in 0 until 256) out[nameOffset + i] = 0
                val utf16 = newPackageName.take(127).toByteArray(StandardCharsets.UTF_16LE)
                System.arraycopy(utf16, 0, out, nameOffset, minOf(utf16.size, 254))
                break
            }
            cursor += chunkSize
        }
        return out
    }

    /**
     * Generates a crisp rounded app icon PNG (uses customBitmap if provided, else styled monogram).
     */
    fun renderIconPngBytes(
        sizePx: Int,
        appName: String,
        themeColorArgb: Int,
        customBitmap: Bitmap? = null,
        rounded: Boolean = true
    ): ByteArray {
        val safeSize = sizePx.coerceIn(48, 512)
        val bmp = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val rect = RectF(0f, 0f, safeSize.toFloat(), safeSize.toFloat())
        val radius = if (rounded) safeSize * 0.22f else 0f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = themeColorArgb }

        if (customBitmap != null && !customBitmap.isRecycled) {
            val clipPath = android.graphics.Path().apply { addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW) }
            canvas.clipPath(clipPath)
            val srcRatio = customBitmap.width.toFloat() / customBitmap.height.coerceAtLeast(1).toFloat()
            val dst = if (srcRatio > 1f) {
                val drawW = safeSize * srcRatio
                val left = (safeSize - drawW) / 2f
                RectF(left, 0f, left + drawW, safeSize.toFloat())
            } else {
                val drawH = safeSize / srcRatio.coerceAtLeast(0.01f)
                val top = (safeSize - drawH) / 2f
                RectF(0f, top, safeSize.toFloat(), top + drawH)
            }
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(customBitmap, null, dst, imgPaint)
        } else {
            canvas.drawRoundRect(rect, radius, radius, bgPaint)
            val lum = 0.299 * Color.red(themeColorArgb) + 0.587 * Color.green(themeColorArgb) + 0.114 * Color.blue(themeColorArgb)
            val fg = if (lum > 180) Color.parseColor("#18142C") else Color.WHITE
            // Subtle inner gloss ring
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (lum > 180) Color.argb(24, 0, 0, 0) else Color.argb(38, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = safeSize * 0.03f
            }
            val inset = safeSize * 0.09f
            canvas.drawRoundRect(RectF(inset, inset, safeSize - inset, safeSize - inset), radius * 0.8f, radius * 0.8f, ringPaint)

            val letters = appName.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercaseChar().toString() }
                .ifBlank { "W" }

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = fg
                textSize = safeSize * (if (letters.length == 1) 0.48f else 0.36f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val baseline = safeSize / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(letters, safeSize / 2f, baseline, textPaint)
        }

        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun readUtf8PoolString(data: ByteArray, offset: Int): String {
        var pos = offset
        // Skip UTF-16 char length varint
        if ((data[pos].toInt() and 0x80) != 0) pos += 2 else pos += 1
        // Read UTF-8 byte length varint
        val bLen: Int
        if ((data[pos].toInt() and 0x80) != 0) {
            bLen = ((data[pos].toInt() and 0x7F) shl 8) or (data[pos + 1].toInt() and 0xFF)
            pos += 2
        } else {
            bLen = data[pos].toInt() and 0x7F
            pos += 1
        }
        return String(data, pos, bLen, StandardCharsets.UTF_8)
    }

    private fun readUtf16PoolString(data: ByteArray, offset: Int): String {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        var pos = offset
        val u16Len: Int
        val first = buf.getShort(pos).toInt() and 0xFFFF
        if ((first and 0x8000) != 0) {
            val second = buf.getShort(pos + 2).toInt() and 0xFFFF
            u16Len = ((first and 0x7FFF) shl 16) or second
            pos += 4
        } else {
            u16Len = first
            pos += 2
        }
        return String(data, pos, u16Len * 2, StandardCharsets.UTF_16LE)
    }

    private fun buildStringPoolChunk(
        strings: List<String>,
        isUtf8: Boolean,
        flags: Int,
        styleCount: Int,
        styleOffsets: ByteArray,
        stylesBytes: ByteArray
    ): ByteArray {
        val headerSize = 28
        val offsets = IntArray(strings.size)
        val stringsData = ByteArrayOutputStream()

        strings.forEachIndexed { idx, s ->
            offsets[idx] = stringsData.size()
            if (isUtf8) {
                val utf8 = s.toByteArray(StandardCharsets.UTF_8)
                writeUtf8Length(stringsData, s.length)
                writeUtf8Length(stringsData, utf8.size)
                stringsData.write(utf8)
                stringsData.write(0)
            } else {
                val utf16 = s.toByteArray(StandardCharsets.UTF_16LE)
                writeUtf16Length(stringsData, s.length)
                stringsData.write(utf16)
                stringsData.write(0)
                stringsData.write(0)
            }
        }

        // Pad string data to 4-byte boundary
        while (stringsData.size() % 4 != 0) stringsData.write(0)

        val strBytes = stringsData.toByteArray()
        val stringsStart = headerSize + strings.size * 4 + styleOffsets.size
        val stylesStart = if (styleCount > 0) stringsStart + strBytes.size else 0
        val totalSize = stringsStart + strBytes.size + stylesBytes.size
        val paddedTotal = (totalSize + 3) and 3.inv()

        val out = ByteArray(paddedTotal)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(RES_STRING_POOL_TYPE.toShort())
        bb.putShort(headerSize.toShort())
        bb.putInt(paddedTotal)
        bb.putInt(strings.size)
        bb.putInt(styleCount)
        bb.putInt(flags)
        bb.putInt(stringsStart)
        bb.putInt(stylesStart)

        offsets.forEach { bb.putInt(it) }
        if (styleOffsets.isNotEmpty()) bb.put(styleOffsets)
        bb.put(strBytes)
        if (stylesBytes.isNotEmpty()) bb.put(stylesBytes)
        return out
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x80) {
            out.write(((len shr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun writeUtf16Length(out: ByteArrayOutputStream, len: Int) {
        if (len >= 0x8000) {
            val hi = ((len shr 16) and 0x7FFF) or 0x8000
            val lo = len and 0xFFFF
            val bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
            bb.putShort(hi.toShort())
            bb.putShort(lo.toShort())
            out.write(bb.array())
        } else {
            out.write(len and 0xFF)
            out.write((len shr 8) and 0xFF)
        }
    }
}
