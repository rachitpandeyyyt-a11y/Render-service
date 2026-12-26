package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ui.theme.AppIcons
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.RojBadgeRed
import com.example.ui.theme.RojGold
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
import com.example.ui.theme.RojPurpleLight
import java.io.File

enum class MainTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("tab_home", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    CATEGORIES("tab_categories", "Categories", AppIcons.Category, AppIcons.OutlinedCategory),
    FAVORITES("tab_favorites", "Favorites", Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    PROFILE("tab_profile", "Profile", Icons.Rounded.Person, Icons.Outlined.Person)
}

private val DefaultLightLip = Color(0xFFD5CEF0)
private val DefaultDarkLip = Color(0xFF0E0B1D)
private val DockShape28 = RoundedCornerShape(30.dp)
private val PillShape50 = RoundedCornerShape(50)
private val TabClip18 = RoundedCornerShape(22.dp)

private val PressScaleSpring = spring<Float>(
    dampingRatio = 0.62f,
    stiffness = 620f
)

private val PillSlideSpring = spring<Dp>(
    dampingRatio = 0.74f,
    stiffness = 380f
)

/**
 * Lightweight 3D tactile icon badge using a single cached GPU draw pass (bottom bevel +
 * vertical gloss gradient + specular highlight + rim) and one Icon, minimizing Compose node count.
 */
@Composable
fun IconBadge3D(
    icon: ImageVector,
    fgColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    cornerRadius: Dp = 16.dp,
    iconSize: Dp = 24.dp,
    contentDescription: String? = null,
    useSolidGradient: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val faceColors = remember(fgColor, bgColor, isDark, useSolidGradient) {
        if (useSolidGradient) {
            val top = lerp(fgColor, Color.White, 0.24f)
            val bottom = lerp(fgColor, Color.Black, 0.16f)
            val lip = lerp(fgColor, Color.Black, 0.36f)
            Triple(listOf(top, fgColor, bottom), lip, Color.White)
        } else if (isDark) {
            val top = fgColor.copy(alpha = 0.28f)
            val bottom = fgColor.copy(alpha = 0.14f)
            val lip = lerp(fgColor, Color.Black, 0.55f).copy(alpha = 0.55f)
            Triple(listOf(top, bottom), lip, fgColor)
        } else {
            val top = lerp(bgColor, Color.White, 0.55f)
            val bottom = lerp(bgColor, fgColor, 0.14f)
            val lip = lerp(fgColor, bgColor, 0.62f)
            Triple(listOf(top, bottom), lip, fgColor)
        }
    }
    val innerRim = when {
        useSolidGradient -> Color.White.copy(alpha = 0.28f)
        isDark -> Color.White.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.85f)
    }
    val glossAlpha = if (useSolidGradient) 0.18f else if (isDark) 0.08f else 0.45f

    Box(
        modifier = modifier
            .size(size)
            .drawWithCache {
                val r = cornerRadius.toPx()
                val cr = CornerRadius(r, r)
                val lipPx = 3.dp.toPx()
                val strokePx = 1.dp.toPx()
                val faceHeight = (this.size.height - lipPx).coerceAtLeast(0f)
                val faceSize = Size(this.size.width, faceHeight)
                val faceBrush = Brush.verticalGradient(
                    colors = faceColors.first,
                    startY = 0f,
                    endY = faceHeight
                )
                val glossRadius = (minOf(this.size.width, faceHeight)) * 0.42f
                val glossCenter = Offset(this.size.width * 0.28f, faceHeight * 0.22f)
                onDrawBehind {
                    drawRoundRect(color = faceColors.second, cornerRadius = cr)
                    drawRoundRect(brush = faceBrush, size = faceSize, cornerRadius = cr)
                    drawCircle(
                        color = Color.White.copy(alpha = glossAlpha),
                        radius = glossRadius,
                        center = glossCenter
                    )
                    drawRoundRect(
                        color = innerRim,
                        size = faceSize,
                        cornerRadius = cr,
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .padding(bottom = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = faceColors.third,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun RojCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = null,
    bevelDp: Dp = 2.5.dp,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val lipColor = if (isDark) DefaultDarkLip else DefaultLightLip
    val outlineColor = MaterialTheme.colorScheme.outlineVariant
    val hasBorder = border != null
    val strokeColor = if (border?.brush is androidx.compose.ui.graphics.SolidColor) {
        (border.brush as androidx.compose.ui.graphics.SolidColor).value
    } else {
        outlineColor
    }
    val strokeWidthDp = border?.width ?: 1.dp

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = PressScaleSpring,
        label = "card_press_scale"
    )
    val animatedBevel by animateDpAsState(
        targetValue = if (onClick != null && isPressed) (bevelDp * 0.45f) else bevelDp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 600f),
        label = "card_bevel"
    )
    val topHighlight = if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.7f)

    Box(
        modifier = modifier
            .graphicsLayer {
                if (onClick != null) {
                    scaleX = scale
                    scaleY = scale
                }
            }
            .drawWithCache {
                val r = cornerRadius.toPx()
                val cr = CornerRadius(r, r)
                val lipPx = animatedBevel.toPx()
                val faceHeight = (this.size.height - lipPx).coerceAtLeast(0f)
                val faceSize = Size(this.size.width, faceHeight)
                val strokePx = strokeWidthDp.toPx()
                val halfStroke = strokePx * 0.5f
                val insetSize = Size(
                    (this.size.width - strokePx).coerceAtLeast(0f),
                    (faceHeight - strokePx).coerceAtLeast(0f)
                )
                val strokeStyle = Stroke(width = strokePx)
                val strokeOffset = Offset(halfStroke, halfStroke)
                val strokeColorFinal = if (hasBorder) strokeColor else outlineColor
                val topRimBrush = Brush.verticalGradient(
                    colors = listOf(topHighlight, Color.Transparent),
                    startY = 0f,
                    endY = (faceHeight * 0.16f).coerceAtLeast(1f)
                )
                onDrawBehind {
                    drawRoundRect(color = lipColor, cornerRadius = cr)
                    drawRoundRect(color = containerColor, size = faceSize, cornerRadius = cr)
                    drawRoundRect(brush = topRimBrush, size = faceSize, cornerRadius = cr)
                    drawRoundRect(
                        color = strokeColorFinal,
                        topLeft = strokeOffset,
                        size = insetSize,
                        cornerRadius = cr,
                        style = strokeStyle
                    )
                }
            }
            .padding(bottom = animatedBevel)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            onClick = onClick
                        )
                } else {
                    Modifier
                }
            ),
        propagateMinConstraints = true
    ) {
        content()
    }
}

