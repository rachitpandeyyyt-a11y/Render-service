package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatTealBg
import com.example.ui.theme.CatTealFg
import com.example.ui.theme.softTint
import com.example.util.ApkExtractorHelper
import com.example.util.InstalledApkInfo
import com.example.util.VideoCompressHandle
import com.example.util.VideoCompressionPreset
import com.example.util.VideoCompressionResult
import com.example.util.VideoCompressorHelper
import com.example.util.VideoSourceMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MediaApkToolsScreen(
    initialTab: Int,
    isFavorite: Boolean,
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
            title = "Media & APK",
            subtitle = if (selectedTab == 0) "Video Compressor • On-Device" else "APK Extractor • Zero Permissions",
            accentColor = CatTealFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatTealFg
        ) {
            listOf("Video Compressor", "APK Extractor").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, style = MaterialTheme.typography.titleSmall) },
                    modifier = Modifier.testTag("media_apk_tab_$idx")
                )
            }
        }

        when (selectedTab) {
            0 -> VideoCompressorTab()
            else -> ApkExtractorTab()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoCompressorTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceMeta by remember { mutableStateOf<VideoSourceMetadata?>(null) }
    var selectedPreset by remember { mutableStateOf(VideoCompressionPreset.HD_720) }
    var muteAudio by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var progressPct by remember { mutableIntStateOf(0) }
    var activeHandle by remember { mutableStateOf<VideoCompressHandle?>(null) }
    var compressResult by remember { mutableStateOf<VideoCompressionResult?>(null) }
    var statusMessage by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { activeHandle?.cancel() }
    }

    val videoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                errorMessage = null
                statusMessage = ""
                compressResult = null
                sourceMeta = VideoCompressorHelper.readVideoMetadata(context, uri)
            }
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(AppIcons.Movie, contentDescription = null, tint = CatTealFg, modifier = Modifier.size(28.dp))
                        Column(Modifier.weight(1f)) {
                            Text("On-Device Video Compressor", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Uses Media3 hardware encoder + zero storage permissions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        enabled = !isCompressing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_video_button")
                    ) {
                        Icon(AppIcons.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (sourceMeta == null) "Pick Video from Gallery" else "Choose Different Video")
                    }

                    sourceMeta?.let { meta ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = softTint(CatTealFg, CatTealBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(meta.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    buildString {
                                        if (meta.width > 0 && meta.height > 0) append("${meta.width}×${meta.height} • ")
                                        append(VideoCompressorHelper.formatDuration(meta.durationMs))
                                        if (meta.sizeBytes > 0) append(" • ${formatMbLabel(meta.sizeBytes)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CatTealFg
                                )
                            }
                        }

                        Text("Target Quality & Size", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VideoCompressionPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = selectedPreset == preset,
                                    onClick = { if (!isCompressing) selectedPreset = preset },
                                    label = { Text(preset.label) },
                                    modifier = Modifier.testTag("video_preset_${preset.shortSidePx}")
                                )
                            }
                        }
                        Text(
                            selectedPreset.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = muteAudio,
                                onCheckedChange = { if (!isCompressing) muteAudio = it }
                            )
                            Text("Remove audio track (even smaller file)", style = MaterialTheme.typography.bodyMedium)
                        }

                        if (!isCompressing) {
                            GradientPillButton(
                                text = "Compress Video Now",
                                leadingIcon = AppIcons.Compress,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_video_compress_button"),
                                onClick = {
                                    errorMessage = null
                                    statusMessage = ""
                                    compressResult = null
                                    progressPct = 0
                                    isCompressing = true
                                    activeHandle = VideoCompressorHelper.startCompression(
                                        context = context,
                                        source = meta,
                                        preset = selectedPreset,
                                        muteAudio = muteAudio,
                                        onProgress = { pct -> progressPct = pct },
                                        onSuccess = { res ->
                                            isCompressing = false
                                            activeHandle = null
                                            compressResult = res
                                        },
                                        onFailure = { err ->
                                            isCompressing = false
                                            activeHandle = null
                                            errorMessage = err
                                        }
                                    )
                                }
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Compressing video...", style = MaterialTheme.typography.labelLarge, color = CatTealFg)
                                    Text("$progressPct%", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                                LinearProgressIndicator(
                                    progress = { progressPct / 100f },
                                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                                    color = CatTealFg
                                )
                                OutlinedButton(
                                    onClick = {
                                        activeHandle?.cancel()
                                        activeHandle = null
                                        isCompressing = false
                                        statusMessage = "Compression cancelled."
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Cancel")
                                }
                            }
                        }
                    }

                    errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = CatRedFg)
                    }
                    if (statusMessage.isNotEmpty()) {
                        Text(statusMessage, style = MaterialTheme.typography.bodySmall, color = CatTealFg)
                    }
                }
            }
        }

        compressResult?.let { res ->
            item {
                val origBytes = sourceMeta?.sizeBytes ?: 0L
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(50), color = softTint(CatGreenFg, CatGreenBg)) {
                            Text(
                                text = if (res.savedPercent > 0) "Saved ${res.savedPercent}% space!" else "Compression Complete",
                                color = CatGreenFg,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Text(
                            text = if (origBytes > 0) {
                                "Before: ${formatMbLabel(origBytes)}  ->  After: ${formatMbLabel(res.outputBytes)}"
                            } else {
                                "Compressed size: ${formatMbLabel(res.outputBytes)}"
                            },
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val saved = VideoCompressorHelper.saveVideoToGallery(context, res.outputFile)
                                        statusMessage = saved.fold(
                                            onSuccess = { "Saved to $it" },
                                            onFailure = { it.message ?: "Save failed" }
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CatGreenFg),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(AppIcons.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Gallery")
                            }
                            OutlinedButton(
                                onClick = {
                                    FileShareHelper.shareFile(context, res.outputFile, "video/mp4", "Share Compressed Video")
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share MP4")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkExtractorTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apps by remember { mutableStateOf<List<InstalledApkInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("USER") } // USER, ALL, SYSTEM
    var statusBanner by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            isLoading = true
            apps = ApkExtractorHelper.loadLaunchableApps(context)
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val filtered = remember(apps, query, filterMode) {
        val q = query.trim().lowercase()
        apps.filter { app ->
            val matchesFilter = when (filterMode) {
                "USER" -> !app.isSystemApp
                "SYSTEM" -> app.isSystemApp
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                app.appName.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            RojCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Launchable Apps (${filtered.size})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Play-compliant launcher query • Extracts base.apk safely.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { reload() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh apps")
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search app or package name...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apk_search_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("USER" to "User Apps", "ALL" to "All", "SYSTEM" to "System").forEach { (key, label) ->
                            FilterChip(
                                selected = filterMode == key,
                                onClick = { filterMode = key },
                                label = { Text(label) }
                            )
                        }
                    }

                    if (statusBanner.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(12.dp), color = softTint(CatGreenFg, CatGreenBg)) {
                            Text(
                                statusBanner,
                                style = MaterialTheme.typography.bodySmall,
                                color = CatGreenFg,
                                modifier = Modifier.fillMaxWidth().padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Scanning launchable apps...")
                }
            }
        } else if (filtered.isEmpty()) {
            item {
                RojCard(Modifier.fillMaxWidth()) {
                    Text(
                        "No matching launchable apps found.",
                        modifier = Modifier.padding(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.packageName }) { app ->
                ApkRowCard(
                    app = app,
                    onSaveDownloads = {
                        scope.launch {
                            val res = ApkExtractorHelper.saveApkToDownloads(context, app)
                            statusBanner = res.fold(
                                onSuccess = { "${app.appName} saved -> $it" },
                                onFailure = { it.message ?: "Extraction failed" }
                            )
                        }
                    },
                    onShareApk = {
                        scope.launch {
                            val res = ApkExtractorHelper.extractToCache(context, app)
                            res.onSuccess { file ->
                                statusBanner = "Ready to share ${file.name}"
                                FileShareHelper.shareFile(
                                    context,
                                    file,
                                    "application/vnd.android.package-archive",
                                    "Share ${app.appName} APK"
                                )
                            }.onFailure { err ->
                                statusBanner = err.message ?: "Share failed"
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ApkRowCard(
    app: InstalledApkInfo,
    onSaveDownloads: () -> Unit,
    onShareApk: () -> Unit
) {
    val context = LocalContext.current
    val iconBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val drawable = context.packageManager.getApplicationIcon(app.packageName)
                if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    drawable.bitmap.asImageBitmap()
                } else {
                    val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    drawable.setBounds(0, 0, 96, 96)
                    drawable.draw(canvas)
                    bmp.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    RojCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(softTint(CatTealFg, CatTealBg)),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap!!,
                        contentDescription = app.appName,
                        modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Icon(AppIcons.AndroidApk, contentDescription = null, tint = CatTealFg)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val splitTag = if (app.splitCount > 0) " • Base + ${app.splitCount} splits" else ""
                Text(
                    "v${app.versionName} • ${formatMbLabel(app.apkSizeBytes)}$splitTag",
                    style = MaterialTheme.typography.labelSmall,
                    color = CatTealFg
                )
            }
            IconButton(onClick = onSaveDownloads) {
                Icon(AppIcons.SaveAlt, contentDescription = "Save APK to Downloads", tint = CatTealFg)
            }
            IconButton(onClick = onShareApk) {
                Icon(Icons.Rounded.Share, contentDescription = "Share APK", tint = CatTealFg)
            }
        }
    }
}

private fun formatMbLabel(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.2f MB", mb)
    else String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
}
