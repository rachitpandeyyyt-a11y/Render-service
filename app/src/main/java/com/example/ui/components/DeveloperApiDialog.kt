package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.softTint

@Composable
fun DeveloperApiDialog(
    dashboard: DeveloperApiDashboard?,
    isLoading: Boolean,
    isCreating: Boolean,
    errorMessage: String?,
    newlyCreatedRawKey: String?,
    onDismissReveal: () -> Unit,
    onRefresh: () -> Unit,
    onCreateKey: (String) -> Unit,
    onRevokeKey: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var newKeyLabel by remember { mutableStateOf("") }
    var selectedSnippet by remember { mutableStateOf("curl") }

    fun copyText(label: String, text: String) {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 22.dp)
                .testTag("developer_api_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.Code,
                        contentDescription = null,
                        tint = NovaEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Nova Developer API",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "OpenAI-compatible API keys & Base URL",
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
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = NovaEmerald)
                    }
                    return@Column
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 500.dp),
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
                                shape = RoundedCornerShape(14.dp),
                                color = softTint(NovaEmerald, BuildxBlueSoft),
                                border = BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Save your new API key now",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = NovaEmerald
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
                                                Icon(AppIcons.ContentCopy, contentDescription = "Copy API Key", tint = NovaEmerald, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        TextButton(onClick = onDismissReveal) {
                                            Text("I've copied it", color = NovaEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Base URL & Endpoints Card
                    dashboard?.let { info ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EndpointCopyRow("Base URL", info.baseUrl) {
                                        copyText("Base URL", info.baseUrl)
                                    }
                                    EndpointCopyRow("Chat Endpoint", info.chatEndpoint) {
                                        copyText("Chat Endpoint", info.chatEndpoint)
                                    }
                                    EndpointCopyRow("Models", info.availableModels.joinToString(", ")) {
                                        copyText("Model", info.defaultModel)
                                    }
                                }
                            }
                        }

                        // Create API Key Form
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newKeyLabel,
                                    onValueChange = { newKeyLabel = it.take(40) },
                                    singleLine = true,
                                    placeholder = { Text("Key name (e.g. My Website)") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("api_key_label_input")
                                )
                                Button(
                                    enabled = !isCreating && info.keys.size < info.maxKeysPerUser,
                                    colors = ButtonDefaults.buttonColors(containerColor = NovaEmerald),
                                    onClick = {
                                        val label = newKeyLabel.trim()
                                        newKeyLabel = ""
                                        onCreateKey(label)
                                    },
                                    modifier = Modifier
                                        .height(52.dp)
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
                                        Spacer(Modifier.width(4.dp))
                                        Text("Create")
                                    }
                                }
                            }
                            Text(
                                text = "${info.keys.size} / ${info.maxKeysPerUser} keys • ${info.defaultDailyLimit} requests/day per key",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                            )
                        }

                        // Keys List
                        if (info.keys.isNotEmpty()) {
                            item {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "Your API Keys",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(info.keys, key = { it.id }) { item ->
                                ApiKeyRowCard(
                                    item = item,
                                    onCopyMasked = { copyText("Key preview", item.keyMasked) },
                                    onRevoke = { onRevokeKey(item.id) }
                                )
                            }
                        } else {
                            item {
                                Text(
                                    text = "No API keys created yet. Tap Create above to get your first key.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Quick Start Snippet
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
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SnippetChip("cURL", selectedSnippet == "curl") { selectedSnippet = "curl" }
                                    SnippetChip("Python", selectedSnippet == "python") { selectedSnippet = "python" }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val sampleKey = newlyCreatedRawKey ?: "YOUR_NOVA_API_KEY"
                            val snippet = if (selectedSnippet == "curl") {
                                """curl ${info.chatEndpoint} \
  -H "Authorization: Bearer $sampleKey" \
  -H "Content-Type: application/json" \
  -d '{"model":"${info.defaultModel}","messages":[{"role":"user","content":"Hello Nova!"}]}'"""
                            } else {
                                """from openai import OpenAI
client = OpenAI(
    base_url="${info.baseUrl}",
    api_key="$sampleKey"
)
res = client.chat.completions.create(
    model="${info.defaultModel}",
    messages=[{"role": "user", "content": "Hello Nova!"}]
)
print(res.choices[0].message.content)"""
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF0F131A),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        TextButton(onClick = { copyText("Code snippet", snippet) }) {
                                            Icon(AppIcons.ContentCopy, contentDescription = null, tint = NovaEmerald, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copy", color = NovaEmerald, fontSize = 11.5.sp)
                                        }
                                    }
                                    Text(
                                        text = snippet,
                                        color = Color(0xFFE5E7EB),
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
                    fontSize = 11.5.sp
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
                tint = NovaEmerald,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun ApiKeyRowCard(
    item: DeveloperApiKeyItem,
    onCopyMasked: () -> Unit,
    onRevoke: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.keyMasked,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${item.usedToday}/${item.dailyLimit} today • ${item.totalRequests} total" +
                        if (!item.enabled) " • Disabled" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.enabled) NovaEmerald else MaterialTheme.colorScheme.error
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
        color = if (selected) softTint(NovaEmerald, BuildxBlueSoft) else MaterialTheme.colorScheme.surfaceVariant,
        onClick = onClick
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) NovaEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
