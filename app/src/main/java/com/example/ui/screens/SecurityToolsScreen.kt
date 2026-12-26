package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.SecureNoteEntity
import com.example.data.UserPreferences
import com.example.data.VaultItemEntity
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.components.ToolSuiteTopBar
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.CatShieldBg
import com.example.ui.theme.CatShieldFg
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.softTint
import java.security.SecureRandom
import kotlin.math.log2
import com.example.ui.theme.AppIcons

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import com.example.ui.components.FileShareHelper
import com.example.util.VaultFileEntry

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecurityToolsScreen(
    initialTab: Int,
    prefs: UserPreferences,
    vaultUnlocked: Boolean,
    vaultItems: List<VaultItemEntity>,
    secureNotes: List<SecureNoteEntity>,
    vaultFiles: List<VaultFileEntry> = emptyList(),
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSetPin: (String) -> Unit,
    onTryUnlock: (String) -> Boolean,
    onLockVault: () -> Unit,
    onAddVaultItem: (String, String, String) -> Unit,
    onDeleteVaultItem: (Int) -> Unit,
    onAddSecureNote: (String, String) -> Unit,
    onDeleteSecureNote: (Int) -> Unit,
    onImportEncryptedFile: (Uri, (String) -> Unit) -> Unit = { _, _ -> },
    onDecryptPreviewBytes: (String, (ByteArray?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onRestoreVaultFile: (VaultFileEntry, (String) -> Unit) -> Unit = { _, _ -> },
    onShareVaultFile: (VaultFileEntry, (Result<java.io.File>) -> Unit) -> Unit = { _, _ -> },
    onDeleteEncryptedFile: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 4)) }

    // Password Generator State
    var length by remember { mutableFloatStateOf(16f) }
    var useUpper by remember { mutableStateOf(true) }
    var useNumbers by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var generatedPw by remember { mutableStateOf(generateSecurePassword(16, true, true, true)) }
    var copiedBanner by remember { mutableStateOf(false) }

    // Strength Checker State
    var checkInput by remember { mutableStateOf("") }

    // Vault Dialogs
    var pinEntry by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showAddVaultDialog by remember { mutableStateOf(false) }
    var showAddSecNoteDialog by remember { mutableStateOf(false) }
    var fileVaultStatus by remember { mutableStateOf("") }
    var fileVaultBusy by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<Pair<String, Bitmap>?>(null) }

    val (pickVaultPhoto, pickVaultDoc) = rememberVaultPickers { uri ->
        fileVaultBusy = true
        fileVaultStatus = ""
        onImportEncryptedFile(uri) { msg ->
            fileVaultBusy = false
            fileVaultStatus = msg
        }
    }

    previewPhoto?.let { (title, bmp) ->
        VaultPhotoPreviewDialog(title = title, bitmap = bmp, onDismiss = { previewPhoto = null })
    }

    if (showAddVaultDialog) {
        var title by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("Password") }
        var secret by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddVaultDialog = false },
            title = { Text("Add Vault Item") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. Wi-Fi, Bank)") }, singleLine = true)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Password", "ID", "Card").forEach { c ->
                            FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(value = secret, onValueChange = { secret = it }, label = { Text("Secret value") })
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank() && secret.isNotBlank()) {
                            onAddVaultItem(title.trim(), cat, secret.trim())
                            showAddVaultDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddVaultDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAddSecNoteDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSecNoteDialog = false },
            title = { Text("New Secure Note") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Private content") }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            onAddSecureNote(title.trim(), content.trim())
                            showAddSecNoteDialog = false
                        }
                    }
                ) { Text("Lock Note") }
            },
            dismissButton = { TextButton(onClick = { showAddSecNoteDialog = false }) { Text("Cancel") } }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        ToolSuiteTopBar(
            title = "Security Tools",
            subtitle = "Protect & Secure • Device-Local",
            accentColor = CatShieldFg,
            isFavorite = isFavorite,
            onBack = onBack,
            onToggleFavorite = onToggleFavorite
        )

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 16.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = CatShieldFg
        ) {
            listOf("Generator", "Strength", "PIN Vault", "Secure Notes", "File Vault").forEachIndexed { idx, label ->
                Tab(selected = selectedTab == idx, onClick = { selectedTab = idx }, text = { Text(label) })
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = softTint(CatShieldFg, CatShieldBg),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            generatedPw,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = CatShieldFg,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString(generatedPw))
                                            copiedBanner = true
                                        }) {
                                            Icon(AppIcons.ContentCopy, contentDescription = "Copy", tint = CatShieldFg)
                                        }
                                    }
                                }
                                if (copiedBanner) {
                                    Text("Copied to clipboard!", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                                }
                                Text("Length: ${length.toInt()} characters", style = MaterialTheme.typography.labelLarge)
                                Slider(value = length, onValueChange = { length = it }, valueRange = 8f..32f)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { useUpper = !useUpper },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = useUpper, onCheckedChange = { useUpper = it })
                                    Text("Uppercase (A-Z)")
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { useNumbers = !useNumbers },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = useNumbers, onCheckedChange = { useNumbers = it })
                                    Text("Numbers (0-9)")
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { useSymbols = !useSymbols },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = useSymbols, onCheckedChange = { useSymbols = it })
                                    Text("Symbols (!@#\$%)")
                                }
                                GradientPillButton(
                                    text = "Generate New Password",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        generatedPw = generateSecurePassword(length.toInt(), useUpper, useNumbers, useSymbols)
                                        copiedBanner = false
                                    }
                                )
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        val analysis = remember(checkInput) { analyzePassword(checkInput) }
                        RojCard(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Password Strength Checker", style = MaterialTheme.typography.titleLarge)
                                OutlinedTextField(
                                    value = checkInput,
                                    onValueChange = { checkInput = it },
                                    label = { Text("Type a password to test locally") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (checkInput.isNotEmpty()) {
                                    val color = when (analysis.level) {
                                        "Weak" -> CatRedFg
                                        "Fair" -> CatOrangeFg
                                        "Strong" -> CatGreenFg
                                        else -> CatShieldFg
                                    }
                                    Text(
                                        "${analysis.level} • ${analysis.entropyBits.toInt()} bits entropy",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = color
                                    )
                                    LinearProgressIndicator(
                                        progress = { (analysis.entropyBits / 90.0).toFloat().coerceIn(0f, 1f) },
                                        color = color,
                                        modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50))
                                    )
                                    analysis.tips.forEach { tip ->
                                        Text("• $tip", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
                2, 3, 4 -> {
                    if (!vaultUnlocked) {
                        val hasPin = prefs.vaultPinHash.isNotBlank()
                        item {
                            RojCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = CatShieldFg, modifier = Modifier.size(44.dp))
                                    Text(
                                        if (hasPin) "Vault Locked" else "Set Your Local Vault PIN",
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Text(
                                        if (hasPin) "Enter your 4+ digit PIN to view saved vault items & secure notes."
                                        else "Create a 4+ digit local PIN (salted SHA-256 stored offline).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = pinEntry,
                                        onValueChange = { pinEntry = it.filter(Char::isDigit).take(8); pinError = null },
                                        label = { Text("PIN") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                        visualTransformation = PasswordVisualTransformation(),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    pinError?.let { err ->
                                        Text(err, color = CatRedFg, style = MaterialTheme.typography.bodySmall)
                                    }
                                    GradientPillButton(
                                        text = if (hasPin) "Unlock Vault" else "Create PIN & Open",
                                        leadingIcon = AppIcons.LockOpen,
                                        enabled = pinEntry.length >= 4,
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = {
                                            if (hasPin) {
                                                val ok = onTryUnlock(pinEntry)
                                                if (!ok) pinError = "Incorrect PIN. Try again." else pinEntry = ""
                                            } else {
                                                onSetPin(pinEntry)
                                                pinEntry = ""
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    } else if (selectedTab == 2) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                GradientPillButton(
                                    text = "Add Item",
                                    leadingIcon = Icons.Rounded.Add,
                                    onClick = { showAddVaultDialog = true },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = onLockVault, shape = RoundedCornerShape(50)) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lock")
                                }
                            }
                        }
                        if (vaultItems.isEmpty()) {
                            item {
                                RojCard(Modifier.fillMaxWidth()) {
                                    Text("Your vault is empty. Add passwords, IDs, or private cards.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        items(vaultItems, key = { it.id }) { item ->
                            var revealed by remember { mutableStateOf(false) }
                            RojCard(Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(AppIcons.Key, contentDescription = null, tint = CatShieldFg)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (revealed) item.secretValue else "••••••••••",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { revealed = !revealed }) {
                                        Icon(if (revealed) AppIcons.VisibilityOff else AppIcons.Visibility, contentDescription = "Toggle reveal")
                                    }
                                    IconButton(onClick = { onDeleteVaultItem(item.id) }) {
                                        Icon(AppIcons.DeleteOutline, contentDescription = "Delete")
                                    }
                                }
                            }
                        }
                    } else if (selectedTab == 3) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                GradientPillButton(
                                    text = "New Secure Note",
                                    leadingIcon = Icons.Rounded.Add,
                                    onClick = { showAddSecNoteDialog = true },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = onLockVault, shape = RoundedCornerShape(50)) {
                                    Icon(Icons.Rounded.Lock, contentDescription = null)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lock")
                                }
                            }
                        }
                        if (secureNotes.isEmpty()) {
                            item {
                                RojCard(Modifier.fillMaxWidth()) {
                                    Text(
                                        "No secure notes yet. Lock private notes offline behind your PIN.",
                                        Modifier.padding(20.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        items(secureNotes, key = { it.id }) { note ->
                            RojCard(Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1f)) {
                                        Text(note.title, style = MaterialTheme.typography.titleMedium, color = CatShieldFg)
                                        Spacer(Modifier.height(4.dp))
                                        Text(note.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    IconButton(onClick = { onDeleteSecureNote(note.id) }) {
                                        Icon(AppIcons.DeleteOutline, contentDescription = "Delete")
                                    }
                                }
                            }
                        }
                    } else {
                        encryptedFileVaultItems(
                            files = vaultFiles,
                            statusMessage = fileVaultStatus,
                            isBusy = fileVaultBusy,
                            onImportPhoto = pickVaultPhoto,
                            onImportDocument = pickVaultDoc,
                            onLockVault = onLockVault,
                            onPreviewImage = { entry ->
                                onDecryptPreviewBytes(entry.id) { bytes ->
                                    val bmp = bytes?.let { decodeVaultPreviewBitmap(it) }
                                    if (bmp != null) {
                                        previewPhoto = entry.displayName to bmp
                                    } else {
                                        fileVaultStatus = "Could not decode image preview."
                                    }
                                }
                            },
                            onExportDownloads = { entry ->
                                onRestoreVaultFile(entry) { msg -> fileVaultStatus = msg }
                            },
                            onShareEntry = { entry ->
                                onShareVaultFile(entry) { res ->
                                    res.onSuccess { f ->
                                        FileShareHelper.shareFile(context, f, entry.mimeType, "Share ${entry.displayName}")
                                    }.onFailure { err ->
                                        fileVaultStatus = err.message ?: "Share failed"
                                    }
                                }
                            },
                            onDeleteEntry = onDeleteEncryptedFile
                        )
                    }
                }
            }
        }
    }
}

private fun generateSecurePassword(len: Int, upper: Boolean, numbers: Boolean, symbols: Boolean): String {
    val sbPool = StringBuilder("abcdefghijklmnopqrstuvwxyz")
    if (upper) sbPool.append("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
    if (numbers) sbPool.append("0123456789")
    if (symbols) sbPool.append("!@#\$%^&*()-_=+[]?")
    val pool = sbPool.toString()
    val rng = SecureRandom()
    return (0 until len).map { pool[rng.nextInt(pool.length)] }.joinToString("")
}

private data class PwAnalysis(val level: String, val entropyBits: Double, val tips: List<String>)

private fun analyzePassword(pw: String): PwAnalysis {
    if (pw.isEmpty()) return PwAnalysis("Weak", 0.0, emptyList())
    var pool = 0
    val tips = mutableListOf<String>()
    if (pw.any { it.isLowerCase() }) pool += 26 else tips.add("Add lowercase letters")
    if (pw.any { it.isUpperCase() }) pool += 26 else tips.add("Add uppercase letters")
    if (pw.any { it.isDigit() }) pool += 10 else tips.add("Add numbers")
    if (pw.any { !it.isLetterOrDigit() }) pool += 32 else tips.add("Add special symbols (!@#)")
    if (pw.length < 12) tips.add("Use at least 12 characters")
    val entropy = pw.length * log2(pool.coerceAtLeast(1).toDouble())
    val level = when {
        entropy < 40 -> "Weak"
        entropy < 60 -> "Fair"
        entropy < 80 -> "Strong"
        else -> "Very Strong"
    }
    return PwAnalysis(level, entropy, tips)
}
