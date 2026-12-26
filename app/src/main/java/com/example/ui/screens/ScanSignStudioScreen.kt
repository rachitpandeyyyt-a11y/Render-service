package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import androidx.core.content.ContextCompat
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.RojIconActionButton
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatIndigoBg
import com.example.ui.theme.CatIndigoFg
import com.example.ui.theme.RojBadgeRed
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.example.util.DocumentAndImageHelpers
import com.example.util.SignatureStroke
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ScanSignStudioScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onSavePngToGallery: suspend (Context, Bitmap, String) -> Result<Uri>,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Scan & Sign",
            subtitle = "OCR, Bill/ID PDF & Signature Pad",
            accentColor = CatIndigoFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatIndigoFg,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            listOf("OCR Text", "Bill & ID PDF", "Signature").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
                    modifier = Modifier.testTag("scansign_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> OcrScannerTab()
            1 -> BillAndIdPdfMakerTab()
            else -> SignaturePadTab(onSavePngToGallery = onSavePngToGallery)
        }
    }
}

@Composable
private fun OcrScannerTab() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var extractedText by remember { mutableStateOf("") }
    var isScanning by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun scanBitmap(bmp: Bitmap) {
        sourceBitmap = bmp
        isScanning = true
        statusMsg = null
        scope.launch {
            val res = DocumentAndImageHelpers.extractTextFromBitmap(bmp)
            isScanning = false
            res.onSuccess { text ->
                extractedText = text
                statusMsg = "Extracted ${text.length} characters (${text.lines().size} lines)."
            }.onFailure { err ->
                statusMsg = err.message ?: "No text found."
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri) }
                if (bmp != null) scanBitmap(bmp) else statusMsg = "Could not load selected photo."
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingCameraUri
        if (saved && uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri) }
                if (bmp != null) scanBitmap(bmp) else statusMsg = "Could not read captured photo."
            }
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val (_, uri) = DocumentAndImageHelpers.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Camera permission is needed to take a photo.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (_, uri) = DocumentAndImageHelpers.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ocr_scanner_tab"),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Photo to Text (Offline OCR)",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = CatIndigoFg
                    )
                    Text(
                        "Extract printed text from receipts, books, notes, cards, or signs completely offline.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val preview = sourceBitmap
                    if (preview != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = "OCR source image",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                            if (isScanning) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0x88141028)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = Color.White)
                                }
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        GradientPillButton(
                            text = if (preview == null) "Pick Photo" else "Reselect",
                            leadingIcon = AppIcons.AddPhotoAlternate,
                            modifier = Modifier.weight(1f),
                            testTag = "ocr_pick_photo_btn",
                            onClick = {
                                galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                        RojOutlinedPillButton(
                            text = "Camera",
                            leadingIcon = AppIcons.CameraAlt,
                            accentColor = CatIndigoFg,
                            modifier = Modifier.weight(1f),
                            testTag = "ocr_camera_btn",
                            onClick = { launchCamera() }
                        )
                        if (preview != null) {
                            RojIconActionButton(
                                icon = AppIcons.DeleteOutline,
                                contentDescription = "Clear photo",
                                accentColor = RojBadgeRed,
                                testTag = "ocr_clear_photo_btn",
                                onClick = {
                                    sourceBitmap = null
                                    statusMsg = "Photo cleared. Pick or capture a new one."
                                }
                            )
                        }
                    }

                    if (!statusMsg.isNullOrBlank()) {
                        Text(statusMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CatIndigoFg)
                    }
                }
            }
        }

        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Extracted Text",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    OutlinedTextField(
                        value = extractedText,
                        onValueChange = { extractedText = it },
                        placeholder = { Text("Recognized text will appear here. You can edit before copying or saving to PDF.") },
                        minLines = 5,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ocr_result_field")
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RojOutlinedPillButton(
                            text = "Copy",
                            leadingIcon = AppIcons.ContentCopy,
                            enabled = extractedText.isNotBlank(),
                            accentColor = CatIndigoFg,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (extractedText.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(extractedText))
                                    Toast.makeText(context, "Copied text!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        RojOutlinedPillButton(
                            text = "Share",
                            leadingIcon = Icons.Rounded.Share,
                            enabled = extractedText.isNotBlank(),
                            accentColor = CatIndigoFg,
                            modifier = Modifier.weight(1f),
                            onClick = { FileShareHelper.shareText(context, extractedText, "Share OCR Text") }
                        )
                        GradientPillButton(
                            text = "PDF",
                            leadingIcon = AppIcons.PictureAsPdf,
                            enabled = extractedText.isNotBlank(),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    val pdf = DocumentAndImageHelpers.createOcrTextPdf(context, "Scanned Text", extractedText)
                                    if (pdf != null) {
                                        FileShareHelper.shareFile(context, pdf, "application/pdf", "Save / Share OCR PDF")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BillAndIdPdfMakerTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var mode by remember { mutableIntStateOf(0) } // 0 = Bills/Receipts, 1 = ID Card Front+Back
    var bwEnhance by remember { mutableStateOf(true) }
    var isBuilding by remember { mutableStateOf(false) }

    // Bill state
    var billTitle by remember { mutableStateOf("") }
    var billTotal by remember { mutableStateOf("") }
    var billNotes by remember { mutableStateOf("") }
    val billPhotos = remember { mutableStateListOf<Bitmap>() }

    // ID Card state
    var idTitle by remember { mutableStateOf("ID Card Copy") }
    var frontBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var backBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pickSlot by remember { mutableIntStateOf(0) } // 0=front, 1=back

    var lastPdf by remember { mutableStateOf<File?>(null) }

    val multiBillPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    uris.mapNotNull { DocumentAndImageHelpers.decodeBitmapCorrectly(context, it, maxDim = 1400) }
                }
                billPhotos.addAll(loaded)
                lastPdf = null
            }
        }
    }

    val idPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri, maxDim = 1400)
                }
                if (bmp != null) {
                    if (pickSlot == 0) frontBitmap = bmp else backBitmap = bmp
                    lastPdf = null
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("bill_id_pdf_tab"),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                FilterChip(
                    selected = mode == 0,
                    onClick = { mode = 0; lastPdf = null },
                    leadingIcon = { Icon(AppIcons.Receipt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("Bills & Receipts") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = mode == 1,
                    onClick = { mode = 1; lastPdf = null },
                    leadingIcon = { Icon(AppIcons.Badge, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = { Text("ID Card (1-Page)") },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Crisp B&W Scan Filter", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text("Sharpens ink & boosts contrast for clear bills/IDs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = bwEnhance, onCheckedChange = { bwEnhance = it })
                }
            }
        }

        if (mode == 0) {
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = billTitle,
                            onValueChange = { billTitle = it },
                            label = { Text("Vendor / Bill Title") },
                            placeholder = { Text("e.g., Medical Store Bill / Office Lunch") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = billTotal,
                            onValueChange = { billTotal = it },
                            label = { Text("Date / Total Amount (optional)") },
                            placeholder = { Text("e.g., 23 Dec • ₹1,450") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = billNotes,
                            onValueChange = { billNotes = it },
                            label = { Text("Items / Notes (optional)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (billPhotos.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(billPhotos) { idx, bmp ->
                                    Box(
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    ) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Bill photo ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        IconButton(
                                            onClick = {
                                                billPhotos.removeAt(idx)
                                                lastPdf = null
                                            },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xCC161229)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Remove bill photo ${idx + 1}",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            RojOutlinedPillButton(
                                text = if (billPhotos.isEmpty()) "Add Bill Photos" else "Add / Reselect (${billPhotos.size})",
                                leadingIcon = Icons.Rounded.Add,
                                accentColor = CatIndigoFg,
                                testTag = "bill_add_photos_btn",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    multiBillPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            if (billPhotos.isNotEmpty()) {
                                RojIconActionButton(
                                    icon = AppIcons.DeleteOutline,
                                    contentDescription = "Clear bill photos",
                                    accentColor = RojBadgeRed,
                                    testTag = "bill_clear_photos_btn",
                                    onClick = { billPhotos.clear(); lastPdf = null }
                                )
                            }
                        }

                        GradientPillButton(
                            text = if (isBuilding) "Generating PDF..." else "Create Bill PDF",
                            leadingIcon = AppIcons.PictureAsPdf,
                            enabled = !isBuilding && (billPhotos.isNotEmpty() || billTitle.isNotBlank() || billNotes.isNotBlank()),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "generate_bill_pdf_btn",
                            onClick = {
                                isBuilding = true
                                scope.launch {
                                    lastPdf = DocumentAndImageHelpers.createBillPdf(
                                        context = context,
                                        title = billTitle,
                                        metaLine = billTotal,
                                        notes = billNotes,
                                        photos = billPhotos.toList(),
                                        bwEnhance = bwEnhance
                                    )
                                    isBuilding = false
                                }
                            }
                        )
                    }
                }
            }
        } else {
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = idTitle,
                            onValueChange = { idTitle = it },
                            label = { Text("Document Header") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            IdSlotCard(
                                label = "Front Side",
                                bitmap = frontBitmap,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickSlot = 0
                                    idPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onClear = { frontBitmap = null; lastPdf = null }
                            )
                            IdSlotCard(
                                label = "Back Side",
                                bitmap = backBitmap,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    pickSlot = 1
                                    idPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onClear = { backBitmap = null; lastPdf = null }
                            )
                        }
                        GradientPillButton(
                            text = if (isBuilding) "Generating PDF..." else "Create Front+Back PDF",
                            leadingIcon = AppIcons.PictureAsPdf,
                            enabled = !isBuilding && (frontBitmap != null || backBitmap != null),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "generate_id_pdf_btn",
                            onClick = {
                                isBuilding = true
                                scope.launch {
                                    lastPdf = DocumentAndImageHelpers.createIdCardPdf(
                                        context = context,
                                        titleLabel = idTitle,
                                        frontBitmap = frontBitmap,
                                        backBitmap = backBitmap,
                                        bwEnhance = bwEnhance
                                    )
                                    isBuilding = false
                                }
                            }
                        )
                    }
                }
            }
        }

        val ready = lastPdf
        if (ready != null) {
            item {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "PDF Ready: ${ready.name} (${ready.length() / 1024} KB)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = CatIndigoFg
                        )
                        Button(
                            onClick = { FileShareHelper.shareFile(context, ready, "application/pdf", "Share / Save PDF") },
                            colors = ButtonDefaults.buttonColors(containerColor = RojPurple),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Save / Share PDF")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IdSlotCard(
    label: String,
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = softTint(CatIndigoFg, CatIndigoBg),
        border = BorderStroke(1.dp, CatIndigoFg.copy(alpha = 0.25f)),
        modifier = modifier.height(136.dp)
    ) {
        if (bitmap != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "$label - tap to reselect",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (onClear != null) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC161229)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear $label",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
                Surface(
                    color = Color(0xBB161229),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp)
                ) {
                    Text(
                        "$label • Reselect",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(AppIcons.AddPhotoAlternate, contentDescription = null, tint = CatIndigoFg, modifier = Modifier.size(28.dp))
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CatIndigoFg)
            }
        }
    }
}

