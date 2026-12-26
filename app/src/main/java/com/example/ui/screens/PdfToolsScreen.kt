package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.RojIconActionButton
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import com.example.ui.theme.AppIcons

@Composable
fun PdfToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var lastOutputFile by remember { mutableStateOf<File?>(null) }
    var selectedPdfUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageRangeText by remember { mutableStateOf("1-1") }
    var compressScale by remember { mutableFloatStateOf(0.6f) }
    var noteForPdfText by remember { mutableStateOf("Meeting Notes\n\n• Finalize Q1 roadmap\n• Share project summary PDF") }
    var extractedInfo by remember { mutableStateOf("") }

    val pickMultiplePdfs = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedPdfUris = uris
            statusMessage = "Selected ${uris.size} PDF file(s)."
            lastOutputFile = null
        }
    }

    val pickSinglePdf = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedPdfUris = listOf(uri)
            lastOutputFile = null
            isWorking = true
            scope.launch {
                val (bmp, info) = withContext(Dispatchers.IO) { inspectPdf(context, uri) }
                isWorking = false
                previewBitmap = bmp
                extractedInfo = info
                statusMessage = if (bmp != null) "Loaded PDF successfully." else info
            }
        }
    }

    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedImages = uris
            statusMessage = "Selected ${uris.size} image(s) to convert into PDF."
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
            title = "PDF Tools",
            subtitle = "Convert & Edit • Offline Android PDF",
            accentColor = CatRedFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatRedFg
        ) {
            listOf("Merge", "Split", "Compress", "Convert", "Info & Text").forEachIndexed { i, title ->
                Tab(
                    selected = selectedTab == i,
                    onClick = { selectedTab = i; statusMessage = null },
                    text = { Text(title, style = MaterialTheme.typography.titleSmall) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.MergeType, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("Merge Multiple PDFs", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Pick 2 or more PDFs via the system document picker and combine all pages into a single offline PDF.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RojOutlinedPillButton(
                                        text = if (selectedPdfUris.isEmpty()) "Select PDFs" else "Reselect (${selectedPdfUris.size})",
                                        leadingIcon = AppIcons.UploadFile,
                                        accentColor = CatRedFg,
                                        modifier = Modifier.weight(1f),
                                        onClick = { pickMultiplePdfs.launch(arrayOf("application/pdf")) }
                                    )
                                    if (selectedPdfUris.isNotEmpty()) {
                                        RojIconActionButton(
                                            icon = AppIcons.DeleteOutline,
                                            contentDescription = "Clear PDFs",
                                            accentColor = CatRedFg,
                                            onClick = { selectedPdfUris = emptyList(); statusMessage = null; lastOutputFile = null }
                                        )
                                    }
                                }
                                GradientPillButton(
                                    text = "Merge & Prepare PDF",
                                    enabled = selectedPdfUris.size >= 2 && !isWorking,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        isWorking = true
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO + NonCancellable) {
                                                mergePdfUris(context, selectedPdfUris)
                                            }
                                            isWorking = false
                                            lastOutputFile = out
                                            statusMessage = if (out != null) "Merged into ${out.name} (${out.length() / 1024} KB)" else "Could not merge selected PDFs."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.Description, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("Split / Extract Pages", style = MaterialTheme.typography.titleLarge)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RojOutlinedPillButton(
                                        text = if (selectedPdfUris.isEmpty()) "Select a PDF" else getFileDisplayName(context, selectedPdfUris.first()),
                                        leadingIcon = AppIcons.UploadFile,
                                        accentColor = CatRedFg,
                                        modifier = Modifier.weight(1f),
                                        onClick = { pickSinglePdf.launch(arrayOf("application/pdf")) }
                                    )
                                    if (selectedPdfUris.isNotEmpty()) {
                                        RojIconActionButton(
                                            icon = AppIcons.DeleteOutline,
                                            contentDescription = "Clear PDF",
                                            accentColor = CatRedFg,
                                            onClick = { selectedPdfUris = emptyList(); statusMessage = null; lastOutputFile = null }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = pageRangeText,
                                    onValueChange = { pageRangeText = it },
                                    label = { Text("Page range (e.g. 1-2)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GradientPillButton(
                                    text = "Extract Pages",
                                    enabled = selectedPdfUris.isNotEmpty() && !isWorking,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        isWorking = true
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO + NonCancellable) {
                                                splitPdfRange(context, selectedPdfUris.first(), pageRangeText)
                                            }
                                            isWorking = false
                                            lastOutputFile = out
                                            statusMessage = if (out != null) "Extracted PDF ready (${out.length() / 1024} KB)" else "Invalid page range or unreadable PDF."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                2 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.Compress, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("Compress PDF", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Re-render pages at a lower resolution ratio to reduce PDF size for easy sharing.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RojOutlinedPillButton(
                                        text = if (selectedPdfUris.isEmpty()) "Choose PDF" else getFileDisplayName(context, selectedPdfUris.first()),
                                        leadingIcon = AppIcons.UploadFile,
                                        accentColor = CatRedFg,
                                        modifier = Modifier.weight(1f),
                                        onClick = { pickSinglePdf.launch(arrayOf("application/pdf")) }
                                    )
                                    if (selectedPdfUris.isNotEmpty()) {
                                        RojIconActionButton(
                                            icon = AppIcons.DeleteOutline,
                                            contentDescription = "Clear PDF",
                                            accentColor = CatRedFg,
                                            onClick = { selectedPdfUris = emptyList(); statusMessage = null; lastOutputFile = null }
                                        )
                                    }
                                }
                                Text("Target quality scale: ${(compressScale * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                                Slider(
                                    value = compressScale,
                                    onValueChange = { compressScale = it },
                                    valueRange = 0.35f..0.9f
                                )
                                GradientPillButton(
                                    text = "Compress PDF",
                                    enabled = selectedPdfUris.isNotEmpty() && !isWorking,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        isWorking = true
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO + NonCancellable) {
                                                mergePdfUris(context, listOf(selectedPdfUris.first()), scale = compressScale, outName = "compressed_rojkit.pdf")
                                            }
                                            isWorking = false
                                            lastOutputFile = out
                                            statusMessage = if (out != null) "Compressed to ${out.length() / 1024} KB" else "Compression failed."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                3 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.AddPhotoAlternate, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("Images to PDF", style = MaterialTheme.typography.titleLarge)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    RojOutlinedPillButton(
                                        text = if (selectedImages.isEmpty()) "Pick Photos" else "Reselect (${selectedImages.size})",
                                        leadingIcon = AppIcons.AddPhotoAlternate,
                                        accentColor = CatRedFg,
                                        modifier = Modifier.weight(1f),
                                        onClick = { pickImages.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                                    )
                                    if (selectedImages.isNotEmpty()) {
                                        RojIconActionButton(
                                            icon = AppIcons.DeleteOutline,
                                            contentDescription = "Clear photos",
                                            accentColor = CatRedFg,
                                            onClick = { selectedImages = emptyList(); statusMessage = null; lastOutputFile = null }
                                        )
                                    }
                                }
                                GradientPillButton(
                                    text = "Convert Photos to PDF",
                                    enabled = selectedImages.isNotEmpty() && !isWorking,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        isWorking = true
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO + NonCancellable) {
                                                imagesToPdf(context, selectedImages)
                                            }
                                            isWorking = false
                                            lastOutputFile = out
                                            statusMessage = if (out != null) "Created ${out.name} (${out.length() / 1024} KB)" else "Conversion failed."
                                        }
                                    }
                                )
                            }
                        }
                    }
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.PictureAsPdf, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("Text to PDF Document", style = MaterialTheme.typography.titleLarge)
                                OutlinedTextField(
                                    value = noteForPdfText,
                                    onValueChange = { noteForPdfText = it },
                                    minLines = 4,
                                    label = { Text("Document text") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GradientPillButton(
                                    text = "Export Text as PDF",
                                    enabled = noteForPdfText.isNotBlank() && !isWorking,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        isWorking = true
                                        scope.launch {
                                            val out = withContext(Dispatchers.IO) {
                                                textToPdf(context, noteForPdfText)
                                            }
                                            isWorking = false
                                            lastOutputFile = out
                                            statusMessage = if (out != null) "Exported ${out.name} (${out.length() / 1024} KB)" else "Could not export text as PDF."
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                4 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(AppIcons.TextSnippet, contentDescription = null, tint = CatRedFg, modifier = Modifier.size(34.dp))
                                Text("PDF Inspector & Page Preview", style = MaterialTheme.typography.titleLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { pickSinglePdf.launch(arrayOf("application/pdf")) },
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Text(if (previewBitmap == null) "Open PDF Document" else "Reselect PDF")
                                    }
                                    if (previewBitmap != null) {
                                        OutlinedButton(
                                            onClick = { previewBitmap = null; extractedInfo = "" },
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                }
                                previewBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "PDF page 1 preview",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(260.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                                if (extractedInfo.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = softTint(CatRedFg, CatRedBg),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            extractedInfo,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isWorking) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = CatRedFg, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("Processing PDF on device...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            statusMessage?.let { msg ->
                item {
                    RojCard(modifier = Modifier.fillMaxWidth(), containerColor = softTint(CatRedFg, CatRedBg)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(msg, style = MaterialTheme.typography.titleSmall, color = CatRedFg)
                            val outFile = lastOutputFile
                            if (outFile != null && outFile.exists()) {
                                Button(
                                    onClick = {
                                        FileShareHelper.shareFile(
                                            context,
                                            outFile,
                                            "application/pdf",
                                            "Share PDF"
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CatRedFg)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share / Save PDF")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun getFileDisplayName(context: Context, uri: Uri): String {
    return try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && idx >= 0) {
                cursor.getString(idx)?.takeIf { it.isNotBlank() }
            } else null
        } ?: uri.lastPathSegment ?: "document.pdf"
    } catch (_: Exception) {
        uri.lastPathSegment ?: "document.pdf"
    }
}

private fun inspectPdf(context: Context, uri: Uri): Pair<Bitmap?, String> {
    val name = getFileDisplayName(context, uri)
    val tempFile = File(context.cacheDir, "inspect_temp.pdf")
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    var page: PdfRenderer.Page? = null
    return try {
        val stream = context.contentResolver.openInputStream(uri) ?: return null to "Could not open PDF stream."
        stream.use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        }
        pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        val count = renderer.pageCount
        if (count <= 0) return null to "This PDF has no readable pages."
        page = renderer.openPage(0)
        val w = page.width
        val h = page.height
        val bmp = Bitmap.createBitmap(w.coerceIn(1, 1200), h.coerceIn(1, 1600), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(AndroidColor.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bmp to "File: $name\nPages: $count\nSize: ${tempFile.length() / 1024} KB\nPage 1 Dimensions: ${w}×${h} pt"
    } catch (_: OutOfMemoryError) {
        null to "PDF page is too large to preview on this device."
    } catch (e: Exception) {
        null to "Could not read PDF: ${e.localizedMessage ?: "Unsupported file"}"
    } finally {
        try { page?.close() } catch (_: Exception) {}
        try { renderer?.close() } catch (_: Exception) {}
        try { pfd?.close() } catch (_: Exception) {}
        try { tempFile.delete() } catch (_: Exception) {}
    }
}

private fun mergePdfUris(
    context: Context,
    uris: List<Uri>,
    scale: Float = 1.0f,
    outName: String = "merged_rojkit.pdf"
): File? {
    val outDoc = PdfDocument()
    return try {
        var pageNum = 1
        uris.forEachIndexed { idx, uri ->
            val temp = File(context.cacheDir, "merge_in_$idx.pdf")
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                val stream = context.contentResolver.openInputStream(uri) ?: return@forEachIndexed
                stream.use { input ->
                    FileOutputStream(temp).use { out -> input.copyTo(out) }
                }
                pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                for (i in 0 until renderer.pageCount) {
                    var srcPage: PdfRenderer.Page? = null
                    var bmp: Bitmap? = null
                    try {
                        srcPage = renderer.openPage(i)
                        val targetW = (srcPage.width * scale).toInt().coerceIn(100, 1600)
                        val targetH = (srcPage.height * scale).toInt().coerceIn(100, 1600)
                        bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(AndroidColor.WHITE)
                        srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val pageInfo = PdfDocument.PageInfo.Builder(targetW, targetH, pageNum++).create()
                        val outPage = outDoc.startPage(pageInfo)
                        outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                        outDoc.finishPage(outPage)
                    } finally {
                        try { srcPage?.close() } catch (_: Exception) {}
                        try { bmp?.recycle() } catch (_: Exception) {}
                    }
                }
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
                try { temp.delete() } catch (_: Exception) {}
            }
        }
        if (pageNum == 1) return null
        val outFile = File(FileShareHelper.getExportsDir(context), outName)
        FileOutputStream(outFile).use { outDoc.writeTo(it) }
        outFile
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    } finally {
        try { outDoc.close() } catch (_: Exception) {}
    }
}

private fun splitPdfRange(context: Context, uri: Uri, rangeStr: String): File? {
    val parts = rangeStr.trim().split("-")
    val start = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return null
    val end = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: start
    if (start < 1 || end < start) return null
    val temp = File(context.cacheDir, "split_in.pdf")
    var pfd: ParcelFileDescriptor? = null
    var renderer: PdfRenderer? = null
    val outDoc = PdfDocument()
    return try {
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        stream.use { input ->
            FileOutputStream(temp).use { out -> input.copyTo(out) }
        }
        pfd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY)
        renderer = PdfRenderer(pfd)
        if (renderer.pageCount <= 0 || start > renderer.pageCount) return null
        val clampedEnd = end.coerceAtMost(renderer.pageCount)
        var outIdx = 1
        for (i in (start - 1) until clampedEnd) {
            var page: PdfRenderer.Page? = null
            var bmp: Bitmap? = null
            try {
                page = renderer.openPage(i)
                val targetW = page.width.coerceIn(100, 1600)
                val targetH = page.height.coerceIn(100, 1600)
                bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(AndroidColor.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                val outPage = outDoc.startPage(PdfDocument.PageInfo.Builder(targetW, targetH, outIdx++).create())
                outPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                outDoc.finishPage(outPage)
            } finally {
                try { page?.close() } catch (_: Exception) {}
                try { bmp?.recycle() } catch (_: Exception) {}
            }
        }
        if (outIdx == 1) return null
        val outFile = File(FileShareHelper.getExportsDir(context), "split_rojkit.pdf")
        FileOutputStream(outFile).use { outDoc.writeTo(it) }
        outFile
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    } finally {
        try { outDoc.close() } catch (_: Exception) {}
        try { renderer?.close() } catch (_: Exception) {}
        try { pfd?.close() } catch (_: Exception) {}
        try { temp.delete() } catch (_: Exception) {}
    }
}

private fun decodePdfSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1600): Bitmap? {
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

private fun imagesToPdf(context: Context, uris: List<Uri>): File? {
    val doc = PdfDocument()
    return try {
        var pageNum = 1
        uris.forEach { uri ->
            val bmp = decodePdfSampledBitmap(context, uri, maxDim = 1600) ?: return@forEach
            try {
                if (bmp.width <= 0 || bmp.height <= 0) return@forEach
                val pageW = 595
                val pageH = 842
                val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum++).create())
                val canvas: Canvas = page.canvas
                canvas.drawColor(AndroidColor.WHITE)
                val ratio = minOf((pageW - 40f) / bmp.width, (pageH - 40f) / bmp.height)
                val drawW = bmp.width * ratio
                val drawH = bmp.height * ratio
                val left = (pageW - drawW) / 2f
                val top = (pageH - drawH) / 2f
                val dst = android.graphics.RectF(left, top, left + drawW, top + drawH)
                canvas.drawBitmap(bmp, null, dst, null)
                doc.finishPage(page)
            } finally {
                try { bmp.recycle() } catch (_: Exception) {}
            }
        }
        if (pageNum == 1) return null
        val outFile = File(FileShareHelper.getExportsDir(context), "images_rojkit.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        outFile
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    } finally {
        try { doc.close() } catch (_: Exception) {}
    }
}

private fun textToPdf(context: Context, text: String): File? {
    val doc = PdfDocument()
    return try {
        val pageW = 595
        val pageH = 842
        val marginX = 44f
        val maxWidth = pageW - marginX * 2f
        val paint = Paint().apply {
            color = AndroidColor.BLACK
            textSize = 13f
            isAntiAlias = true
        }
        val wrappedLines = mutableListOf<String>()
        text.lines().forEach { rawLine ->
            if (rawLine.isEmpty()) {
                wrappedLines.add("")
                return@forEach
            }
            val words = rawLine.split(" ")
            val current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.clear().append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        wrappedLines.add(current.toString())
                        current.clear()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current.append(word)
                    } else {
                        var chunk = ""
                        for (ch in word) {
                            if (paint.measureText(chunk + ch) > maxWidth && chunk.isNotEmpty()) {
                                wrappedLines.add(chunk)
                                chunk = ch.toString()
                            } else {
                                chunk += ch
                            }
                        }
                        if (chunk.isNotEmpty()) current.append(chunk)
                    }
                }
            }
            if (current.isNotEmpty()) wrappedLines.add(current.toString())
        }
        if (wrappedLines.isEmpty()) wrappedLines.add("")

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var y = 60f
        wrappedLines.forEach { line ->
            if (y > 790f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                y = 60f
            }
            page.canvas.drawText(line, marginX, y, paint)
            y += 20f
        }
        doc.finishPage(page)
        val outFile = File(FileShareHelper.getExportsDir(context), "note_rojkit.pdf")
        FileOutputStream(outFile).use { doc.writeTo(it) }
        outFile
    } catch (_: Exception) {
        null
    } finally {
        try { doc.close() } catch (_: Exception) {}
    }
}
