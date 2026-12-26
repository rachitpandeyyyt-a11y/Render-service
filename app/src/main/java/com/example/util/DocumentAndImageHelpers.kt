package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.example.ui.components.FileShareHelper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
data class SignatureStroke(
    val points: List<Pair<Float, Float>>,
    val colorArgb: Int,
    val widthPx: Float
)

@Immutable
data class ColorSampleInfo(
    val argb: Int,
    val hex: String,
    val rgb: String,
    val hsl: String
)

enum class WatermarkPlacement(val label: String) {
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left"),
    CENTER("Center"),
    TILED_GRID("Tiled Grid")
}

object DocumentAndImageHelpers {

    /**
     * Decodes a photo Uri cleanly while respecting EXIF orientation (via ImageDecoder on API 28+)
     * and bounding the longest side to [maxDim] so huge camera photos never OOM.
     */
    fun decodeBitmapCorrectly(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val largest = max(w, h)
                    if (largest > maxDim && largest > 0) {
                        val scale = maxDim.toFloat() / largest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
                var sample = 1
                while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        }
    }

    fun createTempCameraUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return file to uri
    }

    suspend fun extractTextFromBitmap(bitmap: Bitmap): Result<String> = withContext(Dispatchers.Default) {
        val safeBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val image = InputImage.fromBitmap(safeBitmap, 0)
            val result = recognizer.process(image).await()
            val txt = result.text.trim()
            if (txt.isEmpty()) {
                Result.failure(IllegalStateException("No readable text detected in this image."))
            } else {
                Result.success(txt)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Text recognition failed.", e))
        } finally {
            runCatching { recognizer.close() }
        }
    }

    /** High-contrast crisp grayscale document scan filter for bills, receipts, and IDs. */
    fun applyDocumentScanFilter(source: Bitmap): Bitmap {
        val w = source.width.coerceAtLeast(1)
        val h = source.height.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.45f
        val translate = (-0.5f * contrast + 0.5f) * 255f + 12f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(contrastMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    suspend fun createOcrTextPdf(
        context: Context,
        title: String,
        body: String,
        fileName: String = "ocr_scan_${System.currentTimeMillis()}.pdf"
    ): File? = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            val margin = 44f
            val contentW = (pageW - margin * 2).toInt()
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(32, 24, 68)
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(35, 35, 45)
                textSize = 12f
            }

            val fullText = body.ifBlank { "(Empty)" }
            val fullLayout = StaticLayout.Builder
                .obtain(fullText, 0, fullText.length, bodyPaint, contentW)
                .setLineSpacing(4f, 1.15f)
                .build()

            var lineIdx = 0
            var pageNum = 1
            while (lineIdx < fullLayout.lineCount || pageNum == 1) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                val canvas = page.canvas
                canvas.drawColor(AndroidColor.WHITE)
                var yCursor = margin
                if (pageNum == 1 && title.isNotBlank()) {
                    canvas.drawText(title, margin, yCursor + 14f, titlePaint)
                    yCursor += 34f
                    val rule = Paint().apply { color = AndroidColor.rgb(210, 205, 232); strokeWidth = 1.5f }
                    canvas.drawLine(margin, yCursor, pageW - margin, yCursor, rule)
                    yCursor += 18f
                }
                val maxBottom = pageH - margin
                while (lineIdx < fullLayout.lineCount) {
                    val lineTop = fullLayout.getLineTop(lineIdx)
                    val lineBottom = fullLayout.getLineBottom(lineIdx)
                    val lineH = (lineBottom - lineTop).toFloat()
                    if (yCursor + lineH > maxBottom && lineIdx > 0) break
                    val startOff = fullLayout.getLineStart(lineIdx)
                    val endOff = fullLayout.getLineEnd(lineIdx)
                    val baseline = yCursor + (fullLayout.getLineBaseline(lineIdx) - lineTop)
                    canvas.drawText(fullText, startOff, endOff, margin, baseline, bodyPaint)
                    yCursor += lineH
                    lineIdx++
                }
                doc.finishPage(page)
                if (lineIdx >= fullLayout.lineCount) break
                pageNum++
            }
            val out = File(FileShareHelper.getExportsDir(context), fileName)
            FileOutputStream(out).use { doc.writeTo(it) }
            out
        } catch (_: Exception) {
            null
        } finally {
            doc.close()
        }
    }

    suspend fun createBillPdf(
        context: Context,
        title: String,
        metaLine: String,
        notes: String,
        photos: List<Bitmap>,
        bwEnhance: Boolean,
        fileName: String = "bill_${System.currentTimeMillis()}.pdf"
    ): File? = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            val margin = 40f

            val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(45, 32, 110)
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(95, 95, 115)
                textSize = 11.5f
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(30, 30, 36)
                textSize = 12f
            }

            // Cover / Summary + First photo if present, or summary page + photo pages
            val hasTextSection = title.isNotBlank() || metaLine.isNotBlank() || notes.isNotBlank()
            var pageNo = 1
            if (hasTextSection || photos.isEmpty()) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo++).create())
                val c = page.canvas
                c.drawColor(AndroidColor.WHITE)
                var y = margin + 16f
                c.drawText(title.ifBlank { "Receipt / Bill Summary" }, margin, y, headerPaint)
                y += 20f
                if (metaLine.isNotBlank()) {
                    c.drawText(metaLine, margin, y, subPaint)
                    y += 18f
                }
                val rule = Paint().apply { color = AndroidColor.rgb(215, 210, 236); strokeWidth = 1.5f }
                c.drawLine(margin, y, pageW - margin, y, rule)
                y += 16f
                if (notes.isNotBlank()) {
                    val layout = StaticLayout.Builder
                        .obtain(notes, 0, notes.length, bodyPaint, (pageW - margin * 2).toInt())
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(3f, 1.2f)
                        .build()
                    c.save()
                    c.translate(margin, y)
                    layout.draw(c)
                    c.restore()
                    y += layout.height + 20f
                }
                // If 1 photo and enough vertical room below text, fit on same page!
                if (photos.size == 1 && y < pageH - 280f) {
                    val raw = if (bwEnhance) applyDocumentScanFilter(photos[0]) else photos[0]
                    drawFitBitmap(c, raw, RectF(margin, y, pageW - margin, pageH - margin))
                    doc.finishPage(page)
                    val out = File(FileShareHelper.getExportsDir(context), fileName)
                    FileOutputStream(out).use { doc.writeTo(it) }
                    return@withContext out
                }
                doc.finishPage(page)
            }

            photos.forEach { src ->
                val bmp = if (bwEnhance) applyDocumentScanFilter(src) else src
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo++).create())
                page.canvas.drawColor(AndroidColor.WHITE)
                drawFitBitmap(page.canvas, bmp, RectF(margin, margin, pageW - margin, pageH - margin))
                doc.finishPage(page)
            }
            val out = File(FileShareHelper.getExportsDir(context), fileName)
            FileOutputStream(out).use { doc.writeTo(it) }
            out
        } catch (_: Exception) {
            null
        } finally {
            doc.close()
        }
    }

    suspend fun createIdCardPdf(
        context: Context,
        titleLabel: String,
        frontBitmap: Bitmap?,
        backBitmap: Bitmap?,
        bwEnhance: Boolean,
        fileName: String = "id_card_${System.currentTimeMillis()}.pdf"
    ): File? = withContext(Dispatchers.IO) {
        if (frontBitmap == null && backBitmap == null) return@withContext null
        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
            val c = page.canvas
            c.drawColor(AndroidColor.WHITE)

            val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(45, 32, 110)
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(100, 100, 120)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.rgb(198, 194, 224)
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
            }

            c.drawText(titleLabel.ifBlank { "ID Card (Front & Back)" }, 44f, 52f, headerPaint)

            val cardLeft = 72f
            val cardRight = pageW - 72f
            val topStart = 88f
            val slotHeight = 300f

            if (frontBitmap != null) {
                val bmp = if (bwEnhance) applyDocumentScanFilter(frontBitmap) else frontBitmap
                c.drawText("FRONT SIDE", cardLeft, topStart - 8f, labelPaint)
                val rect = RectF(cardLeft, topStart, cardRight, topStart + slotHeight)
                drawFitBitmap(c, bmp, rect)
                c.drawRoundRect(rect, 10f, 10f, borderPaint)
            }

            if (backBitmap != null) {
                val bmp = if (bwEnhance) applyDocumentScanFilter(backBitmap) else backBitmap
                val backTop = topStart + slotHeight + 48f
                c.drawText("BACK SIDE", cardLeft, backTop - 8f, labelPaint)
                val rect = RectF(cardLeft, backTop, cardRight, backTop + slotHeight)
                drawFitBitmap(c, bmp, rect)
                c.drawRoundRect(rect, 10f, 10f, borderPaint)
            }

            doc.finishPage(page)
            val out = File(FileShareHelper.getExportsDir(context), fileName)
            FileOutputStream(out).use { doc.writeTo(it) }
            out
        } catch (_: Exception) {
            null
        } finally {
            doc.close()
        }
    }

    private fun drawFitBitmap(canvas: Canvas, bmp: Bitmap, box: RectF) {
        if (bmp.width <= 0 || bmp.height <= 0) return
        val scale = min(box.width() / bmp.width, box.height() / bmp.height)
        val w = bmp.width * scale
        val h = bmp.height * scale
        val left = box.left + (box.width() - w) / 2f
        val top = box.top + (box.height() - h) / 2f
        canvas.drawBitmap(bmp, null, RectF(left, top, left + w, top + h), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    fun buildSmoothPath(points: List<Pair<Float, Float>>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].first, points[0].second)
        if (points.size == 1) {
            path.lineTo(points[0].first + 0.1f, points[0].second + 0.1f)
            return path
        }
        for (i in 1 until points.size - 1) {
            val (x1, y1) = points[i]
            val (x2, y2) = points[i + 1]
            path.quadTo(x1, y1, (x1 + x2) / 2f, (y1 + y2) / 2f)
        }
        val last = points.last()
        path.lineTo(last.first, last.second)
        return path
    }

    fun renderSignatureBitmap(
        strokes: List<SignatureStroke>,
        widthPx: Int,
        heightPx: Int
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0 || strokes.isEmpty()) return null
        val scale = min(1f, 1200f / max(widthPx, heightPx).toFloat())
        val outW = (widthPx * scale).toInt().coerceAtLeast(1)
        val outH = (heightPx * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.scale(scale, scale)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.points.isNotEmpty()) {
                paint.color = stroke.colorArgb
                paint.strokeWidth = stroke.widthPx
                canvas.drawPath(buildSmoothPath(stroke.points), paint)
            }
        }
        return bmp
    }

    fun stampSignatureOnBitmap(
        base: Bitmap,
        signature: Bitmap,
        xFraction: Float,
        yFraction: Float,
        widthFraction: Float = 0.34f
    ): Bitmap {
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val targetW = (out.width * widthFraction.coerceIn(0.1f, 0.85f))
        val aspect = signature.height.toFloat() / signature.width.coerceAtLeast(1).toFloat()
        val targetH = targetW * aspect
        val cx = out.width * xFraction.coerceIn(0f, 1f)
        val cy = out.height * yFraction.coerceIn(0f, 1f)
        val left = (cx - targetW / 2f).coerceIn(0f, (out.width - targetW).coerceAtLeast(0f))
        val top = (cy - targetH / 2f).coerceIn(0f, (out.height - targetH).coerceAtLeast(0f))
        canvas.drawBitmap(signature, null, RectF(left, top, left + targetW, top + targetH), Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Maps a Compose pointer offset inside a ContentScale.Fit box precisely onto source bitmap pixel coordinates. */
    fun mapFitViewPointToBitmapPixel(
        touchX: Float,
        touchY: Float,
        viewW: Float,
        viewH: Float,
        bmpW: Int,
        bmpH: Int
    ): Pair<Int, Int>? {
        if (viewW <= 0f || viewH <= 0f || bmpW <= 0 || bmpH <= 0) return null
        val scale = min(viewW / bmpW.toFloat(), viewH / bmpH.toFloat())
        val drawnW = bmpW * scale
        val drawnH = bmpH * scale
        val offsetX = (viewW - drawnW) / 2f
        val offsetY = (viewH - drawnH) / 2f
        if (touchX < offsetX || touchX > offsetX + drawnW || touchY < offsetY || touchY > offsetY + drawnH) {
            return null
        }
        val px = ((touchX - offsetX) / scale).toInt().coerceIn(0, bmpW - 1)
        val py = ((touchY - offsetY) / scale).toInt().coerceIn(0, bmpH - 1)
        return px to py
    }

    fun formatColorDetails(argb: Int): ColorSampleInfo {
        val r = AndroidColor.red(argb)
        val g = AndroidColor.green(argb)
        val b = AndroidColor.blue(argb)
        val hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        val rgb = "rgb($r, $g, $b)"

        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val maxC = max(rf, max(gf, bf))
        val minC = min(rf, min(gf, bf))
        val l = (maxC + minC) / 2f
        val d = maxC - minC
        val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
        val h = when {
            d == 0f -> 0f
            maxC == rf -> 60f * (((gf - bf) / d) % 6f)
            maxC == gf -> 60f * (((bf - rf) / d) + 2f)
            else -> 60f * (((rf - gf) / d) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        val hsl = String.format(
            Locale.US,
            "hsl(%d°, %d%%, %d%%)",
            h.roundToInt(),
            (s * 100f).roundToInt().coerceIn(0, 100),
            (l * 100f).roundToInt().coerceIn(0, 100)
        )
        return ColorSampleInfo(argb, hex, rgb, hsl)
    }

    fun extractDominantPalette(bitmap: Bitmap, maxColors: Int = 6): List<ColorSampleInfo> {
        if (bitmap.width <= 0 || bitmap.height <= 0) return emptyList()
        val sampleW = 48
        val sampleH = 48
        val small = Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, true)
        val buckets = HashMap<Int, Int>()
        for (y in 0 until sampleH) {
            for (x in 0 until sampleW) {
                val px = small.getPixel(x, y)
                if (AndroidColor.alpha(px) < 128) continue
                val qr = (AndroidColor.red(px) shr 4) shl 4
                val qg = (AndroidColor.green(px) shr 4) shl 4
                val qb = (AndroidColor.blue(px) shr 4) shl 4
                val key = AndroidColor.rgb(qr, qg, qb)
                buckets[key] = (buckets[key] ?: 0) + 1
            }
        }
        val sorted = buckets.entries.sortedByDescending { it.value }
        val picked = mutableListOf<Int>()
        for ((color, _) in sorted) {
            val isDistinct = picked.all { existing ->
                val dr = abs(AndroidColor.red(existing) - AndroidColor.red(color))
                val dg = abs(AndroidColor.green(existing) - AndroidColor.green(color))
                val db = abs(AndroidColor.blue(existing) - AndroidColor.blue(color))
                (dr + dg + db) >= 64
            }
            if (isDistinct) {
                picked.add(color)
                if (picked.size >= maxColors) break
            }
        }
        return picked.map { formatColorDetails(it) }
    }

    fun renderWatermarkedBitmap(
        source: Bitmap,
        watermarkText: String,
        colorArgb: Int,
        alphaFraction: Float,
        sizeFraction: Float,
        rotationDeg: Float,
        placement: WatermarkPlacement
    ): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        if (watermarkText.isBlank()) return out
        val canvas = Canvas(out)
        val baseDim = min(out.width, out.height).toFloat().coerceAtLeast(100f)
        val textSizePx = (baseDim * sizeFraction.coerceIn(0.03f, 0.18f)).coerceAtLeast(16f)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            alpha = (alphaFraction.coerceIn(0.1f, 1f) * 255).toInt()
            textSize = textSizePx
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(textSizePx * 0.08f, 1.5f, 1.5f, AndroidColor.argb((alpha * 0.45f).toInt(), 0, 0, 0))
        }

        val textW = textPaint.measureText(watermarkText).coerceAtLeast(10f)
        val fm = textPaint.fontMetrics
        val textH = (fm.descent - fm.ascent).coerceAtLeast(10f)
        val pad = baseDim * 0.045f

        when (placement) {
            WatermarkPlacement.BOTTOM_RIGHT -> {
                val x = (out.width - pad - textW / 2f)
                val y = (out.height - pad - fm.descent)
                canvas.save()
                canvas.rotate(rotationDeg, x, y)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(watermarkText, x, y, textPaint)
                canvas.restore()
            }
            WatermarkPlacement.BOTTOM_LEFT -> {
                val x = (pad + textW / 2f)
                val y = (out.height - pad - fm.descent)
                canvas.save()
                canvas.rotate(rotationDeg, x, y)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(watermarkText, x, y, textPaint)
                canvas.restore()
            }
            WatermarkPlacement.CENTER -> {
                val x = out.width / 2f
                val y = out.height / 2f - (fm.ascent + fm.descent) / 2f
                canvas.save()
                canvas.rotate(rotationDeg, x, out.height / 2f)
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(watermarkText, x, y, textPaint)
                canvas.restore()
            }
            WatermarkPlacement.TILED_GRID -> {
                textPaint.textAlign = Paint.Align.CENTER
                val stepX = max(textW * 1.45f, out.width / 3.2f)
                val stepY = max(textH * 2.8f, out.height / 4.2f)
                var row = 0
                var y = -out.height * 0.25f
                while (y < out.height * 1.25f) {
                    var x = if (row % 2 == 0) 0f else stepX * 0.5f
                    while (x < out.width * 1.25f) {
                        canvas.save()
                        canvas.rotate(rotationDeg, x, y)
                        canvas.drawText(watermarkText, x, y, textPaint)
                        canvas.restore()
                        x += stepX
                    }
                    y += stepY
                    row++
                }
            }
        }
        return out
    }
}
