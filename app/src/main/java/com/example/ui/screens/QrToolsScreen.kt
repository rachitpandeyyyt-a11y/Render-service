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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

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
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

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
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, tint = CatQrFg, modifier = Modifier.size(48.dp))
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
                                            val executor = Executors.newSingleThreadExecutor()
                                            val future = ProcessCameraProvider.getInstance(ctx)
                                            future.addListener({
                                                val provider = future.get()
                                                val preview = Preview.Builder().build().also {
                                                    it.setSurfaceProvider(previewView.surfaceProvider)
                                                }
                                                val analysis = ImageAnalysis.Builder()
                                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                                    .build()
                                                val reader = MultiFormatReader()
                                                analysis.setAnalyzer(executor) { imageProxy ->
                                                    try {
                                                        val buffer = imageProxy.planes[0].buffer
                                                        val data = ByteArray(buffer.remaining())
                                                        buffer.get(data)
                                                        val source = PlanarYUVLuminanceSource(
                                                            data,
                                                            imageProxy.width,
                                                            imageProxy.height,
                                                            0,
                                                            0,
                                                            imageProxy.width,
                                                            imageProxy.height,
                                                            false
                                                        )
                                                        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
                                                        if (result.text != scannedResult) {
                                                            scannedResult = result.text
                                                            onAddHistory(result.text, "Scanned")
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
                                            }, ContextCompat.getMainExecutor(ctx))
                                            previewView
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Text("Point your camera at any QR code", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            scannedResult?.let { value ->
                                Surface(shape = RoundedCornerShape(14.dp), color = CatQrBg, modifier = Modifier.fillMaxWidth()) {
                                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(value, style = MaterialTheme.typography.bodyMedium, color = CatQrFg, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { clipboard.setText(AnnotatedString(value)) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = CatQrFg)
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
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Text", "URL", "Contact", "WiFi").forEach { mode ->
                                    FilterChip(selected = qrMode == mode, onClick = { qrMode = mode }, label = { Text(mode) })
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
                                leadingIcon = Icons.Rounded.QrCode2,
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
                                        val file = File(FileShareHelper.getExportsDir(context), "rojkit_qr.png")
                                        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                                        FileShareHelper.shareFile(context, file, "image/png", "Share QR Code")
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
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy")
                            }
                            IconButton(onClick = { onDeleteHistory(entry.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete")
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