@Composable
private fun SignaturePadTab(
    onSavePngToGallery: suspend (Context, Bitmap, String) -> Result<Uri>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val strokes = remember { mutableStateListOf<SignatureStroke>() }
    var activePoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var selectedColor by remember { mutableStateOf(Color(0xFF141830)) }
    var strokeWidth by remember { mutableFloatStateOf(7f) }
    var stampPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var stampedResult by remember { mutableStateOf<Bitmap?>(null) }
    var stampStatus by remember { mutableStateOf<String?>(null) }

    val inkSwatches = remember {
        listOf(
            "Midnight" to Color(0xFF141830),
            "Royal Blue" to Color(0xFF1D4ED8),
            "RojPurple" to Color(0xFF5B47E0),
            "Crimson" to Color(0xFFBE123C)
        )
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { DocumentAndImageHelpers.decodeBitmapCorrectly(context, uri, maxDim = 1600) }
                if (bmp != null) {
                    stampPhoto = bmp
                    stampedResult = null
                    stampStatus = "Tap anywhere on the photo below to stamp your signature."
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("signature_pad_tab"),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Draw Signature",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = CatIndigoFg
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            inkSwatches.forEach { (name, color) ->
                                val isSel = selectedColor == color
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(if (isSel) 3.dp else 1.dp, if (isSel) RojPurple else Color.White, CircleShape)
                                        .clickable { selectedColor = color },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSel) Icon(Icons.Rounded.Check, contentDescription = name, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    // Smooth Signature Canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(selectedColor, strokeWidth) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        activePoints = listOf(start.x to start.y)
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val p = change.position
                                        val cx = p.x.coerceIn(0f, size.width.toFloat())
                                        val cy = p.y.coerceIn(0f, size.height.toFloat())
                                        activePoints = activePoints + (cx to cy)
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            strokes.add(SignatureStroke(activePoints, selectedColor.toArgb(), strokeWidth))
                                            activePoints = emptyList()
                                        }
                                    },
                                    onDragCancel = { activePoints = emptyList() }
                                )
                            }
                            .testTag("signature_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subtle baseline guide
                            drawLine(
                                color = Color(0xFFE2E8F0),
                                start = Offset(24f, size.height * 0.76f),
                                end = Offset(size.width - 24f, size.height * 0.76f),
                                strokeWidth = 2f
                            )
                            fun drawOne(points: List<Pair<Float, Float>>, col: Color, width: Float) {
                                if (points.isEmpty()) return
                                val path = Path()
                                path.moveTo(points[0].first, points[0].second)
                                if (points.size == 1) {
                                    path.lineTo(points[0].first + 0.5f, points[0].second + 0.5f)
                                } else {
                                    for (i in 1 until points.size - 1) {
                                        val (x1, y1) = points[i]
                                        val (x2, y2) = points[i + 1]
                                        path.quadraticTo(x1, y1, (x1 + x2) / 2f, (y1 + y2) / 2f)
                                    }
                                    val last = points.last()
                                    path.lineTo(last.first, last.second)
                                }
                                drawPath(
                                    path = path,
                                    color = col,
                                    style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                            strokes.forEach { s -> drawOne(s.points, Color(s.colorArgb), s.widthPx) }
                            if (activePoints.isNotEmpty()) {
                                drawOne(activePoints, selectedColor, strokeWidth)
                            }
                        }
                        if (strokes.isEmpty() && activePoints.isEmpty()) {
                            Text(
                                "Sign cleanly inside the box",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Pen ${strokeWidth.toInt()}px", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            value = strokeWidth,
                            onValueChange = { strokeWidth = it },
                            valueRange = 3f..16f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RojOutlinedPillButton(
                            text = "Undo",
                            leadingIcon = AppIcons.Undo,
                            enabled = strokes.isNotEmpty(),
                            accentColor = CatIndigoFg,
                            modifier = Modifier.weight(1f),
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
                        )
                        RojOutlinedPillButton(
                            text = "Clear",
                            leadingIcon = AppIcons.DeleteOutline,
                            enabled = strokes.isNotEmpty(),
                            accentColor = RojBadgeRed,
                            modifier = Modifier.weight(1f),
                            onClick = { strokes.clear(); stampedResult = null }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                val bmp = DocumentAndImageHelpers.renderSignatureBitmap(strokes.toList(), canvasSize.width, canvasSize.height)
                                if (bmp != null) {
                                    scope.launch {
                                        val res = onSavePngToGallery(context, bmp, "RojKit_Signature_${System.currentTimeMillis()}")
                                        res.onSuccess {
                                            Toast.makeText(context, "Transparent PNG saved to Pictures/RojKit!", Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            enabled = strokes.isNotEmpty() && canvasSize.width > 0,
                            colors = ButtonDefaults.buttonColors(containerColor = RojPurple),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(AppIcons.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save PNG")
                        }
                        OutlinedButton(
                            onClick = {
                                val bmp = DocumentAndImageHelpers.renderSignatureBitmap(strokes.toList(), canvasSize.width, canvasSize.height)
                                if (bmp != null) {
                                    scope.launch {
                                        val file = withContext(Dispatchers.IO) {
                                            val out = File(FileShareHelper.getExportsDir(context), "signature_${System.currentTimeMillis()}.png")
                                            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                            out
                                        }
                                        FileShareHelper.shareFile(context, file, "image/png", "Share Signature PNG")
                                    }
                                }
                            },
                            enabled = strokes.isNotEmpty() && canvasSize.width > 0,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share PNG")
                        }
                    }
                }
            }
        }

        // Stamp onto a Photo / Bill
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Stamp Signature on Photo",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = CatIndigoFg
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        RojOutlinedPillButton(
                            text = if (stampPhoto == null) "Pick Document Photo" else "Reselect Photo",
                            leadingIcon = AppIcons.Draw,
                            enabled = strokes.isNotEmpty(),
                            accentColor = CatIndigoFg,
                            testTag = "stamp_pick_photo_btn",
                            modifier = Modifier.weight(1f),
                            onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        )
                        if (stampPhoto != null) {
                            RojIconActionButton(
                                icon = AppIcons.DeleteOutline,
                                contentDescription = "Clear photo",
                                accentColor = RojBadgeRed,
                                testTag = "stamp_clear_photo_btn",
                                onClick = {
                                    stampPhoto = null
                                    stampedResult = null
                                    stampStatus = null
                                }
                            )
                        }
                    }
                    val activePhoto = stampedResult ?: stampPhoto
                    if (activePhoto != null && strokes.isNotEmpty()) {
                        var imgBox by remember { mutableStateOf(IntSize.Zero) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .onSizeChanged { imgBox = it }
                                .pointerInput(stampPhoto, strokes.size) {
                                    detectTapGestures { tap ->
                                        val base = stampPhoto ?: return@detectTapGestures
                                        val sig = DocumentAndImageHelpers.renderSignatureBitmap(strokes.toList(), canvasSize.width, canvasSize.height)
                                            ?: return@detectTapGestures
                                        val mapped = DocumentAndImageHelpers.mapFitViewPointToBitmapPixel(
                                            tap.x, tap.y, imgBox.width.toFloat(), imgBox.height.toFloat(), base.width, base.height
                                        )
                                        if (mapped != null) {
                                            stampedResult = DocumentAndImageHelpers.stampSignatureOnBitmap(
                                                base = base,
                                                signature = sig,
                                                xFraction = mapped.first.toFloat() / base.width.toFloat(),
                                                yFraction = mapped.second.toFloat() / base.height.toFloat()
                                            )
                                            stampStatus = "Signature stamped! Save or share below."
                                        }
                                    }
                                }
                        ) {
                            Image(
                                bitmap = activePhoto.asImageBitmap(),
                                contentDescription = "Document with signature",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    }
                    if (!stampStatus.isNullOrBlank()) {
                        Text(stampStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CatIndigoFg)
                    }
                    val stamped = stampedResult
                    if (stamped != null) {
                        Button(
                            onClick = {
                                scope.launch {
                                    onSavePngToGallery(context, stamped, "RojKit_Signed_${System.currentTimeMillis()}")
                                        .onSuccess { Toast.makeText(context, "Signed photo saved to Gallery!", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RojPurple),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(AppIcons.SaveAlt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Save Signed Photo to Gallery")
                        }
                    }
                }
            }
        }
    }
}
