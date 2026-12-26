package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.RojOutlinedPillButton
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatIndigoBg
import com.example.ui.theme.CatIndigoFg
import com.example.ui.theme.RojBadgeRed
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.softTint
import com.example.util.ApkBinaryPatcher
import com.example.util.Web2ApkBuilder
import com.example.util.Web2ApkResult
import com.example.util.WebAppConfig
import java.io.FileInputStream
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Web2ApkBuildState(
    val isBuilding: Boolean = false,
    val progressPercent: Int = 0,
    val statusLabel: String = "",
    val error: String? = null,
    val result: Web2ApkResult? = null,
    val savedLocation: String? = null
)

/**
 * Process-scoped holder so APK generation continues safely across rotations
 * or brief navigation changes instead of cancelling mid-build.
 */
private object Web2ApkJobHolder {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(Web2ApkBuildState())
    val state: StateFlow<Web2ApkBuildState> = _state.asStateFlow()

    fun startBuild(context: Context, config: WebAppConfig, customIcon: Bitmap?) {
        if (_state.value.isBuilding) return
        val appCtx = context.applicationContext
        _state.value = Web2ApkBuildState(
            isBuilding = true,
            progressPercent = 4,
            statusLabel = "Starting package builder..."
        )
        val iconCopy = customIcon?.let { src ->
            runCatching { src.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }
        scope.launch {
            try {
                val res = Web2ApkBuilder.buildApk(
                    context = appCtx,
                    rawConfig = config,
                    customIcon = iconCopy,
                    onProgress = { pct, label ->
                        _state.value = _state.value.copy(
                            isBuilding = true,
                            progressPercent = pct,
                            statusLabel = label
                        )
                    }
                )
                _state.value = Web2ApkBuildState(
                    isBuilding = false,
                    progressPercent = 100,
                    statusLabel = "APK generated successfully",
                    result = res
                )
            } catch (e: Exception) {
                _state.value = Web2ApkBuildState(
                    isBuilding = false,
                    progressPercent = 0,
                    error = e.message ?: "Could not build APK package."
                )
            } finally {
                if (iconCopy != null && !iconCopy.isRecycled) {
                    iconCopy.recycle()
                }
            }
        }
    }

    fun setSavedLocation(location: String) {
        _state.value = _state.value.copy(savedLocation = location)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }
}

private val THEME_COLOR_PRESETS = listOf(
    "#6D5DF6" to "Violet",
    "#2563EB" to "Royal Blue",
    "#0D9488" to "Teal",
    "#16A34A" to "Emerald",
    "#EA580C" to "Sunset",
    "#E11D48" to "Rose",
    "#1E293B" to "Slate",
    "#7C3AED" to "Iris"
)

@Composable
fun Web2ApkStudioScreen(
    initialTab: Int = 0,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val buildState by Web2ApkJobHolder.state.collectAsStateWithLifecycle()

    var activeSection by remember { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    // Core config state (15+ customizations)
    var appName by remember { mutableStateOf("My Web App") }
    var websiteUrl by remember { mutableStateOf("https://example.com") }
    var packageName by remember { mutableStateOf("com.rojkit.mywebapp") }
    var packageEditedManually by remember { mutableStateOf(false) }
    var versionName by remember { mutableStateOf("1.0.0") }
    var versionCode by remember { mutableIntStateOf(1) }

    var themeColorHex by remember { mutableStateOf("#6D5DF6") }
    var customHexInput by remember { mutableStateOf("#6D5DF6") }
    var statusBarDarkIcons by remember { mutableStateOf(false) }
    var orientation by remember { mutableStateOf("portrait") }
    var fullscreen by remember { mutableStateOf(false) }
    var showToolbar by remember { mutableStateOf(true) }
    var darkModeHint by remember { mutableStateOf(false) }

    var splashEnabled by remember { mutableStateOf(true) }
    var splashSubtitle by remember { mutableStateOf("Powered by Web App") }
    var splashDurationMs by remember { mutableStateOf(1100f) }

    var showProgressBar by remember { mutableStateOf(true) }
    var pullToRefresh by remember { mutableStateOf(true) }
    var jsEnabled by remember { mutableStateOf(true) }
    var domStorageEnabled by remember { mutableStateOf(true) }
    var zoomControls by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var cacheMode by remember { mutableStateOf("default") }
    var keepScreenOn by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(true) }
    var openExternalInBrowser by remember { mutableStateOf(true) }
    var fileUploadsEnabled by remember { mutableStateOf(true) }
    var allowHttp by remember { mutableStateOf(true) }
    var customUserAgent by remember { mutableStateOf("") }

    var customIconBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val decoded = decodeIconSample(context, uri, 256)
                withContext(Dispatchers.Main) {
                    if (decoded != null) {
                        customIconBitmap = decoded
                        Toast.makeText(context, "App icon updated!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not load selected image.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri: Uri? ->
        val res = buildState.result ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(res.file).use { it.copyTo(out) }
                    } ?: error("Stream unavailable")
                }.isSuccess
                withContext(Dispatchers.Main) {
                    if (ok) {
                        Web2ApkJobHolder.setSavedLocation("Saved to chosen folder")
                        Toast.makeText(context, "APK saved successfully!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not write APK file.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    LaunchedEffect(appName) {
        if (!packageEditedManually) {
            packageName = ApkBinaryPatcher.sanitizePackageName("", appName)
        }
    }

    val themeComposeColor = remember(themeColorHex) {
        Color(Web2ApkBuilder.parseColorSafe(themeColorHex))
    }

    val currentConfig = WebAppConfig(
        appName = appName.trim().ifBlank { "My Web App" },
        url = websiteUrl.trim().ifBlank { "https://example.com" },
        packageName = ApkBinaryPatcher.sanitizePackageName(packageName, appName),
        versionName = versionName.trim().ifBlank { "1.0.0" },
        versionCode = versionCode.coerceAtLeast(1),
        themeColorHex = themeColorHex,
        statusBarDarkIcons = statusBarDarkIcons,
        orientation = orientation,
        fullscreen = fullscreen,
        showToolbar = showToolbar,
        showProgressBar = showProgressBar,
        pullToRefresh = pullToRefresh,
        splashEnabled = splashEnabled,
        splashSubtitle = splashSubtitle.trim(),
        splashDurationMs = splashDurationMs.toInt().coerceIn(400, 4000),
        jsEnabled = jsEnabled,
        domStorageEnabled = domStorageEnabled,
        zoomControls = zoomControls,
        desktopMode = desktopMode,
        cacheMode = cacheMode,
        keepScreenOn = keepScreenOn,
        confirmExit = confirmExit,
        openExternalInBrowser = openExternalInBrowser,
        customUserAgent = customUserAgent.trim(),
        fileUploadsEnabled = fileUploadsEnabled,
        darkModeHint = darkModeHint,
        allowHttp = allowHttp
    )

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Web2APK Studio",
            subtitle = "Turn any website into an Android app",
            accentColor = CatIndigoFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("web2apk_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live App Preview Card
            item(key = "preview_card") {
                LiveWebAppPreviewCard(
                    appName = currentConfig.appName,
                    url = currentConfig.normalizedUrl(),
                    packageName = currentConfig.packageName,
                    versionName = currentConfig.versionName,
                    versionCode = currentConfig.versionCode,
                    themeColor = themeComposeColor,
                    customIcon = customIconBitmap,
                    showToolbar = showToolbar,
                    showProgressBar = showProgressBar,
                    splashEnabled = splashEnabled,
                    orientation = orientation,
                    onPickIcon = {
                        iconPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onResetIcon = { customIconBitmap = null }
                )
            }

            // Section Switcher Tabs
            item(key = "section_tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tabs = listOf("Basic", "Design", "Behavior")
                    tabs.forEachIndexed { idx, label ->
                        val selected = activeSection == idx
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("web2apk_tab_$idx"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) RojPurple else MaterialTheme.colorScheme.surface,
                            border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            onClick = { activeSection = idx }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Section Content
            when (activeSection) {
                0 -> {
                    item(key = "basic_card") {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SectionHeader(title = "App Identity", badge = "5 Options")
                                OutlinedTextField(
                                    value = appName,
                                    onValueChange = { if (it.length <= 30) appName = it },
                                    label = { Text("App Name") },
                                    placeholder = { Text("e.g. Daily News") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("web2apk_app_name")
                                )
                                OutlinedTextField(
                                    value = websiteUrl,
                                    onValueChange = { websiteUrl = it },
                                    label = { Text("Website URL") },
                                    placeholder = { Text("https://example.com") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("web2apk_url")
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "wikipedia.org",
                                        "github.com",
                                        "youtube.com",
                                        "openai.com"
                                    ).forEach { sample ->
                                        FilterChip(
                                            selected = websiteUrl.contains(sample, ignoreCase = true),
                                            onClick = { websiteUrl = "https://$sample" },
                                            label = { Text(sample) },
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = packageName,
                                    onValueChange = {
                                        packageEditedManually = true
                                        packageName = it
                                    },
                                    label = { Text("Package Name") },
                                    supportingText = { Text("Unique ID on Android (e.g. com.rojkit.myapp)") },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                packageEditedManually = false
                                                packageName = ApkBinaryPatcher.sanitizePackageName("", appName)
                                            }
                                        ) {
                                            Icon(
                                                Icons.Rounded.Refresh,
                                                contentDescription = "Auto-generate package name"
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("web2apk_package_name")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = versionName,
                                        onValueChange = { if (it.length <= 16) versionName = it },
                                        label = { Text("Version Name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        modifier = Modifier.height(56.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        ) {
                                            IconButton(
                                                onClick = { versionCode = (versionCode - 1).coerceAtLeast(1) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Text("−", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                            }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("Code", style = MaterialTheme.typography.labelSmall)
                                                Text(
                                                    "$versionCode",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                                )
                                            }
                                            IconButton(
                                                onClick = { versionCode = (versionCode + 1).coerceAtMost(999) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Add, contentDescription = "Increase version code")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "design_card") {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                SectionHeader(title = "Icon & Theme", badge = "8 Options")

                                // Icon Picker with clear Reselect & Reset controls
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            iconPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("web2apk_pick_icon")
                                    ) {
                                        Icon(AppIcons.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (customIconBitmap == null) "Pick App Icon" else "Reselect Icon")
                                    }
                                    if (customIconBitmap != null) {
                                        OutlinedButton(
                                            onClick = { customIconBitmap = null },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("web2apk_reset_icon")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Reset icon", modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Reset")
                                        }
                                    }
                                }

                                Text("Theme Color", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    THEME_COLOR_PRESETS.forEach { (hex, label) ->
                                        val selected = themeColorHex.equals(hex, ignoreCase = true)
                                        val color = Color(Web2ApkBuilder.parseColorSafe(hex))
                                        Box(
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                                .border(
                                                    width = if (selected) 3.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onBackground else Color.White.copy(alpha = 0.4f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    themeColorHex = hex
                                                    customHexInput = hex
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "$label selected",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = customHexInput,
                                    onValueChange = { raw ->
                                        val v = raw.trim().take(7)
                                        customHexInput = v
                                        if (v.matches(Regex("#?[0-9A-Fa-f]{6}"))) {
                                            themeColorHex = if (v.startsWith("#")) v.uppercase(Locale.US) else "#${v.uppercase(Locale.US)}"
                                        }
                                    },
                                    label = { Text("Custom Theme HEX") },
                                    placeholder = { Text("#6D5DF6") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Orientation", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("portrait" to "Portrait", "landscape" to "Landscape", "auto" to "Auto").forEach { (id, label) ->
                                        FilterChip(
                                            selected = orientation == id,
                                            onClick = { orientation = id },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = softTint(RojPurple, RojPurpleSoft),
                                                selectedLabelColor = RojPurple
                                            ),
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                }

                                Text("Status Bar Icons", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = !statusBarDarkIcons,
                                        onClick = { statusBarDarkIcons = false },
                                        label = { Text("Light Icons") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                    FilterChip(
                                        selected = statusBarDarkIcons,
                                        onClick = { statusBarDarkIcons = true },
                                        label = { Text("Dark Icons") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }

                                ToggleSettingRow("Show Top Toolbar", "App bar with back, reload & share buttons", showToolbar) { showToolbar = it }
                                ToggleSettingRow("Fullscreen Mode", "Immersive view hiding system bars", fullscreen) { fullscreen = it }
                                ToggleSettingRow("Dark Mode Hint", "Ask supported websites for dark theme", darkModeHint) { darkModeHint = it }
                                ToggleSettingRow("Branded Splash Screen", "Animated launch screen with icon & subtitle", splashEnabled) { splashEnabled = it }

                                AnimatedVisibility(visible = splashEnabled) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = splashSubtitle,
                                            onValueChange = { if (it.length <= 42) splashSubtitle = it },
                                            label = { Text("Splash Subtitle") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        val secText = String.format(Locale.US, "%.1fs", splashDurationMs / 1000f)
                                        Text(
                                            "Splash Duration: $secText",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Slider(
                                            value = splashDurationMs,
                                            onValueChange = { splashDurationMs = it },
                                            valueRange = 400f..4000f,
                                            colors = SliderDefaults.colors(thumbColor = RojPurple, activeTrackColor = RojPurple)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "behavior_card") {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SectionHeader(title = "Web & Behavior", badge = "12 Options")
                                ToggleSettingRow("Loading Progress Bar", "Thin colored bar at top while pages load", showProgressBar) { showProgressBar = it }
                                ToggleSettingRow("Pull to Refresh", "Swipe down to reload current page", pullToRefresh) { pullToRefresh = it }
                                ToggleSettingRow("JavaScript Enabled", "Required for modern interactive websites", jsEnabled) { jsEnabled = it }
                                ToggleSettingRow("DOM Storage & Sessions", "Keep logins, carts & saved site preferences", domStorageEnabled) { domStorageEnabled = it }
                                ToggleSettingRow("Pinch Zoom Controls", "Enable zoom gestures on web pages", zoomControls) { zoomControls = it }
                                ToggleSettingRow("Desktop Site Mode", "Request desktop layout by default", desktopMode) { desktopMode = it }
                                ToggleSettingRow("File Uploads", "Allow file & photo selection forms inside site", fileUploadsEnabled) { fileUploadsEnabled = it }
                                ToggleSettingRow("Keep Screen On", "Prevent screen timeout while viewing app", keepScreenOn) { keepScreenOn = it }
                                ToggleSettingRow("Confirm Before Exit", "Show prompt before closing on back press", confirmExit) { confirmExit = it }
                                ToggleSettingRow("External Links in Browser", "Open third-party domains outside the app", openExternalInBrowser) { openExternalInBrowser = it }
                                ToggleSettingRow("Allow HTTP Websites", "Support non-HTTPS local or older sites", allowHttp) { allowHttp = it }

                                Text("Cache Strategy", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf(
                                        "default" to "Default",
                                        "offline_first" to "Offline-First",
                                        "no_cache" to "Always Fresh"
                                    ).forEach { (id, label) ->
                                        FilterChip(
                                            selected = cacheMode == id,
                                            onClick = { cacheMode = id },
                                            label = { Text(label) },
                                            modifier = Modifier.height(48.dp)
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = customUserAgent,
                                    onValueChange = { customUserAgent = it },
                                    label = { Text("Custom User-Agent (Optional)") },
                                    placeholder = { Text("Leave blank for standard browser UA") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // Build Button + Progress
            item(key = "build_action") {
                RojCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (buildState.isBuilding) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = RojPurple
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        buildState.statusLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        "${buildState.progressPercent}% complete",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (buildState.progressPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                color = RojPurple
                            )
                        } else {
                            GradientPillButton(
                                text = if (buildState.result == null) "Generate APK Package" else "Rebuild APK Package",
                                leadingIcon = AppIcons.SaveAlt,
                                testTag = "web2apk_build_button",
                                onClick = {
                                    val urlTrim = websiteUrl.trim()
                                    if (appName.isBlank()) {
                                        Toast.makeText(context, "Please enter an App Name.", Toast.LENGTH_SHORT).show()
                                    } else if (urlTrim.isBlank() || !urlTrim.contains('.')) {
                                        Toast.makeText(context, "Please enter a valid website URL.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Web2ApkJobHolder.clearError()
                                        Web2ApkJobHolder.startBuild(context, currentConfig, customIconBitmap)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (!buildState.error.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RojBadgeRed.copy(alpha = 0.12f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = buildState.error ?: "",
                                    color = RojBadgeRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Export / Ready Card
            val builtResult = buildState.result
            if (builtResult != null && !buildState.isBuilding) {
                item(key = "export_card") {
                    AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(softTint(CatGreenFg, CatGreenBg)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Ready",
                                            tint = CatGreenFg
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${builtResult.appName} v${builtResult.versionName}",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                        )
                                        val kbText = String.format(Locale.US, "%.1f KB", builtResult.sizeBytes / 1024.0)
                                        Text(
                                            text = "${builtResult.packageName} • $kbText • Signed APK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (!buildState.savedLocation.isNullOrBlank()) {
                                    Text(
                                        text = "Saved: ${buildState.savedLocation}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = CatGreenFg
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GradientPillButton(
                                        text = "Save APK",
                                        leadingIcon = AppIcons.SaveAlt,
                                        testTag = "web2apk_save_downloads",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            val saved = Web2ApkBuilder.saveApkToDownloads(context, builtResult.file)
                                            saved.onSuccess { path ->
                                                Web2ApkJobHolder.setSavedLocation(path)
                                                Toast.makeText(context, "Saved to $path", Toast.LENGTH_LONG).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Use Save As instead.", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    )

                                    RojOutlinedPillButton(
                                        text = "Share",
                                        leadingIcon = Icons.Rounded.Share,
                                        accentColor = RojPurple,
                                        testTag = "web2apk_share_apk",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            FileShareHelper.shareFile(
                                                context = context,
                                                file = builtResult.file,
                                                mimeType = "application/vnd.android.package-archive",
                                                chooserTitle = "Share APK"
                                            )
                                        }
                                    )
                                }

                                RojOutlinedPillButton(
                                    text = "Save As (Choose Folder)",
                                    leadingIcon = AppIcons.UploadFile,
                                    accentColor = RojPurple,
                                    testTag = "web2apk_save_as",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { saveAsLauncher.launch(builtResult.file.name) }
                                )

                                Text(
                                    text = "Open the saved APK from your Files / Downloads app to install it on your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveWebAppPreviewCard(
    appName: String,
    url: String,
    packageName: String,
    versionName: String,
    versionCode: Int,
    themeColor: Color,
    customIcon: Bitmap?,
    showToolbar: Boolean,
    showProgressBar: Boolean,
    splashEnabled: Boolean,
    orientation: String,
    onPickIcon: () -> Unit,
    onResetIcon: () -> Unit
) {
    val letters = remember(appName) {
        appName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "W" }
    }
    val host = remember(url) {
        url.removePrefix("https://").removePrefix("http://").substringBefore("/").ifBlank { "example.com" }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Clickable icon preview to pick/reselect immediately
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.linearGradient(listOf(themeColor, themeColor.copy(alpha = 0.8f))))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clickable { onPickIcon() }
                        .testTag("web2apk_preview_icon"),
                    contentAlignment = Alignment.Center
                ) {
                    if (customIcon != null) {
                        Image(
                            bitmap = customIcon.asImageBitmap(),
                            contentDescription = "Custom app icon",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = letters,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = host,
                        style = MaterialTheme.typography.bodySmall,
                        color = themeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$packageName • v$versionName ($versionCode)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (customIcon != null) {
                    IconButton(onClick = onResetIcon) {
                        Icon(Icons.Rounded.Close, contentDescription = "Reset icon")
                    }
                }
            }

            // Mini device bar preview
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (showToolbar) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(themeColor)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "←  $appName",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "↻  ⋮",
                                color = Color.White.copy(alpha = 0.9f),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    if (showProgressBar) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(3.dp)
                                .background(themeColor.copy(alpha = 0.85f))
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviewBadge(text = orientation.replaceFirstChar { it.uppercaseChar() })
                        if (splashEnabled) PreviewBadge(text = "Splash")
                        if (!showToolbar) PreviewBadge(text = "Edge-to-Edge")
                        PreviewBadge(text = "Signed APK")
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = softTint(CatIndigoFg, CatIndigoBg)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = RojPurple,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun SectionHeader(title: String, badge: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = softTint(RojPurple, RojPurpleSoft)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = RojPurple,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = RojPurple)
        )
    }
}

private fun decodeIconSample(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()
}
