package com.example.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.Effects
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.ui.components.FileShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class VideoCompressionPreset(
    val label: String,
    val shortSidePx: Int,
    val bitrateBps: Int,
    val subtitle: String
) {
    HD_1080("1080p HD", 1080, 3_200_000, "High detail • ~3.2 Mbps"),
    HD_720("720p Balanced", 720, 1_650_000, "Best quality/size ratio"),
    SD_480("480p Compact", 480, 900_000, "Fast WhatsApp & Telegram"),
    MINI_360("360p Ultra", 360, 480_000, "Maximum space savings")
}

data class VideoSourceMetadata(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int
)

data class VideoCompressionResult(
    val outputFile: File,
    val outputBytes: Long,
    val savedPercent: Int
)

interface VideoCompressHandle {
    fun cancel()
}

object VideoCompressorHelper {

    suspend fun readVideoMetadata(context: Context, uri: Uri): VideoSourceMetadata =
        withContext(Dispatchers.IO) {
            var name = "video.mp4"
            var sizeBytes = 0L
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0) name = c.getString(nameIdx) ?: name
                        if (sizeIdx >= 0 && !c.isNull(sizeIdx)) sizeBytes = c.getLong(sizeIdx)
                    }
                }
            }
            if (sizeBytes <= 0L) {
                runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0) sizeBytes = afd.length
                    }
                }
            }

            var durationMs = 0L
            var width = 0
            var height = 0
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val rawW = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rawH = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                if (rot == 90 || rot == 270) {
                    width = rawH
                    height = rawW
                } else {
                    width = rawW
                    height = rawH
                }
            } catch (_: Exception) {
            } finally {
                runCatching { mmr.release() }
            }

            VideoSourceMetadata(
                uri = uri,
                displayName = name,
                sizeBytes = sizeBytes,
                durationMs = durationMs,
                width = width,
                height = height
            )
        }

    @OptIn(UnstableApi::class)
    fun startCompression(
        context: Context,
        source: VideoSourceMetadata,
        preset: VideoCompressionPreset,
        muteAudio: Boolean,
        onProgress: (Int) -> Unit,
        onSuccess: (VideoCompressionResult) -> Unit,
        onFailure: (String) -> Unit
    ): VideoCompressHandle {
        val mainHandler = Handler(Looper.getMainLooper())
        val outFile = File(
            FileShareHelper.getExportsDir(context),
            "compressed_${preset.shortSidePx}p_${System.currentTimeMillis()}.mp4"
        )
        if (outFile.exists()) outFile.delete()

        var cancelled = false
        var transformer: Transformer? = null
        var progressRunnable: Runnable? = null

        val handle = object : VideoCompressHandle {
            override fun cancel() {
                cancelled = true
                mainHandler.post {
                    progressRunnable?.let { mainHandler.removeCallbacks(it) }
                    runCatching { transformer?.cancel() }
                    runCatching { if (outFile.exists()) outFile.delete() }
                }
            }
        }

        mainHandler.post {
            if (cancelled) return@post
            try {
                val inputMediaItem = MediaItem.fromUri(source.uri)
                val targetShort = preset.shortSidePx
                val srcShort = minOf(source.width, source.height)
                val effects = if (srcShort <= 0 || srcShort > targetShort) {
                    Effects(emptyList(), listOf(Presentation.createForShortSide(targetShort)))
                } else {
                    Effects.EMPTY
                }

                val editedItem = EditedMediaItem.Builder(inputMediaItem)
                    .setRemoveAudio(muteAudio)
                    .setEffects(effects)
                    .build()

                val encoderFactory = DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(
                        VideoEncoderSettings.Builder()
                            .setBitrate(preset.bitrateBps)
                            .build()
                    )
                    .setEnableFallback(true)
                    .build()

                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        progressRunnable?.let { mainHandler.removeCallbacks(it) }
                        if (cancelled) return
                        val outSize = outFile.length().coerceAtLeast(1L)
                        val savedPct = if (source.sizeBytes > 0L) {
                            (((source.sizeBytes - outSize).toDouble() / source.sizeBytes.toDouble()) * 100.0)
                                .toInt()
                                .coerceIn(-99, 99)
                        } else 0
                        onProgress(100)
                        onSuccess(
                            VideoCompressionResult(
                                outputFile = outFile,
                                outputBytes = outSize,
                                savedPercent = savedPct
                            )
                        )
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        progressRunnable?.let { mainHandler.removeCallbacks(it) }
                        if (cancelled) return
                        runCatching { if (outFile.exists()) outFile.delete() }
                        onFailure(exportException.localizedMessage ?: "Video compression failed on this device codec.")
                    }
                }

                val built = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setEncoderFactory(encoderFactory)
                    .addListener(listener)
                    .build()
                transformer = built
                built.start(editedItem, outFile.absolutePath)

                val holder = ProgressHolder()
                val poller = object : Runnable {
                    override fun run() {
                        if (cancelled) return
                        val state = runCatching { built.getProgress(holder) }.getOrDefault(Transformer.PROGRESS_STATE_NOT_STARTED)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress(holder.progress.coerceIn(0, 99))
                        }
                        if (state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                            mainHandler.postDelayed(this, 250L)
                        }
                    }
                }
                progressRunnable = poller
                mainHandler.postDelayed(poller, 250L)
            } catch (e: Exception) {
                runCatching { if (outFile.exists()) outFile.delete() }
                onFailure(e.localizedMessage ?: "Could not start video compressor.")
            }
        }
        return handle
    }

    suspend fun saveVideoToGallery(context: Context, file: File): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext Result.failure(IllegalStateException("Video file not found."))
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/RojKit")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Could not create Movies gallery entry."))
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return@withContext Result.failure(IllegalStateException("Could not write video output stream."))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            Result.success("Movies/RojKit/${file.name}")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hrs = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hrs > 0) String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        else String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}
