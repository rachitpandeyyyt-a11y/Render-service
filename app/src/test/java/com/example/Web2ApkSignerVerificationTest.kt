package com.example

import com.example.util.ApkBinaryPatcher
import com.example.util.ApkSignerV2
import com.example.util.WebAppConfig
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class Web2ApkSignerVerificationTest {
    @Test
    fun buildsValidAlignedSignedApk() {
        val shell = File("src/main/assets/web2apk_shell.apk")
        assertTrue("web2apk_shell.apk missing at ${shell.absolutePath}", shell.exists())

        val config = WebAppConfig(
            appName = "Daily News Pro",
            url = "https://wikipedia.org",
            packageName = "com.rojkit.dailynews",
            versionName = "2.1.0",
            versionCode = 7,
            themeColorHex = "#2563EB",
            orientation = "auto",
            showToolbar = true,
            splashEnabled = true,
            splashSubtitle = "Fast reader",
            splashDurationMs = 900,
            allowHttp = false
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

        entries["AndroidManifest.xml"] = ApkSignerV2.RawZipEntry(
            "AndroidManifest.xml",
            ApkBinaryPatcher.patchManifestAxml(entries.getValue("AndroidManifest.xml").bytes, config),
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

        val identity = ApkSignerV2.generateSigningIdentity(config.appName)
        val signedApk = ApkSignerV2.buildAlignedAndSignedApk(entries.values.toList(), identity)
        assertTrue("Signed APK should be non-trivial", signedApk.size > 10_000)

        val outFile = File("/tmp/rojkit_web2apk_verify.apk")
        outFile.writeBytes(signedApk)
        assertTrue(outFile.exists() && outFile.length() > 10_000)
    }

    @Test
    fun buildsValidDefaultPortraitFullscreenApk() {
        val shell = File("src/main/assets/web2apk_shell.apk")
        assertTrue(shell.exists())
        val config = WebAppConfig(
            appName = "My Web App",
            url = "https://example.com",
            packageName = "com.rojkit.mywebapp",
            versionName = "1.0.0",
            versionCode = 1,
            orientation = "portrait",
            fullscreen = true,
            showToolbar = false,
            showProgressBar = false,
            splashEnabled = true,
            splashSubtitle = "Powered by Web App",
            allowHttp = true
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
        entries["AndroidManifest.xml"] = ApkSignerV2.RawZipEntry(
            "AndroidManifest.xml",
            ApkBinaryPatcher.patchManifestAxml(entries.getValue("AndroidManifest.xml").bytes, config),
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
        val identity = ApkSignerV2.generateSigningIdentity(config.appName)
        val signedApk = ApkSignerV2.buildAlignedAndSignedApk(entries.values.toList(), identity)
        val outFile = File("/tmp/rojkit_web2apk_default_verify.apk")
        outFile.writeBytes(signedApk)
        assertTrue(outFile.exists() && outFile.length() > 10_000)
    }
}
