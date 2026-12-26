package com.example

import android.graphics.Bitmap
import com.example.model.ToolCatalog
import com.example.model.ToolCategoryId
import com.example.util.DevToolsEngine
import com.example.util.EncryptedVaultManager
import com.example.util.InstaGridLayout
import com.example.util.PassportAndGridHelper
import com.example.util.PassportPreset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PowerToolsSuiteTest {

    @Test
    fun jsonFormatterBeautifyMinifyAndRejectTrailingGarbage() {
        val raw = """{"a":1,"b":[true,false]}"""
        val pretty = DevToolsEngine.formatJson(raw, indentSpaces = 2)
        assertTrue(pretty.ok)
        assertTrue(pretty.output.contains("\n"))
        assertEquals("JSON", pretty.detectedType)

        val mini = DevToolsEngine.minifyJson(pretty.output)
        assertTrue(mini.ok)
        assertEquals(raw, mini.output)

        val bad = DevToolsEngine.formatJson("""{"a":1} trailing""")
        assertFalse(bad.ok)
        assertTrue(!bad.errorMessage.isNullOrBlank())
    }

    @Test
    fun xmlFormatterBeautifyMinifyAndRejectBrokenTags() {
        val raw = "<root><item id=\"1\">Hello</item></root>"
        val pretty = DevToolsEngine.formatXml(raw, indentSpaces = 2)
        assertTrue(pretty.ok)
        assertTrue(pretty.output.contains("<item id=\"1\">Hello</item>"))

        val mini = DevToolsEngine.minifyXml(pretty.output)
        assertTrue(mini.ok)
        assertFalse(mini.output.contains("\n"))

        val bad = DevToolsEngine.formatXml("<root><item></root>")
        assertFalse(bad.ok)
    }

    @Test
    fun encryptedVaultRoundtripAndWrongPinRejected() {
        val tempDir = Files.createTempDirectory("rojkit_vault_test").toFile()
        try {
            val salt = "testSalt123"
            val correctKey = EncryptedVaultManager.deriveAesKey("4829", salt)
            val wrongKey = EncryptedVaultManager.deriveAesKey("9999", salt)

            val payload = "SecretPassportData-XYZ-123".toByteArray(Charsets.UTF_8)
            val entry = EncryptedVaultManager.addPlainBytesSync(
                vaultDir = tempDir,
                key = correctKey,
                displayName = "id_scan.png",
                mimeType = "image/png",
                plainBytes = payload
            )

            val loaded = EncryptedVaultManager.loadEntriesSync(tempDir, correctKey)
            assertEquals(1, loaded.size)
            assertEquals("id_scan.png", loaded.first().displayName)

            val decrypted = EncryptedVaultManager.readPlainBytesSync(tempDir, correctKey, entry.id)
            assertArrayEquals(payload, decrypted)

            val wrongAttempt = runCatching {
                EncryptedVaultManager.readPlainBytesSync(tempDir, wrongKey, entry.id)
            }
            assertTrue("Decrypting with wrong PIN must fail GCM auth", wrongAttempt.isFailure)

            val afterDelete = EncryptedVaultManager.deleteEntrySync(tempDir, correctKey, entry.id)
            assertTrue(afterDelete.isEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun passportSheetAndInstaGridRenderExactDimensions() {
        val source = Bitmap.createBitmap(1200, 1200, Bitmap.Config.ARGB_8888)
        val single = PassportAndGridHelper.renderSinglePassportPhoto(source, PassportPreset.INDIA_STD)
        assertEquals(PassportPreset.INDIA_STD.widthPx, single.width)
        assertEquals(PassportPreset.INDIA_STD.heightPx, single.height)

        val sheet = PassportAndGridHelper.renderPassportA4Sheet(single, PassportPreset.INDIA_STD, copies = 6)
        assertEquals(1240, sheet.width)
        assertEquals(1754, sheet.height)

        val grid = PassportAndGridHelper.splitIntoInstaGrid(source, InstaGridLayout.GRID_3X3, reverseOrderForIg = true)
        assertEquals(9, grid.size)
        assertEquals(9, grid.first().postOrderNumber)
        assertEquals(1, grid.last().postOrderNumber)
        assertEquals(grid.first().bitmap.width, grid.first().bitmap.height)
    }

    @Test
    fun allSixNewToolsAreRegisteredInCatalogAndGridIsDivisibleByThree() {
        assertEquals(0, ToolCategoryId.entries.size % 3)
        val ids = ToolCatalog.allSubTools.map { it.id }.toSet()
        assertTrue("dev_api_tester" in ids)
        assertTrue("dev_json_xml" in ids)
        assertTrue("media_video_compress" in ids)
        assertTrue("media_apk_extractor" in ids)
        assertTrue("sec_file_vault" in ids)
        assertTrue("photo_passport" in ids)
        assertTrue("photo_insta_grid" in ids)
    }
}
