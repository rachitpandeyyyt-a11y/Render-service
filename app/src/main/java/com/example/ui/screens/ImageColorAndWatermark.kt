package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.util.ColorSampleInfo
import com.example.util.DocumentAndImageHelpers
import com.example.util.WatermarkPlacement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageColorPickerSection(
    sourceBitmap: Bitmap?,
    onPickPhoto: () -> Unit,
    onClearPhoto: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var crosshairView by remember(sourceBitmap) { mutableStateOf<Offset?>(null) }
    var sampledColor by remember(sourceBitmap) {
        mutableStateOf(
            sourceBitmap?.let { bmp ->
                val px = bmp.getPixel(bmp.width / 2, bmp.height / 2)
                DocumentAndImageHelpers.formatColorDetails(px)
            }
        )
    }
    var palette by remember(sourceBitmap) { mutableStateOf<List<ColorSampleInfo>>(emptyList()) }

    LaunchedEffect(sourceBitmap) {
        val bmp = sourceBitmap ?: return@LaunchedEffect
        palette = withContext(Dispatchers.Default) {
            DocumentAndImageHelpers.extractDominantPalette(bmp, maxColors = 6)
        }
    }

    fun pickAt(viewPos: Offset) {
        val bmp = sourceBitmap ?: return
        val mapped = DocumentAndImageHelpers.mapFitViewPointToBitmapPixel(
            touchX = viewPos.x,
            touchY = viewPos.y,
            viewW = boxSize.width.toFloat(),
            viewH = boxSize.height.toFloat(),
            bmpW = bmp.width,
            bmpH = bmp.height
        ) ?: return
        crosshairView = viewPos
        val pixel = bmp.getPixel(mapped.first, mapped.second)
        sampledColor = DocumentAndImageHelpers.formatColorDetails(pixel)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Color Picker from Image",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = CatGreenFg
                )
                Text(
                    "Tap or drag anywhere on the image to sample exact HEX, RGB & HSL color codes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (sourceBitmap == null) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(AppIcons.Colorize, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo to Sample Colors")
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .onSizeChanged { boxSize = it }
                            .pointerInput(sourceBitmap, boxSize) {
                                detectTapGestures { offset -> pickAt(offset) }
                            }
                            .pointerInput(sourceBitmap, boxSize) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    pickAt(change.position)
                                }
                            }
                            .testTag("color_picker_canvas")
                    ) {
                        Image(
                            bitmap = sourceBitmap.asImageBitmap(),
                            contentDescription = "Color picker image",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        val pt = crosshairView
                        val active = sampledColor
                        if (pt != null && active != null) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = Color(active.argb),
                                    radius = 18f,
                                    center = pt
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 20f,
                                    center = pt,
                                    style = Stroke(width = 4f)
                                )
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    radius = 22f,
                                    center = pt,
                                    style = Stroke(width = 1.5f)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onPickPhoto,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("color_picker_reselect_btn")
                        ) {
                            Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reselect Photo", maxLines = 1)
                        }
                        if (onClearPhoto != null) {
                            OutlinedButton(
                                onClick = onClearPhoto,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("color_picker_clear_btn")
                            ) {
                                Icon(AppIcons.DeleteOutline, contentDescription = "Clear photo", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", maxLines = 1)
                            }
                        }
                    }

                    val active = sampledColor
                    if (active != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = softTint(CatGreenFg, CatGreenBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(active.argb))
                                        .border(1.5.dp, Color.White, RoundedCornerShape(12.dp))
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(active.hex, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.testTag("picked_color_hex"))
                                    Text(active.rgb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(active.hsl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(active.hex))
                                        Toast.makeText(context, "Copied ${active.hex}", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(AppIcons.ContentCopy, contentDescription = "Copy HEX", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                            }
                        }
                    }

                    if (palette.isNotEmpty()) {
                        Text("Dominant Image Palette (Tap to copy)", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            palette.forEach { swatch ->
                                Surface(
                                    onClick = {
                                        sampledColor = swatch
                                        clipboard.setText(AnnotatedString(swatch.hex))
                                        Toast.makeText(context, "Copied ${swatch.hex}", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(swatch.argb))
                                        )
                                        Text(swatch.hex, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageWatermarkSection(
    sourceBitmap: Bitmap?,
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri>,
    onPickPhoto: () -> Unit,
    onClearPhoto: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var wmText by remember { mutableStateOf("© RojKit") }
    var alpha by remember { mutableFloatStateOf(0.55f) }
    var sizePct by remember { mutableFloatStateOf(0.08f) }
    var rotation by remember { mutableFloatStateOf(-24f) }
    var placement by remember { mutableStateOf(WatermarkPlacement.TILED_GRID) }
    var inkColor by remember { mutableStateOf(Color.White) }
    var previewBitmap by remember(sourceBitmap) { mutableStateOf(sourceBitmap) }
    var isSaving by remember { mutableStateOf(false) }

    val colorChoices = remember {
        listOf(
            "White" to Color.White,
            "Black" to Color(0xFF121218),
            "Gold" to Color(0xFFFBBF24),
            "RojPurple" to Color(0xFF6D5DF6),
            "Crimson" to Color(0xFFEF4444)
        )
    }

    LaunchedEffect(sourceBitmap, wmText, alpha, sizePct, rotation, placement, inkColor) {
        val base = sourceBitmap ?: return@LaunchedEffect
        delay(80L)
        previewBitmap = withContext(Dispatchers.Default) {
            DocumentAndImageHelpers.renderWatermarkedBitmap(
                source = base,
                watermarkText = wmText,
                colorArgb = inkColor.toArgb(),
                alphaFraction = alpha,
                sizeFraction = sizePct,
                rotationDeg = rotation,
                placement = placement
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Photo Watermark Studio",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = CatGreenFg
                )
                if (sourceBitmap == null) {
                    OutlinedButton(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Icon(AppIcons.BrandingWatermark, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo to Watermark")
                    }
                } else {
                    val rendered = previewBitmap ?: sourceBitmap
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = rendered.asImageBitmap(),
                            contentDescription = "Watermarked preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onPickPhoto,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("watermark_reselect_btn")
                        ) {
                            Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Reselect Photo", maxLines = 1)
                        }
                        if (onClearPhoto != null) {
                            OutlinedButton(
                                onClick = onClearPhoto,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("watermark_clear_btn")
                            ) {
                                Icon(AppIcons.DeleteOutline, contentDescription = "Clear photo", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", maxLines = 1)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = wmText,
                        onValueChange = { if (it.length <= 48) wmText = it },
                        label = { Text("Watermark Text") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watermark_text_input")
                    )

                    Text("Placement", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        WatermarkPlacement.entries.forEach { mode ->
                            FilterChip(
                                selected = placement == mode,
                                onClick = { placement = mode },
                                label = { Text(mode.label) }
                            )
                        }
                    }

                    Text("Ink Color", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        colorChoices.forEach { (name, col) ->
                            val sel = inkColor == col
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(col)
                                    .border(if (sel) 3.dp else 1.dp, if (sel) RojPurple else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable { inkColor = col },
                                contentAlignment = Alignment.Center
                            ) {
                                if (sel) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = name,
                                        tint = if (col == Color.White || col == Color(0xFFFBBF24)) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text("Opacity: ${(alpha * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0.15f..1f)

                    Text("Text Size: ${(sizePct * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                    Slider(value = sizePct, onValueChange = { sizePct = it }, valueRange = 0.04f..0.16f)

                    Text("Rotation: ${rotation.toInt()}°", style = MaterialTheme.typography.labelMedium)
                    Slider(value = rotation, onValueChange = { rotation = it }, valueRange = -45f..45f)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        GradientPillButton(
                            text = if (isSaving) "Saving..." else "Save Gallery",
                            leadingIcon = AppIcons.SaveAlt,
                            enabled = !isSaving && wmText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            testTag = "watermark_save_btn",
                            onClick = {
                                val outBmp = previewBitmap ?: return@GradientPillButton
                                isSaving = true
                                scope.launch {
                                    val res = onSaveToGallery(context, outBmp, "RojKit_Watermark_${System.currentTimeMillis()}")
                                    isSaving = false
                                    res.onSuccess {
                                        Toast.makeText(context, "Saved to Pictures/RojKit!", Toast.LENGTH_SHORT).show()
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                        OutlinedButton(
                            onClick = {
                                val outBmp = previewBitmap ?: return@OutlinedButton
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        val f = File(FileShareHelper.getExportsDir(context), "watermarked_${System.currentTimeMillis()}.jpg")
                                        FileOutputStream(f).use { outBmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                                        f
                                    }
                                    FileShareHelper.shareFile(context, file, "image/jpeg", "Share Watermarked Photo")
                                }
                            },
                            enabled = wmText.isNotBlank(),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}
