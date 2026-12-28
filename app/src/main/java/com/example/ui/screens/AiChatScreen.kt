package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import android.graphics.Bitmap
import android.net.Uri
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AiChatHelpers
import com.example.data.AiChatMode
import com.example.data.AiResponseDepth
import com.example.data.AppCustomizationConfig
import com.example.data.ChatMessage
import com.example.data.LivePhase
import com.example.data.ParsedBuildxAppSpec
import com.example.data.PreviewWorkspaceState
import com.example.ui.BuildxApkBuildState
import com.example.ui.BuildxChatUiState
import com.example.ui.components.ApkCustomizerDialog
import com.example.ui.components.BuildxCard
import com.example.ui.components.BuildxIconActionButton
import com.example.ui.components.BuildxLivePreviewPane
import com.example.ui.components.BuildxOutlinedPillButton
import com.example.ui.components.CircleIconButton
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GradientPillButton
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxCyan
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.BuildxGold
import com.example.ui.theme.BuildxIndigo
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.softTint
import java.io.File
import java.util.Locale

private val BuilderEmblemBrush = Brush.linearGradient(listOf(BuildxBlue, BuildxIndigo, BuildxCyan))

@Composable
fun AiChatScreen(
    chatState: BuildxChatUiState,
    previewWorkspace: PreviewWorkspaceState,
    apkBuildState: BuildxApkBuildState,
    templateCount: Int,
    customIconBitmap: Bitmap?,
    customizationConfig: AppCustomizationConfig,
    onBack: () -> Unit,
    onSelectTab: (Int) -> Unit,
    onBrowseTemplates: () -> Unit,
    onDraftChange: (String) -> Unit,
    onModeChange: (AiChatMode) -> Unit,
    onDepthChange: (AiResponseDepth) -> Unit,
    onSendPrompt: (String) -> Unit,
    onCustomizePreviewWithAi: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onContinueMessage: (Long) -> Unit,
    onRegenerateLast: () -> Unit,
    onClearChat: () -> Unit,
    onReportMessage: (snippet: String, reason: String, note: String) -> Unit,
    onPreviewHtml: (String) -> Unit,
    onOpenSpecInPreview: (ParsedBuildxAppSpec) -> Unit,
    onPickCustomIconUri: (Uri?) -> Unit,
    onClearCustomIcon: () -> Unit,
    onUpdateCustomization: (AppCustomizationConfig) -> Unit,
    onBuildApk: (spec: ParsedBuildxAppSpec, appName: String, packageName: String, customization: AppCustomizationConfig?, messageId: Long?) -> Unit,
    onRebuildExistingApp: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApkToDownloads: () -> Unit,
    onShareApk: (File) -> Unit
) {
    val activeTab = previewWorkspace.selectedTab
    BackHandler {
        if (activeTab == 1) {
            onSelectTab(0)
        } else {
            onBack()
        }
    }

    val listState = rememberLazyListState()
    var reportTargetSnippet by remember { mutableStateOf<String?>(null) }
    var customizerTarget by remember { mutableStateOf<Pair<ParsedBuildxAppSpec, Long?>?>(null) }

    LaunchedEffect(chatState.messages.size, chatState.messages.lastOrNull()?.text?.length) {
        if (chatState.messages.isNotEmpty()) {
            listState.animateScrollToItem((chatState.messages.size - 1).coerceAtLeast(0))
        }
    }

    reportTargetSnippet?.let { snippet ->
        ReportAiDialog(
            onDismiss = { reportTargetSnippet = null },
            onSubmit = { reason, note ->
                onReportMessage(snippet, reason, note)
                reportTargetSnippet = null
            }
        )
    }

    customizerTarget?.let { (spec, msgId) ->
        val initialCfg = remember(spec, customizationConfig) {
            customizationConfig.copy(
                appName = customizationConfig.appName.ifBlank { spec.appName },
                packageName = customizationConfig.packageName.ifBlank { spec.packageName },
                versionName = customizationConfig.versionName.ifBlank { spec.versionName },
                themeColorHex = customizationConfig.themeColorHex.ifBlank { spec.themeColorHex },
                orientation = customizationConfig.orientation.ifBlank { spec.orientation },
                splashSubtitle = customizationConfig.splashSubtitle.ifBlank { spec.splashSubtitle }
            )
        }
        ApkCustomizerDialog(
            initialConfig = initialCfg,
            customIconBitmap = customIconBitmap,
            onPickCustomIconUri = onPickCustomIconUri,
            onClearCustomIcon = onClearCustomIcon,
            onDismiss = { customizerTarget = null },
            onApplyOnly = { cfg ->
                onUpdateCustomization(cfg)
                customizerTarget = null
            },
            onApplyAndBuild = { cfg ->
                onUpdateCustomization(cfg)
                customizerTarget = null
                onBuildApk(spec, cfg.appName, cfg.packageName, cfg, msgId)
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    testTag = "chat_back_button"
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Buildx AI",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(BuildxBlue, BuildxBlueSoft)
                        ) {
                            Text(
                                text = chatState.selectedMode.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = BuildxBlue,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = "${chatState.remainingToday} / ${chatState.dailyLimit} tokens left • ${chatState.usedToday} used",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                CircleIconButton(
                    icon = AppIcons.DeleteOutline,
                    contentDescription = "Clear chat",
                    onClick = onClearChat,
                    testTag = "chat_clear_button"
                )
            }

            // Top Studio Tab Switcher: AI Chat | Live Preview
            val hasPreviewReady = !previewWorkspace.htmlCode.isNullOrBlank() || previewWorkspace.isLoading
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuilderWorkspaceTabPill(
                    label = "AI Chat",
                    selected = activeTab == 0,
                    showReadyDot = false,
                    onClick = { onSelectTab(0) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("builder_tab_chat")
                )
                BuilderWorkspaceTabPill(
                    label = "Live Preview",
                    selected = activeTab == 1,
                    showReadyDot = hasPreviewReady,
                    onClick = { onSelectTab(1) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("builder_tab_preview")
                )
            }

            if (activeTab == 1) {
                BuildxLivePreviewPane(
                    workspace = previewWorkspace,
                    apkBuildState = apkBuildState,
                    isSendingAi = chatState.isSending,
                    remainingTokens = chatState.remainingToday,
                    templateCount = templateCount,
                    onSwitchToChat = { onSelectTab(0) },
                    onBrowseTemplates = onBrowseTemplates,
                    onCustomizeWithAi = onCustomizePreviewWithAi,
                    onOpenApkCustomizer = { spec -> customizerTarget = spec to null },
                    onBuildApk = { spec, appName, pkg ->
                        onBuildApk(spec, appName, pkg, customizationConfig, null)
                    },
                    onRebuildExistingApp = onRebuildExistingApp,
                    onInstallApk = onInstallApk,
                    onSaveApkToDownloads = onSaveApkToDownloads,
                    onShareApk = onShareApk,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                // Mode & Depth toggles
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedPillRow(
                        options = AiChatMode.entries.map { it to it.label },
                        selected = chatState.selectedMode,
                        onSelect = onModeChange
                    )
                    SegmentedPillRow(
                        options = AiResponseDepth.entries.map { it to it.label },
                        selected = chatState.selectedDepth,
                        onSelect = onDepthChange
                    )
                }

                if (!chatState.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = softTint(CatRedFg, CatRedBg),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = chatState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CatRedFg,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Active Project context pill when editing an existing app or template
                val loadedSpec = previewWorkspace.activeSpec
                if (loadedSpec != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = softTint(BuildxBlue, BuildxBlueSoft),
                        border = BorderStroke(1.dp, BuildxBlue.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Active Workspace: ${loadedSpec.appName}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = BuildxBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Ask AI to customize features, design, or switch to Live Preview",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(onClick = { onSelectTab(1) }) {
                                Text("Preview")
                            }
                        }
                    }
                }

                // Conversation list or empty studio prompt starters
                if (chatState.messages.isEmpty()) {
                    EmptyBuilderState(
                        activeProjectName = loadedSpec?.appName,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        onPickStarter = { starter -> onSendPrompt(starter) }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(chatState.messages, key = { it.id }) { msg ->
                            if (msg.isUser) {
                                UserPromptBubble(message = msg)
                            } else {
                                AssistantBuilderMessage(
                                    message = msg,
                                    liveProgress = if (msg.isStreaming) chatState.liveProgress else null,
                                    isLastAssistant = chatState.messages.lastOrNull { !it.isUser }?.id == msg.id,
                                    isSending = chatState.isSending,
                                    apkBuildState = apkBuildState,
                                    onCopy = {},
                                    onContinue = { onContinueMessage(msg.id) },
                                    onRegenerate = onRegenerateLast,
                                    onReport = { reportTargetSnippet = msg.text.take(400) },
                                    onPreviewHtml = onPreviewHtml,
                                    onOpenSpecInPreview = onOpenSpecInPreview,
                                    onCustomizeSpec = { spec -> customizerTarget = spec to msg.id },
                                    onBuildApk = { appName, pkg ->
                                        msg.appSpec?.let { spec ->
                                            onBuildApk(spec, appName, pkg, customizationConfig, msg.id)
                                        }
                                    },
                                    onRebuildExistingApp = onRebuildExistingApp,
                                    onInstallApk = onInstallApk,
                                    onSaveApkToDownloads = onSaveApkToDownloads,
                                    onShareApk = onShareApk
                                )
                            }
                        }
                    }
                }

                // Bottom composer
                ChatComposerBar(
                    draft = chatState.draftPrompt,
                    placeholder = chatState.selectedMode.placeholder,
                    isSending = chatState.isSending,
                    remainingTokens = chatState.remainingToday,
                    mode = chatState.selectedMode,
                    depth = chatState.selectedDepth,
                    onDraftChange = onDraftChange,
                    onSend = { onSendPrompt(chatState.draftPrompt) },
                    onStop = onStopGeneration
                )
            }
        }
    }
}

@Composable
private fun BuilderWorkspaceTabPill(
    label: String,
    selected: Boolean,
    showReadyDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            selected -> BuildxBlue
            isDark -> Color(0xFF161E2E)
            else -> Color(0xFFE8EEF8)
        },
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showReadyDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (selected) Color(0xFF6EE7B7) else BuildxEmerald)
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                ),
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun <T> SegmentedPillRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) Color(0xFF161E2E) else Color(0xFFE8EEF8),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            options.forEach { (item, label) ->
                val active = item == selected
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (active) MaterialTheme.colorScheme.surface else Color.Transparent,
                    onClick = { onSelect(item) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (active) BuildxBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyBuilderState(
    activeProjectName: String? = null,
    modifier: Modifier = Modifier,
    onPickStarter: (String) -> Unit
) {
    val starters = if (!activeProjectName.isNullOrBlank()) {
        listOf(
            "Redesign $activeProjectName with a modern dark Material UI",
            "Add haptic feedback, sound effects, and history log to $activeProjectName",
            "Add a settings screen and export button to $activeProjectName"
        )
    } else {
        listOf(
            "Create a calculator app",
            "Create a QR camera scanner app",
            "Build a personal expense tracker app"
        )
    }
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(BuilderEmblemBrush),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (!activeProjectName.isNullOrBlank()) "Customize $activeProjectName" else "What app should we build?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (!activeProjectName.isNullOrBlank()) {
                "Your project is loaded. Tell Buildx AI what features or UI upgrades to add, then preview and rebuild your APK."
            } else {
                "Buildx checks ready app blueprints first, sets your app name & package ID, adds Android permissions, and compiles a signed APK."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(18.dp))
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            starters.forEach { prompt ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    onClick = { onPickStarter(prompt) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "~16 tok",
                            style = MaterialTheme.typography.labelSmall,
                            color = BuildxBlue
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserPromptBubble(message: ChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp),
            color = BuildxBlue,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun AssistantBuilderMessage(
    message: ChatMessage,
    liveProgress: com.example.data.LiveChatProgress?,
    isLastAssistant: Boolean,
    isSending: Boolean,
    apkBuildState: BuildxApkBuildState,
    onCopy: () -> Unit,
    onContinue: () -> Unit,
    onRegenerate: () -> Unit,
    onReport: () -> Unit,
    onPreviewHtml: (String) -> Unit,
    onOpenSpecInPreview: (ParsedBuildxAppSpec) -> Unit,
    onCustomizeSpec: (ParsedBuildxAppSpec) -> Unit,
    onBuildApk: (appName: String, packageName: String) -> Unit,
    onRebuildExistingApp: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApkToDownloads: () -> Unit,
    onShareApk: (File) -> Unit
) {
    val context = LocalContext.current
    var copied by remember(message.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(BuilderEmblemBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = "Buildx AI",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            if (message.isStreaming) {
                val estTokens = ((message.text.length + 3) / 4).coerceAtLeast(1)
                Surface(
                    shape = RoundedCornerShape(50),
                    color = softTint(BuildxBlue, BuildxBlueSoft)
                ) {
                    Text(
                        text = "Live • ~$estTokens gen",
                        style = MaterialTheme.typography.labelSmall,
                        color = BuildxBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            } else if (message.quotaCost != null && message.quotaCost > 0) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "~${message.quotaCost} tok",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            message.templateMatch?.let { match ->
                if (match.matched && match.templateName.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(CatPurpleFg, CatPurpleBg)
                    ) {
                        Text(
                            text = "Template: ${match.templateName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = CatPurpleFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        if (liveProgress != null && message.isStreaming && (liveProgress.phase == LivePhase.CHECKING_TEMPLATES || message.text.isBlank())) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = softTint(BuildxBlue, BuildxBlueSoft),
                border = BorderStroke(1.dp, BuildxBlue.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = BuildxBlue
                    )
                    Text(
                        text = liveProgress.statusText.ifBlank { "Checking templates & thinking..." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (message.text.isNotBlank()) {
            MarkdownMessageContent(
                markdown = message.text,
                textColor = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Interactive Buildx App Package Card when appSpec parsed and streaming finished
        val spec = message.appSpec
        if (spec != null && !message.isStreaming) {
            BuildxAppBuilderCard(
                messageId = message.id,
                spec = spec,
                apkBuildState = apkBuildState,
                onPreviewHtml = {
                    onOpenSpecInPreview(spec)
                },
                onCustomize = { onCustomizeSpec(spec) },
                onBuildApk = onBuildApk,
                onRebuildExistingApp = onRebuildExistingApp,
                onInstallApk = onInstallApk,
                onSaveApk = onSaveApkToDownloads,
                onShareApk = onShareApk
            )
        }

        if (!message.isStreaming && message.text.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallTextAction(
                    icon = if (copied) Icons.Rounded.Check else AppIcons.ContentCopy,
                    label = if (copied) "Copied" else "Copy",
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Buildx", message.text))
                        copied = true
                        onCopy()
                    }
                )
                SmallTextAction(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    onClick = { FileShareHelper.shareText(context, message.text, "Share Buildx response") }
                )
                if (!isSending && AiChatHelpers.looksIncompleteReply(message.text)) {
                    SmallTextAction(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Continue",
                        tint = BuildxBlue,
                        onClick = onContinue
                    )
                }
                if (isLastAssistant && !isSending) {
                    SmallTextAction(
                        icon = Icons.Rounded.Refresh,
                        label = "Regenerate",
                        onClick = onRegenerate
                    )
                }
                SmallTextAction(
                    icon = AppIcons.Flag,
                    label = "Report",
                    onClick = onReport
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildxAppBuilderCard(
    messageId: Long,
    spec: ParsedBuildxAppSpec,
    apkBuildState: BuildxApkBuildState,
    onPreviewHtml: () -> Unit,
    onCustomize: () -> Unit,
    onBuildApk: (appName: String, packageName: String) -> Unit,
    onRebuildExistingApp: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApk: () -> Unit,
    onShareApk: (File) -> Unit
) {
    var appName by remember(messageId, spec.appName) { mutableStateOf(spec.appName) }
    var packageName by remember(messageId, spec.packageName) { mutableStateOf(spec.packageName) }

    val isThisBuilding = apkBuildState.isBuilding && apkBuildState.activeMessageId == messageId
    val isThisError = !apkBuildState.isBuilding &&
        !apkBuildState.errorMessage.isNullOrBlank() &&
        apkBuildState.activeMessageId == messageId
    val builtResult = apkBuildState.lastResult?.takeIf { apkBuildState.activeMessageId == messageId }

    BuildxCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("buildx_app_package_card"),
        cornerRadius = 20.dp,
        border = BorderStroke(1.dp, BuildxBlue.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = AppIcons.AndroidApk,
                        contentDescription = null,
                        tint = BuildxEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Buildx APK Package",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = softTint(
                        if (spec.isTemplateBacked) CatPurpleFg else CatBlueFg,
                        if (spec.isTemplateBacked) CatPurpleBg else CatBlueBg
                    )
                ) {
                    val badgeLabel = when {
                        spec.isTemplateBacked -> spec.matchedTemplateName ?: "Blueprint"
                        spec.extraFiles.isNotEmpty() -> "${spec.extraFiles.size + 1} Modules"
                        else -> "Custom App"
                    }
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (spec.isTemplateBacked) CatPurpleFg else CatBlueFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            OutlinedTextField(
                value = appName,
                onValueChange = { if (it.length <= 30) appName = it },
                label = { Text("App Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_name_input"),
                shape = RoundedCornerShape(12.dp)
            )

            OutlinedTextField(
                value = packageName,
                onValueChange = { if (it.length <= 50) packageName = it.lowercase(Locale.US) },
                label = { Text("Package Name") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("package_name_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Android Permissions (${spec.permissions.size.coerceAtLeast(1)})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val permList = spec.permissions.ifEmpty { listOf("android.permission.INTERNET") }
                    permList.forEach { perm ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(BuildxGold, Color(0xFFFEF3C7))
                        ) {
                            Text(
                                text = perm,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp
                                ),
                                color = BuildxGold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (isThisBuilding) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { (apkBuildState.progressPercent / 100f).coerceIn(0f, 1f) },
                        color = BuildxBlue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Text(
                        text = "${apkBuildState.progressPercent}% • ${apkBuildState.progressLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isThisError) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = softTint(CatRedFg, CatRedBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = apkBuildState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = CatRedFg
                        )
                        if (apkBuildState.limitReachedApp != null) {
                            BuildxOutlinedPillButton(
                                text = "Rebuild ${apkBuildState.limitReachedApp.appName}",
                                accentColor = BuildxBlue,
                                onClick = onRebuildExistingApp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "rebuild_existing_from_limit_button"
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (spec.isReadyToBuild) {
                    BuildxOutlinedPillButton(
                        text = "Preview",
                        leadingIcon = Icons.Rounded.PlayArrow,
                        accentColor = BuildxEmerald,
                        onClick = onPreviewHtml,
                        modifier = Modifier.weight(0.9f),
                        testTag = "card_preview_html_button"
                    )
                    BuildxIconActionButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "Customize APK icon & theme",
                        accentColor = CatPurpleFg,
                        onClick = onCustomize,
                        testTag = "card_customize_apk_button"
                    )
                }
                GradientPillButton(
                    text = if (isThisBuilding) "Building APK..." else "Build & Sign APK",
                    leadingIcon = AppIcons.AndroidApk,
                    enabled = !apkBuildState.isBuilding && spec.isReadyToBuild,
                    onClick = { onBuildApk(appName, packageName) },
                    modifier = Modifier.weight(1.2f),
                    testTag = "build_apk_button"
                )
            }

            if (builtResult != null) {
                val sizeMb = String.format(Locale.US, "%.2f MB", builtResult.sizeBytes / (1024.0 * 1024.0))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = softTint(CatGreenFg, CatGreenBg),
                    border = BorderStroke(1.dp, CatGreenFg.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "APK Built: ${builtResult.file.name} ($sizeMb)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = CatGreenFg
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GradientPillButton(
                                text = "Install APK",
                                accentStart = BuildxEmerald,
                                accentEnd = Color(0xFF059669),
                                onClick = { onInstallApk(builtResult.file) },
                                modifier = Modifier.weight(1f),
                                testTag = "install_apk_button"
                            )
                            BuildxIconActionButton(
                                icon = AppIcons.SaveAlt,
                                contentDescription = "Save APK to Downloads",
                                onClick = onSaveApk,
                                testTag = "save_apk_button"
                            )
                            BuildxIconActionButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Share APK",
                                onClick = { onShareApk(builtResult.file) },
                                testTag = "share_apk_button"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallTextAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint)
    }
}

@Composable
private fun ChatComposerBar(
    draft: String,
    placeholder: String,
    isSending: Boolean,
    remainingTokens: Int,
    mode: AiChatMode,
    depth: AiResponseDepth,
    onDraftChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val estimatedCost = remember(draft, mode, depth) {
        AiChatHelpers.estimateChatTokenCost(draft, mode, depth)
    }
    Surface(
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BuildxBlue,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_prompt_input")
                )

                val canSend = draft.isNotBlank() && remainingTokens > 0
                Surface(
                    shape = CircleShape,
                    color = when {
                        isSending -> CatRedFg
                        canSend -> BuildxBlue
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    onClick = {
                        if (isSending) onStop()
                        else if (canSend) onSend()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(if (isSending) "chat_stop_button" else "chat_send_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSending) AppIcons.Stop else Icons.AutoMirrored.Rounded.Send,
                            contentDescription = if (isSending) "Stop" else "Send",
                            tint = if (isSending || canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Est. ~$estimatedCost tok • $remainingTokens tokens remaining",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${draft.length}/4000",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReportAiDialog(
    onDismiss: () -> Unit,
    onSubmit: (reason: String, note: String) -> Unit
) {
    val reasons = listOf("INACCURATE", "INAPPROPRIATE", "UNSAFE", "OTHER")
    var selectedReason by remember { mutableStateOf(reasons.first()) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report AI Response") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                reasons.forEach { r ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedReason == r) softTint(BuildxBlue, BuildxBlueSoft) else MaterialTheme.colorScheme.surfaceVariant,
                        onClick = { selectedReason = r },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = r,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selectedReason == r) BuildxBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(280) },
                    label = { Text("Optional details") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(selectedReason, note) }) { Text("Submit") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
