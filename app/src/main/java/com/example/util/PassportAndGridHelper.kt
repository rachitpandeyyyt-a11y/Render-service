package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.example.ui.components.FileShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

enum class PassportPreset(
    val label: String,
    val shortLabel: String,
    val widthPx: Int,
    val heightPx: Int
) {
    INDIA_STD("India / EU 35×45 mm", "35×45 mm", 413, 531),
    US_VISA("US / Visa 2×2 in", "2×2 inch", 600, 600),
    PAN_FORM("PAN / Form 25×35 mm", "25×35 mm", 295, 413),
    STAMP("Stamp 20×25 mm", "20×25 mm", 236, 295)
}

enum class InstaGridLayout(
    val label: String,
    val cols: Int,
    val rows: Int
) {
    GRID_3X1("3×1 Strip", 3, 1),
    GRID_3X2("3×2 Banner", 3, 2),
    GRID_3X3("3×3 Square", 3, 3),
    GRID_3X4("3×4 Tall", 3, 4)
}

data class InstaGridTile(
    val indexZeroBased: Int,
    val postOrderNumber: Int,
    val row: Int,
    val col: Int,
    val bitmap: Bitmap
)

object PassportAndGridHelper {

    fun renderSinglePassportPhoto(
        source: Bitmap,
        preset: PassportPreset,
        zoom: Float = 1f,
        verticalOffsetFraction: Float = 0f,
        borderColorArgb: Int? = AndroidColor.rgb(210, 210, 220),
        backdropFillArgb: Int? = null
    ): Bitmap {
        val outW = preset.widthPx.coerceAtLeast(64)
        val outH = preset.heightPx.coerceAtLeast(64)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(backdropFillArgb ?: AndroidColor.WHITE)

        val targetAspect = outW.toFloat() / outH.toFloat()
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val srcAspect = srcW / srcH

        val baseScale = if (srcAspect > targetAspect) {
            outH.toFloat() / srcH
        } else {
            outW.toFloat() / srcW
        }
        val effectiveScale = baseScale * zoom.coerceIn(0.8f, 2.2f)
        val drawW = srcW * effectiveScale
        val drawH = srcH * effectiveScale
        val left = (outW - drawW) / 2f
        val top = (outH - drawH) / 2f + verticalOffsetFraction.coerceIn(-0.4f, 0.4f) * outH
        canvas.drawBitmap(
            source,
            null,
            RectF(left, top, left + drawW, top + drawH),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )

        if (borderColorArgb != null) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = borderColorArgb
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRect(1.5f, 1.5f, outW - 1.5f, outH - 1.5f, borderPaint)
        }
        return out
    }

    /**
     * Generates a 150-DPI A4 print sheet (1240×1754 px) arranged neatly with optional dashed cut marks.
     */
    fun renderPassportA4Sheet(
        singlePhoto: Bitmap,
        preset: PassportPreset,
        copies: Int,
        showCutGuides: Boolean = true
    ): Bitmap {
        val pageW = 1240
        val pageH = 1754
        val margin = 72f
        val gap = 28f

        val sheet = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(AndroidColor.WHITE)

        // Scale tile relative to 300-DPI preset -> 150-DPI sheet (0.5x + slightly crisp padding)
        val drawW = (preset.widthPx * 0.56f).coerceAtLeast(110f)
        val drawH = (preset.heightPx * 0.56f).coerceAtLeast(130f)
        val cols = (((pageW - margin * 2 + gap) / (drawW + gap)).toInt()).coerceIn(1, 5)
        val totalGridW = cols * drawW + (cols - 1) * gap
        val startX = (pageW - totalGridW) / 2f
        var yCursor = margin

        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.rgb(175, 178, 194)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }

        val count = copies.coerceIn(1, 24)
        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val left = startX + col * (drawW + gap)
            val top = yCursor + row * (drawH + gap)
            if (top + drawH > pageH - margin) break
            val rect = RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(singlePhoto, null, rect, drawPaint)
            if (showCutGuides) {
                canvas.drawRect(rect, guidePaint)
            }
        }
        return sheet
    }

    suspend fun createPassportSheetPdf(
        context: Context,
        sheetBitmap: Bitmap,
        fileName: String = "passport_sheet_${System.currentTimeMillis()}.pdf"
    ): File? = withContext(Dispatchers.IO) {
        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
            page.canvas.drawColor(AndroidColor.WHITE)
            page.canvas.drawBitmap(
                sheetBitmap,
                null,
                RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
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

    /**
     * Splits [source] into cols*rows crisp square tiles for Instagram profile grids.
     * Post order starts at bottom-right (#1) and moves left & up to top-left (#N) so sequential
     * posting forms the complete banner on an Instagram profile.
     */
    fun splitIntoInstaGrid(
        source: Bitmap,
        layout: InstaGridLayout,
        maxTilePx: Int = 900,
        reverseOrderForIg: Boolean = true
    ): List<InstaGridTile> {
        val cols = layout.cols.coerceAtLeast(1)
        val rows = layout.rows.coerceAtLeast(1)
        val targetAspect = cols.toFloat() / rows.toFloat()
        val srcW = source.width
        val srcH = source.height
        if (srcW <= 0 || srcH <= 0) return emptyList()

        val srcAspect = srcW.toFloat() / srcH.toFloat()
        val cropW: Int
        val cropH: Int
        if (srcAspect > targetAspect) {
            cropH = srcH
            cropW = (srcH * targetAspect).toInt().coerceIn(cols, srcW)
        } else {
            cropW = srcW
            cropH = (srcW / targetAspect).toInt().coerceIn(rows, srcH)
        }
        val offsetX = (srcW - cropW) / 2
        val offsetY = (srcH - cropH) / 2

        val tileSize = min(maxTilePx, min(cropW / cols, cropH / rows)).coerceAtLeast(120)
        val total = cols * rows
        val tiles = ArrayList<InstaGridTile>(total)
        val cellW = cropW.toFloat() / cols
        val cellH = cropH.toFloat() / rows
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                val postOrder = if (reverseOrderForIg) total - idx else idx + 1
                val sx = (offsetX + c * cellW).toInt().coerceIn(0, srcW - 1)
                val sy = (offsetY + r * cellH).toInt().coerceIn(0, srcH - 1)
                val sw = cellW.toInt().coerceIn(1, srcW - sx)
                val sh = cellH.toInt().coerceIn(1, srcH - sy)

                val tileBmp = Bitmap.createBitmap(tileSize, tileSize, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(tileBmp)
                canvas.drawBitmap(
                    source,
                    android.graphics.Rect(sx, sy, sx + sw, sy + sh),
                    RectF(0f, 0f, tileSize.toFloat(), tileSize.toFloat()),
                    paint
                )
                tiles.add(
                    InstaGridTile(
                        indexZeroBased = idx,
                        postOrderNumber = postOrder,
                        row = r,
                        col = c,
                        bitmap = tileBmp
                    )
                )
            }
        }
        return tiles
    }
}
