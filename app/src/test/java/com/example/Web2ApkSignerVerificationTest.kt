package com.example

import com.example.data.AiChatHelpers
import com.example.data.TemplateMatchInfo
import com.example.util.ApkBinaryPatcher
import com.example.util.ApkSignerV2
import com.example.util.WebAppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

class Web2ApkSignerVerificationTest {

    @Test
    fun buildsValidAlignedSignedApkWithDynamicPermissionsAndAssets() {
        val shell = File("src/main/assets/web2apk_shell.apk")
        assertTrue("web2apk_shell.apk missing at ${shell.absolutePath}", shell.exists())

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
            permissions = listOf("CAMERA", "android.permission.record_audio", "CAMERA")
        )

        val entries = LinkedHashMap<String, ApkSignerV2.RawZipEntry>()
        shell.inputStream().use { fis ->
            ZipInputStream(fis).use { zis ->
                var ze = zis.nextEntry
                while (ze != null) {
                    if (!ze.isDirectory && !ze.name.startsWith("META-INF/", ignoreCase = true)) {
                        val baos = ByteArrayOutputStream()
                        zis.copyTo(baos)
                        val keepStored = ze.name == "resources.arsc" ||
                            ze.name == "classes.dex" ||
                            ze.name.endsWith(".png", ignoreCase = true)
                        entries[ze.name] = ApkSignerV2.RawZipEntry(ze.name, baos.toByteArray(), keepStored)
                    }
                    zis.closeEntry()
                    ze = zis.nextEntry
                }
            }
        }

        val patchedManifest = ApkBinaryPatcher.patchManifestAxml(
            entries.getValue("AndroidManifest.xml").bytes,
            config
        )
        entries["AndroidManifest.xml"] = ApkSignerV2.RawZipEntry(
            "AndroidManifest.xml",
            patchedManifest,
            stored = false
        )
        entries["resources.arsc"] = ApkSignerV2.RawZipEntry(
            "resources.arsc",
            ApkBinaryPatcher.patchResourcesArsc(entries.getValue("resources.arsc").bytes, config.packageName),
            stored = true
        )
        entries["assets/web_app_config.json"] = ApkSignerV2.RawZipEntry(
            "assets/web_app_config.json",
            config.toJsonBytes(),
            stored = false
        )
        entries["assets/web2apk/index.html"] = ApkSignerV2.RawZipEntry(
            "assets/web2apk/index.html",
            "<!DOCTYPE html><html><head><title>Smart Scanner Pro</title></head><body><h1>Scanner</h1></body></html>"
                .toByteArray(StandardCharsets.UTF_8),
            stored = false
        )
        entries["assets/web2apk/app.js"] = ApkSignerV2.RawZipEntry(
            "assets/web2apk/app.js",
            "console.log('Buildx ready');".toByteArray(StandardCharsets.UTF_8),
            stored = false
        )

        val manifestStrings = ApkBinaryPatcher.extractManifestStrings(patchedManifest)
        assertTrue("Manifest should include package name", "gr.builx.smartscanner" in manifestStrings)
        assertTrue("Manifest should include app name", "Smart Scanner Pro" in manifestStrings)
        assertTrue("Manifest should inject CAMERA permission", "android.permission.CAMERA" in manifestStrings)
        assertTrue("Manifest should inject RECORD_AUDIO permission", "android.permission.RECORD_AUDIO" in manifestStrings)

        val identity = ApkSignerV2.generateSigningIdentity(config.appName)
        val signedApk = ApkSignerV2.buildAlignedAndSignedApk(entries.values.toList(), identity)
        assertTrue("Signed APK should be non-trivial", signedApk.size > 10_000)

        val entryNames = HashSet<String>()
        ZipInputStream(ByteArrayInputStream(signedApk)).use { zis ->
            var ze = zis.nextEntry
            while (ze != null) {
                entryNames.add(ze.name)
                zis.closeEntry()
                ze = zis.nextEntry
            }
        }
        assertTrue("Built APK should embed index.html", "assets/web2apk/index.html" in entryNames)
        assertTrue("Built APK should embed template app.js", "assets/web2apk/app.js" in entryNames)

        val outFile = File("/tmp/buildx_web2apk_verify.apk")
        outFile.writeBytes(signedApk)
        assertTrue(outFile.exists() && outFile.length() > 10_000)
    }

    @Test
    fun parsesBuildxAppSpecFromAiReplyAndTemplateMatch() {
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
    }
}
