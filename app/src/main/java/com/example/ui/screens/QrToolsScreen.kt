package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.QrHistoryEntity
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatQrBg
import com.example.ui.theme.CatQrFg
import com.example.ui.theme.softTint
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import com.example.ui.theme.AppIcons

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QrToolsScreen(
    initialTab: Int,
    history: List<QrHistoryEntity>,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddHistory: (String, String) -> Unit,
    onDeleteHistory: (Int) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    // CameraX lifecycle cleanup
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            try { cameraProvider?.unbindAll() } catch (_: Exception) {}
            try { analyzerExecutor.shutdown() } catch (_: Exception) {}
        }
    }

    // Camera permission
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }
    var scannedResult by remember { mutableStateOf<String?>(null) }

    // Generator state
    var qrMode by remember { mutableStateOf("Text") }
    var inputA by remember { mutableStateOf("https://rojkit.app") }
    var inputB by remember { mutableStateOf("") }
    var qrBitmap by remember { mutableStateOf(generateQrBitmap("https://rojkit.app")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "QR Tools",
            subtitle = "Scan & Generate • Offline ZXing",
            accentColor = CatQrFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatQrFg,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            listOf("Scanner", "Generator").forEachIndexed { idx, lbl ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(lbl) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (selectedTab == 0) {
                item {
                    RojCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!hasCameraPerm) {
                                Icon(AppIcons.QrCodeScanner, contentDescription = null, tint = CatQrFg, modifier = Modifier.size(48.dp))
                                Text("Camera permission needed to scan QR codes live.", style = MaterialTheme.typography.bodyMedium)
                                GradientPillButton(
                                    text = "Enable Camera Scanner",
                                    onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) }
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            val previewView = PreviewView(ctx)
                                            val mainExecutor = ContextCompat.getMainExecutor(ctx)
                                            val future = ProcessCameraProvider.getInstance(ctx)
                                            future.addListener({
                                                val provider = try {
                                                    future.get()
                                                } catch (_: Exception) {
                                                    return@addListener
                                                }
                                                cameraProvider = provider
                                                val preview = Preview.Builder().build().also {
                                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                                }
                                                val analysis = ImageAnalysis.Builder()
                                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                                    .build()
                                                val reader = MultiFormatReader()
                                                analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                                    try {
                                                        val yPlane = imageProxy.planes[0]
                                                        val buffer = yPlane.buffer
                                                        val width = imageProxy.width
                                                        val height = imageProxy.height
                                                        val rowStride = yPlane.rowStride
                                                        val pixelStride = yPlane.pixelStride
                                                        val data = if (pixelStride == 1 && rowStride == width) {
                                                            ByteArray(buffer.remaining()).also { buffer.get(it) }
                                                        } else {
                                                            val yBytes = ByteArray(width * height)
                                                            for (row in 0 until height) {
                                                                for (col in 0 until width) {
                                                                    val idx = row * rowStride + col * pixelStride
                                                                    if (idx < buffer.limit()) {
                                                                        yBytes[row * width + col] = buffer.get(idx)
                                                                    }
                                                                }
                                                            }
                                                            yBytes
                                                        }
                                                        val source = PlanarYUVLuminanceSource(
                                                            data,
                                                            width,
                                                            height,
                                                            0,
                                                            0,
                                                            width,
                                                            height,
                                                            false
                                                        )
                                                        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
                                                        val text = result.text
                                                        if (!text.isNullOrBlank()) {
                                                            mainExecutor.execute {
                                                                if (text != scannedResult) {
                                                                    scannedResult = text
                                                                    onAddHistory(text, "Scanned")
                                                                }
                                                            }
                                                        }
                                                    } catch (_: Exception) {
                                                        // No QR in this frame
                                                    } finally {
                                                        reader.reset()
                                                        imageProxy.close()
                                                    }
                                                }
                                                try {
                                                    provider.unbindAll()
                                                    provider.bindToLifecycle(
                                                        lifecycleOwner,
                                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                                        preview,
                                                        analysis
                                                    )
                                                } catch (_: Exception) {
                                                }
                                            }, mainExecutor)
                                            previewView
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text("Point your camera at any QR code", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            scannedResult?.let { value ->
                                Surface(shape = RoundedCornerShape(14.dp), color = softTint(CatQrFg, CatQrBg), modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(value, style = MaterialTheme.typography.bodyMedium, color = CatQrFg, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy", tint = CatQrFg)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    RojCard(Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Text", "URL", "Contact", "WiFi").forEach { mode ->
                                    FilterChip(
                                        selected = qrMode == mode,
                                        onClick = {
                                            if (qrMode != mode) {
                                                qrMode = mode
                                                if (mode == "Contact" || mode == "WiFi") {
                                                    if (inputA.startsWith("http")) inputA = ""
                                                } else if (mode == "URL" && inputA.isBlank()) {
                                                    inputA = "https://rojkit.app"
                                                }
                                                inputB = ""
                                            }
                                        },
                                        label = { Text(mode) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = inputA,
                                onValueChange = { inputA = it },
                                label = {
                                    Text(
                                        when (qrMode) {
                                            "URL" -> "https://example.com"
                                            "Contact" -> "Full Name"
                                            "WiFi" -> "Network Name (SSID)"
                                            else -> "Text content"
                                        }
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (qrMode == "Contact" || qrMode == "WiFi") {
                                OutlinedTextField(
                                    value = inputB,
                                    onValueChange = { inputB = it },
                                    label = { Text(if (qrMode == "Contact") "Phone / Email" else "WiFi Password") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            GradientPillButton(
                                text = "Generate QR Code",
                                leadingIcon = AppIcons.QrCode2,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val payload = when (qrMode) {
                                        "Contact" -> "BEGIN:VCARD\nVERSION:3.0\nFN:$inputA\nTEL:$inputB\nEND:VCARD"
                                        "WiFi" -> "WIFI:T:WPA;S:$inputA;P:$inputB;;"
                                        else -> inputA.trim()
                                    }
                                    if (payload.isNotBlank()) {
                                        qrBitmap = generateQrBitmap(payload)
                                        onAddHistory(payload, "Generated")
                                    }
                                }
                            )
                            qrBitmap?.let { bmp ->
                                Surface(shape = RoundedCornerShape(20.dp), color = Color.White, tonalElevation = 2.dp) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Generated QR code",
                                        modifier = Modifier.size(210.dp).padding(14.dp)
                                    )
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val file = withContext(Dispatchers.IO) {
                                                try {
                                                    val out = File(FileShareHelper.getExportsDir(context), "rojkit_qr.png")
                                                    FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                                    out
                                                } catch (_: Exception) {
                                                    null
                                                }
                                            }
                                            if (file != null) {
                                                FileShareHelper.shareFile(context, file, "image/png", "Share QR Code")
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CatQrFg),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share QR PNG")
                                }
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    Text("Recent QR Activity", style = MaterialTheme.typography.titleMedium)
                }
                items(history, key = { it.id }) { entry ->
                    RojCard(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.type, style = MaterialTheme.typography.labelSmall, color = CatQrFg)
                                Text(entry.payload, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                            }
                            IconButton(onClick = { clipboard.setText(AnnotatedString(entry.payload)) }) {
                                Icon(AppIcons.ContentCopy, contentDescription = "Copy")
                            }
                            IconButton(onClick = { onDeleteHistory(entry.id) }) {
                                Icon(AppIcons.DeleteOutline, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
    return try {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp
    } catch (_: Exception) {
        null
    }
}
