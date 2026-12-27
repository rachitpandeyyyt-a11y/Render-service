package com.example.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.onGoogleSignInClicked
import com.example.ui.theme.AppIcons
import com.example.ui.theme.BuildxBlue
import com.example.ui.theme.BuildxBlueSoft
import com.example.ui.theme.BuildxCyan
import com.example.ui.theme.BuildxIndigo
import com.example.ui.theme.CatGreenFg
import com.example.ui.theme.CatRedBg
import com.example.ui.theme.CatRedFg
import com.example.ui.theme.softTint
import com.google.firebase.auth.FirebaseUser

private val GoogleBadgeBrush = Brush.linearGradient(
    listOf(Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFFBBC05), Color(0xFFEA4335))
)
private val BuildxEmblemBrush = Brush.linearGradient(listOf(BuildxBlue, BuildxIndigo, BuildxCyan))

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
        targetValue = if (!isLoading && isPressed) 0.5.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "google_btn_lip"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(55.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .shadow(
                    elevation = if (isPressed) 2.dp else 8.dp,
                    shape = RoundedCornerShape(50),
                    ambientColor = BuildxBlue.copy(alpha = 0.22f),
                    spotColor = BuildxBlue.copy(alpha = 0.22f)
                )
                .background(Color(0xFFC8D7EE), RoundedCornerShape(50))
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .height(52.dp)
                .testTag("google_sign_in_button"),
            shape = RoundedCornerShape(50),
            color = Color.White,
            border = BorderStroke(1.dp, Color(0xFFDCE5F2)),
            enabled = !isLoading,
            interactionSource = interactionSource,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                isLoading = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = { user ->
                        isLoading = false
                        onAuthSuccess(user)
                    },
                    onAuthError = { msg ->
                        isLoading = false
                        onAuthError(msg)
                    },
                    onAuthCancelled = {
                        isLoading = false
                    }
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
                        color = BuildxBlue,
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
                        color = Color(0xFF0F172A)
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
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))

            Box(
                modifier = Modifier
                    .size(92.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(28.dp),
                        spotColor = BuildxBlue.copy(alpha = 0.35f)
                    )
                    .clip(RoundedCornerShape(28.dp))
                    .background(BuildxEmblemBrush),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.AndroidApk,
                    contentDescription = "Buildx Studio",
                    tint = Color.White,
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(Modifier.height(22.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = softTint(BuildxBlue, BuildxBlueSoft),
                border = BorderStroke(1.dp, BuildxBlue.copy(alpha = 0.25f))
            ) {
                Text(
                    text = "BUILDX STUDIO • v1.0",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = BuildxBlue,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Build Android APKs\nwith AI & Templates",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Sign in with Google to access the AI App Builder, match ready-made templates, and package real signed APKs right on your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 6.dp)
            )

            Spacer(Modifier.height(24.dp))

            BuildxCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AuthFeatureRow(
                        icon = Icons.Rounded.CheckCircle,
                        text = "1 complete Android app slot included per account"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.AutoAwesome,
                        text = "Template matching + instant on-device APK signing"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.VerifiedUser,
                        text = "$dailyChatLimit daily AI builder tokens synced to your profile"
                    )
                    AuthFeatureRow(
                        icon = AppIcons.Security,
                        text = if (boundEmailMasked.isNotBlank()) {
                            "1 Google account per phone • Linked to $boundEmailMasked"
                        } else {
                            "1 Google account per device • Protected studio access"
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
                        color = BuildxBlue
                    )
                    Text(
                        text = "Verifying device & studio workspace...",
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

            Spacer(Modifier.height(22.dp))

            GoogleSignInButton(
                text = "Sign in with Google to Start",
                onAuthSuccess = { user ->
                    localError = null
                    onSignedIn(user)
                },
                onAuthError = { msg -> localError = msg }
            )

            Spacer(Modifier.height(14.dp))
            Spacer(Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun AuthFeatureRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(softTint(BuildxBlue, BuildxBlueSoft)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = CatGreenFg, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
