package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.softTint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import com.example.ui.theme.AppIcons

@Composable
fun ImageToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var widthInput by remember { mutableStateOf("800") }
    var heightInput by remember { mutableStateOf("800") }
    var quality by remember { mutableFloatStateOf(0.8f) }
    var targetFormat by remember { mutableStateOf("JPG") }
    var tolerance by remember { mutableFloatStateOf(38f) }
    var infoLabel by remember { mutableStateOf("") }
    var lastFile by remember { mutableStateOf<File?>(null) }
    var estKb by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(editedBitmap, quality, selectedTab) {
        val bmp = editedBitmap
        if (selectedTab != 1 || bmp == null) {
            estKb = null
            return@LaunchedEffect
        }
        delay(120)
        val q = (quality * 100).toInt().coerceIn(10, 100)
        estKb = withContext(Dispatchers.Default) {
            try {
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, q, baos)
                baos.size() / 1024
            } catch (_: Exception) {
                null
            }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(context, uri, maxDim = 1600)
                }
                if (bmp != null) {
                    originalBitmap = bmp
                    editedBitmap = bmp
                    widthInput = bmp.width.toString()
                    heightInput = bmp.height.toString()
                    infoLabel = "Loaded ${bmp.width}×${bmp.height} px"
                    lastFile = null
                } else {
                    infoLabel = "Could not load selected image."
                }
            }
        }
    }

    fun exportBitmap(bmp: Bitmap, format: String, q: Int, name: String) {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val ext = format.lowercase()
                    val out = File(FileShareHelper.getExportsDir(context), "$name.$ext")
                    val compressFmt = when (format) {
                        "PNG" -> Bitmap.CompressFormat.PNG
                        "WEBP" -> if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
                        else -> Bitmap.CompressFormat.JPEG
                    }
                    FileOutputStream(out).use { bmp.compress(compressFmt, q.coerceIn(10, 100), it) }
                    out
                } catch (_: OutOfMemoryError) {
                    null
                } catch (_: Exception) {
                    null
                }
            }
            if (file != null) {
                lastFile = file
                infoLabel = "Exported ${file.name} • ${file.length() / 1024} KB (${bmp.width}×${bmp.height})"
            } else {
                infoLabel = "Could not export image. Try smaller dimensions."
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Image Tools",
            subtitle = "Edit & Enhance • Zero Permissions",
            accentColor = CatGreenFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatGreenFg
        ) {
            listOf("Resize", "Compress", "Crop/Rotate", "BG Remover", "Convert").forEachIndexed { idx, t ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(t, style = MaterialTheme.typography.titleSmall) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val preview = editedBitmap
                        if (preview != null) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = "Selected image preview",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(softTint(CatGreenFg, CatGreenBg)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(AppIcons.AddPhotoAlternate, contentDescription = null, tint = CatGreenFg, modifier = Modifier.size(40.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Text("Choose a photo from Gallery", style = MaterialTheme.typography.titleSmall, color = CatGreenFg)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (preview == null) "Pick Image" else "Change", maxLines = 1)
                            }
                            val orig = originalBitmap
                            if (orig != null && editedBitmap != orig) {
                                OutlinedButton(onClick = {
                                    editedBitmap = orig
                                    widthInput = orig.width.toString()
                                    heightInput = orig.height.toString()
                                    lastFile = null
                                    infoLabel = "Reset to original (${orig.width}×${orig.height})"
                                }) {
                                    Text("Reset", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            val activeBmp = editedBitmap
            if (activeBmp != null) {
                item {
                    RojCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            when (selectedTab) {
                                0 -> {
                                    Text("Resize Dimensions (px)", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(
                                            value = widthInput,
                                            onValueChange = { widthInput = it.filter(Char::isDigit).take(4) },
                                            label = { Text("Width") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = heightInput,
                                            onValueChange = { heightInput = it.filter(Char::isDigit).take(4) },
                                            label = { Text("Height") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    GradientPillButton(
                                        text = "Apply Resize",
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            val w = (widthInput.toIntOrNull() ?: 800).coerceIn(32, 2400)
                                            val h = (heightInput.toIntOrNull() ?: 800).coerceIn(32, 2400)
                                            scope.launch {
                                                val resized = withContext(Dispatchers.Default) {
                                                    try {
                                                        Bitmap.createScaledBitmap(activeBmp, w, h, true)
                                                    } catch (_: OutOfMemoryError) {
                                                        null
                                                    } catch (_: Exception) {
                                                        null
                                                    }
                                                }
                                                if (resized != null) {
                                                    editedBitmap = resized
                                                    widthInput = resized.width.toString()
                                                    heightInput = resized.height.toString()
                                                    exportBitmap(resized, "PNG", 100, "resized_rojkit")
                                                } else {
                                                    infoLabel = "Resize failed — try smaller dimensions."
                                                }
                                            }
                                        }
                                    )
                                }
                                1 -> {
                                    Text("Compress Quality: ${(quality * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                                    Slider(value = quality, onValueChange = { quality = it }, valueRange = 0.1f..1.0f)
                                    Text(
                                        text = estKb?.let { "Estimated JPEG size: ~$it KB" } ?: "Calculating estimated size...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CatGreenFg
                                    )
                                    GradientPillButton(
                                        text = "Compress & Ready to Share",
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { exportBitmap(activeBmp, "JPG", (quality * 100).toInt(), "compressed_rojkit") }
                                    )
                                }
                                2 -> {
                                    Text("Crop & Rotate", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val rotated = withContext(Dispatchers.Default) {
                                                        try {
                                                            val m = Matrix().apply { postRotate(90f) }
                                                            Bitmap.createBitmap(activeBmp, 0, 0, activeBmp.width, activeBmp.height, m, true)
                                                        } catch (_: OutOfMemoryError) {
                                                            null
                                                        } catch (_: Exception) {
                                                            null
                                                        }
                                                    }
                                                    if (rotated != null) {
                                                        editedBitmap = rotated
                                                        widthInput = rotated.width.toString()
                                                        heightInput = rotated.height.toString()
                                                        exportBitmap(rotated, "PNG", 100, "rotated_rojkit")
                                                    } else {
                                                        infoLabel = "Could not rotate image."
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                        ) {
                                            Icon(AppIcons.RotateRight, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Rotate 90°", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    val cropped = withContext(Dispatchers.Default) {
                                                        try {
                                                            val side = minOf(activeBmp.width, activeBmp.height).coerceAtLeast(1)
                                                            val x = (activeBmp.width - side) / 2
                                                            val y = (activeBmp.height - side) / 2
                                                            Bitmap.createBitmap(activeBmp, x, y, side, side)
                                                        } catch (_: OutOfMemoryError) {
                                                            null
                                                        } catch (_: Exception) {
                                                            null
                                                        }
                                                    }
                                                    if (cropped != null) {
                                                        editedBitmap = cropped
                                                        widthInput = cropped.width.toString()
                                                        heightInput = cropped.height.toString()
                                                        exportBitmap(cropped, "PNG", 100, "square_rojkit")
                                                    } else {
                                                        infoLabel = "Could not crop image."
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                                        ) {
                                            Icon(AppIcons.Crop, contentDescription = null)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Crop 1:1", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                                3 -> {
                                    Text("Edge Background Remover (Offline)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Samples the corner color and makes matching pixels transparent — ideal for logos, documents, and clean studio shots.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text("Color tolerance: ${tolerance.toInt()}", style = MaterialTheme.typography.labelLarge)
                                    Slider(value = tolerance, onValueChange = { tolerance = it }, valueRange = 10f..110f)
                                    GradientPillButton(
                                        text = "Remove Corner Background",
                                        leadingIcon = AppIcons.AutoFixHigh,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            scope.launch {
                                                val out = withContext(Dispatchers.Default) {
                                                    try {
                                                        removeSolidBackground(activeBmp, tolerance.toInt())
                                                    } catch (_: OutOfMemoryError) {
                                                        null
                                                    } catch (_: Exception) {
                                                        null
                                                    }
                                                }
                                                if (out != null) {
                                                    editedBitmap = out
                                                    exportBitmap(out, "PNG", 100, "cutout_rojkit")
                                                } else {
                                                    infoLabel = "Background removal failed. Try a smaller image."
                                                }
                                            }
                                        }
                                    )
                                }
                                4 -> {
                                    Text("Convert Format", style = MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("JPG", "PNG", "WEBP").forEach { fmt ->
                                            FilterChip(
                                                selected = targetFormat == fmt,
                                                onClick = { targetFormat = fmt },
                                                label = { Text(fmt) }
                                            )
                                        }
                                    }
                                    GradientPillButton(
                                        text = "Export as $targetFormat",
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { exportBitmap(activeBmp, targetFormat, 92, "converted_rojkit") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (infoLabel.isNotBlank()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = softTint(CatGreenFg, CatGreenBg)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(infoLabel, style = MaterialTheme.typography.titleSmall, color = CatGreenFg)
                            val shareFile = lastFile
                            if (shareFile != null && shareFile.exists()) {
                                Button(
                                    onClick = {
                                        val mime = when (shareFile.extension.lowercase()) {
                                            "png" -> "image/png"
                                            "webp" -> "image/webp"
                                            else -> "image/jpeg"
                                        }
                                        FileShareHelper.shareFile(context, shareFile, mime, "Share Image")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CatGreenFg)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share Image")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }
}

private fun removeSolidBackground(source: Bitmap, tolerance: Int): Bitmap? {
    if (source.width <= 0 || source.height <= 0) return null
    val maxDim = 900
    val scale = if (maxOf(source.width, source.height) > maxDim) {
        maxDim.toFloat() / maxOf(source.width, source.height)
    } else 1f
    val w = (source.width * scale).toInt().coerceAtLeast(1)
    val h = (source.height * scale).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(source, w, h, true)
    val out = scaled.copy(Bitmap.Config.ARGB_8888, true) ?: return null
    val pixels = IntArray(w * h)
    if (pixels.isEmpty()) return out
    out.getPixels(pixels, 0, w, 0, 0, w, h)
    val bg = pixels[0]
    val br = AndroidColor.red(bg)
    val bgG = AndroidColor.green(bg)
    val bb = AndroidColor.blue(bg)
    for (i in pixels.indices) {
        val c = pixels[i]
        val dr = abs(AndroidColor.red(c) - br)
        val dg = abs(AndroidColor.green(c) - bgG)
        val db = abs(AndroidColor.blue(c) - bb)
        if (dr <= tolerance && dg <= tolerance && db <= tolerance) {
            pixels[i] = AndroidColor.TRANSPARENT
        }
    }
    out.setPixels(pixels, 0, w, 0, 0, w, h)
    return out
}
