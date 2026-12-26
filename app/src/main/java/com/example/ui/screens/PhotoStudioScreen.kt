package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BgBackdropOption
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatPinkBg
import com.example.ui.theme.CatPinkFg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import com.example.util.DocumentAndImageHelpers
import com.example.util.InstaGridLayout
import com.example.util.InstaGridTile
import com.example.util.PassportAndGridHelper
import com.example.util.PassportPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun PhotoStudioScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onRemoveBackgroundOnDevice: suspend (Bitmap) -> Result<Bitmap>,
    onCompositeBackdrop: suspend (Bitmap, BgBackdropOption) -> Bitmap?,
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri>,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Passport & Grid",
            subtitle = if (selectedTab == 0) "Passport Print Sheet • Offline" else "Instagram Grid Splitter • Offline",
            accentColor = CatPinkFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatPinkFg
        ) {
            listOf("Passport Photo", "Insta Grid Maker").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.testTag("photo_studio_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> PassportPhotoTab(
                onRemoveBackgroundOnDevice = onRemoveBackgroundOnDevice,
                onCompositeBackdrop = onCompositeBackdrop,
                onSaveToGallery = onSaveToGallery
            )
            else -> InstaGridTab(onSaveToGallery = onSaveToGallery)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PassportPhotoTab(
    onRemoveBackgroundOnDevice: suspend (Bitmap) -> Result<Bitmap>,
    onCompositeBackdrop: suspend (Bitmap, BgBackdropOption) -> Bitmap?,
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var preset by remember { mutableStateOf(PassportPreset.INDIA_STD) }
    var copies by remember { mutableIntStateOf(6) }
    var zoom by remember { mutableFloatStateOf(1.0f) }
    var verticalBias by remember { mutableFloatStateOf(0.0f) }
    var showBorder by remember { mutableStateOf(true) }
    var showCutGuides by remember { mutableStateOf(true) }
    var isProcessingBg by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf<String?>(null) }

    val studioBgColors = listOf(
        "Pure White" to AndroidColor.WHITE,
        "Passport Blue" to AndroidColor.rgb(214, 234, 252),
        "Soft Grey" to AndroidColor.rgb(235, 238, 242),
        "Cream" to AndroidColor.rgb(252, 248, 236)
    )
    var selectedStudioBg by remember { mutableIntStateOf(AndroidColor.WHITE) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                errMsg = null
                statusMsg = ""
                val bmp = withContext(Dispatchers.IO) {
                    DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri, maxDim = 1600)
                }
                if (bmp != null) {
                    rawBitmap = bmp
                    workingBitmap = bmp
                    cutoutBitmap = null
                } else {
                    errMsg = "Could not load selected portrait."
                }
            }
        }
    }

    val renderedSingle = remember(workingBitmap, preset, zoom, verticalBias, showBorder, selectedStudioBg) {
        workingBitmap?.let {
            PassportAndGridHelper.renderSinglePassportPhoto(
                source = it,
                preset = preset,
                zoom = zoom,
                verticalOffsetFraction = verticalBias,
                borderColorArgb = if (showBorder) AndroidColor.rgb(200, 204, 215) else null,
                backdropFillArgb = selectedStudioBg
            )
        }
    }

    val renderedSheet = remember(renderedSingle, preset, copies, showCutGuides) {
        renderedSingle?.let {
            PassportAndGridHelper.renderPassportA4Sheet(it, preset, copies, showCutGuides)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isProcessingBg && !isExporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("passport_pick_photo_button")
                    ) {
                        Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (rawBitmap == null) "Choose Portrait Photo" else "Change Portrait Photo")
                    }

                    if (renderedSingle != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                Text("Single (${preset.shortLabel})", style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(6.dp))
                                Image(
                                    bitmap = renderedSingle.asImageBitmap(),
                                    contentDescription = "Single passport preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .height(148.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                )
                            }
                            if (renderedSheet != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                                    Text("A4 Print Sheet ($copies×)", style = MaterialTheme.typography.labelMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Image(
                                        bitmap = renderedSheet.asImageBitmap(),
                                        contentDescription = "A4 print sheet preview",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .height(148.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val src = rawBitmap ?: return@OutlinedButton
                                scope.launch {
                                    isProcessingBg = true
                                    errMsg = null
                                    statusMsg = ""
                                    val cut = onRemoveBackgroundOnDevice(src)
                                    cut.onSuccess { fg ->
                                        cutoutBitmap = fg
                                        workingBitmap = fg
                                        statusMsg = "Studio background removed! Pick backdrop color below."
                                    }.onFailure { e ->
                                        errMsg = e.message ?: "Background removal failed."
                                    }
                                    isProcessingBg = false
                                }
                            },
                            enabled = !isProcessingBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isProcessingBg) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Cleaning studio background...")
                            } else {
                                Icon(AppIcons.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Auto Replace Background (AI Studio)")
                            }
                        }

                        if (cutoutBitmap != null) {
                            Text("Studio Backdrop", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                studioBgColors.forEach { (label, argb) ->
                                    val selected = selectedStudioBg == argb
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) softTint(CatPinkFg, CatPinkBg) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, if (selected) CatPinkFg else MaterialTheme.colorScheme.outlineVariant),
                                        onClick = { selectedStudioBg = argb }
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                Modifier.size(16.dp).clip(CircleShape).background(Color(argb))
                                                    .border(1.dp, Color(0x44000000), CircleShape)
                                            )
                                            Text(label, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (renderedSingle != null) {
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Passport Size", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PassportPreset.entries.forEach { p ->
                                FilterChip(
                                    selected = preset == p,
                                    onClick = { preset = p },
                                    label = { Text(p.label) }
                                )
                            }
                        }

                        Text("Copies on A4 Sheet", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 4, 6, 8, 12).forEach { c ->
                                FilterChip(
                                    selected = copies == c,
                                    onClick = { copies = c },
                                    label = { Text("${c}x") }
                                )
                            }
                        }

                        Text("Zoom: ${String.format(java.util.Locale.US, "%.1fx", zoom)}", style = MaterialTheme.typography.labelMedium)
                        Slider(value = zoom, onValueChange = { zoom = it }, valueRange = 0.85f..1.8f)

                        Text("Vertical Position", style = MaterialTheme.typography.labelMedium)
                        Slider(value = verticalBias, onValueChange = { verticalBias = it }, valueRange = -0.3f..0.3f)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = showBorder, onCheckedChange = { showBorder = it })
                            Text("Photo border", modifier = Modifier.weight(1f))
                            Checkbox(checked = showCutGuides, onCheckedChange = { showCutGuides = it })
                            Text("Cut guides")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val target = renderedSheet ?: return@Button
                                    scope.launch {
                                        isExporting = true
                                        val res = onSaveToGallery(context, target, "RojKit_Passport_A4_${System.currentTimeMillis()}")
                                        statusMsg = res.fold(
                                            onSuccess = { "A4 sheet saved to Pictures/RojKit!" },
                                            onFailure = { it.message ?: "Save failed" }
                                        )
                                        isExporting = false
                                    }
                                },
                                enabled = !isExporting,
                                colors = ButtonDefaults.buttonColors(containerColor = CatGreenFg),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Save Sheet PNG", maxLines = 1)
                            }
                            GradientPillButton(
                                text = "Print / Share PDF",
                                leadingIcon = AppIcons.PictureAsPdf,
                                enabled = !isExporting,
                                modifier = Modifier.weight(1.1f),
                                onClick = {
                                    val target = renderedSheet ?: return@GradientPillButton
                                    scope.launch {
                                        isExporting = true
                                        val pdf = PassportAndGridHelper.createPassportSheetPdf(context, target)
                                        isExporting = false
                                        if (pdf != null) {
                                            statusMsg = "Ready: ${pdf.name}"
                                            FileShareHelper.shareFile(context, pdf, "application/pdf", "Share / Print Passport A4 PDF")
                                        } else {
                                            errMsg = "Could not create PDF."
                                        }
                                    }
                                }
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = onSaveToGallery(context, renderedSingle, "RojKit_Passport_Single_${System.currentTimeMillis()}")
                                    statusMsg = res.fold(
                                        onSuccess = { "Single HD photo saved to Pictures/RojKit!" },
                                        onFailure = { it.message ?: "Save failed" }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(AppIcons.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Single Passport Photo (${renderedSingle.width}×${renderedSingle.height})")
                        }

                        errMsg?.let { Text(it, color = CatRedFg, style = MaterialTheme.typography.bodySmall) }
                        if (statusMsg.isNotEmpty()) Text(statusMsg, color = CatGreenFg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstaGridTab(
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var layout by remember { mutableStateOf(InstaGridLayout.GRID_3X3) }
    var reverseOrder by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf("") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                statusMsg = ""
                sourceBitmap = withContext(Dispatchers.IO) {
                    DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri, maxDim = 2200)
                }
            }
        }
    }

    val tiles: List<InstaGridTile> = remember(sourceBitmap, layout, reverseOrder) {
        sourceBitmap?.let { PassportAndGridHelper.splitIntoInstaGrid(it, layout, reverseOrderForIg = reverseOrder) }
            ?: emptyList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("insta_grid_pick_button")
                    ) {
                        Icon(AppIcons.GridOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (sourceBitmap == null) "Pick Photo for Insta Grid" else "Choose Another Photo")
                    }

                    Text("Grid Size", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InstaGridLayout.entries.forEach { g ->
                            FilterChip(
                                selected = layout == g,
                                onClick = { layout = g },
                                label = { Text(g.label) }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = reverseOrder, onCheckedChange = { reverseOrder = it })
                        Text("Number tiles in Instagram upload order (#1 bottom-right)", style = MaterialTheme.typography.bodySmall)
                    }

                    if (tiles.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (r in 0 until layout.rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for (c in 0 until layout.cols) {
                                        val tile = tiles[r * layout.cols + c]
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(6.dp))
                                        ) {
                                            Image(
                                                bitmap = tile.bitmap.asImageBitmap(),
                                                contentDescription = "Tile ${tile.postOrderNumber}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xBB161428),
                                                modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                            ) {
                                                Text(
                                                    "#${tile.postOrderNumber}",
                                                    color = Color.White,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GradientPillButton(
                            text = if (isSaving) "Saving ${tiles.size} tiles..." else "Save All ${tiles.size} Tiles to Gallery",
                            leadingIcon = AppIcons.SaveAlt,
                            enabled = !isSaving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("insta_grid_save_all_button"),
                            onClick = {
                                scope.launch {
                                    isSaving = true
                                    statusMsg = ""
                                    val stamp = System.currentTimeMillis() / 1000L
                                    var savedCount = 0
                                    // Save in upload order 1..N so gallery shows #1 -> #N cleanly
                                    tiles.sortedBy { it.postOrderNumber }.forEach { t ->
                                        val res = onSaveToGallery(
                                            context,
                                            t.bitmap,
                                            "RojKit_Grid_${stamp}_${String.format(java.util.Locale.US, "%02d", t.postOrderNumber)}"
                                        )
                                        if (res.isSuccess) savedCount++
                                    }
                                    statusMsg = "Saved $savedCount/${tiles.size} tiles to Pictures/RojKit! Post #1 -> #${tiles.size} in order."
                                    isSaving = false
                                }
                            }
                        )

                        OutlinedButton(
                            onClick = {
                                val firstTile = tiles.minByOrNull { it.postOrderNumber } ?: return@OutlinedButton
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        val f = File(FileShareHelper.getExportsDir(context), "insta_tile_1.png")
                                        FileOutputStream(f).use { firstTile.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                        f
                                    }
                                    FileShareHelper.shareFile(context, file, "image/png", "Share Tile #1 to Instagram")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Tile #1 First")
                        }
                    }

                    if (statusMsg.isNotEmpty()) {
                        Text(statusMsg, color = CatGreenFg, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
