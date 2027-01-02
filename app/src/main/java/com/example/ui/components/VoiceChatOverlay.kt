package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppIcons
import com.example.ui.theme.HubRose
import com.example.ui.theme.NovaCyan
import com.example.ui.theme.NovaEmerald
import com.example.ui.theme.NovaMint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class VoiceOrbPhase {
    READY,
    LISTENING,
    THINKING,
    SPEAKING
}

@Composable
fun VoiceChatOverlay(
    phase: VoiceOrbPhase,
    rmsLevel: Float,
    liveUserTranscript: String,
    liveAssistantText: String,
    voiceError: String?,
    activeVoiceLabel: String,
    isLoadingVoice: Boolean = false,
    onOpenVoicePicker: () -> Unit,
    onToggleMic: () -> Unit,
    onInterruptSpeaking: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val smoothRms by animateFloatAsState(
        targetValue = rmsLevel.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
        label = "voice_rms"
    )
    val inf = rememberInfiniteTransition(label = "voice_orb_inf")
    val pulse by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (phase == VoiceOrbPhase.THINKING) 1100 else 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_pulse"
    )
    val orbit by inf.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (phase == VoiceOrbPhase.THINKING) 2400 else 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "voice_orbit"
    )

    val phaseColor = when (phase) {
        VoiceOrbPhase.LISTENING -> NovaEmerald
        VoiceOrbPhase.THINKING -> Color(0xFF8B5CF6)
        VoiceOrbPhase.SPEAKING -> HubRose
        VoiceOrbPhase.READY -> HubRose
    }
    val statusLabel = when {
        isLoadingVoice -> "Preparing Anaya AI's voice…"
        phase == VoiceOrbPhase.LISTENING -> "Anaya AI is listening…"
        phase == VoiceOrbPhase.THINKING -> "Anaya AI is thinking…"
        phase == VoiceOrbPhase.SPEAKING -> "Anaya AI speaking"
        else -> "Tap mic to ask Anaya AI"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A0920), Color(0xFF130716), Color(0xFF0E0510))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("voice_chat_overlay")
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = phaseColor.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, phaseColor.copy(alpha = 0.38f)),
                onClick = onOpenVoicePicker,
                modifier = Modifier.testTag("voice_overlay_picker_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.GraphicEq,
                        contentDescription = null,
                        tint = phaseColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = activeVoiceLabel.substringBefore(" • ").ifBlank { "Online HD Voice" },
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color(0xFFCBD5E1)
            )
            Text(
                text = "Powered by EKOAHAM Cloud",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = HubRose.copy(alpha = 0.85f)
            )
        }

        // Center animated orb + live subtitles
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(260.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val center = Offset(cx, cy)
                    val baseR = size.minDimension * 0.27f
                    val reactiveBoost = when (phase) {
                        VoiceOrbPhase.LISTENING -> smoothRms * 28.dp.toPx()
                        VoiceOrbPhase.SPEAKING -> (0.28f + smoothRms * 0.72f) * 20.dp.toPx() * (0.6f + 0.4f * pulse)
                        VoiceOrbPhase.THINKING -> pulse * 14.dp.toPx()
                        VoiceOrbPhase.READY -> pulse * 7.dp.toPx()
                    }
                    val outerR = baseR + reactiveBoost + 28.dp.toPx()
                    val midR = baseR + reactiveBoost * 0.65f + 12.dp.toPx()

                    // Soft ambient glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                phaseColor.copy(alpha = 0.38f),
                                phaseColor.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = outerR * 1.45f
                        ),
                        radius = outerR * 1.45f,
                        center = center
                    )

                    // Outer harmonic ring
                    drawCircle(
                        color = phaseColor.copy(alpha = 0.24f + 0.2f * pulse),
                        radius = outerR,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Middle subtle ring
                    drawCircle(
                        color = Color.White.copy(alpha = 0.14f),
                        radius = midR,
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )

                    // Orbiting shimmer dot during thinking/speaking
                    if (phase == VoiceOrbPhase.THINKING || phase == VoiceOrbPhase.SPEAKING) {
                        val ox = cx + cos(orbit) * (midR + 6.dp.toPx())
                        val oy = cy + sin(orbit) * (midR + 6.dp.toPx())
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = 4.dp.toPx(),
                            center = Offset(ox, oy)
                        )
                    }

                    // Core liquid-gradient sphere
                    val coreR = baseR + reactiveBoost * 0.35f
                    drawCircle(
                        brush = Brush.linearGradient(
                            colors = when (phase) {
                                VoiceOrbPhase.SPEAKING -> listOf(HubRose, NovaEmerald, NovaCyan)
                                VoiceOrbPhase.THINKING -> listOf(Color(0xFF8B5CF6), HubRose, NovaCyan)
                                else -> listOf(HubRose, NovaMint, NovaEmerald)
                            },
                            start = Offset(cx - coreR, cy - coreR),
                            end = Offset(cx + coreR, cy + coreR)
                        ),
                        radius = coreR,
                        center = center
                    )

                    // Inner highlight sheen
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                            center = Offset(cx - coreR * 0.28f, cy - coreR * 0.3f),
                            radius = coreR * 0.72f
                        ),
                        radius = coreR * 0.72f,
                        center = Offset(cx - coreR * 0.28f, cy - coreR * 0.3f)
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            val displayText = when {
                !voiceError.isNullOrBlank() -> voiceError
                phase == VoiceOrbPhase.LISTENING && liveUserTranscript.isNotBlank() -> "\"$liveUserTranscript\""
                phase == VoiceOrbPhase.SPEAKING && liveAssistantText.isNotBlank() -> liveAssistantText
                phase == VoiceOrbPhase.THINKING && liveUserTranscript.isNotBlank() -> liveUserTranscript
                liveAssistantText.isNotBlank() -> liveAssistantText
                else -> "Hinglish, Hindi ya English me bolo — ya phone control command do!"
            }

            Text(
                text = displayText,
                style = MaterialTheme.typography.titleMedium.copy(
                    lineHeight = 26.sp,
                    fontWeight = if (phase == VoiceOrbPhase.LISTENING) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (!voiceError.isNullOrBlank()) Color(0xFFFCA5A5) else Color(0xFFE5E7EB),
                textAlign = TextAlign.Center,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Bottom controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 36.dp, vertical = 30.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Primary mic / interrupt button
            val micActive = phase == VoiceOrbPhase.LISTENING
            val speaking = phase == VoiceOrbPhase.SPEAKING
            Surface(
                shape = CircleShape,
                color = when {
                    micActive -> NovaEmerald
                    speaking -> NovaCyan.copy(alpha = 0.22f)
                    else -> Color(0xFF1F242D)
                },
                border = BorderStroke(
                    1.dp,
                    when {
                        micActive -> NovaMint
                        speaking -> NovaCyan.copy(alpha = 0.6f)
                        else -> Color(0xFF323947)
                    }
                ),
                onClick = {
                    if (speaking) onInterruptSpeaking() else onToggleMic()
                },
                modifier = Modifier
                    .size(68.dp)
                    .testTag("voice_overlay_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            speaking -> AppIcons.Stop
                            micActive -> AppIcons.Mic
                            else -> AppIcons.MicOff
                        },
                        contentDescription = if (speaking) "Interrupt Anaya" else if (micActive) "Stop listening" else "Start listening",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Close overlay button
            Surface(
                shape = CircleShape,
                color = Color(0xFFEF4444).copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                onClick = onClose,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("voice_overlay_close_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Exit voice mode",
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}
