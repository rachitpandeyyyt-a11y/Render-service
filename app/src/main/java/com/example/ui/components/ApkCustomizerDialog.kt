package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppCustomizationConfig
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.softTint
import java.util.Locale

private val AccentSwatches = listOf(
    "#2563EB" to "Buildx Blue",
    "#7C3AED" to "Royal Violet",
    "#059669" to "Emerald",
    "#EA580C" to "Sunset Orange",
    "#DC2626" to "Crimson",
    "#0F172A" to "Obsidian"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkCustomizerDialog(
    initialConfig: AppCustomizationConfig,
    customIconBitmap: Bitmap?,
    onPickCustomIconUri: (Uri?) -> Unit,
    onClearCustomIcon: () -> Unit,
    onDismiss: () -> Unit,
    onApplyOnly: (AppCustomizationConfig) -> Unit,
    onApplyAndBuild: (AppCustomizationConfig) -> Unit
) {
    var appName by remember(initialConfig) { mutableStateOf(initialConfig.appName) }
    var packageName by remember(initialConfig) { mutableStateOf(initialConfig.packageName) }
    var versionName by remember(initialConfig) { mutableStateOf(initialConfig.versionName.ifBlank { "1.0.0" }) }
    var themeColorHex by remember(initialConfig) { mutableStateOf(initialConfig.themeColorHex.ifBlank { "#2563EB" }) }
    var orientation by remember(initialConfig) { mutableStateOf(initialConfig.orientation.ifBlank { "portrait" }) }
    var fullscreen by remember(initialConfig) { mutableStateOf(initialConfig.fullscreen) }
    var splashEnabled by remember(initialConfig) { mutableStateOf(initialConfig.splashEnabled) }
    var splashSubtitle by remember(initialConfig) {
        mutableStateOf(initialConfig.splashSubtitle.ifBlank { "Powered by Buildx" })
    }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickCustomIconUri(uri)
        }
    }

    fun buildConfig(): AppCustomizationConfig {
        return AppCustomizationConfig(
            appName = appName.trim().ifBlank { initialConfig.appName.ifBlank { "Buildx App" } }.take(30),
            packageName = packageName.trim().lowercase(Locale.US).ifBlank { initialConfig.packageName },
            versionName = versionName.trim().ifBlank { "1.0.0" },
            themeColorHex = themeColorHex,
            orientation = orientation,
            fullscreen = fullscreen,
            splashEnabled = splashEnabled,
            splashSubtitle = splashSubtitle.trim().ifBlank { "Powered by Buildx" },
            customIconLabel = if (customIconBitmap != null) "Custom Icon" else null
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconBadge3D(
                            icon = AppIcons.AndroidApk,
                            fgColor = CatBlueFg,
                            bgColor = CatBlueBg,
                            size = 42.dp,
                            useSolidGradient = true
                        )
                        Column {
                            Text(
                                text = "Customize Android APK",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Icon, theme, orientation & launch screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_apk_customizer")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close customizer")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // App Launcher Icon Picker
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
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
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(parseHexOrDefault(themeColorHex, BuildxBlue)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (customIconBitmap != null) {
                                Image(
                                    bitmap = customIconBitmap.asImageBitmap(),
                                    contentDescription = "Selected app launcher icon",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = AppIcons.AndroidApk,
                                    contentDescription = "Default Buildx app icon",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "App Launcher Icon",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (customIconBitmap != null) {
                                    "Custom PNG/JPEG icon ready"
                                } else {
                                    "Uses adaptive tinted icon by default"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BuildxOutlinedPillButton(
                                text = if (customIconBitmap != null) "Change" else "Pick Icon",
                                leadingIcon = AppIcons.AddPhotoAlternate,
                                onClick = {
                                    iconPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                testTag = "pick_custom_icon_button"
                            )
                            if (customIconBitmap != null) {
                                BuildxIconActionButton(
                                    icon = AppIcons.DeleteOutline,
                                    contentDescription = "Reset custom icon",
                                    onClick = onClearCustomIcon,
                                    testTag = "reset_custom_icon_button"
                                )
                            }
                        }
                    }
                }

                // Identity fields
                OutlinedTextField(
                    value = appName,
                    onValueChange = { if (it.length <= 30) appName = it },
                    label = { Text("App Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customizer_app_name")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { if (it.length <= 50) packageName = it.lowercase(Locale.US) },
                        label = { Text("Package ID") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("customizer_package_name")
                    )
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { if (it.length <= 16) versionName = it },
                        label = { Text("Version") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.8f)
                            .testTag("customizer_version_name")
                    )
                }

                // Accent theme swatches
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Android Accent & Splash Color",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentSwatches.forEach { (hex, label) ->
                            val selected = themeColorHex.equals(hex, ignoreCase = true)
                            val swatchColor = parseHexOrDefault(hex, BuildxBlue)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                                    .clickable { themeColorHex = hex },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "$label selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Screen orientation pills
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Screen Orientation",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "portrait" to "Portrait",
                            "landscape" to "Landscape",
                            "auto" to "Auto Rotate"
                        ).forEach { (value, label) ->
                            val selected = orientation.equals(value, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) BuildxBlue else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) BuildxBlue else MaterialTheme.colorScheme.outlineVariant
                                ),
                                onClick = { orientation = value },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Toggles
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = softTint(BuildxBlue, BuildxBlueSoft),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Immersive Fullscreen", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Hide status bar for games & full-bleed tools",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = fullscreen,
                                onCheckedChange = { fullscreen = it }
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Native Launch Splash", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Branded startup screen while app initializes",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = splashEnabled,
                                onCheckedChange = { splashEnabled = it }
                            )
                        }

                        if (splashEnabled) {
                            OutlinedTextField(
                                value = splashSubtitle,
                                onValueChange = { if (it.length <= 48) splashSubtitle = it },
                                label = { Text("Splash Subtitle") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BuildxOutlinedPillButton(
                        text = "Save Settings",
                        onClick = { onApplyOnly(buildConfig()) },
                        modifier = Modifier.weight(0.85f),
                        testTag = "apply_customizer_button"
                    )
                    GradientPillButton(
                        text = "Build APK",
                        leadingIcon = AppIcons.AndroidApk,
                        accentStart = BuildxEmerald,
                        accentEnd = BuildxBlue,
                        onClick = { onApplyAndBuild(buildConfig()) },
                        modifier = Modifier.weight(1.15f),
                        testTag = "customizer_build_apk_button"
                    )
                }
            }
        }
    }
}

private fun parseHexOrDefault(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrDefault(fallback)
}
