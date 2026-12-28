package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AiChatHelpers
import com.example.data.KeylessMultiProviderChatRepository
import com.example.data.TemplateMatchInfo
import com.example.util.ApkBinaryPatcher
import com.example.util.Web2ApkBuilder
import com.example.util.WebAppConfig
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Web2ApkSignerVerificationTest {

    @Test
    fun buildsValidEncryptedSignedApkWithAutoDetectedPermissionsAndAssets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val html = """
            <!DOCTYPE html>
            <html>
            <head><title>Camera & Voice Studio</title></head>
            <body>
              <video id="cam"></video>
              <script>
                navigator.mediaDevices.getUserMedia({ video: true });
                const sr = new (window.SpeechRecognition || window.webkitSpeechRecognition)();
                navigator.clipboard.writeText("ok");
              </script>
            </body>
            </html>
        """.trimIndent()

        val config = WebAppConfig(
            appName = "Smart Scanner Pro",
            url = "https://localhost/",
            packageName = "gr.builx.smartscanner",
            versionName = "1.2.0",
            versionCode = 3,
            themeColorHex = "#2563EB",
            orientation = "portrait",
            showToolbar = false,
            splashEnabled = true,
            splashSubtitle = "Built with Buildx",
            splashDurationMs = 800,
            allowHttp = true,
            permissions = emptyList()
        )

        val result = Web2ApkBuilder.buildApk(
            context = context,
            rawConfig = config,
            inlineHtmlContent = html,
            extraAssetFiles = mapOf(
                "index.html" to "<html><body>old</body></html>".toByteArray(StandardCharsets.UTF_8),
                "app.js" to "console.log('Buildx ready');".toByteArray(StandardCharsets.UTF_8)
            )
        )

        assertTrue("Built APK should exist and be non-trivial", result.file.exists() && result.sizeBytes > 10_000)

        val entries = LinkedHashMap<String, ByteArray>()
        result.file.inputStream().use { fis ->
            ZipInputStream(fis).use { zis ->
                var ze = zis.nextEntry
                while (ze != null) {
                    if (!ze.isDirectory) {
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        entries[ze.name] = baos.toByteArray()
                    }
                    zis.closeEntry()
                    ze = zis.nextEntry
                }
            }
        }

        val manifestBytes = entries["AndroidManifest.xml"]
        assertNotNull("AndroidManifest.xml missing", manifestBytes)
        val manifestStrings = ApkBinaryPatcher.extractManifestStrings(manifestBytes!!)
        assertTrue("Manifest should include package name", "gr.builx.smartscanner" in manifestStrings)
        assertTrue("Manifest should include app name", "Smart Scanner Pro" in manifestStrings)
        assertTrue("Manifest should auto-detect CAMERA permission", "android.permission.CAMERA" in manifestStrings)
        assertTrue("Manifest should auto-detect RECORD_AUDIO permission", "android.permission.RECORD_AUDIO" in manifestStrings)

        assertFalse("Plaintext index.html should NOT exist inside APK", "assets/web2apk/index.html" in entries)
        assertTrue("Encrypted index.html.bxe should exist", "assets/web2apk/index.html.bxe" in entries)
        assertTrue("Encrypted app.js.bxe should exist", "assets/web2apk/app.js.bxe" in entries)

        val decryptedHtml = Web2ApkBuilder.decryptVaultBytes(
            "gr.builx.smartscanner",
            entries.getValue("assets/web2apk/index.html.bxe")
        )?.toString(StandardCharsets.UTF_8)
        assertEquals("Decrypted index.html must match edited inlineHtml (not old bundle)", html, decryptedHtml)

        val decryptedJs = Web2ApkBuilder.decryptVaultBytes(
            "gr.builx.smartscanner",
            entries.getValue("assets/web2apk/app.js.bxe")
        )?.toString(StandardCharsets.UTF_8)
        assertEquals("console.log('Buildx ready');", decryptedJs)

        val verifyCopy = File("/tmp/buildx_web2apk_verify.apk")
        result.file.copyTo(verifyCopy, overwrite = true)
        assertTrue(verifyCopy.exists() && verifyCopy.length() > 10_000)
    }

    @Test
    fun loadsAll138BundledTemplatesAndExtractsCameraAndSpeechBundles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = KeylessMultiProviderChatRepository(context)
        val templates = repo.loadBundledTemplates()
        assertEquals("Expected all 138 bundled templates", 138, templates.size)

        val camBundle = repo.fetchTemplateBundle("seed-camera", "My Camera", "gr.builx.mycam").getOrNull()
        assertNotNull("Camera template bundle must resolve offline", camBundle)
        assertTrue("Camera template must include CAMERA perm", "android.permission.CAMERA" in camBundle!!.permissions)
        assertTrue("Camera bundle must have non-empty HTML", !camBundle.indexHtmlText().isNullOrBlank())

        val sttBundle = repo.fetchTemplateBundle("seed-speech-to-text", "Voice Notes", "gr.builx.voicenotes").getOrNull()
        assertNotNull("Speech-to-text template bundle must resolve offline", sttBundle)
        assertTrue("Speech template must include RECORD_AUDIO perm", "android.permission.RECORD_AUDIO" in sttBundle!!.permissions)
        assertTrue("Speech bundle must have non-empty HTML", !sttBundle.indexHtmlText().isNullOrBlank())
    }

    @Test
    fun parsesBuildxAppSpecFromAiReplyAndAutoDetectsHtmlPermissions() {
        val reply = """
            I checked your templates and matched **Calculator Studio**! Here is your app package config:
            ```buildx_app
            {
              "appName": "Pocket Calc",
              "packageName": "gr.builx.pocketcalc",
              "versionName": "1.0.0",
              "themeColor": "#0EA5E9",
              "permissions": ["VIBRATE"],
              "matchedTemplateId": "tpl_calc_01"
            }
            ```
            ```html
            <!DOCTYPE html><html><body><script>navigator.geolocation.getCurrentPosition(()=>{});</script></body></html>
            ```
        """.trimIndent()

        val match = TemplateMatchInfo(
            matched = true,
            score = 88,
            templateId = "tpl_calc_01",
            templateName = "Calculator Studio",
            permissions = listOf("android.permission.CAMERA")
        )

        val spec = AiChatHelpers.parseBuildxAppSpec(replyText = reply, templateMatch = match)
        assertNotNull(spec)
        assertEquals("Pocket Calc", spec!!.appName)
        assertEquals("gr.builx.pocketcalc", spec.packageName)
        assertEquals("tpl_calc_01", spec.matchedTemplateId)
        assertTrue("android.permission.VIBRATE" in spec.permissions)
        assertTrue("android.permission.CAMERA" in spec.permissions)
        assertTrue("android.permission.ACCESS_FINE_LOCATION" in spec.permissions)
    }

    @Test
    fun parsesMultiFileModulesAndPreparesPreviewWithoutTapHighlightCss() {
        val reply = """
            Your modular app **Habit Pulse** is ready!
            ```buildx_app
            {
              "appName": "Habit Pulse",
              "packageName": "gr.builx.habitpulse",
              "versionName": "1.1.0",
              "themeColor": "#7C3AED",
              "orientation": "portrait",
              "fullscreen": false,
              "splashEnabled": true,
              "splashSubtitle": "Powered by Buildx"
            }
            ```
            ```html index.html
            <!DOCTYPE html>
            <html><head><title>Habit Pulse</title></head><body><main id="app">Hi</main></body></html>
            ```
            ```css style.css
            body { margin: 0; font-family: system-ui, sans-serif; }
            ```
            ```js app.js
            document.getElementById('app').textContent = 'Ready';
            ```
        """.trimIndent()

        val spec = AiChatHelpers.parseBuildxAppSpec(replyText = reply)
        assertNotNull("Multi-file spec should parse", spec)
        assertEquals("Habit Pulse", spec!!.appName)
        assertEquals("portrait", spec.orientation)
        assertTrue("extraFiles should include style.css", spec.extraFiles.containsKey("style.css"))
        assertTrue("extraFiles should include app.js", spec.extraFiles.containsKey("app.js"))

        val prepared = AiChatHelpers.prepareHtmlForPreview(
            rawHtml = spec.inlineHtml.orEmpty(),
            extraAssets = spec.toExtraAssetsMap()
        )
        assertTrue("Prepared preview should link style.css", prepared.contains("https://app.buildx.local/style.css"))
        assertTrue("Prepared preview should link app.js", prepared.contains("https://app.buildx.local/app.js"))
        assertFalse(
            "Must never include webkit tap highlight color",
            prepared.contains("webkit-tap-highlight-color", ignoreCase = true)
        )
    }
}
