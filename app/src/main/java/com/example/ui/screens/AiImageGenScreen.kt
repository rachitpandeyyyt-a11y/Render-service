package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GeneratedImageItem
import com.example.data.ImgGenAspectRatio
import com.example.data.ImgGenQuotaState
import com.example.data.ImgGenStyle
import com.example.ui.components.FileShareHelper
import com.example.ui.components.GoogleSignInButton
import com.example.ui.components.GradientPillButton
import com.example.ui.components.RojCard
import com.example.ui.theme.AppIcons
import com.example.ui.theme.CatGreenBg
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatOrangeBg
import com.example.ui.theme.CatOrangeFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private val ImgGenHeroBrush = Brush.linearGradient(listOf(RojPurple, RojIndigo))

private val SurprisePrompts = listOf(
    "Futuristic cyber tiger in neon rain",
    "Minimalist coffee cup logo on white",
    "Peaceful Himalayan sunrise over clouds",
    "Cute 3D robot holding a flower",
    "Cozy anime street at dusk with lanterns"
)

@Composable
fun AiImageGenScreen(
    currentUser: FirebaseUser?,
    quota: ImgGenQuotaState,
    isGenerating: Boolean,
    errorMessage: String?,
    history: List<GeneratedImageItem>,
    boundEmailMasked: String = "",
    onSignedIn: (FirebaseUser) -> Unit,
    onRefreshQuota: () -> Unit,
    onDismissError: () -> Unit,
    onGenerate: (prompt: String, style: ImgGenStyle, aspect: ImgGenAspectRatio, onSuccess: (GeneratedImageItem) -> Unit) -> Unit,
    onSaveToGallery: suspend (Context, Bitmap, String) -> Result<Uri>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var prompt by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(ImgGenStyle.REALISTIC) }
    var selectedAspect by remember { mutableStateOf(ImgGenAspectRatio.SQUARE) }
    var activeItem by remember { mutableStateOf<GeneratedImageItem?>(history.firstOrNull()) }
    var authError by remember { mutableStateOf<String?>(null) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val displayItem = activeItem ?: history.firstOrNull()

    fun triggerGenerate(targetPrompt: String = prompt) {
        val clean = targetPrompt.trim()
        if (clean.length < 3 || isGenerating) return
        statusNotice = null
        onGenerate(clean, selectedStyle, selectedAspect) { item ->
            activeItem = item
            statusNotice = if (item.warningMessage.isNullOrBlank()) {
                "Created via ${item.providerName} (${item.aspectRatio})"
            } else {
                null
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top App Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("img_gen_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back"
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ImgGenHeroBrush),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AI Image Generator",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentUser != null) "Used ${quota.used}/${quota.limit} • ${quota.remaining} left" else "Sign in to unlock free daily images",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (currentUser != null) {
                    IconButton(
                        onClick = onRefreshQuota,
                        enabled = !isGenerating,
                        modifier = Modifier.testTag("img_gen_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh image quota"
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (currentUser == null) {
                item {
                    RojCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(ImgGenHeroBrush),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Text(
                                text = "Turn Words into HD Art",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Sign in with Google to generate up to ${quota.limit} AI images every day with multiple styles, aspect ratios & instant Gallery download.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = softTint(RojPurple, Color(0xFFEEEBFF))
                                ) {
                                    Text(
                                        text = if (boundEmailMasked.isNotBlank()) "Linked: $boundEmailMasked" else "1 Gmail = 1 Device",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RojPurple,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = softTint(CatGreenFg, CatGreenBg)
                                ) {
                                    Text(
                                        "${quota.limit} Free / Day",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CatGreenFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (!authError.isNullOrBlank()) {
                                Text(
                                    text = authError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CatRedFg,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            GoogleSignInButton(
                                text = "Sign in with Google",
                                onAuthSuccess = { user ->
                                    authError = null
                                    onSignedIn(user)
                                },
                                onAuthError = { msg -> authError = msg }
                            )
                        }
                    }
                }
            } else {
                // Quota Banner Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (quota.remaining > 0) softTint(RojPurple, Color(0xFFEEEBFF)) else softTint(CatRedFg, CatRedBg),
                            modifier = Modifier.testTag("img_gen_quota_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (quota.remaining > 0) RojPurple else CatRedFg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Used ${quota.used}/${quota.limit} • ${quota.remaining} left (${if (quota.quotaMode == "lifetime") "Account" else "Today"})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (quota.remaining > 0) RojPurple else CatRedFg
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = softTint(CatGreenFg, CatGreenBg)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.VerifiedUser,
                                    contentDescription = null,
                                    tint = CatGreenFg,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (quota.ready) "AI Engine Ready" else "Paused",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CatGreenFg,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Generated Image Preview Card
                item {
                    RojCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (displayItem != null) 310.dp else 170.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                if (displayItem != null) {
                                    Image(
                                        bitmap = displayItem.bitmap.asImageBitmap(),
                                        contentDescription = displayItem.prompt,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Image,
                                            contentDescription = null,
                                            tint = RojPurple,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = "Describe your imagination below",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = RojPurple,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Your generated artwork will appear here in HD",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }

                                if (isGenerating) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(0xB3141028)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = "Creating your artwork...",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Usually takes 5–20 seconds",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color(0xFFDCD8FF)
                                            )
                                        }
                                    }
                                }
                            }

                            if (displayItem != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            isSaving = true
                                            scope.launch {
                                                val res = onSaveToGallery(
                                                    context,
                                                    displayItem.bitmap,
                                                    "RojKit_AI_${displayItem.id}"
                                                )
                                                isSaving = false
                                                statusNotice = res.fold(
                                                    onSuccess = { "Saved to Gallery (Pictures/RojKit)!" },
                                                    onFailure = { "Save failed: ${it.message ?: "Try Share instead."}" }
                                                )
                                            }
                                        },
                                        enabled = !isSaving && !isGenerating,
                                        colors = ButtonDefaults.buttonColors(containerColor = CatGreenFg),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("img_gen_save_button")
                                    ) {
                                        if (isSaving) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Text("Save Gallery", maxLines = 1)
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val out = withContext(Dispatchers.IO) {
                                                    runCatching {
                                                        val f = File(
                                                            FileShareHelper.getExportsDir(context),
                                                            "rojkit_ai_${displayItem.id}.png"
                                                        )
                                                        FileOutputStream(f).use {
                                                            displayItem.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                                                        }
                                                        f
                                                    }.getOrNull()
                                                }
                                                if (out != null) {
                                                    FileShareHelper.shareFile(context, out, "image/png", "Share AI Image")
                                                } else {
                                                    statusNotice = "Could not share image."
                                                }
                                            }
                                        },
                                        enabled = !isGenerating,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("img_gen_share_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share PNG", maxLines = 1)
                                    }

                                    IconButton(
                                        onClick = { triggerGenerate(displayItem.prompt) },
                                        enabled = !isGenerating && !(quota.loadedFromServer && quota.remaining <= 0),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .border(
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                RoundedCornerShape(50)
                                            )
                                            .testTag("img_gen_regen_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Regenerate"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Error Banner
                if (!errorMessage.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = softTint(CatRedFg, CatRedBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CatRedFg,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = onDismissError) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss error",
                                        tint = CatRedFg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Fallback Quality Warning Notice (when Pollinations fallback is used)
                val activeWarning = displayItem?.warningMessage
                if (!activeWarning.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = softTint(CatOrangeFg, CatOrangeBg),
                            border = BorderStroke(1.dp, CatOrangeFg.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("img_gen_fallback_warning")
                        ) {
                            Text(
                                text = activeWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = CatOrangeFg,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Success / Status Notice
                if (!statusNotice.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = softTint(CatGreenFg, CatGreenBg),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = statusNotice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = CatGreenFg,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Prompt & Controls Card
                item {
                    RojCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = prompt,
                                onValueChange = { prompt = it.take(quota.maxPromptChars) },
                                label = { Text("Describe your image") },
                                placeholder = { Text("e.g. A glowing cyberpunk city in rain...") },
                                minLines = 2,
                                maxLines = 4,
                                trailingIcon = if (prompt.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { prompt = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear prompt")
                                        }
                                    }
                                } else null,
                                supportingText = {
                                    Text("${prompt.length} / ${quota.maxPromptChars}")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("img_gen_prompt_input")
                            )

                            // Surprise Me chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SurprisePrompts.forEach { idea ->
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                        onClick = { prompt = idea }
                                    ) {
                                        Text(
                                            text = idea,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Style",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImgGenStyle.entries.forEach { style ->
                                    val selected = style == selectedStyle
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) softTint(RojPurple, Color(0xFFEEEBFF)) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = if (selected) BorderStroke(1.5.dp, RojPurple) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("img_style_${style.id}"),
                                        onClick = { selectedStyle = style }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = RojPurple,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            Text(
                                                text = style.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) RojPurple else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                text = "Aspect Ratio",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ImgGenAspectRatio.entries.forEach { ratio ->
                                    val selected = ratio == selectedAspect
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) softTint(RojPurple, Color(0xFFEEEBFF)) else MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = if (selected) BorderStroke(1.5.dp, RojPurple) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("img_ratio_${ratio.id.replace(":", "_")}"),
                                        onClick = { selectedAspect = ratio }
                                    ) {
                                        Text(
                                            text = ratio.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) RojPurple else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }

                            val limitReached = quota.loadedFromServer && quota.remaining <= 0
                            GradientPillButton(
                                text = when {
                                    isGenerating -> "Generating..."
                                    !quota.enabled -> "Temporarily Paused"
                                    limitReached -> "Limit Reached (${quota.limit}/${quota.limit})"
                                    else -> "Generate Image"
                                },
                                leadingIcon = AppIcons.AutoFixHigh,
                                enabled = prompt.trim().length >= 3 && !isGenerating && quota.enabled && !limitReached,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("img_gen_submit_button"),
                                onClick = { triggerGenerate() }
                            )
                        }
                    }
                }

                // Recent Session Gallery
                if (history.size > 1) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Recent This Session",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(history, key = { it.id }) { item ->
                                    val isCurrent = item.id == displayItem?.id
                                    Box(
                                        modifier = Modifier
                                            .size(82.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(
                                                width = if (isCurrent) 2.5.dp else 1.dp,
                                                color = if (isCurrent) RojPurple else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .clickable { activeItem = item }
                                    ) {
                                        Image(
                                            bitmap = item.bitmap.asImageBitmap(),
                                            contentDescription = item.prompt,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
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
}
