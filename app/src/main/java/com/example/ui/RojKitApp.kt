package com.example.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.model.ToolCategoryId
import com.example.ui.components.ChatAuthGateScreen
import com.example.ui.components.MainTab
import com.example.ui.components.RojKitBottomBar
import com.example.ui.components.RojKitGlobalKeyboardHost
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.ConverterToolsScreen
import com.example.ui.screens.DevToolsScreen
import com.example.ui.screens.ExploreToolsScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FinanceToolsScreen
import com.example.ui.screens.HealthToolsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToolsScreen
import com.example.ui.screens.LanguageToolsScreen
import com.example.ui.screens.MediaApkToolsScreen
import com.example.ui.screens.NotificationsDialog
import com.example.ui.screens.PdfToolsScreen
import com.example.ui.screens.PhotoStudioScreen
import com.example.ui.screens.PocketToolsScreen
import com.example.ui.screens.ProductivityScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QrToolsScreen
import com.example.ui.screens.ScanSignStudioScreen
import com.example.ui.screens.SecurityToolsScreen
import com.example.ui.screens.TextStudioScreen
import com.example.ui.screens.TimeToolsScreen
import com.example.ui.screens.VpnToolScreen
import com.example.ui.screens.WeatherToolsScreen
import com.example.ui.screens.Web2ApkStudioScreen
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatRedFg
import kotlinx.coroutines.delay

private const val ROUTE_AI_CHAT = "screen_ai_chat"

