package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.DeveloperApiDashboard
import com.example.data.DeveloperApiKeyItem
import com.example.data.HubModel
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubCyan
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubGold
import com.example.ui.theme.HubViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private const val SUPPORT_BOT_URL = "https://t.me/STHelpDeskBot"
private val HUB_EXPIRY_OPTIONS = listOf(7 to "7d", 30 to "30d", 90 to "90d", 180 to "180d", 365 to "1y", 730 to "2y")
private val HUB_MONTHLY_OPTIONS = listOf(500 to "500/mo", 2000 to "2k/mo", 10000 to "10k/mo", 50000 to "50k/mo", 0 to "Unlimited")

private sealed interface PingState {
    data object Checking : PingState
    data class Online(val latencyMs: Long) : PingState
    data object Offline : PingState
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApiHubTabScreen(
    dashboard: DeveloperApiDashboard?,
    isLoading: Boolean,
    isCreating: Boolean,
    errorMessage: String?,
    newlyCreatedRawKey: String?,
    onDismissReveal: () -> Unit,
    onRefresh: () -> Unit,
    onCreateKey: (label: String, expiryDays: Int, monthlyLimit: Int) -> Unit,
    onRevokeKey: (String) -> Unit,
    onOpenRewards: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val siteUrl = remember {
        BuildConfig.CHAT_PROXY_URL.ifBlank { "https://render-service-dzbh.onrender.com" }.trimEnd('/')
    }
    val downloadUrl = "$siteUrl/download"
    val baseUrl = dashboard?.baseUrl?.takeIf { it.isNotBlank() } ?: "$siteUrl/v1"
    val chatEndpoint = dashboard?.chatEndpoint?.takeIf { it.isNotBlank() } ?: "$baseUrl/chat/completions"
    val imageEndpoint = dashboard?.imageEndpoint?.takeIf { it.isNotBlank() } ?: "$baseUrl/images/generations"

    var pingState by remember { mutableStateOf<PingState>(PingState.Checking) }
    var newKeyLabel by remember { mutableStateOf("") }
    var selectedExpiryDays by remember { mutableIntStateOf(365) }
    var selectedMonthlyLimit by remember { mutableIntStateOf(10000) }
    var showConfirmCreate by remember { mutableStateOf(false) }
    var selectedSnippet by remember { mutableStateOf("curl") }
    var selectedDocModel by remember { mutableStateOf(HubModel.CHAT) }
    var keyToRevoke by remember { mutableStateOf<DeveloperApiKeyItem?>(null) }

    fun copyText(label: String, value: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun openExternal(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Could not open link", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun runPing() {
        pingState = PingState.Checking
        val result = withContext(Dispatchers.IO) {
            val t0 = System.currentTimeMillis()
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("$siteUrl/health").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    useCaches = false
                }
                val code = conn.responseCode
                val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                if (code in 200..299) PingState.Online(elapsed) else PingState.Offline
            } catch (_: Exception) {
                PingState.Offline
            } finally {
                conn?.disconnect()
            }
        }
        pingState = result
    }

    LaunchedEffect(Unit) {
        runPing()
        if (dashboard == null && !isLoading) {
            onRefresh()
        }
    }