/**
 * Perfectly circular 3D tactile icon button inside a full 48.dp x 48.dp touch target
 * (never squished into an oval) with spring press-down feedback and specular rim.
 */
@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurface,
    activeGlowColor: Color? = null,
    showBadgeDot: Boolean = false,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = PressScaleSpring,
        label = "circle_btn_scale"
    )
    val pressOffsetY by animateDpAsState(
        targetValue = if (isPressed) 1.5.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "circle_btn_offset"
    )

    val lipColor = when {
        activeGlowColor != null -> lerp(activeGlowColor, if (isDark) Color.Black else DefaultLightLip, 0.55f)
        isDark -> DefaultDarkLip
        else -> DefaultLightLip
    }
    val faceColor = when {
        activeGlowColor != null -> if (isDark) activeGlowColor.copy(alpha = 0.22f) else lerp(Color.White, activeGlowColor, 0.12f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        activeGlowColor != null -> activeGlowColor.copy(alpha = if (isDark) 0.55f else 0.45f)
        isDark -> Color.White.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val shadowAmbient = (activeGlowColor ?: RojPurple).copy(alpha = if (isDark) 0.35f else 0.18f)
    val shadowSpot = (activeGlowColor ?: RojPurple).copy(alpha = if (isDark) 0.45f else 0.22f)

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        // Stationary base bevel circle (44.dp true circle)
        Box(
            modifier = Modifier
                .size(44.dp)
                .offset(y = 1.5.dp)
                .shadow(
                    elevation = if (isPressed) 1.dp else 4.dp,
                    shape = CircleShape,
                    ambientColor = shadowAmbient,
                    spotColor = shadowSpot
                )
                .background(lipColor, CircleShape)
        )
        // Tactile circular face (44.dp true circle, shifts down on press)
        Surface(
            modifier = Modifier
                .size(44.dp)
                .offset(y = (-1).dp + pressOffsetY),
            shape = CircleShape,
            color = faceColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.08f else 0.65f),
                                Color.Transparent
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-9).dp, y = 9.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(1.5.dp)
                            .clip(CircleShape)
                            .background(RojBadgeRed)
                    )
                }
            }
        }
    }
}

@Composable
fun ToolSuiteTopBar(
    title: String,
    subtitle: String,
    accentColor: Color,
    isFavorite: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircleIconButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
            testTag = "tool_back_button"
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        CircleIconButton(
            icon = if (isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
            contentDescription = if (isFavorite) "Remove favorite" else "Add to favorites",
            iconTint = if (isFavorite) RojGold else MaterialTheme.colorScheme.onSurfaceVariant,
            activeGlowColor = if (isFavorite) RojGold else null,
            onClick = onToggleFavorite,
            testTag = "tool_favorite_button"
        )
    }
}

