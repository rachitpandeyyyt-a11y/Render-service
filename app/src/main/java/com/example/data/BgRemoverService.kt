package com.example.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class BgBackdropOption(
    val id: String,
    val label: String,
    val previewColorHex: Long,
    val secondaryColorHex: Long? = null
) {
    TRANSPARENT("transparent", "Transparent", 0x00000000),
    WHITE("white", "White", 0xFFFFFFFF),
    BLACK("black", "Studio Black", 0xFF121218),
    LAVENDER("lavender", "Soft Lavender", 0xFFECE7FF),
    STUDIO_BLUE("studio_blue", "Studio Blue", 0xFFDCEBFF, 0xFFF3F8FF),
    SUNSET("sunset", "Sunset", 0xFFFF9A8B, 0xFFFF6A88)
}

/**
 * Pure on-device background remover powered by Google ML Kit Subject Segmentation.
 * Zero login, zero server upload, unlimited free cutouts.
 */
class BgRemoverService {

    suspend fun removeBackgroundOnDevice(source: Bitmap): Result<Bitmap> = withContext(Dispatchers.Default) {
        val scaled = scaleBitmapDown(source, maxDim = 1280)
            ?: return@withContext Result.failure(IllegalStateException("Could not resize image."))
        val safeBitmap = if (scaled.config == Bitmap.Config.ARGB_8888 && !scaled.isMutable) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, false) ?: scaled
        }

        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundBitmap()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)
        try {
            val input = InputImage.fromBitmap(safeBitmap, 0)
            val result = segmenter.process(input).await()
            val fg = result.foregroundBitmap
                ?: return@withContext Result.failure(
                    IllegalStateException("No clear subject detected. Try a photo with better lighting or contrast.")
                )
            val output = fg.copy(Bitmap.Config.ARGB_8888, false) ?: fg
            Result.success(output)
        } catch (e: Exception) {
            val raw = e.message.orEmpty()
            val friendly = when {
                raw.contains("download", ignoreCase = true) ||
                    raw.contains("unavailable", ignoreCase = true) ||
                    raw.contains("optional module", ignoreCase = true) ||
                    raw.contains("waiting", ignoreCase = true) ->
                    "On-device AI cutout model is downloading via Google Play Services. Stay connected for a few seconds and try again."
                else -> "On-device AI cutout failed: ${raw.ifBlank { "Please try another image." }}"
            }
            Result.failure(IllegalStateException(friendly, e))
        } finally {
            runCatching { segmenter.close() }
        }
    }

    suspend fun compositeBackground(cutout: Bitmap, backdrop: BgBackdropOption): Bitmap? =
        withContext(Dispatchers.Default) {
            if (backdrop == BgBackdropOption.TRANSPARENT) return@withContext cutout
            try {
                val w = cutout.width.coerceAtLeast(1)
                val h = cutout.height.coerceAtLeast(1)
                val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val secondary = backdrop.secondaryColorHex
                if (secondary != null) {
                    paint.shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        backdrop.previewColorHex.toInt(),
                        secondary.toInt(),
                        Shader.TileMode.CLAMP
                    )
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
                } else {
                    canvas.drawColor(backdrop.previewColorHex.toInt())
                }
                canvas.drawBitmap(cutout, 0f, 0f, null)
                out
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: Exception) {
                null
            }
        }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        displayName: String = "RojKit_Cutout_${System.currentTimeMillis()}"
    ): Result<Uri> = savePngToGallery(context, bitmap, displayName)

    private fun scaleBitmapDown(source: Bitmap, maxDim: Int): Bitmap? {
        if (source.width <= 0 || source.height <= 0) return null
        val largest = maxOf(source.width, source.height)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return try {
            Bitmap.createScaledBitmap(source, w, h, true)
        } catch (_: OutOfMemoryError) {
            null
        }
    }

    companion object {
        suspend fun savePngToGallery(
            context: Context,
            bitmap: Bitmap,
            displayName: String
        ): Result<Uri> = withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/RojKit")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create gallery entry."))
                resolver.openOutputStream(uri)?.use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IllegalStateException("PNG compression failed.")
                    }
                } ?: return@withContext Result.failure(IllegalStateException("Could not open gallery output stream."))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(uri, done, null, null)
                }
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
