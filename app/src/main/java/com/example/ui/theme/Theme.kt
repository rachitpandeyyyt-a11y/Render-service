package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val LocalIsDarkTheme = staticCompositionLocalOf { false }

/**
 * Returns [lightBg] in light theme, or a balanced translucent dark surface tint of [fg] in dark theme.
 */
@Composable
fun softTint(fg: Color, lightBg: Color, darkAlpha: Float = 0.16f): Color {
    return if (LocalIsDarkTheme.current) fg.copy(alpha = darkAlpha) else lightBg
}

private val LightColorScheme = lightColorScheme(
    primary = RojPurple,
    onPrimary = Color.White,
    primaryContainer = RojPurpleSoft,
    onPrimaryContainer = RojIndigo,
    secondary = RojIndigo,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5E0FF),
    onSecondaryContainer = LightTextPrimary,
    tertiary = CatPinkFg,
    onTertiary = Color.White,
    background = RojLavenderBg,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = RojLavenderSurface,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFEDEAF9),
    error = ErrorCoral,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = RojPurpleLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF332B66),
    onPrimaryContainer = Color(0xFFE6E1FF),
    secondary = RojPurple,
    onSecondary = Color.White,
    secondaryContainer = DarkCardElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = CatPinkFg,
    onTertiary = Color.White,
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2B254A),
    error = ErrorCoral,
    onError = Color.White
)

val RojKitShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RojKitTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = RojKitShapes,
            content = content
        )
    }
}