/**
 * Premium tactile 3D gradient pill button with real press-down physics, top specular sheen,
 * crisp inner rim, soft brand shadow glow, and theme-aware dark/light disabled states.
 */
@Composable
fun GradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    accentStart: Color = RojPurpleLight,
    accentEnd: Color = RojIndigo,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.975f else 1f,
        animationSpec = PressScaleSpring,
        label = "grad_btn_scale"
    )
    val lipHeight by animateDpAsState(
        targetValue = if (enabled && isPressed) 1.dp else 3.5.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "grad_btn_lip"
    )

    val faceBrush = remember(enabled, isDark, accentStart, accentEnd) {
        if (enabled) {
            Brush.linearGradient(
                colors = listOf(accentStart, lerp(accentStart, accentEnd, 0.55f), accentEnd)
            )
        } else if (isDark) {
            Brush.horizontalGradient(listOf(Color(0xFF332F4D), Color(0xFF28243E)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFFD9D5EA), Color(0xFFCAC4E2)))
        }
    }
    val lipColor = when {
        enabled -> lerp(accentEnd, Color.Black, 0.36f)
        isDark -> Color(0xFF19162B)
        else -> Color(0xFFB3ACC9)
    }
    val contentTint = when {
        enabled -> Color.White
        isDark -> Color.White.copy(alpha = 0.45f)
        else -> Color(0xFF6B6682)
    }
    val rimColor = if (enabled) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = if (isDark) 0.05f else 0.35f)
    val glowColor = accentEnd.copy(alpha = if (enabled) (if (isDark) 0.45f else 0.28f) else 0f)

    Box(
        modifier = modifier
            .height(51.5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Base shadow + 3D bevel lip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .then(
                    if (enabled) {
                        Modifier.shadow(
                            elevation = if (isPressed) 2.dp else 8.dp,
                            shape = PillShape50,
                            ambientColor = glowColor,
                            spotColor = glowColor
                        )
                    } else {
                        Modifier
                    }
                )
                .background(lipColor, PillShape50)
        )
        // Tactile glossy pill face
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .height(48.dp)
                .clip(PillShape50)
                .background(faceBrush)
                .drawWithCache {
                    val glossBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (enabled) 0.26f else 0.08f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = size.height * 0.56f
                    )
                    val strokePx = 1.dp.toPx()
                    val cr = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                    onDrawBehind {
                        drawRoundRect(brush = glossBrush, cornerRadius = cr)
                        drawRoundRect(
                            color = rimColor,
                            topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            cornerRadius = cr,
                            style = Stroke(width = strokePx)
                        )
                    }
                }
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = ripple(color = Color.White.copy(alpha = 0.28f)),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.15.sp
                    ),
                    color = contentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Matching tactile 3D outlined secondary pill button with smart responsive padding,
 * optional accent/destructive tinting, and crisp press-down animation.
 */
