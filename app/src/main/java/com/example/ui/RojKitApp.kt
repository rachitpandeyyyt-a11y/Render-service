package com.example.ui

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatRedFg
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.attemptAutoSignIn
import com.example.model.ToolCategoryId
import com.example.ui.components.ChatAuthGateScreen
import com.example.ui.components.MainTab
import com.example.ui.components.RojKitBottomBar
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.CalculatorScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.HealthToolsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageToolsScreen
import com.example.ui.screens.LanguageToolsScreen
import com.example.ui.screens.NotificationsDialog
import com.example.ui.screens.PdfToolsScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.ProductivityScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.QrToolsScreen
import com.example.ui.screens.SecurityToolsScreen
import com.example.ui.screens.TimeToolsScreen

private const val ROUTE_PREMIUM = "screen_premium"
private const val ROUTE_AI_CHAT = "screen_ai_chat"

@Composable
fun RojKitApp(vm: RojKitViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MainTab.HOME.route

    val prefs by vm.preferences.collectAsStateWithLifecycle()
    val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
    val calcHistory by vm.calcHistory.collectAsStateWithLifecycle()
    val notes by vm.notes.collectAsStateWithLifecycle()
    val todos by vm.todos.collectAsStateWithLifecycle()
    val plannerItems by vm.plannerItems.collectAsStateWithLifecycle()
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    val waterLogs by vm.waterLogs.collectAsStateWithLifecycle()
    val calorieLogs by vm.calorieLogs.collectAsStateWithLifecycle()
    val vaultUnlocked by vm.vaultUnlocked.collectAsStateWithLifecycle()
    val vaultItems by vm.vaultItems.collectAsStateWithLifecycle()
    val secureNotes by vm.secureNotes.collectAsStateWithLifecycle()
    val qrHistory by vm.qrHistory.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val notificationsRefreshing by vm.notificationsRefreshing.collectAsStateWithLifecycle()
    val announcementBanner by vm.announcementBanner.collectAsStateWithLifecycle()
    val deviceLockError by vm.deviceLockError.collectAsStateWithLifecycle()
    val currentUser by vm.currentUser.collectAsStateWithLifecycle()
    val cloudAccount by vm.cloudAccount.collectAsStateWithLifecycle()
    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val chatSending by vm.chatSending.collectAsStateWithLifecycle()
    val chatError by vm.chatError.collectAsStateWithLifecycle()
    val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
    val maxChatChars by vm.maxChatCharsFlow.collectAsStateWithLifecycle()
    val proxyUsedToday by vm.proxyUsedToday.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    LaunchedEffect(Unit) {
        vm.refreshLiveUpdates(force = true)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = vm::onUserSignedIn,
            onUnauthenticated = {},
            scope = scope
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshLiveUpdates(force = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showNotifications by remember { mutableStateOf(false) }

    val openCategory: (ToolCategoryId, Int) -> Unit = { cat, tabIdx ->
        navController.navigate("${cat.route}/$tabIdx") {
            launchSingleTop = true
        }
    }

    val safePopBack: () -> Unit = {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }

    val navigateTab: (MainTab) -> Unit = { tab ->
        navController.navigate(tab.route) {
            popUpTo(MainTab.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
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

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MainTab.HOME.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(MainTab.HOME.route) {
                HomeScreen(
                    searchQuery = searchQuery,
                    hasUnreadNotifications = notifications.any { it.unread },
                    dailyChatLimit = dailyChatLimit,
                    announcementBanner = announcementBanner,
                    onSearchChange = vm::updateSearchQuery,
                    onOpenNotifications = {
                        showNotifications = true
                        vm.refreshLiveUpdates(force = true)
                    },
                    onOpenSettings = { navigateTab(MainTab.PROFILE) },
                    onOpenPremium = { navController.navigate(ROUTE_PREMIUM) { launchSingleTop = true } },
                    onOpenChat = { navController.navigate(ROUTE_AI_CHAT) { launchSingleTop = true } },
                    onViewAllTools = { navigateTab(MainTab.CATEGORIES) },
                    onOpenCategory = openCategory
                )
            }

            composable(MainTab.CATEGORIES.route) {
                CategoriesScreen(
                    favoriteIds = favoriteIds,
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenCategory = openCategory
                )
            }

            composable(MainTab.FAVORITES.route) {
                FavoritesScreen(
                    favoriteIds = favoriteIds,
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenCategory = openCategory,
                    onExploreAll = { navigateTab(MainTab.CATEGORIES) }
                )
            }

            composable(MainTab.PROFILE.route) {
                ProfileScreen(
                    prefs = prefs,
                    currentUser = currentUser,
                    favoriteCount = favoriteIds.size,
                    noteCount = notes.size,
                    todoCount = todos.size,
                    dailyChatLimit = dailyChatLimit,
                    onToggleTheme = vm::setDarkTheme,
                    onUpdateName = vm::setDisplayName,
                    onOpenPremium = { navController.navigate(ROUTE_PREMIUM) { launchSingleTop = true } },
                    onSignedIn = vm::onUserSignedIn,
                    onSignedOut = vm::onUserSignedOut,
                    onDeleteCloudData = vm::deleteCloudAccountData
                )
            }

            composable(ROUTE_PREMIUM) {
                PremiumScreen(
                    isProUnlocked = prefs.isProUnlocked,
                    onToggleProPreview = vm::setProUnlocked,
                    onBack = safePopBack
                )
            }

            composable(ROUTE_AI_CHAT) {
                val user = currentUser
                if (user == null) {
                    ChatAuthGateScreen(
                        dailyChatLimit = dailyChatLimit,
                        onBack = safePopBack,
                        onSignedIn = vm::onUserSignedIn
                    )
                } else {
                    key(user.uid) {
                        LaunchedEffect(user.uid) {
                            vm.refreshRemoteChatConfig()
                        }
                        AiChatScreen(
                            messages = chatMessages,
                            isSending = chatSending,
                            errorMessage = chatError,
                            remainingToday = vm.remainingChatMessages(
                                p = prefs,
                                account = cloudAccount,
                                limitOverride = dailyChatLimit,
                                serverUsedOverride = proxyUsedToday
                            ),
                            dailyLimit = dailyChatLimit,
                            maxChars = maxChatChars,
                            resetLabel = vm.chatResetLabel(prefs),
                            onBack = safePopBack,
                            onSendMessage = vm::sendChatMessage,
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
                ImageToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    isFavorite = ToolCategoryId.IMAGE.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.IMAGE.route) }
                )
            }

            composable(
                route = "${ToolCategoryId.TIME.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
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
                SecurityToolsScreen(
                    initialTab = entry.arguments?.getInt("tab") ?: 0,
                    prefs = prefs,
                    vaultUnlocked = vaultUnlocked,
                    vaultItems = vaultItems,
                    secureNotes = secureNotes,
                    isFavorite = ToolCategoryId.SECURITY.route in favoriteIds,
                    onBack = safePopBack,
                    onToggleFavorite = { vm.toggleFavorite(ToolCategoryId.SECURITY.route) },
                    onSetPin = vm::setVaultPin,
                    onTryUnlock = vm::tryUnlockVault,
                    onLockVault = vm::lockVault,
                    onAddVaultItem = vm::addVaultItem,
                    onDeleteVaultItem = vm::deleteVaultItem,
                    onAddSecureNote = vm::addSecureNote,
                    onDeleteSecureNote = vm::deleteSecureNote
                )
            }

            composable(
                route = "${ToolCategoryId.PRODUCTIVITY.route}/{tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType })
            ) { entry ->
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
