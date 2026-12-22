package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.R
import com.example.data.UserPreferences
import com.example.data.deleteGoogleAccount
import com.example.data.signOutFromGoogle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import com.example.model.ToolCatalog
import com.example.model.ToolCategoryId
import com.example.ui.AppNotification
import com.example.ui.components.CircleIconButton
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.RojGold
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPremiumBlue
import com.example.ui.theme.RojPremiumViolet
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleSoft
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser
import com.example.ui.theme.AppIcons

private val ProfilePremiumBrush = Brush.horizontalGradient(listOf(RojPremiumBlue, RojPremiumViolet))
private val PremiumHeroBrush = Brush.linearGradient(listOf(RojPremiumBlue, RojPurple, RojIndigo))

@Composable
fun FavoritesScreen(
    favoriteIds: List<String>,
    onToggleFavorite: (String) -> Unit,
    onOpenCategory: (ToolCategoryId, Int) -> Unit,
    onExploreAll: () -> Unit
) {
    val favoriteCategories = remember(favoriteIds) {
        ToolCategoryId.entries.filter { it.route in favoriteIds }
    }
    val favoriteSubTools = remember(favoriteIds) {
        ToolCatalog.allSubTools.filter { it.id in favoriteIds }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.statusBarsPadding()) {
                Text(
                    text = "Favorites",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Quick access to your pinned everyday tools",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (favoriteCategories.isEmpty() && favoriteSubTools.isEmpty()) {
            item {
                RojCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    cornerRadius = 24.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(softTint(RojPurple, RojPurpleSoft)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                AppIcons.StarOutline,
                                contentDescription = null,
                                tint = RojPurple,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            "No pinned tools yet",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap the star icon in Categories or inside any tool suite to pin it right here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        GradientPillButton(
                            text = "Browse All Tools",
                            onClick = onExploreAll,
                            testTag = "favorites_browse_button"
                        )
                    }
                }
            }
        } else {
            if (favoriteCategories.isNotEmpty()) {
                item {
                    Text(
                        "Pinned Suites",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(favoriteCategories, key = { it.route }) { cat ->
                    RojCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        onClick = { onOpenCategory(cat, 0) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(softTint(cat.fgColor, cat.bgColor)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(cat.icon, contentDescription = null, tint = cat.fgColor, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(cat.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onToggleFavorite(cat.route) }) {
                                Icon(Icons.Rounded.Favorite, contentDescription = "Unpin", tint = Color(0xFFE84393))
                            }
                        }
                    }
                }
            }
            if (favoriteSubTools.isNotEmpty()) {
                item {
                    Text(
                        "Pinned Tools",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(favoriteSubTools, key = { it.id }) { tool ->
                    SubToolRowCard(
                        tool = tool,
                        isFavorite = true,
                        showStar = true,
                        onClick = { onOpenCategory(tool.category, tool.tabIndex) },
                        onToggleFav = { onToggleFavorite(tool.id) }
                    )
                }
            }
        }
    }
}

private val AvatarHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
}

@Composable
private fun ProfileAvatarImage(
    photoUrl: String?,
    modifier: Modifier = Modifier
) {
    var remoteBitmap by remember(photoUrl) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(photoUrl) {
        if (photoUrl.isNullOrBlank() || !photoUrl.startsWith("https://")) {
            remoteBitmap = null
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(photoUrl).get().build()
                AvatarHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val bytes = resp.body?.bytes() ?: return@use null
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            }.getOrNull()
        }
        remoteBitmap = decoded
    }
    val bmp = remoteBitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "Google profile photo",
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    } else {
        Image(
            painter = painterResource(R.drawable.img_profile_avatar),
            contentDescription = "Profile avatar",
            modifier = modifier,
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun ProfileScreen(
    prefs: UserPreferences,
    currentUser: FirebaseUser?,
    favoriteCount: Int,
    noteCount: Int,
    todoCount: Int,
    dailyChatLimit: Int = 25,
    isDarkTheme: Boolean = prefs.darkTheme,
    onToggleTheme: (Boolean) -> Unit,
    onUpdateName: (String) -> Unit,
    onOpenPremium: () -> Unit,
    onSignedIn: (FirebaseUser) -> Unit,
    onSignedOut: () -> Unit,
    onDeleteCloudData: suspend (String) -> Result<Unit>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var editingName by remember { mutableStateOf(false) }
    var nameDraft by remember(prefs.displayName) { mutableStateOf(prefs.displayName) }
    var authError by remember { mutableStateOf<String?>(null) }
    var confirmDeleteAccount by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            icon = { Icon(AppIcons.Policy, contentDescription = null, tint = RojPurple) },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "RojKit keeps your everyday toolkit data (notes, tasks, alarms, calculator history, health logs, and PIN vault) stored locally on your device.\n\n" +
                        "When you sign in with Google for RojKit AI, we store only your display name, email, profile photo URL, and daily chat message count in Firebase to provide and enforce the $dailyChatLimit messages/day quota.\n\n" +
                        "Camera is used solely on-device for QR scanning. Activity Recognition is used for the step counter. Translator, Dictionary, and RojKit AI send text online to fulfill your request.\n\n" +
                        "You can permanently delete your Google account profile and quota data anytime using \"Delete Account\" in Profile & Settings.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            }
        )
    }

    if (confirmDeleteAccount) {
        AlertDialog(
            onDismissRequest = { if (!isDeletingAccount) confirmDeleteAccount = false },
            title = { Text("Delete Account?") },
            text = {
                Text(
                    "This permanently removes your RojKit Google account record and daily chat quota from Firebase. Your local offline tools (notes, tasks, calculator) stay on your device."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = {
                        isDeletingAccount = true
                        authError = null
                        deleteGoogleAccount(
                            credentialManager = credentialManager,
                            scope = scope,
                            deleteCloudData = onDeleteCloudData,
                            onSuccess = {
                                isDeletingAccount = false
                                confirmDeleteAccount = false
                                onSignedOut()
                            },
                            onError = { msg ->
                                isDeletingAccount = false
                                confirmDeleteAccount = false
                                authError = msg
                            }
                        )
                    }
                ) {
                    Text(if (isDeletingAccount) "Deleting..." else "Delete", color = CatRedFg)
                }
            },
            dismissButton = {
                TextButton(enabled = !isDeletingAccount, onClick = { confirmDeleteAccount = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (editingName) {
        AlertDialog(
            onDismissRequest = { editingName = false },
            title = { Text("Update Display Name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    singleLine = true,
                    label = { Text("Your name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = nameDraft.isNotBlank(),
                    onClick = {
                        onUpdateName(nameDraft.trim())
                        editingName = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingName = false }) { Text("Cancel") }
            }
        )
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 104.dp + navBottom),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.statusBarsPadding()) {
                Text(
                    text = "Profile & Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (currentUser != null) "Google account connected for RojKit Chat" else "All everyday tools work offline without sign-in",
                    style = MaterialTheme.typography.bodySmall,
                    color = CatGreenFg
                )
            }
        }

        // Google Account / Local Profile Card
        item {
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val photoUrl = currentUser?.photoUrl?.toString()
                        ProfileAvatarImage(
                            photoUrl = photoUrl,
                            modifier = Modifier
                                .size(66.dp)
                                .clip(CircleShape)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: prefs.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (currentUser != null) {
                                Text(
                                    text = currentUser.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(AppIcons.VerifiedUser, contentDescription = null, tint = CatGreenFg, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Signed in with Google",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CatGreenFg
                                    )
                                }
                            } else {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(AppIcons.OfflinePin, contentDescription = null, tint = CatGreenFg, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Guest • Everyday tools ready",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (currentUser == null) {
                            IconButton(onClick = {
                                nameDraft = prefs.displayName
                                editingName = true
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit name", tint = RojPurple)
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (currentUser == null) {
                        Text(
                            text = if (prefs.boundEmailMasked.isNotBlank()) {
                                "This phone is linked to ${prefs.boundEmailMasked}. Only that Google account can sign in on this device."
                            } else {
                                "Only 1 Google account can sign up and sign in per phone. Sign in to unlock RojKit AI ($dailyChatLimit messages/day)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!authError.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = authError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = CatRedFg
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        GoogleSignInButton(
                            text = "Sign in with Google",
                            onAuthSuccess = { user ->
                                authError = null
                                onSignedIn(user)
                            },
                            onAuthError = { msg -> authError = msg }
                        )
                    } else {
                        if (!authError.isNullOrBlank()) {
                            Text(
                                text = authError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = CatRedFg
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onComplete = onSignedOut
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("google_sign_out_button"),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RojPurple),
                                border = BorderStroke(1.dp, RojPurple.copy(alpha = 0.4f))
                            ) {
                                Icon(AppIcons.Logout, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign out")
                            }
                            OutlinedButton(
                                onClick = { confirmDeleteAccount = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("delete_account_button"),
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CatRedFg),
                                border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.4f))
                            ) {
                                Icon(AppIcons.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }

        // Quick Local Stats
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatChipCard("Pinned", favoriteCount.toString(), Modifier.weight(1f))
                StatChipCard("Notes", noteCount.toString(), Modifier.weight(1f))
                StatChipCard("Tasks", todoCount.toString(), Modifier.weight(1f))
            }
        }

        // Upgrade to Premium Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(ProfilePremiumBrush)
                    .clickable(onClick = onOpenPremium)
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.WorkspacePremium, contentDescription = null, tint = RojGold, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (prefs.isProUnlocked) "RojKit Pro Preview Active" else "Upgrade to RojKit Pro",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Explore power PDF, Image & Vault workflows",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.88f)
                        )
                    }
                    IconButton(onClick = onOpenPremium) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Open premium", tint = Color.White)
                    }
                }
            }
        }

        // Settings Group
        item {
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTheme(!isDarkTheme) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("theme_toggle_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(softTint(RojPurple, RojPurpleSoft)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isDarkTheme) AppIcons.DarkMode else AppIcons.LightMode,
                                contentDescription = null,
                                tint = RojPurple
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dark Theme", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (isDarkTheme) "Midnight lavender active" else "Soft lavender light active",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = onToggleTheme,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = RojPurple,
                                checkedBorderColor = RojPurple,
                                uncheckedThumbColor = RojPurple,
                                uncheckedTrackColor = RojPurpleSoft,
                                uncheckedBorderColor = RojPurple.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.testTag("theme_toggle_switch")
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyDialog = true }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("privacy_policy_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(softTint(CatGreenFg, CatGreenBg)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.Shield, contentDescription = null, tint = CatGreenFg)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Privacy Policy & Data", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Tap to view how RojKit handles local & Google account data.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(softTint(RojPurple, RojPurpleSoft)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = RojPurple)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("About RojKit", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "Version ${BuildConfig.VERSION_NAME} • Your Everyday Toolkit",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChipCard(label: String, value: String, modifier: Modifier = Modifier) {
    RojCard(modifier = modifier, cornerRadius = 18.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = RojPurple)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun PremiumScreen(
    isProUnlocked: Boolean,
    onToggleProPreview: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val perks = listOf(
        "Batch PDF Compression & High-Speed Export",
        "Smart Edge Background Removal & HD Resizing",
        "Unlimited PIN-Protected Vault Entries & Secure Notes",
        "Custom Daily Health Goals & Full History Logs",
        "Clean Ad-Free Everyday Utility Experience"
    )
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack
                )
                Spacer(Modifier.width(12.dp))
                Text("RojKit Pro", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(PremiumHeroBrush)
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.WorkspacePremium, contentDescription = null, tint = RojGold, modifier = Modifier.size(38.dp))
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Unlock Your Full Toolkit",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "All core utilities stay free offline. Toggle Pro preview locally to explore enhanced badges and tools.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        item {
            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Included Pro Highlights", style = MaterialTheme.typography.titleLarge)
                    perks.forEach { perk ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(perk, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = softTint(RojPurple, RojPurpleSoft),
                border = BorderStroke(1.dp, RojPurple.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(AppIcons.AutoAwesome, contentDescription = null, tint = RojPurple)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "No login or subscription required here — toggle Pro access directly on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        item {
            GradientPillButton(
                text = if (isProUnlocked) "Pro Tools Unlocked ✓" else "Unlock Pro Tools",
                leadingIcon = AppIcons.LockOpen,
                onClick = { onToggleProPreview(!isProUnlocked) },
                modifier = Modifier.fillMaxWidth(),
                testTag = "toggle_pro_preview_button"
            )
        }
    }
}

@Composable
fun NotificationsDialog(
    notifications: List<AppNotification>,
    isRefreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Notifications, contentDescription = null, tint = RojPurple) },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text("Notifications")
                if (isRefreshing) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Syncing...",
                        style = MaterialTheme.typography.labelSmall,
                        color = RojPurple
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                notifications.forEach { item ->
                    val isLive = item.remoteId != null
                    val badgeColor = when (item.type) {
                        "alert" -> CatRedFg
                        "update" -> CatGreenFg
                        "promo" -> RojGold
                        else -> RojPurple
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (item.unread) softTint(badgeColor, RojPurpleSoft) else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (isLive && item.unread) BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLive) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = badgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (item.type == "info") "LIVE" else item.type.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = badgeColor,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(item.timeLabel, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(item.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onRefresh, enabled = !isRefreshing) {
                Text(if (isRefreshing) "Checking..." else "Refresh")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
