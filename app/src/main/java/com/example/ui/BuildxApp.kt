package com.example.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.BuildxAuthGateScreen
import com.example.ui.components.HtmlPreviewDialog
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.BuildxHomeScreen

private object BuildxRoutes {
    const val HOME = "home"
    const val AI_BUILDER = "ai_builder"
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
    val previewHtml by vm.previewHtml.collectAsStateWithLifecycle()
    val previewWorkspace by vm.previewWorkspace.collectAsStateWithLifecycle()

    if (previewHtml != null) {
        HtmlPreviewDialog(
            htmlCode = previewHtml.orEmpty(),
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

    NavHost(
        navController = navController,
        startDestination = BuildxRoutes.HOME
    ) {
        composable(BuildxRoutes.HOME) {
            BuildxHomeScreen(
                user = signedInUser,
                isDarkTheme = isDarkTheme,
                templates = templates,
                templatesLoading = templatesLoading,
                appQuotaStatus = appQuotaStatus,
                apkBuildState = apkBuildState,
                dailyLimit = chatState.dailyLimit,
                remainingTokens = chatState.remainingToday,
                announcementText = announcementText,
                maintenanceMode = maintenanceMode,
                notifications = notifications,
                unreadNotificationCount = unreadCount,
                onToggleDarkTheme = { vm.toggleDarkTheme() },
                onRefresh = { vm.refreshAllStudioData() },
                onOpenAiBuilder = { seedPrompt ->
                    vm.selectBuilderTab(0)
                    navController.navigate(BuildxRoutes.AI_BUILDER)
                    if (!seedPrompt.isNullOrBlank()) {
                        vm.sendChatMessage(seedPrompt)
                    }
                },
                onPreviewTemplate = { template ->
                    vm.openTemplateInPreview(template, switchToPreviewTab = true)
                    navController.navigate(BuildxRoutes.AI_BUILDER)
                },
                onRebuildSavedApp = { vm.rebuildSavedApp() },
                onPreviewSavedApp = { builtApp -> vm.previewBuiltApp(builtApp) },
                onInstallApk = { file -> vm.installApk(file) },
                onSaveApkToDownloads = {
                    apkBuildState.lastResult?.let { vm.saveApkToDownloads(it) }
                },
                onShareApk = { file -> vm.shareApk(file) },
                onClearApkError = { vm.clearApkError() },
                onMarkNotificationsRead = { vm.markAllNotificationsRead() }
            )
        }

        composable(BuildxRoutes.AI_BUILDER) {
            AiChatScreen(
                chatState = chatState,
                previewWorkspace = previewWorkspace,
                apkBuildState = apkBuildState,
                onBack = { navController.popBackStack() },
                onSelectTab = { vm.selectBuilderTab(it) },
                onBrowseTemplates = { navController.popBackStack() },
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
                onBuildApk = { spec, appName, pkg, msgId ->
                    vm.buildApkFromSpec(
                        spec = spec,
                        customAppName = appName,
                        customPackageName = pkg,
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
