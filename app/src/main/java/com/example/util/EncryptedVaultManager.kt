package com.example.util

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import com.example.ui.components.FileShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Immutable
data class VaultFileEntry(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val addedAtMs: Long
) {
    val isImage: Boolean get() = mimeType.startsWith("image/", ignoreCase = true)
}

object EncryptedVaultManager {
    private const val MAGIC = "RJV1"
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private const val PBKDF2_ITERATIONS = 15_000
    private const val MAX_FILE_BYTES = 35L * 1024L * 1024L
    private const val INDEX_FILE = "vault_index.rvault"

    fun getVaultDir(context: Context): File {
        val dir = File(context.filesDir, "private_vault")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun deriveAesKey(pin: String, saltBase64OrText: String): SecretKey {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(
            pin.toCharArray(),
            ("RojKitVault:$saltBase64OrText").toByteArray(Charsets.UTF_8),
            PBKDF2_ITERATIONS,
            256
        )
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }

    fun encryptBytes(plain: ByteArray, key: SecretKey): ByteArray {
        val iv = ByteArray(IV_LEN)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plain)
        val out = ByteArrayOutputStream(MAGIC.length + IV_LEN + cipherBytes.size)
        out.write(MAGIC.toByteArray(Charsets.US_ASCII))
        out.write(iv)
        out.write(cipherBytes)
        return out.toByteArray()
    }

    fun decryptBytes(sealed: ByteArray, key: SecretKey): ByteArray {
        val magicBytes = MAGIC.toByteArray(Charsets.US_ASCII)
        if (sealed.size <= magicBytes.size + IV_LEN) {
            throw IllegalStateException("Corrupted encrypted vault entry.")
        }
        for (i in magicBytes.indices) {
            if (sealed[i] != magicBytes[i]) throw IllegalStateException("Invalid vault format header.")
        }
        val iv = sealed.copyOfRange(magicBytes.size, magicBytes.size + IV_LEN)
        val payload = sealed.copyOfRange(magicBytes.size + IV_LEN, sealed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(payload)
    }

    fun loadEntriesSync(vaultDir: File, key: SecretKey): List<VaultFileEntry> {
        val indexFile = File(vaultDir, INDEX_FILE)
        if (!indexFile.exists()) return emptyList()
        val raw = decryptBytes(indexFile.readBytes(), key)
        val arr = JSONArray(String(raw, Charsets.UTF_8))
        val list = ArrayList<VaultFileEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list.add(
                VaultFileEntry(
                    id = obj.optString("id"),
                    displayName = obj.optString("name", "file"),
                    mimeType = obj.optString("mime", "application/octet-stream"),
                    sizeBytes = obj.optLong("size", 0L),
                    addedAtMs = obj.optLong("added", 0L)
                )
            )
        }
        return list.sortedByDescending { it.addedAtMs }
    }

    private fun saveEntriesSync(vaultDir: File, key: SecretKey, entries: List<VaultFileEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("name", e.displayName)
                    put("mime", e.mimeType)
                    put("size", e.sizeBytes)
                    put("added", e.addedAtMs)
                }
            )
        }
        val sealed = encryptBytes(arr.toString().toByteArray(Charsets.UTF_8), key)
        File(vaultDir, INDEX_FILE).writeBytes(sealed)
    }

    fun addPlainBytesSync(
        vaultDir: File,
        key: SecretKey,
        displayName: String,
        mimeType: String,
        plainBytes: ByteArray
    ): VaultFileEntry {
        val id = UUID.randomUUID().toString()
        val blobFile = File(vaultDir, "item_$id.rvault")
        blobFile.writeBytes(encryptBytes(plainBytes, key))
        val entry = VaultFileEntry(
            id = id,
            displayName = displayName.ifBlank { "vault_file" },
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = plainBytes.size.toLong(),
            addedAtMs = System.currentTimeMillis()
        )
        val current = runCatching { loadEntriesSync(vaultDir, key) }.getOrDefault(emptyList())
        saveEntriesSync(vaultDir, key, listOf(entry) + current)
        return entry
    }

    fun readPlainBytesSync(vaultDir: File, key: SecretKey, id: String): ByteArray {
        val blobFile = File(vaultDir, "item_$id.rvault")
        if (!blobFile.exists()) throw IllegalStateException("Encrypted file missing from vault.")
        return decryptBytes(blobFile.readBytes(), key)
    }

    fun deleteEntrySync(vaultDir: File, key: SecretKey, id: String): List<VaultFileEntry> {
        File(vaultDir, "item_$id.rvault").delete()
        val updated = runCatching { loadEntriesSync(vaultDir, key) }.getOrDefault(emptyList())
            .filterNot { it.id == id }
        saveEntriesSync(vaultDir, key, updated)
        return updated
    }

    suspend fun importFromUri(context: Context, key: SecretKey, uri: Uri): Result<VaultFileEntry> =
        withContext(Dispatchers.IO) {
            try {
                var name = "file_${System.currentTimeMillis()}"
                var declaredSize = -1L
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                            if (nIdx >= 0) name = c.getString(nIdx) ?: name
                            if (sIdx >= 0 && !c.isNull(sIdx)) declaredSize = c.getLong(sIdx)
                        }
                    }
                }
                if (declaredSize > MAX_FILE_BYTES) {
                    return@withContext Result.failure(
                        IllegalStateException("File exceeds 35 MB encrypted locker limit.")
                    )
                }
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_FILE_BYTES) {
                            throw IllegalStateException("File exceeds 35 MB encrypted locker limit.")
                        }
                        baos.write(buf, 0, read)
                    }
                    baos.toByteArray()
                } ?: return@withContext Result.failure(IllegalStateException("Could not read selected file."))

                val entry = addPlainBytesSync(getVaultDir(context), key, name, mime, bytes)
                Result.success(entry)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportEntryToDownloads(
        context: Context,
        key: SecretKey,
        entry: VaultFileEntry
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val plain = readPlainBytesSync(getVaultDir(context), key, entry.id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, entry.displayName)
                    put(MediaStore.Downloads.MIME_TYPE, entry.mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/RojKit")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create Downloads entry."))
                resolver.openOutputStream(uri)?.use { it.write(plain) }
                    ?: return@withContext Result.failure(IllegalStateException("Could not write file."))
                val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                Result.success("Downloads/RojKit/${entry.displayName}")
            } else {
                val out = File(FileShareHelper.getExportsDir(context), entry.displayName)
                out.writeBytes(plain)
                Result.success(out.absolutePath)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportEntryToTempShareFile(
        context: Context,
        key: SecretKey,
        entry: VaultFileEntry
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val plain = readPlainBytesSync(getVaultDir(context), key, entry.id)
            val safeName = entry.displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "vault_file" }
            val out = File(FileShareHelper.getExportsDir(context), safeName)
            out.writeBytes(plain)
            Result.success(out)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
