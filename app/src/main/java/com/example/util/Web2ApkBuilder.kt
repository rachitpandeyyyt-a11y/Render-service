package com.example.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.ui.components.FileShareHelper
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

data class Web2ApkResult(
    val file: File,
    val appName: String,
    val packageName: String,
    val versionName: String,
    val sizeBytes: Long
)

object Web2ApkBuilder {
    private const val SHELL_ASSET_NAME = "web2apk_shell.apk"
    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    private val MIPMAP_SPECS = listOf(
        "res/mipmap-mdpi-v4/ic_launcher.png" to 48,
        "res/mipmap-hdpi-v4/ic_launcher.png" to 72,
        "res/mipmap-xhdpi-v4/ic_launcher.png" to 96,
        "res/mipmap-xxhdpi-v4/ic_launcher.png" to 144,
        "res/mipmap-xxxhdpi-v4/ic_launcher.png" to 192
    )

    fun buildApk(
        context: Context,
        rawConfig: WebAppConfig,
        customIcon: Bitmap? = null,
        inlineHtmlContent: String? = null,
        extraAssetFiles: Map<String, ByteArray> = emptyMap(),
        onProgress: (percent: Int, stepLabel: String) -> Unit = { _, _ -> }
    ): Web2ApkResult {
        val cleanName = rawConfig.appName.trim().ifBlank { "Buildx App" }.take(30)
        val cleanPackage = ApkBinaryPatcher.sanitizePackageName(rawConfig.packageName, cleanName)
        val cleanVersion = rawConfig.versionName.trim().ifBlank { "1.0.0" }.take(20)
        val cleanPerms = ApkBinaryPatcher.normalizePermissions(rawConfig.permissions)
        val config = rawConfig.copy(
            appName = cleanName,
            url = rawConfig.normalizedUrl(),
            packageName = cleanPackage,
            versionName = cleanVersion,
            versionCode = rawConfig.versionCode.coerceAtLeast(1),
            permissions = cleanPerms
        )

        onProgress(10, "Loading Buildx app package shell...")
        val entryMap = LinkedHashMap<String, ApkSignerV2.RawZipEntry>()
        context.assets.open(SHELL_ASSET_NAME).use { input ->
            ZipInputStream(input).use { zis ->
                var ze: ZipEntry? = zis.nextEntry
                while (ze != null) {
                    if (!ze.isDirectory && !ze.name.startsWith("META-INF/", ignoreCase = true)) {
                        val bytes = readAllBytes(zis)
                        val keepStored = ze.name == "resources.arsc" ||
                            ze.name == "classes.dex" ||
                            ze.name.endsWith(".png", ignoreCase = true)
                        entryMap[ze.name] = ApkSignerV2.RawZipEntry(
                            name = ze.name,
                            bytes = bytes,
                            stored = keepStored
                        )
                    }
                    zis.closeEntry()
                    ze = zis.nextEntry
                }
            }
        }

        onProgress(28, "Applying app name, package ID & permissions...")
        val origManifest = entryMap["AndroidManifest.xml"]?.bytes
            ?: error("App manifest template is missing.")
        entryMap["AndroidManifest.xml"] = ApkSignerV2.RawZipEntry(
            name = "AndroidManifest.xml",
            bytes = ApkBinaryPatcher.patchManifestAxml(origManifest, config),
            stored = false
        )

        val origArsc = entryMap["resources.arsc"]?.bytes
            ?: error("App resources template is missing.")
        entryMap["resources.arsc"] = ApkSignerV2.RawZipEntry(
            name = "resources.arsc",
            bytes = ApkBinaryPatcher.patchResourcesArsc(origArsc, config.packageName),
            stored = true
        )

        onProgress(45, "Embedding HTML bundle & app config...")
        entryMap["assets/web_app_config.json"] = ApkSignerV2.RawZipEntry(
            name = "assets/web_app_config.json",
            bytes = config.toJsonBytes(),
            stored = false
        )

        var hasIndexHtml = false
        for ((rawPath, fileBytes) in extraAssetFiles) {
            val cleanRel = sanitizeRelativeAssetPath(rawPath) ?: continue
            if (cleanRel.equals("index.html", ignoreCase = true)) {
                hasIndexHtml = true
            }
            val assetEntryName = "assets/web2apk/$cleanRel"
            val keepUncompressed = cleanRel.endsWith(".png", ignoreCase = true) ||
                cleanRel.endsWith(".jpg", ignoreCase = true) ||
                cleanRel.endsWith(".jpeg", ignoreCase = true) ||
                cleanRel.endsWith(".webp", ignoreCase = true) ||
                cleanRel.endsWith(".mp3", ignoreCase = true) ||
                cleanRel.endsWith(".wav", ignoreCase = true)
            entryMap[assetEntryName] = ApkSignerV2.RawZipEntry(
                name = assetEntryName,
                bytes = fileBytes,
                stored = keepUncompressed
            )
        }

        val trimmedHtml = inlineHtmlContent?.trim()
        if (!trimmedHtml.isNullOrEmpty() && !hasIndexHtml) {
            entryMap["assets/web2apk/index.html"] = ApkSignerV2.RawZipEntry(
                name = "assets/web2apk/index.html",
                bytes = trimmedHtml.toByteArray(Charsets.UTF_8),
                stored = false
            )
        }

        onProgress(64, "Rendering launcher icons...")
        val themeArgb = parseColorSafe(config.themeColorHex)
        for ((path, px) in MIPMAP_SPECS) {
            val pngBytes = ApkBinaryPatcher.renderIconPngBytes(
                sizePx = px,
                appName = config.appName,
                themeColorArgb = themeArgb,
                customBitmap = customIcon,
                rounded = true
            )
            entryMap[path] = ApkSignerV2.RawZipEntry(name = path, bytes = pngBytes, stored = true)
        }

        val splashPng = ApkBinaryPatcher.renderIconPngBytes(
            sizePx = 192,
            appName = config.appName,
            themeColorArgb = themeArgb,
            customBitmap = customIcon,
            rounded = true
        )
        entryMap["res/drawable/splash_icon.png"] = ApkSignerV2.RawZipEntry(
            name = "res/drawable/splash_icon.png",
            bytes = splashPng,
            stored = true
        )
        entryMap["assets/splash_icon.png"] = ApkSignerV2.RawZipEntry(
            name = "assets/splash_icon.png",
            bytes = splashPng,
            stored = true
        )

        onProgress(78, "Preparing app signing certificate...")
        val identity = loadOrCreateIdentity(context, config.packageName, config.appName)

        onProgress(90, "Aligning & signing APK package...")
        val signedApkBytes = ApkSignerV2.buildAlignedAndSignedApk(
            entries = entryMap.values.toList(),
            identity = identity
        )

        val slug = config.appName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "buildx-app" }
        val fileName = "${slug}-v${config.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")}.apk"
        val outFile = File(FileShareHelper.getExportsDir(context), fileName)
        FileOutputStream(outFile).use { fos ->
            fos.write(signedApkBytes)
            fos.flush()
        }

        onProgress(100, "APK ready!")
        return Web2ApkResult(
            file = outFile,
            appName = config.appName,
            packageName = config.packageName,
            versionName = config.versionName,
            sizeBytes = outFile.length()
        )
    }

    private fun sanitizeRelativeAssetPath(raw: String): String? {
        val norm = raw.replace('\\', '/').trim().trimStart('/')
        if (norm.isBlank()) return null
        val parts = norm.split('/').filter { it.isNotBlank() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }

    fun saveApkToDownloads(context: Context, apkFile: File, displayName: String = apkFile.name): Result<String> {
        return runCatching {
            val safeName = displayName.trim().ifBlank { apkFile.name }.let {
                if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, APK_MIME_TYPE)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Buildx")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create file in Downloads.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(apkFile).use { it.copyTo(out) }
                    } ?: error("Could not open Downloads output stream.")
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    throw e
                }
                "Downloads/Buildx/$safeName"
            } else {
                error("Use Save As or Share APK on this Android version.")
            }
        }
    }

    fun parseColorSafe(hex: String): Int {
        return try {
            val clean = if (hex.startsWith("#")) hex else "#$hex"
            Color.parseColor(clean)
        } catch (_: Exception) {
            Color.parseColor("#6D5DF6")
        }
    }

    private fun loadOrCreateIdentity(
        context: Context,
        packageName: String,
        commonName: String
    ): ApkSignerV2.SigningIdentity {
        val dir = File(context.filesDir, "web2apk_keys").apply { if (!exists()) mkdirs() }
        val keyId = MessageDigest.getInstance("SHA-256")
            .digest(packageName.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { String.format(Locale.US, "%02x", it) }
        val pkFile = File(dir, "$keyId.pk8")
        val certFile = File(dir, "$keyId.der")
        if (pkFile.exists() && certFile.exists()) {
            runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val privateKey = kf.generatePrivate(PKCS8EncodedKeySpec(pkFile.readBytes()))
                val certDer = certFile.readBytes()
                if (certDer.isNotEmpty()) {
                    return ApkSignerV2.SigningIdentity(privateKey, certDer)
                }
            }
        }
        val created = ApkSignerV2.generateSigningIdentity(commonName)
        runCatching {
            val pkEncoded = created.privateKey.encoded
            if (pkEncoded != null && pkEncoded.isNotEmpty()) {
                pkFile.writeBytes(pkEncoded)
                certFile.writeBytes(created.certDer)
            }
        }
        return created
    }

    private fun readAllBytes(zis: ZipInputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = zis.read(buf)
            if (n <= 0) break
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }
}
