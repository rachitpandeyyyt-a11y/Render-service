package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AiImageGenScreen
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
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatRedFg
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

private const val ROUTE_PREMIUM = "screen_premium"
private const val ROUTE_AI_CHAT = "screen_ai_chat"
private const val ROUTE_AI_IMAGE_GEN = "screen_ai_image_gen"

@Composable
fun RojKitApp(vm: RojKitViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: MainTab.HOME.route

    // Only collect tiny root-level dialog state here; screen flows are scoped per route
    // so Room/Firestore queries lazy-load and never recompose unrelated screens.
    val deviceLockError by vm.deviceLockError.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    // Restore an already-signed-in Firebase session silently without prompting Google Sign-In.
    // New sign-ins only happen when the user explicitly taps "Sign in with Google".
    LaunchedEffect(Unit) {
        Firebase.auth.currentUser?.let { existing ->
            vm.onUserSignedIn(existing, refreshUpdates = false)
        }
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

            composable(ROUTE_AI_IMAGE_GEN) {
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val imgQuota by vm.imgGenQuota.collectAsStateWithLifecycle()
                val imgGenerating by vm.imgGenGenerating.collectAsStateWithLifecycle()
                val imgError by vm.imgGenError.collectAsStateWithLifecycle()
                val imgHistory by vm.imgGenHistory.collectAsStateWithLifecycle()
                LaunchedEffect(currentUser?.uid) {
                    vm.refreshImgGenStatus()
                }
                AiImageGenScreen(
                    currentUser = currentUser,
                    quota = imgQuota,
                    isGenerating = imgGenerating,
                    errorMessage = imgError,
                    history = imgHistory,
                    onSignedIn = vm::onUserSignedIn,
                    onRefreshQuota = vm::refreshImgGenStatus,
                    onDismissError = vm::clearImgGenError,
                    onGenerate = vm::generateAiImage,
                    onSaveToGallery = vm.bgRemoverService::saveBitmapToGallery,
                    onBack = safePopBack
                )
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

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = MainTab.HOME.route,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(120)) },
            exitTransition = { fadeOut(tween(90)) },
            popEnterTransition = { fadeIn(tween(120)) },
            popExitTransition = { fadeOut(tween(90)) }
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
                    onOpenPremium = { navController.navigate(ROUTE_PREMIUM) { launchSingleTop = true } },
                    onOpenChat = { navController.navigate(ROUTE_AI_CHAT) { launchSingleTop = true } },
                    onOpenImageGen = { navController.navigate(ROUTE_AI_IMAGE_GEN) { launchSingleTop = true } },
                    onViewAllTools = { navigateTab(MainTab.CATEGORIES) },
                    onOpenCategory = openCategory
                )
            }

            composable(MainTab.CATEGORIES.route) {
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                CategoriesScreen(
                    favoriteIds = favoriteIds,
                    onToggleFavorite = vm::toggleFavorite,
                    onOpenCategory = openCategory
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
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
                val notes by vm.notes.collectAsStateWithLifecycle()
                val todos by vm.todos.collectAsStateWithLifecycle()
                val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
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
                val prefs by vm.preferences.collectAsStateWithLifecycle()
                PremiumScreen(
                    isProUnlocked = prefs.isProUnlocked,
                    onToggleProPreview = vm::setProUnlocked,
                    onBack = safePopBack
                )
            }

            composable(ROUTE_AI_CHAT) {
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val dailyChatLimit by vm.dailyChatLimitFlow.collectAsStateWithLifecycle()
                val user = currentUser
                if (user == null) {
                    ChatAuthGateScreen(
                        dailyChatLimit = dailyChatLimit,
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
                        LaunchedEffect(user.uid) {
                            vm.refreshLiveUpdates(force = false)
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

            composable(ROUTE_AI_IMAGE_GEN) {
                val currentUser by vm.currentUser.collectAsStateWithLifecycle()
                val imgQuota by vm.imgGenQuota.collectAsStateWithLifecycle()
                val imgGenerating by vm.imgGenGenerating.collectAsStateWithLifecycle()
                val imgError by vm.imgGenError.collectAsStateWithLifecycle()
                val imgHistory by vm.imgGenHistory.collectAsStateWithLifecycle()
                LaunchedEffect(currentUser?.uid) {
                    vm.refreshImgGenStatus()
                }
                AiImageGenScreen(
                    currentUser = currentUser,
                    quota = imgQuota,
                    isGenerating = imgGenerating,
                    errorMessage = imgError,
                    history = imgHistory,
                    onSignedIn = vm::onUserSignedIn,
                    onRefreshQuota = vm::refreshImgGenStatus,
                    onDismissError = vm::clearImgGenError,
                    onGenerate = vm::generateAiImage,
                    onSaveToGallery = vm.bgRemoverService::saveBitmapToGallery,
                    onBack = safePopBack
                )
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
                val favoriteIds by vm.favoriteIds.collectAsStateWithLifecycle()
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
