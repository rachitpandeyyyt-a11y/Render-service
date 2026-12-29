package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.DeveloperApiDashboard
import com.example.data.DeveloperApiKeyItem
import com.example.data.HubModel
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.HubCyan
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubGold
import com.example.ui.theme.HubViolet
import com.example.ui.theme.softTint

private val EXPIRY_OPTIONS = listOf(
    7 to "7d",
    30 to "30d",
    90 to "90d",
    180 to "180d",
    365 to "1y",
    730 to "2y"
)

private val MONTHLY_LIMIT_OPTIONS = listOf(
    500 to "500/mo",
    2000 to "2k/mo",
    10000 to "10k/mo",
    50000 to "50k/mo",
    0 to "Unlimited"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeveloperApiDialog(
    dashboard: DeveloperApiDashboard?,
    isLoading: Boolean,
    isCreating: Boolean,
    errorMessage: String?,
    newlyCreatedRawKey: String?,
    onDismissReveal: () -> Unit,
    onRefresh: () -> Unit,
    onCreateKey: (label: String, expiryDays: Int, monthlyLimit: Int) -> Unit,
    onRevokeKey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newKeyLabel by remember { mutableStateOf("") }
    var selectedExpiryDays by remember { mutableIntStateOf(365) }
    var selectedMonthlyLimit by remember { mutableIntStateOf(10000) }
    var showConfirmCreate by remember { mutableStateOf(false) }

    var selectedSnippet by remember { mutableStateOf("curl") }
    var selectedDocModel by remember { mutableStateOf(HubModel.CHAT) }

    fun copyText(label: String, text: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    fun formatMonthlyLimit(limit: Int): String = if (limit <= 0) "Unlimited" else "$limit/mo"

    fun formatExpiryLabel(days: Int): String = when {
        days >= 730 -> "2 years (730 days)"
        days >= 365 -> "1 year (365 days)"
        else -> "$days days"
    }

    if (showConfirmCreate) {
        AlertDialog(
            onDismissRequest = { showConfirmCreate = false },
            title = { Text("Confirm API Key Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Please confirm the limits before generating your key:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            ConfirmMetaRow("Name", newKeyLabel.trim().ifEmpty { "AiApiHub Key" })
                            ConfirmMetaRow("Expires In", formatExpiryLabel(selectedExpiryDays))
                            ConfirmMetaRow("Monthly Limit", formatMonthlyLimit(selectedMonthlyLimit))
                            ConfirmMetaRow("Models", "ai-api-hub, ai-api-hub-image")
                        }
                    }
                    if (dashboard?.offerActive == true) {
                        Text(
                            text = "Note: ${dashboard.offerLabel} is currently ON — limits are waived while the offer is active.",
                            style = MaterialTheme.typography.labelSmall,
                            color = HubEmerald
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                    onClick = {
                        val label = newKeyLabel.trim()
                        newKeyLabel = ""
                        showConfirmCreate = false
                        onCreateKey(label, selectedExpiryDays, selectedMonthlyLimit)
                    }
                ) {
                    Text("Generate Key", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCreate = false }) { Text("Edit") }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.25f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
                .testTag("developer_api_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 15.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(HubEmerald, HubCyan))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Api,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ai Api Hub • API Keys",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "ai-api-hub & ai-api-hub-image • /v1 endpoints",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh API keys")
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close API dialog")
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (isLoading && dashboard == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = HubEmerald)
                    }
                    return@Column
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 540.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!errorMessage.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }

                    if (!newlyCreatedRawKey.isNullOrBlank()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = softTint(HubEmerald, BuildxBlueSoft),
                                border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Save your new API key now",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = HubEmerald
                                    )
                                    Text(
                                        text = "For security, this full key is shown only once.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = newlyCreatedRawKey,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.5.sp
                                                ),
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2
                                            )
                                            IconButton(onClick = { copyText("API Key", newlyCreatedRawKey) }) {
                                                Icon(AppIcons.ContentCopy, contentDescription = "Copy API Key", tint = HubEmerald, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        TextButton(onClick = onDismissReveal) {
                                            Text("I've copied it", color = HubEmerald, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    dashboard?.let { info ->
                        // Today's Total Requests & KPI Strip
                        item {
                            val activeKeysCount = info.keys.count { it.enabled && !it.isExpired }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ApiKpiCard(
                                    label = "Today's Reqs",
                                    value = info.todayTotalRequests.toString(),
                                    accent = HubEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                                ApiKpiCard(
                                    label = "Active Keys",
                                    value = "$activeKeysCount/${info.maxKeysPerUser}",
                                    accent = HubCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                ApiKpiCard(
                                    label = "Month Used",
                                    value = info.monthTotalRequests.toString(),
                                    accent = HubViolet,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (info.offerActive) {
                                Spacer(Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = HubEmerald.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, HubEmerald.copy(alpha = 0.45f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(AppIcons.AutoAwesome, contentDescription = null, tint = HubGold, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "${info.offerLabel.ifBlank { "Free Unlimited" }} • All limits waived",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = HubEmerald
                                        )
                                    }
                                }
                            }
                        }

                        // Base URL & Both Model Endpoints
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    EndpointCopyRow("Base URL", info.baseUrl) {
                                        copyText("Base URL", info.baseUrl)
                                    }
                                    EndpointCopyRow("Chat (ai-api-hub)", info.chatEndpoint) {
                                        copyText("Chat Endpoint", info.chatEndpoint)
                                    }
                                    EndpointCopyRow("Image (ai-api-hub-image)", info.imageEndpoint) {
                                        copyText("Image Endpoint", info.imageEndpoint)
                                    }
                                }
                            }
                        }

                        // Create API Key Form with Expiry (max 2y) & Monthly Limit
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(13.dp),
                                    verticalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Text(
                                        text = "Create New API Key",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    OutlinedTextField(
                                        value = newKeyLabel,
                                        onValueChange = { newKeyLabel = it.take(40) },
                                        singleLine = true,
                                        placeholder = { Text("Key name (e.g. My Website)") },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("api_key_label_input")
                                    )

                                    Text(
                                        text = "Expiry (max 2 years)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        EXPIRY_OPTIONS.forEach { (days, label) ->
                                            LimitPill(
                                                label = label,
                                                selected = selectedExpiryDays == days,
                                                accent = HubCyan,
                                                onClick = { selectedExpiryDays = days }
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Monthly Request Limit",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        MONTHLY_LIMIT_OPTIONS.forEach { (limit, label) ->
                                            LimitPill(
                                                label = label,
                                                selected = selectedMonthlyLimit == limit,
                                                accent = HubViolet,
                                                onClick = { selectedMonthlyLimit = limit }
                                            )
                                        }
                                    }

                                    Button(
                                        enabled = !isCreating && info.keys.size < info.maxKeysPerUser,
                                        colors = ButtonDefaults.buttonColors(containerColor = HubEmerald),
                                        onClick = { showConfirmCreate = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("create_api_key_button")
                                    ) {
                                        if (isCreating) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Review & Create Key", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        // Keys List
                        if (info.keys.isNotEmpty()) {
                            item {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "Your API Keys (${info.keys.size}/${info.maxKeysPerUser})",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                            items(info.keys, key = { it.id }) { item ->
                                ApiKeyRowCard(
                                    item = item,
                                    offerActive = info.offerActive,
                                    onCopyMasked = { copyText("Key preview", item.keyMasked) },
                                    onRevoke = { onRevokeKey(item.id) }
                                )
                            }
                        } else {
                            item {
                                Text(
                                    text = "No API keys created yet. Pick an expiry & monthly limit above to create your first key.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Quick Start Snippet (Chat & Image)
                        item {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Quick Start",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SnippetChip("cURL", selectedSnippet == "curl") { selectedSnippet = "curl" }
                                    SnippetChip("Python", selectedSnippet == "python") { selectedSnippet = "python" }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SnippetChip("ai-api-hub", selectedDocModel == HubModel.CHAT) { selectedDocModel = HubModel.CHAT }
                                SnippetChip("ai-api-hub-image", selectedDocModel == HubModel.IMAGE) { selectedDocModel = HubModel.IMAGE }
                            }
                            Spacer(Modifier.height(8.dp))
                            val sampleKey = newlyCreatedRawKey ?: "YOUR_AI_API_HUB_KEY"
                            val snippet = buildSnippet(
                                lang = selectedSnippet,
                                model = selectedDocModel,
                                baseUrl = info.baseUrl,
                                chatEndpoint = info.chatEndpoint,
                                imageEndpoint = info.imageEndpoint,
                                apiKey = sampleKey
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF070D19),
                                border = BorderStroke(1.dp, HubCyan.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { copyText("Code snippet", snippet) }) {
                                            Icon(AppIcons.ContentCopy, contentDescription = null, tint = HubEmerald, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy", color = HubEmerald, fontSize = 11.5.sp)
                                        }
                                    }
                                    Text(
                                        text = snippet,
                                        color = Color(0xFFE2E8F0),
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        ),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildSnippet(
    lang: String,
    model: HubModel,
    baseUrl: String,
    chatEndpoint: String,
    imageEndpoint: String,
    apiKey: String
): String {
    return if (model == HubModel.CHAT) {
        if (lang == "curl") {
            """curl $chatEndpoint \
  -H "Authorization: Bearer $apiKey" \
  -H "Content-Type: application/json" \
  -d '{"model":"ai-api-hub","messages":[{"role":"user","content":"Hello Ai Api Hub!"}]}'"""
        } else {
            """from openai import OpenAI
client = OpenAI(base_url="$baseUrl", api_key="$apiKey")
res = client.chat.completions.create(
    model="ai-api-hub",
    messages=[{"role": "user", "content": "Hello Ai Api Hub!"}]
)
print(res.choices[0].message.content)"""
        }
    } else {
        if (lang == "curl") {
            """curl $imageEndpoint \
  -H "Authorization: Bearer $apiKey" \
  -H "Content-Type: application/json" \
  -d '{"model":"ai-api-hub-image","prompt":"Futuristic neon city","size":"1024x1024"}'"""
        } else {
            """from openai import OpenAI
client = OpenAI(base_url="$baseUrl", api_key="$apiKey")
img = client.images.generate(
    model="ai-api-hub-image",
    prompt="Futuristic neon city",
    size="1024x1024"
)
print(img.data[0].b64_json[:40])"""
        }
    }
}

@Composable
private fun ConfirmMetaRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
    }
}

@Composable
private fun ApiKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LimitPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) accent else MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun EndpointCopyRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = AppIcons.ContentCopy,
                contentDescription = "Copy $label",
                tint = HubEmerald,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun ApiKeyRowCard(
    item: DeveloperApiKeyItem,
    offerActive: Boolean,
    onCopyMasked: () -> Unit,
    onRevoke: () -> Unit
) {
    val monthlyText = when {
        offerActive -> "${item.usedThisMonth} / Unlimited (Offer)"
        item.monthlyLimit <= 0 -> "${item.usedThisMonth} / Unlimited"
        else -> "${item.usedThisMonth} / ${item.monthlyLimit} mo"
    }
    val statusText = when {
        item.isExpired -> "Expired"
        !item.enabled -> "Disabled"
        else -> "Active"
    }
    val statusColor = when {
        item.isExpired || !item.enabled -> MaterialTheme.colorScheme.error
        else -> HubEmerald
    }
    val expDate = item.expiresAt.take(10).ifBlank { "${item.expiryDays}d" }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(shape = RoundedCornerShape(50), color = statusColor.copy(alpha = 0.16f)) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = item.keyMasked,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Today: ${item.usedToday} • Month: $monthlyText",
                    style = MaterialTheme.typography.labelSmall,
                    color = HubCyan
                )
                Text(
                    text = "Total: ${item.totalRequests} • Expires: $expDate",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onCopyMasked, modifier = Modifier.size(48.dp)) {
                Icon(AppIcons.ContentCopy, contentDescription = "Copy masked key", modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = onRevoke, modifier = Modifier.size(48.dp)) {
                Icon(
                    AppIcons.DeleteOutline,
                    contentDescription = "Revoke API key",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SnippetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) softTint(HubEmerald, BuildxBlueSoft) else MaterialTheme.colorScheme.surfaceVariant,
        border = if (selected) BorderStroke(1.dp, HubEmerald.copy(alpha = 0.45f)) else null,
        onClick = onClick,
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) HubEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
