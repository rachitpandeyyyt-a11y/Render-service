package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import com.example.ui.theme.AppIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AiProviderType
import com.example.data.ExternalAiProvider
import com.example.data.ExternalAiProvidersStore
import com.example.data.ExternalProvidersState
import com.example.ui.theme.HubEmerald
import com.example.ui.theme.HubLavender
import com.example.ui.theme.HubRose
import com.example.ui.theme.HubRoseDeep
import com.example.ui.theme.HubViolet

@Composable
fun ExternalAiProvidersDialog(
    state: ExternalProvidersState,
    liveGeminiModels: List<String> = ExternalAiProvidersStore.GEMINI_MODELS,
    isRefreshingGeminiModels: Boolean = false,
    geminiModelsStatus: String? = null,
    onRefreshGeminiModels: (apiKey: String) -> Unit = {},
    onSelectProvider: (String) -> Unit,
    onSaveGeminiConfig: (apiKey: String, model: String) -> Unit,
    onAddCustomProvider: (name: String, baseUrl: String, model: String, apiKey: String) -> Unit,
    onDeleteCustomProvider: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val existingGemini = remember(state.providers) {
        state.providers.firstOrNull { it.id == ExternalAiProvidersStore.ID_GEMINI }
            ?: ExternalAiProvidersStore.defaultGemini()
    }
    var geminiKey by remember(existingGemini.apiKey) { mutableStateOf(existingGemini.apiKey) }
    var geminiModel by remember(existingGemini.model) {
        mutableStateOf(ExternalAiProvidersStore.normalizeGeminiModel(existingGemini.model))
    }
    var showGeminiKey by remember { mutableStateOf(false) }

    var showAddForm by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var customUrl by remember { mutableStateOf("") }
    var customModel by remember { mutableStateOf("") }
    var customKey by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, HubRose.copy(alpha = 0.28f)),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    Brush.linearGradient(listOf(HubRose, HubLavender))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Api,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "AI Providers Setup",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Active: ${state.activeProvider.name} • EKOAHAM Cloud",
                                style = MaterialTheme.typography.labelSmall,
                                color = HubRose,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("providers_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 1. Pre-configured Ai Api Hub Card
                val hub = state.providers.firstOrNull { it.type == AiProviderType.AI_API_HUB }
                    ?: ExternalAiProvidersStore.defaultAiApiHub()
                val hubActive = state.activeProviderId == hub.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectProvider(hub.id) }
                        .testTag("provider_card_ai_api_hub"),
                    shape = RoundedCornerShape(18.dp),
                    color = if (hubActive) HubRose.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        if (hubActive) 1.5.dp else 1.dp,
                        if (hubActive) HubRose else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(HubRose.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = HubRose,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Anaya AI Cloud",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = HubEmerald.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "PRE-CONFIGURED",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = HubEmerald,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Built-in API ready • Chat, Voice & Watermark-free Images",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (hubActive) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active",
                                tint = HubRose,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 2. Pre-listed Google Gemini Card with "Create Free API Key" -> AI Studio
                val geminiActive = state.activeProviderId == ExternalAiProvidersStore.ID_GEMINI
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = if (geminiActive) HubLavender.copy(alpha = 0.13f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        if (geminiActive) 1.5.dp else 1.dp,
                        if (geminiActive) HubLavender else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (existingGemini.apiKey.isNotBlank()) {
                                        onSelectProvider(ExternalAiProvidersStore.ID_GEMINI)
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(HubLavender.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.Key,
                                    contentDescription = null,
                                    tint = HubLavender,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Gemini",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (existingGemini.apiKey.isNotBlank()) "Key saved • Tap Use Gemini to activate" else "Free API key from Google AI Studio",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (geminiActive) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Active",
                                    tint = HubLavender,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Model header + Live model discovery refresh
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Active Gemini Model",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { onRefreshGeminiModels(geminiKey.trim()) },
                                enabled = !isRefreshingGeminiModels,
                                modifier = Modifier.testTag("gemini_refresh_models_button")
                            ) {
                                if (isRefreshingGeminiModels) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = HubLavender
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Checking...", fontSize = 11.sp, color = HubLavender)
                                } else {
                                    Icon(
                                        imageVector = AppIcons.RotateRight,
                                        contentDescription = null,
                                        tint = HubLavender,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Refresh Live Models", fontSize = 11.sp, color = HubLavender)
                                }
                            }
                        }

                        if (!geminiModelsStatus.isNullOrBlank()) {
                            Text(
                                text = geminiModelsStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (geminiModelsStatus.startsWith("Found")) HubEmerald else HubRose
                            )
                        }

                        val displayedModels = remember(liveGeminiModels, geminiModel) {
                            (liveGeminiModels + ExternalAiProvidersStore.GEMINI_MODELS + listOf(geminiModel))
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && !ExternalAiProvidersStore.isRetiredGeminiModel(it) }
                                .distinct()
                        }

                        // Model selector chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            displayedModels.forEach { m ->
                                val selected = geminiModel == m
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { geminiModel = m },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) HubViolet else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) HubViolet else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Text(
                                        text = m,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = geminiModel,
                            onValueChange = { geminiModel = it },
                            label = { Text("Gemini Model ID") },
                            placeholder = { Text(ExternalAiProvidersStore.DEFAULT_GEMINI_MODEL) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_model_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("Gemini API Key") },
                            placeholder = { Text("AIzaSy...") },
                            singleLine = true,
                            visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                    Icon(
                                        imageVector = if (showGeminiKey) AppIcons.VisibilityOff else AppIcons.Visibility,
                                        contentDescription = "Toggle key visibility"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(ExternalAiProvidersStore.GEMINI_FREE_KEY_URL)
                                        )
                                        context.startActivity(intent)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gemini_create_free_key_button"),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, HubRose.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = AppIcons.Public,
                                    contentDescription = null,
                                    tint = HubRose,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Create Free API",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = HubRose,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = {
                                    val normalized = ExternalAiProvidersStore.normalizeGeminiModel(geminiModel)
                                    geminiModel = normalized
                                    onSaveGeminiConfig(geminiKey.trim(), normalized)
                                    if (geminiKey.trim().isNotEmpty()) {
                                        onSelectProvider(ExternalAiProvidersStore.ID_GEMINI)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("gemini_save_activate_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = HubRoseDeep,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(
                                    text = if (geminiKey.trim().isNotEmpty()) "Save & Use" else "Save",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 3. Custom OpenAI-compatible providers
                val customProviders = state.providers.filter { !it.isBuiltIn }
                if (customProviders.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Text(
                        text = "Custom Providers",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    customProviders.forEach { p ->
                        CustomProviderRow(
                            provider = p,
                            isActive = state.activeProviderId == p.id,
                            onSelect = { onSelectProvider(p.id) },
                            onDelete = { onDeleteCustomProvider(p.id) }
                        )
                    }
                }

                // 4. Add custom provider form toggle
                if (!showAddForm) {
                    OutlinedButton(
                        onClick = { showAddForm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_custom_provider_toggle"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HubLavender.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = HubLavender,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Add Custom Provider (OpenAI / Groq / OpenRouter)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = HubLavender,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, HubRose.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "New Custom AI Provider",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            OutlinedTextField(
                                value = customName,
                                onValueChange = { customName = it },
                                label = { Text("Provider Name") },
                                placeholder = { Text("e.g. Groq Llama / OpenRouter") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = customUrl,
                                onValueChange = { customUrl = it },
                                label = { Text("Base URL") },
                                placeholder = { Text("https://api.groq.com/openai/v1") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = customModel,
                                onValueChange = { customModel = it },
                                label = { Text("Model ID") },
                                placeholder = { Text("llama-3.3-70b-versatile") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            OutlinedTextField(
                                value = customKey,
                                onValueChange = { customKey = it },
                                label = { Text("API Key") },
                                placeholder = { Text("sk-...") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showAddForm = false }) {
                                    Text("Cancel")
                                }
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (customName.isNotBlank() && customUrl.isNotBlank()) {
                                            onAddCustomProvider(
                                                customName.trim(),
                                                customUrl.trim(),
                                                customModel.trim().ifBlank { "gpt-4o-mini" },
                                                customKey.trim()
                                            )
                                            customName = ""
                                            customUrl = ""
                                            customModel = ""
                                            customKey = ""
                                            showAddForm = false
                                        }
                                    },
                                    enabled = customName.isNotBlank() && customUrl.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HubRoseDeep,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text("Add Provider")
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
private fun CustomProviderRow(
    provider: ExternalAiProvider,
    isActive: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onSelect() },
        shape = RoundedCornerShape(16.dp),
        color = if (isActive) HubRose.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            if (isActive) 1.5.dp else 1.dp,
            if (isActive) HubRose else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${provider.model} • ${provider.baseUrl}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isActive) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Active",
                    tint = HubRose,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = AppIcons.DeleteOutline,
                    contentDescription = "Remove provider",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}
