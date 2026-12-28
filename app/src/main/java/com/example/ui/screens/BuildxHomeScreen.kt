package com.example.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.BuiltAppRecord
import com.example.data.RemoteNotification
import com.example.data.TemplateSummary
import com.example.data.UserAppQuotaStatus
import com.example.data.UserCloudRepository
import com.example.data.deleteGoogleAccount
import com.example.data.signOutFromGoogle
import com.example.ui.BuildxApkBuildState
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
import com.example.ui.theme.BuildxGold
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
import com.example.ui.theme.LocalIsDarkTheme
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
    templatesLoading: Boolean,
    appQuotaStatus: UserAppQuotaStatus,
    apkBuildState: BuildxApkBuildState,
    dailyLimit: Int,
    remainingTokens: Int,
    announcementText: String,
    maintenanceMode: Boolean,
    notifications: List<RemoteNotification>,
    unreadNotificationCount: Int,
    onToggleDarkTheme: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAiBuilder: (seedPrompt: String?) -> Unit,
    onPreviewTemplate: (TemplateSummary) -> Unit,
    onRebuildSavedApp: () -> Unit,
    onPreviewSavedApp: (BuiltAppRecord) -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApkToDownloads: () -> Unit,
    onShareApk: (File) -> Unit,
    onClearApkError: () -> Unit,
    onMarkNotificationsRead: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val cloudRepo = remember(context) { UserCloudRepository(context) }

    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }

    val filteredTemplates = remember(templates, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase(Locale.US)
        templates.filter { tpl ->
            val catMatch = when (selectedCategory) {
                "Camera & Mic" -> tpl.permissions.any {
                    it.contains("CAMERA") || it.contains("RECORD_AUDIO") || it.contains("LOCATION")
                } || tpl.slug.contains("camera") || tpl.slug.contains("speech") || tpl.slug.contains("voice") || tpl.slug.contains("audio")
                "Calculators" -> listOf("calc", "converter", "bmi", "loan", "tip", "currency", "gpa", "age", "discount", "percentage")
                    .any { kw -> tpl.slug.contains(kw) || tpl.name.lowercase(Locale.US).contains(kw) }
                "Games" -> listOf("game", "snake", "chess", "tic", "tetris", "sudoku", "2048", "flappy", "pong", "quiz", "memory", "dino", "breakout", "minesweeper", "whack", "simon")
                    .any { kw -> tpl.slug.contains(kw) || tpl.name.lowercase(Locale.US).contains(kw) || tpl.description.lowercase(Locale.US).contains(kw) }
                "Tools" -> listOf("note", "todo", "timer", "clock", "paint", "draw", "qr", "password", "markdown", "json", "regex", "color", "editor", "clipboard", "calendar")
                    .any { kw -> tpl.slug.contains(kw) || tpl.name.lowercase(Locale.US).contains(kw) }
                else -> true
            }
            if (!catMatch) return@filter false
            if (q.isEmpty()) return@filter true
            tpl.name.lowercase(Locale.US).contains(q) ||
                tpl.slug.lowercase(Locale.US).contains(q) ||
                tpl.description.lowercase(Locale.US).contains(q) ||
                tpl.keywords.any { it.lowercase(Locale.US).contains(q) } ||
                tpl.permissions.any { it.lowercase(Locale.US).contains(q) }
        }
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
                        "No notifications yet. New templates and server updates appear here.",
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
                    Text("App Slot Quota", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${appQuotaStatus.appsBuiltCount} / ${appQuotaStatus.maxAppsPerUser} App Built",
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
                if (!deleteError.isNullOrBlank()) {
                    Text(deleteError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = CatRedFg)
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
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "delete_account_button"
                )
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Buildx Account?") },
            text = { Text("This permanently deletes your Buildx cloud profile and quota record.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        deleteGoogleAccount(
                            credentialManager = credentialManager,
                            scope = scope,
                            deleteCloudData = { uid -> cloudRepo.deleteAccountData(uid) },
                            onSuccess = { showAccountSheet = false },
                            onError = { err -> deleteError = err }
                        )
                    }
                ) {
                    Text("Delete", color = CatRedFg)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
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
                                text = "Buildx",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "AI App Builder • $remainingTokens/$dailyLimit tok",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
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

            // Hero Studio Card (1-App Slot)
            item {
                val builtApp = appQuotaStatus.builtApp
                if (appQuotaStatus.canBuildNewApp || builtApp == null) {
                    CreateAppHeroCard(
                        appsBuiltCount = appQuotaStatus.appsBuiltCount,
                        maxAppsPerUser = appQuotaStatus.maxAppsPerUser,
                        remainingTokens = remainingTokens,
                        dailyLimit = dailyLimit,
                        templatesCount = templates.size,
                        onCreateApp = { onOpenAiBuilder(null) }
                    )
                } else {
                    BuiltAppSummaryCard(
                        builtApp = builtApp,
                        apkBuildState = apkBuildState,
                        onRebuild = onRebuildSavedApp,
                        onPreview = { onPreviewSavedApp(builtApp) },
                        onOpenBuilder = { onOpenAiBuilder(null) },
                        onInstallApk = onInstallApk,
                        onSaveApk = onSaveApkToDownloads,
                        onShareApk = onShareApk,
                        onClearError = onClearApkError
                    )
                }
            }

            // Uploaded Templates Header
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
                            text = "App Templates",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Check permissions & build instant APK via AI Chat",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = softTint(BuildxBlue, BuildxBlueSoft)
                        ) {
                            Text(
                                text = "${templates.size} ZIP",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = BuildxBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        CircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Refresh templates",
                            onClick = onRefresh,
                            testTag = "refresh_templates_button"
                        )
                    }
                }
            }

            if (templates.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search ${templates.size} templates (camera, speech, calc...)") },
                            leadingIcon = {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BuildxBlue,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("template_search_input")
                        )

                        val categories = listOf("All", "Camera & Mic", "Calculators", "Games", "Tools")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { cat ->
                                val selected = selectedCategory == cat
                                val labelText = if (cat == "All") "All (${templates.size})" else cat
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) BuildxBlue else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) BuildxBlue else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    onClick = { selectedCategory = cat },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = labelText,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (templatesLoading && templates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Loading templates from server...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else if (templates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No ZIP Templates Uploaded Yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tap \"Create an App\" above to describe any app in Buildx AI Chat, or upload HTML .zip templates with Android permissions in your Admin Panel.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GradientPillButton(
                                text = "Open AI App Builder",
                                leadingIcon = AppIcons.AutoAwesome,
                                onClick = { onOpenAiBuilder(null) },
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "empty_templates_create_button"
                            )
                        }
                    }
                }
            } else if (filteredTemplates.isEmpty()) {
                item {
                    BuildxCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "No matching template found",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "You can build \"$searchQuery\" from scratch using Buildx AI!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GradientPillButton(
                                text = "Ask Buildx AI to Build It",
                                leadingIcon = AppIcons.AutoAwesome,
                                onClick = {
                                    val q = searchQuery.trim()
                                    onOpenAiBuilder(if (q.isNotEmpty()) "Create a $q app" else null)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else {
                items(filteredTemplates, key = { it.id }) { tpl ->
                    TemplateCatalogCard(
                        template = tpl,
                        onPreviewTemplate = { onPreviewTemplate(tpl) },
                        onUseTemplate = {
                            onOpenAiBuilder("Create a ${tpl.name} app")
                        }
                    )
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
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
    onCreateApp: () -> Unit
) {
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
                            text = "$appsBuiltCount / $maxAppsPerUser APP SLOT FREE",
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
                    text = "Create an App",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )

                Text(
                    text = "Chat what you want to build (e.g. \"Create a calculator app\"). Buildx checks $templatesCount uploaded template(s), sets your app name & package ID, adds permissions, and signs your APK offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFE2E8F0)
                )

                GradientPillButton(
                    text = "Create an App",
                    leadingIcon = Icons.Rounded.Add,
                    accentStart = BuildxCyan,
                    accentEnd = BuildxBlue,
                    onClick = onCreateApp,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "create_app_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltAppSummaryCard(
    builtApp: BuiltAppRecord,
    apkBuildState: BuildxApkBuildState,
    onRebuild: () -> Unit,
    onPreview: () -> Unit,
    onOpenBuilder: () -> Unit,
    onInstallApk: (File) -> Unit,
    onSaveApk: () -> Unit,
    onShareApk: (File) -> Unit,
    onClearError: () -> Unit
) {
    BuildxCard(
        modifier = Modifier.fillMaxWidth(),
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
                        text = "1 / 1 APP SLOT CLAIMED",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = CatGreenFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "v${builtApp.versionName} • Rebuild #${builtApp.rebuildCount}",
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

            if (builtApp.templateName.isNotBlank() || builtApp.permissions.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (builtApp.templateName.isNotBlank()) {
                        SmallPillTag(
                            label = "Template: ${builtApp.templateName}",
                            fg = CatPurpleFg,
                            bg = CatPurpleBg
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GradientPillButton(
                    text = if (apkBuildState.isBuilding) "Building..." else "Rebuild APK",
                    leadingIcon = AppIcons.AndroidApk,
                    enabled = !apkBuildState.isBuilding,
                    onClick = onRebuild,
                    modifier = Modifier.weight(1f),
                    testTag = "rebuild_saved_app_button"
                )
                if (builtApp.html.isNotBlank() || builtApp.templateId.isNotBlank()) {
                    BuildxIconActionButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview HTML",
                        accentColor = BuildxEmerald,
                        onClick = onPreview,
                        testTag = "preview_saved_app_button"
                    )
                }
                BuildxIconActionButton(
                    icon = AppIcons.AutoAwesome,
                    contentDescription = "Open AI Builder",
                    accentColor = BuildxBlue,
                    onClick = onOpenBuilder,
                    testTag = "open_ai_chat_button"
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateCatalogCard(
    template: TemplateSummary,
    onPreviewTemplate: () -> Unit,
    onUseTemplate: () -> Unit
) {
    BuildxCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        onClick = onUseTemplate
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconBadge3D(
                    icon = AppIcons.Code,
                    fgColor = CatBlueFg,
                    bgColor = CatBlueBg,
                    size = 46.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = template.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val sizeKb = (template.sizeBytes / 1024L).coerceAtLeast(1L)
                    Text(
                        text = "${template.entryFile} • ${template.fileCount} files • ${sizeKb} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BuildxIconActionButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Preview ${template.name}",
                        accentColor = BuildxEmerald,
                        onClick = onPreviewTemplate,
                        testTag = "preview_tpl_${template.slug}"
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = softTint(BuildxBlue, BuildxBlueSoft)
                    ) {
                        Text(
                            text = "Use",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = BuildxBlue,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (template.description.isNotBlank()) {
                Text(
                    text = template.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (template.permissions.isNotEmpty() || template.keywords.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    template.permissions.forEach { perm ->
                        SmallPillTag(
                            label = perm,
                            fg = BuildxGold,
                            bg = Color(0xFFFEF3C7)
                        )
                    }
                    template.keywords.take(4).forEach { kw ->
                        SmallPillTag(
                            label = "#$kw",
                            fg = MaterialTheme.colorScheme.onSurfaceVariant,
                            bg = MaterialTheme.colorScheme.surfaceVariant
                        )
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