    if (showConfirmCreate) {
        val labelDisplay = newKeyLabel.trim().ifBlank { "My API Key" }
        val limitDisplay = if (selectedMonthlyLimit <= 0) "Unlimited" else "$selectedMonthlyLimit reqs / month"
        AlertDialog(
            onDismissRequest = { showConfirmCreate = false },
            title = { Text("Confirm API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Review your key settings before generating:", style = MaterialTheme.typography.bodySmall)
                    ConfirmRow("Label", labelDisplay)
                    ConfirmRow("Validity", "$selectedExpiryDays days")
                    ConfirmRow("Monthly Limit", limitDisplay)
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                    onClick = {
                        showConfirmCreate = false
                        onCreateKey(labelDisplay, selectedExpiryDays, selectedMonthlyLimit)
                        newKeyLabel = ""
                    },
                    modifier = Modifier.testTag("api_tab_confirm_create_btn")
                ) { Text("Generate Key", color = Color(0xFF041016), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCreate = false }) { Text("Cancel") }
            }
        )
    }

    val revokeTarget = keyToRevoke
    if (revokeTarget != null) {
        AlertDialog(
            onDismissRequest = { keyToRevoke = null },
            title = { Text("Revoke API Key?") },
            text = { Text("This will permanently disable \"${revokeTarget.label}\" (${revokeTarget.keyMasked}).") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val id = revokeTarget.id
                        keyToRevoke = null
                        onRevokeKey(id)
                    }
                ) { Text("Revoke") }
            },
            dismissButton = {
                TextButton(onClick = { keyToRevoke = null }) { Text("Cancel") }
            }
        )
    }

    val keys = dashboard?.keys.orEmpty()
    val todayTotal = dashboard?.todayTotalRequests ?: 0
    val monthTotal = dashboard?.monthTotalRequests ?: 0
    val activeKeysCount = keys.count { it.enabled && !it.isExpired }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Live Server Status Ping
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "API Keys Hub",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
                    )
                    Text(
                        text = "ai-api-hub • ai-api-hub-image",
                        style = MaterialTheme.typography.labelSmall,
                        color = HubEmerald
                    )
                }
                val isOnline = pingState is PingState.Online
                val isChecking = pingState is PingState.Checking
                val statusColor = when (pingState) {
                    is PingState.Online -> HubEmerald
                    is PingState.Offline -> MaterialTheme.colorScheme.error
                    PingState.Checking -> HubCyan
                }
                val statusLabel = when (val ps = pingState) {
                    is PingState.Online -> "Online • ${ps.latencyMs}ms"
                    is PingState.Offline -> "Offline • Tap"
                    PingState.Checking -> "Pinging..."
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    onClick = { scope.launch { runPing() } },
                    modifier = Modifier.testTag("api_tab_live_ping_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Text(
                            text = if (isChecking) statusLabel else statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusColor
                        )
                    }
                }
                IconButton(
                    onClick = {
                        onRefresh()
                        scope.launch { runPing() }
                    },
                    modifier = Modifier.testTag("api_tab_refresh_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = HubEmerald)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh API keys")
                    }
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HubKpiCard(
                    title = "Today Reqs",
                    value = todayTotal.toString(),
                    accent = HubEmerald,
                    modifier = Modifier.weight(1f)
                )
                HubKpiCard(
                    title = "This Month",
                    value = monthTotal.toString(),
                    accent = HubCyan,
                    modifier = Modifier.weight(1f)
                )
                HubKpiCard(
                    title = "Active Keys",
                    value = activeKeysCount.toString(),
                    accent = HubViolet,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Hub Actions: Check Website + Download APK + Contact Support @STHelpDeskBot
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HubActionPill(
                    icon = AppIcons.Public,
                    label = "Website",
                    subLabel = "Check Portal",
                    accent = HubCyan,
                    onClick = { openExternal(siteUrl) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("api_tab_check_website_btn")
                )
                HubActionPill(
                    icon = AppIcons.SaveAlt,
                    label = "Get APK",
                    subLabel = "/download",
                    accent = HubViolet,
                    onClick = { openExternal(downloadUrl) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("api_tab_download_apk_btn")
                )
                HubActionPill(
                    icon = AppIcons.ChatBubble,
                    label = "Support",
                    subLabel = "@STHelpDeskBot",
                    accent = HubEmerald,
                    onClick = { openExternal(SUPPORT_BOT_URL) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("api_tab_support_bot_btn")
                )
            }
        }

        // Rewards strip
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                onClick = onOpenRewards,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("api_tab_rewards_banner")
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF065F46), Color(0xFF0E7490), Color(0xFF5B21B6))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(AppIcons.WorkspacePremium, contentDescription = null, tint = HubGold, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dashboard?.offerLabel?.ifBlank { "Free Unlimited Offer" } ?: "Rewards & Redeem Hub",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Redeem codes • Invite friends • +300 Telegram",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Text("Open →", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = HubGold)
                    }
                }
            }
        }

        // Newly Created Key Reveal Banner
        if (!newlyCreatedRawKey.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = HubEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("New API Key (Save Now!)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold), color = HubEmerald)
                            IconButton(onClick = onDismissReveal) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss key reveal")
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = newlyCreatedRawKey,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = HubEmerald,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                        Button(
                            onClick = { copyText("API Key", newlyCreatedRawKey) },
                            colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                            modifier = Modifier.fillMaxWidth().testTag("api_tab_copy_new_key_btn")
                        ) {
                            Icon(AppIcons.ContentCopy, contentDescription = null, tint = Color(0xFF041016), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy API Key", color = Color(0xFF041016), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (!errorMessage.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Create New Key Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Create New API Key", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    OutlinedTextField(
                        value = newKeyLabel,
                        onValueChange = { newKeyLabel = it.take(48) },
                        label = { Text("Key label (e.g. My Bot / Website)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("api_tab_key_label_input")
                    )
                    Text("Validity (max 2 years)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HUB_EXPIRY_OPTIONS.forEach { (days, label) ->
                            SelectableChip(
                                text = label,
                                selected = selectedExpiryDays == days,
                                accent = HubCyan,
                                onClick = { selectedExpiryDays = days }
                            )
                        }
                    }
                    Text("Monthly Request Limit", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        HUB_MONTHLY_OPTIONS.forEach { (limit, label) ->
                            SelectableChip(
                                text = label,
                                selected = selectedMonthlyLimit == limit,
                                accent = HubViolet,
                                onClick = { selectedMonthlyLimit = limit }
                            )
                        }
                    }
                    Button(
                        onClick = { showConfirmCreate = true },
                        enabled = !isCreating,
                        colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("api_tab_create_key_btn")
                    ) {
                        if (isCreating) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF041016))
                        } else {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color(0xFF041016), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create API Key", color = Color(0xFF041016), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Active Keys Header
        item {
            Text(
                text = "Your API Keys (${keys.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (keys.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isLoading) "Loading your API keys..." else "No API keys yet. Create your first key above or on the website!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(keys, key = { it.id }) { keyItem ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(keyItem.label, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = keyItem.keyMasked,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = HubCyan
                            )
                            val limitLabel = if (keyItem.monthlyLimit <= 0) "Unlim" else keyItem.monthlyLimit.toString()
                            Text(
                                text = "Today: ${keyItem.usedToday} • Month: ${keyItem.usedThisMonth}/$limitLabel • Exp: ${keyItem.expiresAt.take(10).ifBlank { "—" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { keyToRevoke = keyItem }) {
                            Icon(AppIcons.DeleteOutline, contentDescription = "Revoke API key", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        // Base URL & Endpoints
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Base URL & Endpoints", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    EndpointCopyRow("Base URL", baseUrl) { copyText("Base URL", baseUrl) }
                    EndpointCopyRow("Chat (ai-api-hub)", chatEndpoint) { copyText("Chat Endpoint", chatEndpoint) }
                    EndpointCopyRow("Image (ai-api-hub-image)", imageEndpoint) { copyText("Image Endpoint", imageEndpoint) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SelectableChip("cURL", selectedSnippet == "curl", HubEmerald) { selectedSnippet = "curl" }
                        SelectableChip("Python", selectedSnippet == "python", HubEmerald) { selectedSnippet = "python" }
                        Spacer(Modifier.weight(1f))
                        SelectableChip("Chat", selectedDocModel == HubModel.CHAT, HubCyan) { selectedDocModel = HubModel.CHAT }
                        SelectableChip("Image", selectedDocModel == HubModel.IMAGE, HubViolet) { selectedDocModel = HubModel.IMAGE }
                    }
                    val snippet = remember(baseUrl, chatEndpoint, imageEndpoint, selectedSnippet, selectedDocModel) {
                        if (selectedSnippet == "python") {
                            if (selectedDocModel == HubModel.CHAT) {
                                """from openai import OpenAI
client = OpenAI(api_key="YOUR_AAH_KEY", base_url="$baseUrl")
res = client.chat.completions.create(
    model="ai-api-hub",
    messages=[{"role": "user", "content": "Hello!"}]
)
print(res.choices[0].message.content)"""
                            } else {
                                """import requests
r = requests.post(
    "$imageEndpoint",
    headers={"Authorization": "Bearer YOUR_AAH_KEY"},
    json={"model": "ai-api-hub-image", "prompt": "neon cyberpunk city"}
)
print(r.json()["data"][0]["b64_json"][:40])"""
                            }
                        } else {
                            if (selectedDocModel == HubModel.CHAT) {
                                """curl $chatEndpoint \
  -H "Authorization: Bearer YOUR_AAH_KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"ai-api-hub","messages":[{"role":"user","content":"Hi!"}]}'"""
                            } else {
                                """curl $imageEndpoint \
  -H "Authorization: Bearer YOUR_AAH_KEY" \
  -H "Content-Type: application/json" \
  -d '{"model":"ai-api-hub-image","prompt":"glowing crystal lotus","size":"1024x1024"}'"""
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF060912),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = snippet,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                color = Color(0xFFE2E8F0),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { copyText("Snippet", snippet) }) {
                                    Icon(AppIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubKpiCard(title: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = accent)
        }
    }
}

@Composable
private fun HubActionPill(
    icon: ImageVector,
    label: String,
    subLabel: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        onClick = onClick,
        modifier = modifier.height(62.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(15.dp))
                Text(label, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1)
            }
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EndpointCopyRow(label: String, url: String, onCopy: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable { onCopy() }
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(url, fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, color = HubCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCopy) {
                Icon(AppIcons.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SelectableChip(text: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) accent else Color.Transparent),
        onClick = onClick,
        modifier = Modifier.height(40.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ConfirmRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
    }
}
