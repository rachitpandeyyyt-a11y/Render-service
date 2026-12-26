package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BgBackdropOption
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.util.DocumentAndImageHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.ceil

private val BgHeroBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))
private val CheckerLight = Color(0xFFF3F3F7)
private val CheckerDark = Color(0xFFE0E0E8)

@Composable
fun ImageToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onRemoveBackgroundOnDevice: suspend (Bitmap) -> Result<Bitmap>,
    onCompositeBackdrop: suspend (Bitmap, BgBackdropOption) -> Bitmap? = { bmp, _ -> bmp },
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri> = { _, _, _ -> Result.failure(IllegalStateException("Unavailable")) },
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 6)) }
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var editedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var rawCutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedBackdrop by remember { mutableStateOf(BgBackdropOption.TRANSPARENT) }
    var showOriginalCompare by remember { mutableStateOf(false) }
    var showLogoFallback by remember { mutableStateOf(false) }
    var bgProcessing by remember { mutableStateOf(false) }
    var bgError by remember { mutableStateOf<String?>(null) }
    var isSavingGallery by remember { mutableStateOf(false) }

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

    LaunchedEffect(rawCutoutBitmap, selectedBackdrop) {
        val cutout = rawCutoutBitmap ?: return@LaunchedEffect
        val composited = onCompositeBackdrop(cutout, selectedBackdrop)
        if (composited != null) {
            editedBitmap = composited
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
                    rawCutoutBitmap = null
                    selectedBackdrop = BgBackdropOption.TRANSPARENT
                    showOriginalCompare = false
                    widthInput = bmp.width.toString()
                    heightInput = bmp.height.toString()
                    infoLabel = "Loaded ${bmp.width}×${bmp.height} px"
                    lastFile = null
                    bgError = null
                } else {
                    infoLabel = "Could not load selected image."
                }
            }
        }
    }

    fun exportBitmap(bmp: Bitmap, format: String, q: Int, name: String, shareNow: Boolean = false) {
        scope.launch {
            val file = withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) {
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
                infoLabel = "Ready: ${file.name} • ${file.length() / 1024} KB (${bmp.width}×${bmp.height})"
                if (shareNow) {
                    val mime = when (file.extension.lowercase()) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    FileShareHelper.shareFile(context, file, mime, "Share HD Image")
                }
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
            subtitle = "AI Cutout & Edit • Zero Permissions",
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
            listOf("Resize", "Compress", "Crop/Rotate", "BG Remover", "Convert", "Color Picker", "Watermark").forEachIndexed { idx, t ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(t, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.testTag("image_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedTab in 0..4) {
                // Image Preview Card
                item {
                    RojCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val orig = originalBitmap
                            val preview = if (selectedTab == 3 && showOriginalCompare && orig != null) orig else editedBitmap
                            val showCheckerboard = selectedTab == 3 && rawCutoutBitmap != null && !showOriginalCompare && selectedBackdrop == BgBackdropOption.TRANSPARENT

                        if (preview != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                if (showCheckerboard) {
                                    TransparencyCheckerboard(modifier = Modifier.fillMaxSize())
                                }
                                Image(
                                    bitmap = preview.asImageBitmap(),
                                    contentDescription = if (showOriginalCompare) "Original image preview" else "Edited image preview",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                                if (selectedTab == 3 && rawCutoutBitmap != null) {
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .minimumInteractiveComponentSize()
                                            .padding(8.dp)
                                            .testTag("bg_compare_toggle"),
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xCC1C1934),
                                        onClick = { showOriginalCompare = !showOriginalCompare }
                                    ) {
                                        Text(
                                            text = if (showOriginalCompare) "Showing Before" else "Before / After",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                if (bgProcessing) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0x88141028)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp)
                                            Spacer(Modifier.height(10.dp))
                                            Text(
                                                "Removing background...",
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                enabled = !bgProcessing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pick_image_button")
                            ) {
                                Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (preview == null) "Pick Image" else "Reselect Image", maxLines = 1)
                            }
                            if (orig != null && (editedBitmap != orig || rawCutoutBitmap != null)) {
                                OutlinedButton(
                                    onClick = {
                                        editedBitmap = orig
                                        rawCutoutBitmap = null
                                        selectedBackdrop = BgBackdropOption.TRANSPARENT
                                        showOriginalCompare = false
                                        widthInput = orig.width.toString()
                                        heightInput = orig.height.toString()
                                        lastFile = null
                                        infoLabel = "Reset to original (${orig.width}×${orig.height})"
                                    },
                                    enabled = !bgProcessing,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("reset_image_button")
                                ) {
                                    Text("Reset", maxLines = 1)
                                }
                            }
                            if (orig != null) {
                                OutlinedButton(
                                    onClick = {
                                        originalBitmap = null
                                        editedBitmap = null
                                        rawCutoutBitmap = null
                                        selectedBackdrop = BgBackdropOption.TRANSPARENT
                                        showOriginalCompare = false
                                        lastFile = null
                                        bgError = null
                                        infoLabel = "Image cleared. Pick a new photo anytime."
                                    },
                                    enabled = !bgProcessing,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("clear_image_button")
                                ) {
                                    Icon(AppIcons.DeleteOutline, contentDescription = "Clear image", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            }

            if (selectedTab == 5) {
                item {
                    ImageColorPickerSection(
                        sourceBitmap = originalBitmap,
                        onPickPhoto = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClearPhoto = {
                            originalBitmap = null
                            editedBitmap = null
                            rawCutoutBitmap = null
                            lastFile = null
                        }
                    )
                }
            }

            if (selectedTab == 6) {
                item {
                    ImageWatermarkSection(
                        sourceBitmap = originalBitmap,
                        onSaveToGallery = onSaveToGallery,
                        onPickPhoto = {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onClearPhoto = {
                            originalBitmap = null
                            editedBitmap = null
                            rawCutoutBitmap = null
                            lastFile = null
                        }
                    )
                }
            }

            // Login-free On-Device AI BG Remover Tab
            if (selectedTab == 3) {
                item {
                    BgRemoverStudioSection(
                        bgProcessing = bgProcessing,
                        bgError = bgError,
                        hasImage = originalBitmap != null,
                        hasCutout = rawCutoutBitmap != null,
                        selectedBackdrop = selectedBackdrop,
                        tolerance = tolerance,
                        showLogoFallback = showLogoFallback,
                        isSavingGallery = isSavingGallery,
                        onDismissError = { bgError = null },
                        onSelectBackdrop = { opt -> selectedBackdrop = opt },
                        onRunAiRemove = {
                            val src = originalBitmap ?: return@BgRemoverStudioSection
                            showOriginalCompare = false
                            bgError = null
                            bgProcessing = true
                            scope.launch {
                                val res = onRemoveBackgroundOnDevice(src)
                                bgProcessing = false
                                res.onSuccess { cutout ->
                                    rawCutoutBitmap = cutout
                                    selectedBackdrop = BgBackdropOption.TRANSPARENT
                                    editedBitmap = cutout
                                    infoLabel = "HD Cutout ready via On-Device AI (${cutout.width}×${cutout.height})"
                                    lastFile = null
                                }.onFailure { err ->
                                    bgError = err.message ?: "Background removal failed. Try another photo."
                                }
                            }
                        },
                        onSaveGallery = {
                            val bmp = editedBitmap ?: return@BgRemoverStudioSection
                            isSavingGallery = true
                            scope.launch {
                                val res = onSaveToGallery(context, bmp, "RojKit_Cutout_${System.currentTimeMillis()}")
                                isSavingGallery = false
                                infoLabel = res.fold(
                                    onSuccess = { "Saved HD PNG to Gallery (Pictures/RojKit)!" },
                                    onFailure = { "Could not save: ${it.message ?: "Try Share instead."}" }
                                )
                            }
                        },
                        onSharePng = {
                            val bmp = editedBitmap ?: return@BgRemoverStudioSection
                            exportBitmap(bmp, "PNG", 100, "cutout_rojkit", shareNow = true)
                        },
                        onToggleLogoFallback = { showLogoFallback = !showLogoFallback },
                        onToleranceChange = { tolerance = it },
                        onRunSolidLogoRemove = {
                            val src = originalBitmap ?: return@BgRemoverStudioSection
                            scope.launch {
                                val out = withContext(Dispatchers.Default) {
                                    runCatching { removeSolidBackground(src, tolerance.toInt()) }.getOrNull()
                                }
                                if (out != null) {
                                    rawCutoutBitmap = out
                                    selectedBackdrop = BgBackdropOption.TRANSPARENT
                                    editedBitmap = out
                                    exportBitmap(out, "PNG", 100, "logo_cutout_rojkit")
                                } else {
                                    infoLabel = "Background removal failed. Try a smaller image."
                                }
                            }
                        }
                    )
                }
            }

            // Other Image Tool Tabs (Resize, Compress, Crop/Rotate, Convert)
            val activeBmp = editedBitmap
            if (activeBmp != null && selectedTab in setOf(0, 1, 2, 4)) {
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
                                                    runCatching { Bitmap.createScaledBitmap(activeBmp, w, h, true) }.getOrNull()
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
                                                        runCatching {
                                                            val m = Matrix().apply { postRotate(90f) }
                                                            Bitmap.createBitmap(activeBmp, 0, 0, activeBmp.width, activeBmp.height, m, true)
                                                        }.getOrNull()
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
                                                        runCatching {
                                                            val side = minOf(activeBmp.width, activeBmp.height).coerceAtLeast(1)
                                                            val x = (activeBmp.width - side) / 2
                                                            val y = (activeBmp.height - side) / 2
                                                            Bitmap.createBitmap(activeBmp, x, y, side, side)
                                                        }.getOrNull()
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
                            if (shareFile != null && shareFile.exists() && selectedTab != 3) {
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

@Composable
private fun BgRemoverStudioSection(
    bgProcessing: Boolean,
    bgError: String?,
    hasImage: Boolean,
    hasCutout: Boolean,
    selectedBackdrop: BgBackdropOption,
    tolerance: Float,
    showLogoFallback: Boolean,
    isSavingGallery: Boolean,
    onDismissError: () -> Unit,
    onSelectBackdrop: (BgBackdropOption) -> Unit,
    onRunAiRemove: () -> Unit,
    onSaveGallery: () -> Unit,
    onSharePng: () -> Unit,
    onToggleLogoFallback: () -> Unit,
    onToleranceChange: (Float) -> Unit,
    onRunSolidLogoRemove: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BgHeroBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.AutoFixHigh, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text(
                                "On-Device AI BG Remover",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Google ML Kit • No Login • Unlimited",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(CatGreenFg, CatGreenBg)
                    ) {
                        Text(
                            text = "FREE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = CatGreenFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!bgError.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = softTint(CatRedFg, CatRedBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bgError,
                                style = MaterialTheme.typography.bodySmall,
                                color = CatRedFg,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = CatRedFg, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                GradientPillButton(
                    text = when {
                        bgProcessing -> "Removing Background..."
                        !hasImage -> "Pick an image above first"
                        else -> "Remove Background (On-Device AI)"
                    },
                    leadingIcon = AppIcons.AutoFixHigh,
                    enabled = hasImage && !bgProcessing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_remove_bg_button"),
                    onClick = onRunAiRemove
                )

                    // Background Replacer Swatches & Save/Share Actions (shown once cutout is ready)
                    if (hasCutout) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Replace Background",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BgBackdropOption.entries.forEach { option ->
                                val isSelected = option == selectedBackdrop
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) softTint(RojPurple, Color(0xFFEEEBFF)) else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = if (isSelected) BorderStroke(1.5.dp, RojPurple) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("bg_backdrop_${option.id}"),
                                    onClick = { onSelectBackdrop(option) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .border(1.dp, Color(0x44000000), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (option == BgBackdropOption.TRANSPARENT) {
                                                TransparencyCheckerboard(modifier = Modifier.fillMaxSize())
                                            } else if (option.secondaryColorHex != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Brush.linearGradient(
                                                                listOf(Color(option.previewColorHex), Color(option.secondaryColorHex))
                                                            )
                                                        )
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(Color(option.previewColorHex))
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = if (option == BgBackdropOption.BLACK) Color.White else RojPurple,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            option.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) RojPurple else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSaveGallery,
                                enabled = !isSavingGallery && !bgProcessing,
                                colors = ButtonDefaults.buttonColors(containerColor = CatGreenFg),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("bg_save_gallery_button")
                            ) {
                                if (isSavingGallery) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Text("Save Gallery", maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = onSharePng,
                                enabled = !bgProcessing,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("bg_share_png_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share PNG", maxLines = 1)
                            }
                    }
                }
            }
        }

        // Expandable Legacy Solid-Color Logo Mode (Always Free, Offline, Login-free)
        RojCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleLogoFallback),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Solid-Color Logo Mode (Offline, Free)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "Best for plain white/solid logos & documents — works completely offline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onToggleLogoFallback) {
                        Text(if (showLogoFallback) "Hide" else "Open")
                    }
                }
                if (showLogoFallback) {
                    Spacer(Modifier.height(6.dp))
                    Text("Color tolerance: ${tolerance.toInt()}", style = MaterialTheme.typography.labelLarge)
                    Slider(value = tolerance, onValueChange = onToleranceChange, valueRange = 10f..110f)
                    OutlinedButton(
                        onClick = onRunSolidLogoRemove,
                        enabled = hasImage && !bgProcessing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("solid_bg_remove_button")
                    ) {
                        Icon(AppIcons.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Remove Solid Corner Background")
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cellPx = 10.dp.toPx().coerceAtLeast(6f)
        val cols = ceil(size.width / cellPx).toInt()
        val rows = ceil(size.height / cellPx).toInt()
        drawRect(color = CheckerLight)
        for (row in 0..rows) {
            for (col in 0..cols) {
                if ((row + col) % 2 == 1) {
                    drawRect(
                        color = CheckerDark,
                        topLeft = Offset(col * cellPx, row * cellPx),
                        size = Size(cellPx, cellPx)
                    )
                }
            }
        }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? =
    DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri, maxDim)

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
