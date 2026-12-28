package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.ParsedBuildxAppSpec
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.HtmlPreviewDialog
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.BuildxHomeScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.theme.AppIcons

private object BuildxRoutes {
    const val HOME = "home"
    const val AI_BUILDER = "ai_builder"
}

private enum class BuildxMainTab {
    STUDIO,
    TEMPLATES
}

@Composable
fun BuildxApp(vm: BuildxViewModel) {
    val currentUser by vm.currentUser.collectAsStateWithLifecycle()
    val isDarkTheme by vm.isDarkTheme.collectAsStateWithLifecycle()
    val isVerifyingDevice by vm.isVerifyingDevice.collectAsStateWithLifecycle()
    val authErrorMessage by vm.authErrorMessage.collectAsStateWithLifecycle()
    val prefs by vm.preferences.collectAsStateWithLifecycle()

    val templates by vm.templates.collectAsStateWithLifecycle()
    val templatesLoading by vm.templatesLoading.collectAsStateWithLifecycle()
    val appQuotaStatus by vm.appQuotaStatus.collectAsStateWithLifecycle()
    val apkBuildState by vm.apkBuildState.collectAsStateWithLifecycle()
    val chatState by vm.chatUiState.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val unreadCount by vm.unreadNotificationCount.collectAsStateWithLifecycle()
    val announcementText by vm.announcementText.collectAsStateWithLifecycle()
    val maintenanceMode by vm.maintenanceMode.collectAsStateWithLifecycle()
    val previewDialog by vm.previewDialog.collectAsStateWithLifecycle()
    val previewWorkspace by vm.previewWorkspace.collectAsStateWithLifecycle()
    val customIconBitmap by vm.customIconBitmap.collectAsStateWithLifecycle()
    val customizationConfig by vm.customizationConfig.collectAsStateWithLifecycle()

    if (previewDialog != null) {
        val dlg = previewDialog!!
        HtmlPreviewDialog(
            htmlCode = dlg.htmlCode,
            extraAssets = dlg.extraAssets,
            declaredPermissions = dlg.permissions,
            onDismiss = { vm.closeHtmlPreview() }
        )
    }

    val signedInUser = currentUser
    if (signedInUser == null || isVerifyingDevice) {
        BuildxAuthGateScreen(
            dailyChatLimit = chatState.dailyLimit,
            boundEmailMasked = prefs.boundEmailMasked,
            externalError = authErrorMessage,
            isVerifyingDevice = isVerifyingDevice,
            onSignedIn = { vm.clearAuthError() }
        )
        return
    }

    val navController = rememberNavController()
    var activeMainTab by rememberSaveable { mutableStateOf(BuildxMainTab.STUDIO) }

    NavHost(
        navController = navController,
        startDestination = BuildxRoutes.HOME
    ) {
        composable(BuildxRoutes.HOME) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val templatesIcon: @Composable () -> Unit = {
                    BadgedBox(
                        badge = {
                            if (templates.isNotEmpty()) {
                                Badge {
                                    Text(templates.size.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = AppIcons.Category,
                            contentDescription = "Templates"
                        )
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = activeMainTab == BuildxMainTab.STUDIO,
                                    onClick = { activeMainTab = BuildxMainTab.STUDIO },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Home,
                                            contentDescription = "Studio"
                                        )
                                    },
                                    label = { Text("Studio") },
                                    modifier = Modifier.testTag("nav_tab_studio")
                                )
                                NavigationBarItem(
                                    selected = activeMainTab == BuildxMainTab.TEMPLATES,
                                    onClick = { activeMainTab = BuildxMainTab.TEMPLATES },
                                    icon = templatesIcon,
                                    label = { Text("Templates") },
                                    modifier = Modifier.testTag("nav_tab_templates")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail {
                                NavigationRailItem(
                                    selected = activeMainTab == BuildxMainTab.STUDIO,
                                    onClick = { activeMainTab = BuildxMainTab.STUDIO },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Home,
                                            contentDescription = "Studio"
                                        )
                                    },
                                    label = { Text("Studio") },
                                    modifier = Modifier.testTag("rail_tab_studio")
                                )
                                NavigationRailItem(
                                    selected = activeMainTab == BuildxMainTab.TEMPLATES,
                                    onClick = { activeMainTab = BuildxMainTab.TEMPLATES },
                                    icon = templatesIcon,
                                    label = { Text("Templates") },
                                    modifier = Modifier.testTag("rail_tab_templates")
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (activeMainTab) {
                                BuildxMainTab.STUDIO -> {
                                    BuildxHomeScreen(
                                        user = signedInUser,
                                        isDarkTheme = isDarkTheme,
                                        templates = templates,
                                        appQuotaStatus = appQuotaStatus,
                                        apkBuildState = apkBuildState,
                                        customIconBitmap = customIconBitmap,
                                        dailyLimit = chatState.dailyLimit,
                                        remainingTokens = chatState.remainingToday,
                                        announcementText = announcementText,
                                        maintenanceMode = maintenanceMode,
                                        notifications = notifications,
                                        unreadNotificationCount = unreadCount,
                                        onToggleDarkTheme = { vm.toggleDarkTheme() },
                                        onRefresh = { vm.refreshAllStudioData() },
                                        onBrowseTemplates = { activeMainTab = BuildxMainTab.TEMPLATES },
                                        onOpenAiBuilder = { seedPrompt ->
                                            vm.selectBuilderTab(0)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                            if (!seedPrompt.isNullOrBlank()) {
                                                vm.sendChatMessage(seedPrompt)
                                            }
                                        },
                                        onOpenBuiltAppInAi = { builtApp ->
                                            vm.openBuiltAppInAiStudio(builtApp, targetTab = 0)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                        },
                                        onRebuildSavedApp = { builtApp -> vm.rebuildSavedApp(builtApp) },
                                        onBuildCustomizedApp = { builtApp, cfg ->
                                            vm.updateCustomizationConfig(cfg)
                                            val spec = ParsedBuildxAppSpec(
                                                appName = cfg.appName,
                                                packageName = cfg.packageName,
                                                versionName = cfg.versionName,
                                                themeColorHex = cfg.themeColorHex,
                                                matchedTemplateId = builtApp.templateId.ifBlank { null },
                                                matchedTemplateName = builtApp.templateName.ifBlank { null },
                                                permissions = builtApp.permissions,
                                                inlineHtml = builtApp.html.ifBlank { null },
                                                extraFiles = builtApp.extraFiles,
                                                orientation = cfg.orientation,
                                                fullscreen = cfg.fullscreen,
                                                splashEnabled = cfg.splashEnabled,
                                                splashSubtitle = cfg.splashSubtitle
                                            )
                                            vm.buildApkFromSpec(
                                                spec = spec,
                                                customAppName = cfg.appName,
                                                customPackageName = cfg.packageName,
                                                customization = cfg
                                            )
                                        },
                                        onSaveCustomization = { cfg -> vm.updateCustomizationConfig(cfg) },
                                        onPickCustomIconUri = { uri -> vm.setCustomAppIconUri(uri) },
                                        onClearCustomIcon = { vm.clearCustomAppIcon() },
                                        onDeleteProject = { pkg -> vm.deleteProject(pkg) },
                                        onPreviewSavedApp = { builtApp -> vm.previewBuiltApp(builtApp) },
                                        onPreviewTemplate = { template ->
                                            vm.openTemplateInPreview(template, switchToPreviewTab = true)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                        },
                                        onInstallApk = { file -> vm.installApk(file) },
                                        onSaveApkToDownloads = {
                                            apkBuildState.lastResult?.let { vm.saveApkToDownloads(it) }
                                        },
                                        onShareApk = { file -> vm.shareApk(file) },
                                        onClearApkError = { vm.clearApkError() },
                                        onMarkNotificationsRead = { vm.markAllNotificationsRead() }
                                    )
                                }

                                BuildxMainTab.TEMPLATES -> {
                                    TemplatesScreen(
                                        templates = templates,
                                        templatesLoading = templatesLoading,
                                        appQuotaStatus = appQuotaStatus,
                                        onRefresh = { vm.refreshAllStudioData() },
                                        onPreviewTemplate = { template ->
                                            vm.openTemplateInPreview(template, switchToPreviewTab = true)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                        },
                                        onUseTemplateWithAi = { template ->
                                            vm.openTemplateInPreview(template, switchToPreviewTab = false)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                            vm.sendChatMessage("Create a ${template.name} app")
                                        },
                                        onBuildCustomApp = { seedPrompt ->
                                            vm.selectBuilderTab(0)
                                            navController.navigate(BuildxRoutes.AI_BUILDER)
                                            if (!seedPrompt.isNullOrBlank()) {
                                                vm.sendChatMessage(seedPrompt)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composable(BuildxRoutes.AI_BUILDER) {
            AiChatScreen(
                chatState = chatState,
                previewWorkspace = previewWorkspace,
                apkBuildState = apkBuildState,
                templateCount = templates.size,
                customIconBitmap = customIconBitmap,
                customizationConfig = customizationConfig,
                onBack = { navController.popBackStack() },
                onSelectTab = { vm.selectBuilderTab(it) },
                onBrowseTemplates = {
                    activeMainTab = BuildxMainTab.TEMPLATES
                    navController.popBackStack()
                },
                onDraftChange = { vm.setDraftPrompt(it) },
                onModeChange = { vm.setChatMode(it) },
                onDepthChange = { vm.setChatDepth(it) },
                onSendPrompt = { vm.sendChatMessage(it) },
                onCustomizePreviewWithAi = { vm.sendChatMessage(it, forceEditActiveHtml = true) },
                onStopGeneration = { vm.stopGeneration() },
                onContinueMessage = { vm.continueChatMessage(it) },
                onRegenerateLast = { vm.regenerateLast() },
                onClearChat = { vm.clearChat() },
                onReportMessage = { snippet, reason, note -> vm.submitAiReport(snippet, reason, note) },
                onPreviewHtml = { vm.openHtmlPreview(it) },
                onOpenSpecInPreview = { spec -> vm.openSpecInPreviewTab(spec, switchToPreviewTab = true) },
                onPickCustomIconUri = { uri -> vm.setCustomAppIconUri(uri) },
                onClearCustomIcon = { vm.clearCustomAppIcon() },
                onUpdateCustomization = { cfg -> vm.updateCustomizationConfig(cfg) },
                onBuildApk = { spec, appName, pkg, customization, msgId ->
                    vm.buildApkFromSpec(
                        spec = spec,
                        customAppName = appName,
                        customPackageName = pkg,
                        customization = customization,
                        messageId = msgId
                    )
                },
                onRebuildExistingApp = { vm.rebuildSavedApp() },
                onInstallApk = { vm.installApk(it) },
                onSaveApkToDownloads = {
                    apkBuildState.lastResult?.let { vm.saveApkToDownloads(it) }
                },
                onShareApk = { vm.shareApk(it) }
            )
        }
    }
}