@Composable
fun RojKitApp(vm: RojKitViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MainTab.HOME.route

    // Only collect tiny root-level dialog state here; screen flows are scoped per route
    // so Room/Firestore queries lazy-load and never recompose unrelated screens.
    val deviceLockError by vm.deviceLockError.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Background live config off the initial frame critical path
    LaunchedEffect(Unit) {
        delay(900L)
        vm.refreshLiveUpdates(force = false)
    }

    DisposableEffect(lifecycleOwner) {
        var firstResumeSkipped = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (firstResumeSkipped) {
                    firstResumeSkipped = false
                } else {
                    vm.refreshLiveUpdates(force = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showNotifications by remember { mutableStateOf(false) }

    val openCategory: (ToolCategoryId, Int) -> Unit = remember(navController) {
        { cat, tabIdx ->
            navController.navigate("${cat.route}/$tabIdx") {
                launchSingleTop = true
            }
        }
    }

    val safePopBack: () -> Unit = remember(navController) {
        {
            if (navController.previousBackStackEntry != null) {
                navController.popBackStack()
            }
        }
    }

    val navigateTab: (MainTab) -> Unit = remember(navController) {
        { tab ->
            navController.navigate(tab.route) {
                popUpTo(MainTab.HOME.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val isMainTabRoute = MainTab.entries.any { it.route == currentRoute }

    if (deviceLockError != null) {
        AlertDialog(
            onDismissRequest = vm::clearDeviceLockError,
            icon = { Icon(AppIcons.Security, contentDescription = null, tint = CatRedFg) },
            title = { Text("Device Already Linked") },
            text = { Text(deviceLockError.orEmpty()) },
            confirmButton = {
                TextButton(onClick = vm::clearDeviceLockError) {
                    Text("OK")
                }
            }
        )
    }

    if (showNotifications) {
        val notifications by vm.notifications.collectAsStateWithLifecycle()
        val notificationsRefreshing by vm.notificationsRefreshing.collectAsStateWithLifecycle()
        NotificationsDialog(
            notifications = notifications,
            isRefreshing = notificationsRefreshing,
            onRefresh = { vm.refreshLiveUpdates(force = true) },
            onDismiss = {
                vm.markNotificationsRead()
                showNotifications = false
            }
        )
    }

    RojKitGlobalKeyboardHost {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = MainTab.HOME.route,
                modifier = Modifier.fillMaxSize(),
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { ExitTransition.None }
            ) {
                composable(MainTab.HOME.route) {
                    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
                    val hasUnread by vm.hasUnreadNotifications.collectAsStateWithLifecycle()
                    val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
                    val announcementBanner by vm.announcementBanner.collectAsStateWithLifecycle()
                    HomeScreen(
                        searchQuery = searchQuery,
                        hasUnreadNotifications = hasUnread,
                        dailyChatLimit = dailyChatLimit,
                        announcementBanner = announcementBanner,
                        onSearchChange = vm::updateSearchQuery,
                        onOpenNotifications = {
                            showNotifications = true
                            vm.refreshLiveUpdates(force = true)
                        },
                        onOpenSettings = { navigateTab(MainTab.PROFILE) },
                        onOpenChat = { navController.navigate(ROUTE_AI_CHAT) { launchSingleTop = true } },
                        onViewAllTools = { navigateTab(MainTab.CATEGORIES) },
                        onOpenCategory = openCategory
                    )
                }

                composable(MainTab.CATEGORIES.route) {
                    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                    CategoriesScreen(
                        favoriteIds = favoriteIds,
                        onToggleFavorite = vm::toggleFavorite,
                        onOpenCategory = openCategory,
                        onOpenChat = { navController.navigate(ROUTE_AI_CHAT) { launchSingleTop = true } }
                    )
                }

            composable(MainTab.FAVORITES.route) {
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                FavoritesScreen(
                    favoriteIds = favoriteIds,
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenCategory = openCategory,
                    onExploreAll = { navigateTab(MainTab.CATEGORIES) }
                )
            }

            composable(MainTab.PROFILE.route) {
                val prefs by vm.preferences.collectAsStateWithLifecycle()
                val isDarkTheme by vm.isDarkTheme.collectAsStateWithLifecycle()
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                val notes by vm.notes.collectAsStateWithLifecycle()
                val todos by vm.todos.collectAsStateWithLifecycle()
                val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
                ProfileScreen(
                    prefs = prefs,
                    isDarkTheme = isDarkTheme,
                    currentUser = currentUser,
                    favoriteCount = favoriteIds.size,
                    noteCount = notes.size,
                    todoCount = todos.size,
                    dailyChatLimit = dailyChatLimit,
                    onToggleTheme = vm::setDarkTheme,
                    onUpdateName = vm::setDisplayName,
                    onSignedIn = vm::onUserSignedIn,
                    onSignedOut = vm::onUserSignedOut,
                    onDeleteCloudData = vm::deleteCloudAccountData
                )
            }

            composable(ROUTE_AI_CHAT) {
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
                val prefs by vm.preferences.collectAsStateWithLifecycle()
                val user = currentUser
                if (user == null) {
                    ChatAuthGateScreen(
                        dailyChatLimit = dailyChatLimit,
                        boundEmailMasked = prefs.boundEmailMasked,
                        onBack = safePopBack,
                        onSignedIn = vm::onUserSignedIn
                    )
                } else {
                    key(user.uid) {
                        val prefs by vm.preferences.collectAsStateWithLifecycle()
                        val cloudAccount by vm.cloudAccount.collectAsStateWithLifecycle()
                        val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
                        val chatSending by vm.chatSending.collectAsStateWithLifecycle()
                        val chatError by vm.chatError.collectAsStateWithLifecycle()
                        val maxChatChars by vm.maxChatCharsFlow.collectAsStateWithLifecycle()
                        val proxyUsedToday by vm.proxyUsedToday.collectAsStateWithLifecycle()
                        val aiChatMode by vm.aiChatMode.collectAsStateWithLifecycle()
                        val aiResponseDepth by vm.aiResponseDepth.collectAsStateWithLifecycle()
                        val webSearchPref by vm.webSearchPreference.collectAsStateWithLifecycle()
                        val chatStatusText by vm.chatStatusText.collectAsStateWithLifecycle()
                        val liveChatProgress by vm.liveChatProgress.collectAsStateWithLifecycle()
                        val readAloudState by vm.readAloudState.collectAsStateWithLifecycle()
                        LaunchedEffect(user.uid) {
                            vm.refreshLiveUpdates(force = false)
                            vm.refreshChatStatus()
                        }
                        AiChatScreen(
                            messages = chatMessages,
                            isSending = chatSending,
                            chatStatusText = chatStatusText,
                            liveProgress = liveChatProgress,
                            errorMessage = chatError,
                            remainingToday = vm.remainingChatMessages(
                                p = prefs,
                                account = cloudAccount,
                                limitOverride = dailyChatLimit,
                                serverUsedOverride = proxyUsedToday
                            ),
                            usedToday = vm.usedChatMessagesToday(
                                p = prefs,
                                account = cloudAccount,
                                serverUsedOverride = proxyUsedToday
                            ),
                            dailyLimit = dailyChatLimit,
                            maxChars = maxChatChars,
                            resetLabel = vm.chatResetLabel(prefs),
                            selectedMode = aiChatMode,
                            selectedDepth = aiResponseDepth,
                            webSearchPreference = webSearchPref,
                            readAloudState = readAloudState,
                            onSelectMode = vm::setAiChatMode,
                            onSelectDepth = vm::setAiResponseDepth,
                            onCycleWebSearch = vm::cycleWebSearchPreference,
                            onToggleReadAloud = vm::toggleReadAloud,
                            onCycleReadAloudVoice = vm::cycleReadAloudVoice,
                            onDismissReadAloudError = vm::dismissReadAloudError,
                            onBack = safePopBack,
                            onSendMessage = vm::sendChatMessage,
                            onStopGeneration = vm::stopChatGeneration,
                            onContinueMessage = vm::continueLastResponse,
                            onRegenerateLast = vm::regenerateLastResponse,
                            onClearChat = vm::clearChat,
                            onDismissError = vm::dismissChatError,
                            onReportMessage = vm::reportAiMessage
                        )
                    }
                }
            }

            composable(
                route = "${ToolCategoryId.CALCULATOR.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val calcHistory by vm.calcHistory.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                CalculatorScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    history = calcHistory,
                    isFavorite = ToolCategoryId.CALCULATOR.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.CALCULATOR.route) },
                    onSaveHistory = vm::addCalcHistory,
                    onClearHistory = vm::clearCalcHistory
                )
            }

            composable(
                route = "${ToolCategoryId.PDF.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                PdfToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.PDF.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.PDF.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.IMAGE.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                ImageToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.IMAGE.route in favoriteIds,
                    onRemoveBackgroundOnDevice = vm.bgRemoverService::removeBackgroundOnDevice,
                    onCompositeBackdrop = vm.bgRemoverService::compositeBackground,
                    onSaveToGallery = vm.bgRemoverService::saveBitmapToGallery,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.IMAGE.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.TIME.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val alarms by vm.alarms.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                TimeToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    alarms = alarms,
                    isFavorite = ToolCategoryId.TIME.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.TIME.route) },
                    onAddAlarm = vm::addAlarm,
                    onToggleAlarm = vm::toggleAlarm,
                    onDeleteAlarm = vm::deleteAlarm
                )
            }

            composable(
                route = "${ToolCategoryId.HEALTH.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val prefs by vm.preferences.collectAsStateWithLifecycle()
                val waterLogs by vm.waterLogs.collectAsStateWithLifecycle()
                val calorieLogs by vm.calorieLogs.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                HealthToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    prefs = prefs,
                    waterLogs = waterLogs,
                    calorieLogs = calorieLogs,
                    isFavorite = ToolCategoryId.HEALTH.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.HEALTH.route) },
                    onAddWater = vm::addWater,
                    onResetWater = vm::resetWater,
                    onAddManualSteps = vm::addManualSteps,
                    onResetManualSteps = vm::resetManualSteps,
                    onAddCalorie = vm::addCalorie,
                    onDeleteCalorie = vm::deleteCalorie
                )
            }

            composable(
                route = "${ToolCategoryId.SECURITY.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val prefs by vm.preferences.collectAsStateWithLifecycle()
                val vaultUnlocked by vm.vaultUnlocked.collectAsStateWithLifecycle()
                val vaultItems by vm.vaultItems.collectAsStateWithLifecycle()
                val secureNotes by vm.secureNotes.collectAsStateWithLifecycle()
                val vaultFiles by vm.vaultFiles.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                SecurityToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    prefs = prefs,
                    vaultUnlocked = vaultUnlocked,
                    vaultItems = vaultItems,
                    secureNotes = secureNotes,
                    vaultFiles = vaultFiles,
                    isFavorite = ToolCategoryId.SECURITY.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.SECURITY.route) },
                    onSetPin = vm::setVaultPin,
                    onTryUnlock = vm::tryUnlockVault,
                    onLockVault = vm::lockVault,
                    onAddVaultItem = vm::addVaultItem,
                    onDeleteVaultItem = vm::deleteVaultItem,
                    onAddSecureNote = vm::addSecureNote,
                    onDeleteSecureNote = vm::deleteSecureNote,
                    onImportEncryptedFile = vm::importEncryptedVaultFile,
                    onDecryptPreviewBytes = vm::decryptVaultPreviewBytes,
                    onRestoreVaultFile = vm::exportVaultFileToDownloads,
                    onShareVaultFile = vm::exportVaultFileForShare,
                    onDeleteEncryptedFile = vm::deleteEncryptedVaultFile
                )
            }

            composable(
                route = "${ToolCategoryId.PRODUCTIVITY.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val todos by vm.todos.collectAsStateWithLifecycle()
                val notes by vm.notes.collectAsStateWithLifecycle()
                val plannerItems by vm.plannerItems.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                ProductivityScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    todos = todos,
                    notes = notes,
                    plannerItems = plannerItems,
                    isFavorite = ToolCategoryId.PRODUCTIVITY.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.PRODUCTIVITY.route) },
                    onSaveTodo = vm::saveTodo,
                    onToggleTodo = vm::toggleTodo,
                    onDeleteTodo = vm::deleteTodo,
                    onSaveNote = vm::saveNote,
                    onDeleteNote = vm::deleteNote,
                    onAddPlanner = vm::addPlannerItem,
                    onTogglePlanner = vm::togglePlannerItem,
                    onDeletePlanner = vm::deletePlannerItem
                )
            }

            composable(
                route = "${ToolCategoryId.LANGUAGE.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                LanguageToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    languages = vm.supportedLanguages,
                    isFavorite = ToolCategoryId.LANGUAGE.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.LANGUAGE.route) },
                    onTranslate = vm::translateText,
                    onLookupWord = vm::lookupWord
                )
            }

            composable(
                route = "${ToolCategoryId.QR.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val qrHistory by vm.qrHistory.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                QrToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    history = qrHistory,
                    isFavorite = ToolCategoryId.QR.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.QR.route) },
                    onAddHistory = vm::addQrHistory,
                    onDeleteHistory = vm::deleteQrHistory
                )
            }

            composable(
                route = "${ToolCategoryId.CONVERTER.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                ConverterToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.CONVERTER.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.CONVERTER.route) },
                    onFetchRates = vm::fetchExchangeRates
                )
            }

            composable(
                route = "${ToolCategoryId.WEATHER.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                WeatherToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.WEATHER.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.WEATHER.route) },
                    onFetchWeather = vm::fetchWeatherAndAqi
                )
            }

            composable(
                route = "${ToolCategoryId.EXPLORE.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                ExploreToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.EXPLORE.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.EXPLORE.route) },
                    onSearchWiki = vm::searchWikipedia,
                    onFetchWikiSummary = vm::fetchWikiSummary,
                    onFetchTrivia = { diff, catId -> vm.fetchTriviaQuestion(diff, catId) },
                    onFetchFact = vm::fetchRandomFact
                )
            }

            composable(
                route = "${ToolCategoryId.CREATOR.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                TextStudioScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.CREATOR.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.CREATOR.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.FINANCE.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                FinanceToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.FINANCE.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.FINANCE.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.POCKET.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                PocketToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.POCKET.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.POCKET.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.SCAN_SIGN.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                ScanSignStudioScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.SCAN_SIGN.route in favoriteIds,
                    onSavePngToGallery = vm.bgRemoverService::saveBitmapToGallery,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.SCAN_SIGN.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.VPN.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                val vpnState by vm.vpnState.collectAsStateWithLifecycle()
                VpnToolScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    vpnState = vpnState,
                    controller = vm.vpnController,
                    isFavorite = ToolCategoryId.VPN.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.VPN.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.WEB2APK.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                Web2ApkStudioScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.WEB2APK.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.WEB2APK.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.DEV_TOOLS.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                DevToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.DEV_TOOLS.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.DEV_TOOLS.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.VIDEO_APK.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                MediaApkToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.VIDEO_APK.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.VIDEO_APK.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.PHOTO_STUDIO.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                PhotoStudioScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.PHOTO_STUDIO.route in favoriteIds,
                    onRemoveBackgroundOnDevice = vm.bgRemoverService::removeBackgroundOnDevice,
                    onCompositeBackdrop = vm.bgRemoverService::compositeBackground,
                    onSaveToGallery = vm.bgRemoverService::saveBitmapToGallery,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.PHOTO_STUDIO.route) }
                )
            }
        }

        if (isMainTabRoute) {
            val activeTab = MainTab.entries.find { it.route == currentRoute } ?: MainTab.HOME
            Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                RojKitBottomBar(
                    currentTab = activeTab,
                    onSelectTab = navigateTab
                )
            }
        }
    }
    }
}
