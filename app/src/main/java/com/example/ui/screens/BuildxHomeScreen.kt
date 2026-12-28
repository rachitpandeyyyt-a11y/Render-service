package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.data.AppCustomizationConfig
import com.example.data.BuiltAppRecord
import com.example.data.ParsedBuildxAppSpec
import com.example.data.RemoteNotification
import com.example.data.TemplateSummary
import com.example.data.UserAppQuotaStatus
import com.example.data.UserCloudRepository
import com.example.data.deleteGoogleAccount
import com.example.data.signOutFromGoogle
import com.example.ui.BuildxApkBuildState
import com.example.ui.components.ApkCustomizerDialog
import com.example.ui.components.BuildxCard
import com.example.ui.components.BuildxIconActionButton
import com.example.ui.components.BuildxOutlinedPillButton
import com.example.ui.components.CircleIconButton
import com.example.ui.components.GradientPillButton
import com.example.ui.components.IconBadge3D
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxCyan
import com.example.ui.theme.BuildxEmerald
import com.example.ui.theme.BuildxIndigo
import com.example.ui.theme.CatBlueBg
import com.example.ui.theme.CatBlueFg
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatPurpleBg
import com.example.ui.theme.CatPurpleFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser
import java.io.File
import java.util.Locale

private val HeroGradientBrush = Brush.linearGradient(
    listOf(Color(0xFF0F172A), Color(0xFF1E3A8A), Color(0xFF0E7490))
)
private val LogoGradientBrush = Brush.linearGradient(
    listOf(BuildxBlue, BuildxIndigo, BuildxCyan)
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BuildxHomeScreen(
    user: FirebaseUser,
    isDarkTheme: Boolean,
    templates: List<TemplateSummary>,
    appQuotaStatus: UserAppQuotaStatus,
    apkBuildState: BuildxApkBuildState,
    customIconBitmap: Bitmap?,
    dailyLimit: Int,
    remainingTokens: Int,
    announcementText: String,
    maintenanceMode: Boolean,
    notifications: List<RemoteNotification>,
    unreadNotificationCount: Int,
    onToggleDarkTheme: () -> Unit,
    onRefresh: () -> Unit,
    onBrowseTemplates: () -> Unit,
    onOpenAiBuilder: (seedPrompt: String?) -> Unit,
    onOpenBuiltAppInAi: (BuiltAppRecord) -> Unit,
    onRebuildSavedApp: (BuiltAppRecord) -> Unit,
    onBuildCustomizedApp: (BuiltAppRecord, AppCustomizationConfig) -> Unit,
    onSaveCustomization: (AppCustomizationConfig) -> Unit,
    onPickCustomIconUri: (Uri?) -> Unit,
    onClearCustomIcon: () -> Unit,
    onDeleteProject: (packageName: String) -> Unit,
    onPreviewSavedApp: (BuiltAppRecord) -> Unit,
    onPreviewTemplate: (TemplateSummary) -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApkToDownloads: () -> Unit,
    onShareApk: (File) -> Unit,
    onClearApkError: () -> Unit,
    onMarkNotificationsRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val cloudRepo = remember(context) { UserCloudRepository(context) }

    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showDeleteAccountConfirm by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var projectToDelete by remember { mutableStateOf<BuiltAppRecord?>(null) }
    var projectToCustomize by remember { mutableStateOf<BuiltAppRecord?>(null) }

    val builtProjects = remember(appQuotaStatus.builtApps, appQuotaStatus.builtApp) {
        if (appQuotaStatus.builtApps.isNotEmpty()) appQuotaStatus.builtApps
        else listOfNotNull(appQuotaStatus.builtApp)
    }

    val spotlightTemplates = remember(templates) {
        templates.take(4)
    }

    projectToCustomize?.let { target ->
        val initial = remember(target) {
            AppCustomizationConfig(
                appName = target.appName,
                packageName = target.packageName,
                versionName = target.versionName.ifBlank { "1.0.0" },
                themeColorHex = target.themeColorHex.ifBlank { "#2563EB" },
                orientation = target.orientation.ifBlank { "portrait" },
                fullscreen = target.fullscreen,
                splashEnabled = target.splashEnabled,
                splashSubtitle = target.splashSubtitle.ifBlank { "Powered by Buildx" }
            )
        }
        ApkCustomizerDialog(
            initialConfig = initial,
            customIconBitmap = customIconBitmap,
            onPickCustomIconUri = onPickCustomIconUri,
            onClearCustomIcon = onClearCustomIcon,
            onDismiss = { projectToCustomize = null },
            onApplyOnly = { cfg ->
                onSaveCustomization(cfg)
                projectToCustomize = null
            },
            onApplyAndBuild = { cfg ->
                projectToCustomize = null
                onBuildCustomizedApp(target, cfg)
            }
        )
    }

    projectToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Delete ${target.appName}?") },
            text = {
                Text("This frees 1 of your ${appQuotaStatus.maxAppsPerUser} project slots so you can build another Android app.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pkg = target.packageName
                        projectToDelete = null
                        onDeleteProject(pkg)
                    }
                ) {
                    Text("Delete Slot", color = CatRedFg)
                }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showNotificationsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Studio Updates", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${notifications.size} alerts",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (notifications.isEmpty()) {
                    Text(
                        "No notifications yet. New templates and studio updates appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                } else {
                    notifications.take(10).forEach { notif ->
                        BuildxCard(cornerRadius = 16.dp, bevelDp = 2.dp) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(notif.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showAccountSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconBadge3D(
                        icon = Icons.Rounded.Person,
                        fgColor = CatBlueFg,
                        bgColor = CatBlueBg,
                        size = 50.dp,
                        useSolidGradient = true
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = user.displayName?.takeIf { it.isNotBlank() } ?: "Buildx Creator",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = user.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Project Slots", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${builtProjects.size} / ${appQuotaStatus.maxAppsPerUser} Active",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (appQuotaStatus.canBuildNewApp) BuildxEmerald else BuildxBlue
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Daily AI Tokens", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "$remainingTokens / $dailyLimit left today",
                        style = MaterialTheme.typography.labelLarge,
                        color = BuildxBlue
                    )
                }
                if (!deleteAccountError.isNullOrBlank()) {
                    Text(deleteAccountError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CatRedFg)
                }
                BuildxOutlinedPillButton(
                    text = "Sign Out",
                    leadingIcon = AppIcons.Logout,
                    onClick = {
                        showAccountSheet = false
                        signOutFromGoogle(credentialManager, scope)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "sign_out_button"
                )
                BuildxOutlinedPillButton(
                    text = "Delete Account",
                    leadingIcon = AppIcons.DeleteOutline,
                    accentColor = CatRedFg,
                    onClick = { showDeleteAccountConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "delete_account_button"
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showDeleteAccountConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountConfirm = false },
            title = { Text("Delete Buildx Account?") },
            text = { Text("This permanently deletes your Buildx cloud profile and quota record.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteAccountConfirm = false
                        deleteGoogleAccount(
                            credentialManager = credentialManager,
                            scope = scope,
                            deleteCloudData = { uid -> cloudRepo.deleteAccountData(uid) },
                            onSuccess = { showAccountSheet = false },
                            onError = { err -> deleteAccountError = err }
                        )
                    }
                ) {
                    Text("Delete", color = CatRedFg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .shadow(6.dp, RoundedCornerShape(14.dp), spotColor = BuildxBlue.copy(alpha = 0.3f))
                                .clip(RoundedCornerShape(14.dp))
                                .background(LogoGradientBrush),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.AndroidApk,
                                contentDescription = "Buildx",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Buildx Studio",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "${builtProjects.size}/${appQuotaStatus.maxAppsPerUser} projects • $remainingTokens/$dailyLimit tok",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Sync studio",
                            onClick = onRefresh,
                            testTag = "refresh_studio_button"
                        )
                        CircleIconButton(
                            icon = Icons.Rounded.Notifications,
                            contentDescription = "Notifications",
                            showBadgeDot = unreadNotificationCount > 0,
                            onClick = {
                                onMarkNotificationsRead()
                                showNotificationsSheet = true
                            },
                            testTag = "notifications_button"
                        )
                        CircleIconButton(
                            icon = if (isDarkTheme) AppIcons.LightMode else AppIcons.DarkMode,
                            contentDescription = "Toggle theme",
                            onClick = onToggleDarkTheme,
                            testTag = "theme_toggle_button"
                        )
                        CircleIconButton(
                            icon = Icons.Rounded.Person,
                            contentDescription = "Account",
                            activeGlowColor = BuildxBlue,
                            onClick = { showAccountSheet = true },
                            testTag = "account_button"
                        )
                    }
                }
            }

            if (maintenanceMode) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = softTint(CatOrangeFg, CatOrangeBg),
                        border = BorderStroke(1.dp, CatOrangeFg.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = CatOrangeFg)
                            Text(
                                "Buildx AI maintenance mode is active right now.",
                                style = MaterialTheme.typography.bodySmall,
                                color = CatOrangeFg
                            )
                        }
                    }
                }
            }

            if (announcementText.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = softTint(BuildxBlue, BuildxBlueSoft),
                        border = BorderStroke(1.dp, BuildxBlue.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(AppIcons.AutoAwesome, contentDescription = null, tint = BuildxBlue, modifier = Modifier.size(18.dp))
                            Text(
                                text = announcementText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Hero Create App Card (shown whenever user still has free slots out of 5)
            if (appQuotaStatus.canBuildNewApp || builtProjects.isEmpty()) {
                item {
                    CreateAppHeroCard(
                        appsBuiltCount = builtProjects.size,
                        maxAppsPerUser = appQuotaStatus.maxAppsPerUser,
                        remainingTokens = remainingTokens,
                        dailyLimit = dailyLimit,
                        templatesCount = templates.size,
                        onCreateApp = { onOpenAiBuilder(null) },
                        onBrowseTemplates = onBrowseTemplates
                    )
                }
            }

            // User's Built Projects (up to 5 slots)
            if (builtProjects.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Your Projects",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Preview, customize icon/theme, or edit live in AI Studio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(CatGreenFg, CatGreenBg)
                        ) {
                            Text(
                                text = "${builtProjects.size} / ${appQuotaStatus.maxAppsPerUser} Slots",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = CatGreenFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                itemsIndexed(builtProjects, key = { _, app -> app.packageName }) { index, builtApp ->
                    BuiltAppSummaryCard(
                        slotIndex = index + 1,
                        maxSlots = appQuotaStatus.maxAppsPerUser,
                        builtApp = builtApp,
                        apkBuildState = apkBuildState,
                        onRebuild = { onRebuildSavedApp(builtApp) },
                        onCustomize = { projectToCustomize = builtApp },
                        onPreview = { onPreviewSavedApp(builtApp) },
                        onOpenInAi = { onOpenBuiltAppInAi(builtApp) },
                        onDelete = { projectToDelete = builtApp },
                        onInstallApk = onInstallApk,
                        onSaveApk = onSaveApkToDownloads,
                        onShareApk = onShareApk,
                        onClearError = onClearApkError
                    )
                }
            }

            // Spotlight jump to Dedicated Templates Tab
            item {
                BuildxCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    onClick = onBrowseTemplates
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                IconBadge3D(
                                    icon = AppIcons.Category,
                                    fgColor = CatPurpleFg,
                                    bgColor = CatPurpleBg,
                                    size = 46.dp
                                )
                                Column {
                                    Text(
                                        text = "Explore ${templates.size}+ App Templates",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Camera scanners, speech apps, calculators, games & utilities",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = softTint(BuildxBlue, BuildxBlueSoft)
                            ) {
                                Text(
                                    text = "Browse All",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = BuildxBlue,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }

                        if (spotlightTemplates.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                spotlightTemplates.forEach { tpl ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        onClick = { onPreviewTemplate(tpl) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = BuildxEmerald,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = tpl.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun CreateAppHeroCard(
    appsBuiltCount: Int,
    maxAppsPerUser: Int,
    remainingTokens: Int,
    dailyLimit: Int,
    templatesCount: Int,
    onCreateApp: () -> Unit,
    onBrowseTemplates: () -> Unit
) {
    val freeSlots = (maxAppsPerUser - appsBuiltCount).coerceAtLeast(0)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, BuildxCyan.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .shadow(14.dp, RoundedCornerShape(24.dp), spotColor = BuildxBlue.copy(alpha = 0.28f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(HeroGradientBrush)
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$freeSlots OF $maxAppsPerUser PROJECT SLOTS FREE",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF7DD3FC),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$remainingTokens / $dailyLimit tokens",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Build a Native Android App",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )

                Text(
                    text = "Describe your app idea or pick from $templatesCount+ ready blueprints. Buildx configures your icon, package ID, hardware permissions, and compiles a signed APK right on device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFE2E8F0)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GradientPillButton(
                        text = "Create App",
                        leadingIcon = Icons.Rounded.Add,
                        accentStart = BuildxCyan,
                        accentEnd = BuildxBlue,
                        onClick = onCreateApp,
                        modifier = Modifier.weight(1.1f),
                        testTag = "create_app_button"
                    )
                    BuildxOutlinedPillButton(
                        text = "Templates",
                        leadingIcon = AppIcons.Category,
                        accentColor = Color.White,
                        onClick = onBrowseTemplates,
                        modifier = Modifier.weight(0.9f),
                        testTag = "hero_browse_templates_button"
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltAppSummaryCard(
    slotIndex: Int,
    maxSlots: Int,
    builtApp: BuiltAppRecord,
    apkBuildState: BuildxApkBuildState,
    onRebuild: () -> Unit,
    onCustomize: () -> Unit,
    onPreview: () -> Unit,
    onOpenInAi: () -> Unit,
    onDelete: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApk: () -> Unit,
    onShareApk: (File) -> Unit,
    onClearError: () -> Unit
) {
    BuildxCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("built_project_card_${builtApp.packageName}"),
        cornerRadius = 22.dp,
        border = BorderStroke(1.dp, BuildxEmerald.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = softTint(CatGreenFg, CatGreenBg)
                ) {
                    Text(
                        text = "PROJECT #$slotIndex OF $maxSlots",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CatGreenFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "v${builtApp.versionName} • Build #${builtApp.rebuildCount}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconBadge3D(
                    icon = AppIcons.AndroidApk,
                    fgColor = CatGreenFg,
                    bgColor = CatGreenBg,
                    size = 48.dp,
                    useSolidGradient = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = builtApp.appName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = builtApp.packageName,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = BuildxBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (builtApp.templateName.isNotBlank() || builtApp.permissions.isNotEmpty() || builtApp.extraFiles.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (builtApp.templateName.isNotBlank()) {
                        SmallPillTag(
                            label = "Blueprint: ${builtApp.templateName}",
                            fg = CatPurpleFg,
                            bg = CatPurpleBg
                        )
                    }
                    if (builtApp.extraFiles.isNotEmpty()) {
                        SmallPillTag(
                            label = "${builtApp.extraFiles.size + 1} Modules",
                            fg = CatBlueFg,
                            bg = CatBlueBg
                        )
                    }
                    builtApp.permissions.forEach { perm ->
                        SmallPillTag(
                            label = perm.substringAfterLast('.'),
                            fg = CatBlueFg,
                            bg = CatBlueBg
                        )
                    }
                }
            }

            if (apkBuildState.isBuilding && apkBuildState.activeMessageId == null) {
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

            if (!apkBuildState.errorMessage.isNullOrBlank() && apkBuildState.activeMessageId == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = softTint(CatRedFg, CatRedBg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = apkBuildState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CatRedFg,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearError) { Text("Dismiss") }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GradientPillButton(
                    text = if (apkBuildState.isBuilding) "Building..." else "Rebuild APK",
                    leadingIcon = AppIcons.AndroidApk,
                    enabled = !apkBuildState.isBuilding,
                    onClick = onRebuild,
                    modifier = Modifier.weight(1f),
                    testTag = "rebuild_saved_app_button_${slotIndex}"
                )
                BuildxIconActionButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Customize APK settings",
                    accentColor = CatPurpleFg,
                    onClick = onCustomize,
                    testTag = "customize_saved_app_button_${slotIndex}"
                )
                if (builtApp.html.isNotBlank() || builtApp.templateId.isNotBlank() || builtApp.extraFiles.isNotEmpty()) {
                    BuildxIconActionButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview app",
                        accentColor = BuildxEmerald,
                        onClick = onPreview,
                        testTag = "preview_saved_app_button_${slotIndex}"
                    )
                }
                BuildxIconActionButton(
                    icon = AppIcons.AutoAwesome,
                    contentDescription = "Edit in Buildx AI Studio",
                    accentColor = BuildxBlue,
                    onClick = onOpenInAi,
                    testTag = "open_ai_chat_button_${slotIndex}"
                )
                BuildxIconActionButton(
                    icon = AppIcons.DeleteOutline,
                    contentDescription = "Delete project",
                    accentColor = CatRedFg,
                    onClick = onDelete,
                    testTag = "delete_saved_app_button_${slotIndex}"
                )
            }

            val apk = apkBuildState.lastResult
            if (apk != null && apk.packageName == builtApp.packageName) {
                val sizeMb = String.format(Locale.US, "%.2f MB", apk.sizeBytes / (1024.0 * 1024.0))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = softTint(CatGreenFg, CatGreenBg),
                    border = BorderStroke(1.dp, CatGreenFg.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "APK Ready: ${apk.file.name} ($sizeMb)",
                            style = MaterialTheme.typography.labelMedium,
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
                                onClick = { onInstallApk(apk.file) },
                                modifier = Modifier.weight(1f),
                                testTag = "home_install_apk_button"
                            )
                            BuildxIconActionButton(
                                icon = AppIcons.SaveAlt,
                                contentDescription = "Save APK to Downloads",
                                onClick = onSaveApk,
                                testTag = "home_save_apk_button"
                            )
                            BuildxIconActionButton(
                                icon = Icons.Rounded.Share,
                                contentDescription = "Share APK",
                                onClick = { onShareApk(apk.file) },
                                testTag = "home_share_apk_button"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallPillTag(label: String, fg: Color, bg: Color) {
    Surface(
        shape = RoundedCornerShape(50),
        color = softTint(fg, bg)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
