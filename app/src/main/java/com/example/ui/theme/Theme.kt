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

@Composable
fun softTint(fg: Color, lightBg: Color, darkAlpha: Float = 0.16f): Color {
    return if (LocalIsDarkTheme.current) fg.copy(alpha = darkAlpha) else lightBg
}

private val LightColorScheme = lightColorScheme(
    primary = BuildxBlue,
    onPrimary = Color.White,
    primaryContainer = BuildxBlueSoft,
    onPrimaryContainer = BuildxIndigo,
    secondary = BuildxCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = LightTextPrimary,
    tertiary = BuildxEmerald,
    onTertiary = Color.White,
    background = BuildxSlateBg,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = BuildxSlateSurface,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE5ECF6),
    error = ErrorCoral,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = BuildxBlueLight,
    onPrimary = Color(0xFF0A1224),
    primaryContainer = Color(0xFF172554),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = BuildxCyan,
    onSecondary = Color(0xFF06202A),
    secondaryContainer = DarkCardElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = BuildxEmerald,
    onTertiary = Color(0xFF052E16),
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E293B),
    error = ErrorCoral,
    onError = Color.White
)

val BuildxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BuildxTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = BuildxShapes,
            content = content
        )
    }
}