@Composable
fun RojOutlinedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    cornerRadius: Dp = 50.dp,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.975f else 1f,
        animationSpec = PressScaleSpring,
        label = "outlined_btn_scale"
    )
    val lipHeight by animateDpAsState(
        targetValue = if (enabled && isPressed) 0.5.dp else 2.5.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "outlined_btn_lip"
    )
    val lipColor = when {
        enabled -> if (isDark) lerp(accentColor, Color.Black, 0.72f) else lerp(DefaultLightLip, accentColor, 0.12f)
        isDark -> Color(0xFF171329)
        else -> Color(0xFFDDD8EC)
    }
    val faceColor = when {
        enabled -> if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color.White
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = when {
        enabled -> accentColor.copy(alpha = if (isDark) 0.42f else 0.34f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val contentTint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.48f)

    Box(
        modifier = modifier
            .height(50.5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(lipColor, shape)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = lipHeight)
                .height(48.dp)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
            shape = shape,
            color = faceColor,
            border = BorderStroke(1.dp, borderColor),
            enabled = enabled,
            interactionSource = interactionSource,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.05f else 0.8f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = contentTint,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.5.sp
                    ),
                    color = contentTint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact 48.dp x 48.dp tactile square/pill icon action button so Clear / Delete / Stop
 * controls never inflate horizontally and squeeze neighboring buttons in a Row.
 */
@Composable
fun RojIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    cornerRadius: Dp = 50.dp,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.92f else 1f,
        animationSpec = PressScaleSpring,
        label = "icon_act_scale"
    )
    val lipHeight by animateDpAsState(
        targetValue = if (enabled && isPressed) 0.5.dp else 2.5.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 620f),
        label = "icon_act_lip"
    )
    val lipColor = if (isDark) DefaultDarkLip else lerp(DefaultLightLip, accentColor, 0.14f)
    val faceColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color.White
    val borderColor = accentColor.copy(alpha = if (isDark) 0.42f else 0.32f)
    val tint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

    Box(
        modifier = modifier
            .size(width = 48.dp, height = 50.5.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(lipColor, shape)
        )
        Surface(
            modifier = Modifier
                .padding(bottom = lipHeight)
                .size(48.dp)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
            shape = shape,
            color = faceColor,
            border = BorderStroke(1.dp, borderColor),
            enabled = enabled,
            interactionSource = interactionSource,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Full-width docked Material 3 bottom navigation bar with subtle top divider,
 * edge-to-edge navigation bar inset fill, sliding active capsule, spring icon bounce, and haptics.
 */
@Composable
fun RojKitBottomBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val tabs = MainTab.entries
    val selectedIndex = tabs.indexOf(currentTab).coerceAtLeast(0)

    val barFill = if (isDark) Color(0xFF17132B) else Color(0xFFFCFBFF)
    val topDividerColor = if (isDark) Color(0xFF332C58) else Color(0xFFE3DDF5)
    val activeCapsuleBrush = remember(isDark) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(RojPurple.copy(alpha = 0.42f), RojIndigo.copy(alpha = 0.28f))
            } else {
                listOf(Color(0xFFECE8FF), Color(0xFFE0D9FF))
            }
        )
    }
    val activeCapsuleStroke = if (isDark) RojPurpleLight.copy(alpha = 0.32f) else RojPurple.copy(alpha = 0.16f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = barFill,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(topDividerColor)
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(64.dp)
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                val slotWidth = maxWidth / tabs.size
                val capsuleInset = 4.dp
                val capsuleWidth = (slotWidth - capsuleInset * 2).coerceAtLeast(48.dp)
                val targetX = slotWidth * selectedIndex + capsuleInset
                val animatedX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = PillSlideSpring,
                    label = "nav_pill_slide"
                )

                // Sliding active capsule behind the active tab
                Box(
                    modifier = Modifier
                        .offset(x = animatedX)
                        .width(capsuleWidth)
                        .fillMaxHeight()
                        .clip(TabClip18)
                        .background(activeCapsuleBrush)
                        .drawWithCache {
                            val cr = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                            val strokePx = 1.dp.toPx()
                            val glossBrush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.12f else 0.65f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = size.height * 0.55f
                            )
                            onDrawBehind {
                                drawRoundRect(brush = glossBrush, cornerRadius = cr)
                                drawRoundRect(
                                    color = activeCapsuleStroke,
                                    topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                                    size = Size(size.width - strokePx, size.height - strokePx),
                                    cornerRadius = cr,
                                    style = Stroke(width = strokePx)
                                )
                            }
                        }
                ) {
                    // Subtle glowing top micro-accent bar
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 3.dp)
                            .width(18.dp)
                            .height(2.5.dp)
                            .clip(PillShape50)
                            .background(
                                Brush.horizontalGradient(
                                    if (isDark) listOf(RojPurpleLight, RojPurple)
                                    else listOf(RojPurple, RojIndigo)
                                )
                            )
                    )
                }

                // Tab touch items row
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val selected = tab == currentTab
                        val interactionSource = remember { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()

                        val tint by animateColorAsState(
                            targetValue = when {
                                selected && isDark -> Color(0xFFEDE9FF)
                                selected -> RojIndigo
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(durationMillis = 180),
                            label = "nav_tab_tint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = when {
                                isPressed -> 0.88f
                                selected -> 1.1f
                                else -> 1f
                            },
                            animationSpec = spring(dampingRatio = 0.58f, stiffness = 520f),
                            label = "nav_icon_scale"
                        )
                        val iconOffsetY by animateDpAsState(
                            targetValue = if (selected) 1.dp else 0.dp,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f),
                            label = "nav_icon_y"
                        )
                        val onTabClick = remember(tab, onSelectTab) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTab(tab)
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(TabClip18)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = ripple(
                                        bounded = true,
                                        color = RojPurple.copy(alpha = 0.14f)
                                    ),
                                    onClick = onTabClick
                                )
                                .padding(horizontal = 4.dp)
                                .testTag("bottom_nav_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier
                                    .offset(y = iconOffsetY)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                                    .size(22.dp)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = if (selected) 0.1.sp else 0.sp
                                ),
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

object FileShareHelper {
    fun getExportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open share menu on this device.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareText(context: Context, text: String, title: String = "Share via") {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, title))
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open share menu on this device.", Toast.LENGTH_SHORT).show()
        }
    }
}
