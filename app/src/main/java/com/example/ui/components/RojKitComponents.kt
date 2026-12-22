package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.RojIndigo
import com.example.ui.theme.RojPurple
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

private val DefaultLightLip = Color(0xFFDAD3F2)
private val DefaultDarkLip = Color(0xFF141028)
private val DockShape28 = RoundedCornerShape(28.dp)
private val PillShape50 = RoundedCornerShape(50)
private val TabClip18 = RoundedCornerShape(18.dp)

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

    Box(
        modifier = modifier
            .drawWithCache {
                val r = cornerRadius.toPx()
                val cr = CornerRadius(r, r)
                val lipPx = bevelDp.toPx()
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
                onDrawBehind {
                    drawRoundRect(color = lipColor, cornerRadius = cr)
                    drawRoundRect(color = containerColor, size = faceSize, cornerRadius = cr)
                    drawRoundRect(
                        color = strokeColorFinal,
                        topLeft = strokeOffset,
                        size = insetSize,
                        cornerRadius = cr,
                        style = strokeStyle
                    )
                }
            }
            .padding(bottom = bevelDp)
            .then(
                if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
            ),
        propagateMinConstraints = true
    ) {
        content()
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadgeDot: Boolean = false,
    testTag: String = ""
) {
    val isDark = LocalIsDarkTheme.current
    val lipColor = if (isDark) DefaultDarkLip else DefaultLightLip
    Box(
        modifier = modifier
            .size(48.dp)
            .background(lipColor, CircleShape)
            .padding(bottom = 2.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        propagateMinConstraints = true
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            onClick = onClick
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(21.dp)
                )
                if (showBadgeDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = (-10).dp, y = 10.dp)
                            .size(8.dp)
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
    val isDark = LocalIsDarkTheme.current
    val lipColor = if (isDark) DefaultDarkLip else DefaultLightLip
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
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(lipColor, CircleShape)
                .padding(bottom = 2.dp)
                .testTag("tool_favorite_button"),
            propagateMinConstraints = true
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = onToggleFavorite
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Star else AppIcons.StarOutline,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add to favorites",
                        tint = if (isFavorite) Color(0xFFF5B041) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GradientPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    testTag: String = ""
) {
    val brush = remember(enabled) {
        Brush.horizontalGradient(
            if (enabled) listOf(RojPurple, RojIndigo)
            else listOf(Color(0xFFBDB8D8), Color(0xFFA39DC4))
        )
    }
    val lipColor = if (enabled) Color(0xFF332699) else Color(0xFF938DB4)
    Box(
        modifier = modifier
            .background(lipColor, PillShape50)
            .padding(bottom = 3.dp),
        propagateMinConstraints = true
    ) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = PillShape50,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                contentColor = Color.White,
                disabledContentColor = Color.White.copy(alpha = 0.7f)
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .height(48.dp)
                .background(brush, shape = PillShape50)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RojKitBottomBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val lipColor = if (isDark) DefaultDarkLip else DefaultLightLip
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(lipColor, DockShape28)
                .padding(bottom = 3.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = DockShape28,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = tab == currentTab
                        val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        val pillBg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(TabClip18)
                                .clickable { onSelectTab(tab) }
                                .padding(vertical = 4.dp)
                                .testTag("bottom_nav_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(PillShape50)
                                    .background(pillBg)
                                    .padding(horizontal = 18.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = tint,
                                maxLines = 1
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
