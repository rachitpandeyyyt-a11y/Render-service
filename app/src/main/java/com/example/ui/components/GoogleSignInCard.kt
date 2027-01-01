package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.data.onGoogleSignInClicked
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser

private val GoogleBadgeBrush = Brush.linearGradient(
    listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335))
)

@Composable
fun GoogleSignInButton(
    text: String = "Continue with Google",
    modifier: Modifier = Modifier,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (!isLoading && isPressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 620f),
        label = "google_btn_scale"
    )
    val lipHeight by animateDpAsState(
        targetValue = if (!isLoading && isPressed) 0.5.dp else 2.5.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "google_btn_lip"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(55.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .shadow(
                    elevation = if (isPressed) 2.dp else 8.dp,
                    shape = RoundedCornerShape(50),
                    ambientColor = NovaEmerald.copy(alpha = 0.22f),
                    spotColor = NovaEmerald.copy(alpha = 0.22f)
                )
                .background(Color(0xFFCDE3DC), RoundedCornerShape(50))
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .height(52.dp)
                .testTag("google_sign_in_button"),
            shape = RoundedCornerShape(50),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFD8E5E0)),
            enabled = !isLoading,
            interactionSource = interactionSource,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                isLoading = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = { user -> isLoading = false; onAuthSuccess(user) },
                    onAuthError = { msg -> isLoading = false; onAuthError(msg) },
                    onAuthCancelled = { isLoading = false }
                )
            }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = NovaEmerald,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(GoogleBadgeBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "G",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF0D0F12)
                    )
                }
            }
        }
    }
}

@Composable
fun BuildxAuthGateScreen(
    dailyChatLimit: Int = 40,
    boundEmailMasked: String = "",
    externalError: String? = null,
    isVerifyingDevice: Boolean = false,
    onSignedIn: (FirebaseUser) -> Unit
) {
    var localError by remember { mutableStateOf<String?>(null) }
    val activeError = externalError?.takeIf { it.isNotBlank() } ?: localError

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))

            Image(
                painter = painterResource(id = R.drawable.img_anaya_avatar_1798688731809),
                contentDescription = "Anaya portrait",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(104.dp)
                    .shadow(
                        elevation = 22.dp,
                        shape = CircleShape,
                        spotColor = NovaEmerald.copy(alpha = 0.55f)
                    )
                    .clip(CircleShape)
            )

            Spacer(Modifier.height(22.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = softTint(NovaEmerald, BuildxBlueSoft),
                border = BorderStroke(1.dp, NovaEmerald.copy(alpha = 0.42f))
            ) {
                Text(
                    text = "ANAYA • AI GIRLFRIEND & ASSISTANT",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = NovaEmerald,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Meet Anaya, your\npersonal AI companion",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Built-in offline neural voice, background phone control, watermark-free images & external AI providers (Ai Api Hub + Gemini).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(Modifier.height(26.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(13.dp)
                ) {
                    AuthFeatureRow(
                        icon = AppIcons.AutoAwesome,
                        text = "Sweet AI chat & Watermark-Free Image Studio in one tab"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.TouchApp,
                        text = "Background mode & floating quick-control bubble"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.GraphicEq,
                        text = "Built-in offline Hindi & English neural voices + HD Orb"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.VerifiedUser,
                        text = if (boundEmailMasked.isNotBlank()) {
                            "Ai Api Hub + Gemini ready • Linked to $boundEmailMasked"
                        } else {
                            "Ai Api Hub pre-configured + Gemini free key support"
                        }
                    )
                }
            }

            if (isVerifyingDevice) {
                Spacer(Modifier.height(16.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = NovaEmerald
                    )
                    Text(
                        text = "Signing you in...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!activeError.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_error_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = softTint(CatRedFg, CatRedBg),
                    border = BorderStroke(1.dp, CatRedFg.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = activeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CatRedFg,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            GoogleSignInButton(
                text = "Continue with Google",
                onAuthSuccess = { user ->
                    localError = null
                    onSignedIn(user)
                },
                onAuthError = { msg -> localError = msg }
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Powered by EKOAHAM Cloud",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun AuthFeatureRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(softTint(NovaEmerald, BuildxBlueSoft)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = NovaEmerald, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
