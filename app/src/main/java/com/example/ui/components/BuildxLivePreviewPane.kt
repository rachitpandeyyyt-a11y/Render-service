package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ParsedBuildxAppSpec
import com.example.data.PreviewWorkspaceState
import com.example.ui.BuildxApkBuildState
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.BuildxGold
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.softTint
import java.io.File
import java.util.Locale

@Composable
fun BuildxLivePreviewPane(
    workspace: PreviewWorkspaceState,
    apkBuildState: BuildxApkBuildState,
    isSendingAi: Boolean,
    remainingTokens: Int,
    templateCount: Int = 0,
    onSwitchToChat: () -> Unit,
    onBrowseTemplates: () -> Unit,
    onCustomizeWithAi: (String) -> Unit,
    onOpenApkCustomizer: (ParsedBuildxAppSpec) -> Unit,
    onBuildApk: (spec: ParsedBuildxAppSpec, appName: String, packageName: String) -> Unit,
    onRebuildExistingApp: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApkToDownloads: () -> Unit,
    onShareApk: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val htmlCode = workspace.htmlCode.orEmpty()
    val spec = workspace.activeSpec

    if (workspace.isLoading && htmlCode.isBlank()) {
        Column(
            modifier = modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = BuildxBlue, strokeWidth = 3.dp)
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Loading ${spec?.appName ?: "template"} into Live Preview...",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    if (htmlCode.isBlank()) {
        Column(
            modifier = modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = softTint(BuildxBlue, BuildxBlueSoft),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = BuildxBlue,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = "No App Loaded in Preview",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = workspace.errorMessage
                    ?: "Ask Buildx AI to build an app or choose a template to test Camera, Mic, Copy & Permissions live.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BuildxOutlinedPillButton(
                    text = if (templateCount > 0) "$templateCount Templates" else "Templates",
                    onClick = onBrowseTemplates,
                    testTag = "preview_empty_templates_button"
                )
                GradientPillButton(
                    text = "AI Studio",
                    leadingIcon = AppIcons.AutoAwesome,
                    onClick = onSwitchToChat,
                    testTag = "preview_empty_chat_button"
                )
            }
        }
        return
    }

    val controller = rememberBuildxPreviewController(
        htmlCode = htmlCode,
        extraAssets = workspace.extraAssets,
        declaredPermissions = spec?.permissions.orEmpty()
    )

    var viewportMode by remember { mutableStateOf(0) } // 0 = Full, 1 = Phone, 2 = Tablet
    var showSourceDialog by remember { mutableStateOf(false) }
    var showBuildConfigDialog by remember { mutableStateOf(false) }
    var editPrompt by remember { mutableStateOf("") }
    var copiedSource by remember(htmlCode) { mutableStateOf(false) }

    val textModuleFiles = remember(htmlCode, workspace.extraAssets) {
        buildList {
            add("Main Screen" to htmlCode)
            workspace.extraAssets.entries
                .sortedBy { it.key }
                .forEach { (path, bytes) ->
                    val lower = path.lowercase(Locale.US)
                    if (!lower.equals("index.html", ignoreCase = true) &&
                        (lower.endsWith(".css") || lower.endsWith(".js") || lower.endsWith(".mjs") ||
                            lower.endsWith(".json") || lower.endsWith(".svg") || lower.endsWith(".html"))
                    ) {
                        add(path to bytes.toString(Charsets.UTF_8))
                    }
                }
        }
    }

    if (showSourceDialog) {
        var selectedModuleIdx by remember(textModuleFiles) { mutableStateOf(0) }
        val activeModule = textModuleFiles.getOrElse(selectedModuleIdx) { "Main Screen" to htmlCode }
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("App Modules (${textModuleFiles.size})", style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(BuildxBlue, BuildxBlueSoft)
                    ) {
                        Text(
                            text = "${activeModule.second.lines().size} lines",
                            style = MaterialTheme.typography.labelSmall,
                            color = BuildxBlue,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (textModuleFiles.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            textModuleFiles.forEachIndexed { idx, (label, _) ->
                                val selected = idx == selectedModuleIdx
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) BuildxBlue else MaterialTheme.colorScheme.surfaceVariant,
                                    onClick = {
                                        selectedModuleIdx = idx
                                        copiedSource = false
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0D1117),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        Text(
                            text = activeModule.second.take(24_000),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp
                            ),
                            color = Color(0xFFE6EDF3),
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText(activeModule.first, activeModule.second))
                        copiedSource = true
                    }
                ) {
                    Text(if (copiedSource) "Copied!" else "Copy Code")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSourceDialog = false }) { Text("Close") }
            }
        )
    }

    if (showBuildConfigDialog && spec != null) {
        var nameDraft by remember(spec) { mutableStateOf(spec.appName) }
        var pkgDraft by remember(spec) { mutableStateOf(spec.packageName) }
        AlertDialog(
            onDismissRequest = { showBuildConfigDialog = false },
            title = { Text("Build & Sign Android APK") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your app modules will be encrypted inside a signed Android APK with runtime permissions configured.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { if (it.length <= 30) nameDraft = it },
                        label = { Text("App Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pkgDraft,
                        onValueChange = { if (it.length <= 50) pkgDraft = it.lowercase(Locale.US) },
                        label = { Text("Package Name") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextButton(
                        onClick = {
                            showBuildConfigDialog = false
                            onOpenApkCustomizer(spec.copy(appName = nameDraft, packageName = pkgDraft))
                        }
                    ) {
                        Text("Customize Icon, Orientation & Theme...")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBuildConfigDialog = false
                        onBuildApk(spec, nameDraft, pkgDraft)
                    }
                ) {
                    Text("Build APK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBuildConfigDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = modifier) {
        // Preview Header Toolbar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(BuildxEmerald)
                        )
                        Text(
                            text = spec?.appName ?: "Live App",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(
                                if (spec?.isTemplateBacked == true) CatPurpleFg else BuildxBlue,
                                if (spec?.isTemplateBacked == true) CatPurpleBg else BuildxBlueSoft
                            )
                        ) {
                            Text(
                                text = when {
                                    spec?.isTemplateBacked == true -> "Template"
                                    textModuleFiles.size > 1 -> "${textModuleFiles.size} Files"
                                    else -> "App Engine"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (spec?.isTemplateBacked == true) CatPurpleFg else BuildxBlue,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (viewportMode != 0) BuildxBlue else MaterialTheme.colorScheme.surfaceVariant,
                            onClick = { viewportMode = (viewportMode + 1) % 3 },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("preview_tab_viewport_toggle")
                        ) {
                            Text(
                                text = when (viewportMode) {
                                    1 -> "Phone"
                                    2 -> "Tablet"
                                    else -> "Full"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (viewportMode != 0) Color.White else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        IconButton(
                            onClick = { showSourceDialog = true },
                            modifier = Modifier.testTag("preview_tab_source_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.Code,
                                contentDescription = "View app modules",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = { controller.reload() },
                            modifier = Modifier.testTag("preview_tab_reload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Reload preview",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Permission Strip (Camera, Mic, Location, etc.)
                val runtimePerms = controller.permissionStatuses.filter { it.isRuntime }
                if (runtimePerms.isNotEmpty() || controller.permissionStatuses.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = "Protected App Vault",
                            tint = BuildxEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Encrypted",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = BuildxEmerald
                        )
                        runtimePerms.forEach { info ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = softTint(
                                    if (info.isGranted) BuildxEmerald else BuildxGold,
                                    if (info.isGranted) CatGreenBg else Color(0xFFFEF3C7)
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (info.isGranted) BuildxEmerald.copy(alpha = 0.4f) else BuildxGold.copy(alpha = 0.6f)
                                ),
                                onClick = {
                                    if (!info.isGranted) {
                                        controller.requestPermissions(listOf(info.permission))
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (info.isGranted) Icons.Rounded.Check else Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = if (info.isGranted) BuildxEmerald else BuildxGold,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (info.isGranted) info.shortLabel else "Allow ${info.shortLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (info.isGranted) BuildxEmerald else BuildxGold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (controller.loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { controller.loadProgress / 100f },
                color = BuildxBlue,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
            )
        }

        // Interactive App Preview Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (viewportMode != 0) Color(0xFF0B0D12) else Color.White),
            contentAlignment = Alignment.TopCenter
        ) {
            Surface(
                modifier = when (viewportMode) {
                    1 -> Modifier
                        .widthIn(max = 390.dp)
                        .fillMaxSize()
                        .padding(vertical = 8.dp)
                    2 -> Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxSize()
                        .padding(vertical = 8.dp)
                    else -> Modifier.fillMaxSize()
                },
                shape = if (viewportMode != 0) RoundedCornerShape(18.dp) else RoundedCornerShape(0.dp),
                border = if (viewportMode != 0) BorderStroke(1.dp, Color(0xFF28303D)) else null,
                color = Color.White
            ) {
                AndroidView(
                    factory = { controller.webView },
                    update = { controller.loadDocument(htmlCode, workspace.extraAssets) },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("live_preview_webview")
                )
            }
        }

        controller.jsErrorText?.let { err ->
            Surface(
                color = Color(0xFF2D1B12),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Runtime Notice: $err",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFBBF24),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { controller.dismissError() }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Bottom Quick AI Edit + Build APK Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (apkBuildState.isBuilding) {
                    LinearProgressIndicator(
                        progress = { (apkBuildState.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = BuildxBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Text(
                        text = "${apkBuildState.progressPercent}% • ${apkBuildState.progressLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!apkBuildState.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = softTint(CatRedFg, CatRedBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = apkBuildState.errorMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = CatRedFg
                            )
                            if (apkBuildState.limitReachedApp != null) {
                                BuildxOutlinedPillButton(
                                    text = "Rebuild ${apkBuildState.limitReachedApp.appName}",
                                    accentColor = BuildxBlue,
                                    onClick = onRebuildExistingApp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                val built = apkBuildState.lastResult
                if (built != null) {
                    val sizeMb = String.format(Locale.US, "%.2f MB", built.sizeBytes / (1024.0 * 1024.0))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = softTint(CatGreenFg, CatGreenBg),
                        border = BorderStroke(1.dp, CatGreenFg.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = built.file.name,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = CatGreenFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$sizeMb • Signed Android APK",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CatGreenFg
                                )
                            }
                            GradientPillButton(
                                text = "Install",
                                accentStart = BuildxEmerald,
                                accentEnd = Color(0xFF059669),
                                onClick = { onInstallApk(built.file) }
                            )
                            BuildxIconActionButton(
                                icon = AppIcons.SaveAlt,
                                contentDescription = "Save APK to Downloads",
                                onClick = onSaveApkToDownloads
                            )
                            BuildxIconActionButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Share APK",
                                onClick = { onShareApk(built.file) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = editPrompt,
                        onValueChange = { if (it.length <= 500) editPrompt = it },
                        placeholder = {
                            Text(
                                text = "Edit this app with AI...",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BuildxBlue,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("preview_ai_edit_input")
                    )

                    val canEditSend = editPrompt.isNotBlank() && !isSendingAi && remainingTokens > 0
                    Surface(
                        shape = CircleShape,
                        color = if (canEditSend) BuildxBlue else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = {
                            if (canEditSend) {
                                val prompt = editPrompt.trim()
                                editPrompt = ""
                                onCustomizeWithAi(prompt)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("preview_ai_edit_send")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Customize app with AI",
                                tint = if (canEditSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    if (spec != null) {
                        GradientPillButton(
                            text = if (apkBuildState.isBuilding) "Building..." else "APK",
                            leadingIcon = AppIcons.AndroidApk,
                            enabled = !apkBuildState.isBuilding,
                            onClick = { showBuildConfigDialog = true },
                            testTag = "preview_tab_build_apk_button"
                        )
                    }
                }
            }
        }
    }
}
