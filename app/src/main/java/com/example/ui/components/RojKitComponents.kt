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
    cornerRadius: Dp = 14.dp,
    iconSize: Dp = 22.dp,
    contentDescription: String? = null,
    useSolidGradient: Boolean = false
) {
    val isDark = LocalIsDarkTheme.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val bgBrush = remember(fgColor, bgColor, isDark, useSolidGradient) {
        if (useSolidGradient) {
            Brush.linearGradient(
                colors = listOf(lerp(fgColor, Color.White, 0.22f), fgColor, lerp(fgColor, Color.Black, 0.14f))
            )
        } else if (isDark) {
            Brush.verticalGradient(
                colors = listOf(fgColor.copy(alpha = 0.28f), fgColor.copy(alpha = 0.16f))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(lerp(bgColor, Color.White, 0.52f), bgColor, lerp(bgColor, fgColor, 0.10f))
            )
        }
    }
    val tint = if (useSolidGradient) Color.White else fgColor
    val bevelColor = remember(fgColor, bgColor, isDark, useSolidGradient) {
        when {
            useSolidGradient -> lerp(fgColor, Color.Black, 0.26f)
            isDark -> Color.Black.copy(alpha = 0.36f)
            else -> lerp(bgColor, fgColor, 0.22f)
        }
    }
    val ringColor = when {
        useSolidGradient -> Color.White.copy(alpha = 0.28f)
        isDark -> fgColor.copy(alpha = 0.30f)
        else -> Color.White.copy(alpha = 0.78f)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgBrush)
            .drawWithCache {
                val r = cornerRadius.toPx()
                val cr = CornerRadius(r, r)
                val strokePx = 1.dp.toPx()
                val lipPx = 2.5.dp.toPx()
                val glossBrush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = if (isDark) 0.14f else 0.45f), Color.Transparent),
                    startY = 0f,
                    endY = this.size.height * 0.48f
                )
                onDrawBehind {
                    // Bottom bevel lip for tactile 3D feel
                    drawRoundRect(
                        color = bevelColor,
                        topLeft = Offset(0f, this.size.height - lipPx - r * 0.25f),
                        size = Size(this.size.width, lipPx + r * 0.25f),
                        cornerRadius = cr
                    )
                    // Subtle top specular sheen
                    drawRoundRect(
                        brush = glossBrush,
                        topLeft = Offset(0f, 0f),
                        size = Size(this.size.width, this.size.height * 0.48f),
                        cornerRadius = cr
                    )
                    drawRoundRect(
                        color = ringColor,
                        topLeft = Offset(strokePx * 0.5f, strokePx * 0.5f),
                        size = Size(this.size.width - strokePx, this.size.height - strokePx),
                        cornerRadius = cr,
                        style = Stroke(width = strokePx)
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun RojCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    border: BorderStroke? = null,
    bevelDp: Dp = 3.dp,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val resolvedBorder = border ?: BorderStroke(
        1.dp,
        if (isDark) MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)
        else MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)
    )
    val lipColor = if (isDark) DefaultDarkLip else DefaultLightLip
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.975f else 1f,
        animationSpec = PressScaleSpring,
        label = "card_press_scale"
    )
    val lipModifier = if (bevelDp > 0.dp) {
        Modifier
            .shadow(
                elevation = if (isDark) 4.dp else 6.dp,
                shape = shape,
                ambientColor = lipColor.copy(alpha = if (isDark) 0.45f else 0.35f),
                spotColor = if (isDark) Color.Black.copy(alpha = 0.6f) else RojPurple.copy(alpha = 0.14f)
            )
            .background(lipColor, shape)
            .padding(bottom = if (onClick != null && isPressed) 1.dp else bevelDp)
    } else {
        Modifier
    }

    if (onClick != null) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(lipModifier)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shape,
                color = containerColor,
                border = resolvedBorder,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                interactionSource = interactionSource,
                onClick = onClick,
                content = content
            )
        }
    } else {
        Box(modifier = modifier.then(lipModifier)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shape,
                color = containerColor,
                border = resolvedBorder,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                content = content
            )
        }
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
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = PressScaleSpring,
        label = "circle_btn_scale"
    )
    val faceColor = when {
        activeGlowColor != null -> activeGlowColor.copy(alpha = if (isDark) 0.18f else 0.12f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        activeGlowColor != null -> activeGlowColor.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = CircleShape,
            color = faceColor,
            border = BorderStroke(1.dp, borderColor),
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
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-9).dp, y = 9.dp)
                            .size(8.dp)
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
    accentStart: Color = RojPurple,
    accentEnd: Color = RojIndigo,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.98f else 1f,
        animationSpec = PressScaleSpring,
        label = "grad_btn_scale"
    )
    val bgBrush = remember(enabled, isDark, accentStart, accentEnd) {
        if (enabled) {
            Brush.horizontalGradient(listOf(accentStart, accentEnd))
        } else if (isDark) {
            Brush.horizontalGradient(listOf(Color(0xFF232838), Color(0xFF232838)))
        } else {
            Brush.horizontalGradient(listOf(Color(0xFFE2E6EE), Color(0xFFE2E6EE)))
        }
    }
    val contentTint = when {
        enabled -> Color.White
        isDark -> Color.White.copy(alpha = 0.4f)
        else -> Color(0xFF64748B)
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.24f)),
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
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp
                ),
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
    cornerRadius: Dp = 14.dp,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.98f else 1f,
        animationSpec = PressScaleSpring,
        label = "outlined_btn_scale"
    )
    val faceColor = when {
        enabled -> if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color.White
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val borderColor = when {
        enabled -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val contentTint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)

    Surface(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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
    cornerRadius: Dp = 14.dp,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) 0.93f else 1f,
        animationSpec = PressScaleSpring,
        label = "icon_act_scale"
    )
    val faceColor = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color.White
    val borderColor = MaterialTheme.colorScheme.outline
    val tint = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

    Surface(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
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

    val barFill = if (isDark) Color(0xFF141126) else Color.White
    val topDividerColor = if (isDark) Color(0xFF28224A) else Color(0xFFE6E0FA)
    val pillFill = if (isDark) RojPurpleLight.copy(alpha = 0.20f) else RojPurple.copy(alpha = 0.13f)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = barFill,
        tonalElevation = 0.dp,
        shadowElevation = if (isDark) 0.dp else 8.dp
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
                    .height(66.dp)
                    .padding(horizontal = 8.dp)
            ) {
                val slotWidth = maxWidth / tabs.size
                val indicatorWidth = 56.dp.coerceAtMost(slotWidth - 8.dp)
                val targetX = slotWidth * selectedIndex + (slotWidth - indicatorWidth) / 2
                val animatedX by animateDpAsState(
                    targetValue = targetX,
                    animationSpec = PillSlideSpring,
                    label = "nav_pill_slide"
                )

                // Clean Material 3 pill indicator behind the active icon only
                Box(
                    modifier = Modifier
                        .offset(x = animatedX, y = 10.dp)
                        .width(indicatorWidth)
                        .height(30.dp)
                        .clip(PillShape50)
                        .background(pillFill)
                )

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
                                selected && isDark -> RojPurpleLight
                                selected -> RojPurple
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(durationMillis = 160),
                            label = "nav_tab_tint"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isPressed) 0.9f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 560f),
                            label = "nav_icon_scale"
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
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = onTabClick
                                )
                                .testTag("bottom_nav_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.height(30.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = iconScale
                                            scaleY = iconScale
                                        }
                                        .size(21.dp)
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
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
