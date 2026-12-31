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
    primary = HubRoseDeep,
    onPrimary = Color.White,
    primaryContainer = BuildxBlueSoft,
    onPrimaryContainer = Color(0xFF831843),
    secondary = HubViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E8FF),
    onSecondaryContainer = LightTextPrimary,
    tertiary = HubBlush,
    onTertiary = Color.White,
    background = BuildxSlateBg,
    onBackground = LightTextPrimary,
    surface = LightCard,
    onSurface = LightTextPrimary,
    surfaceVariant = BuildxSlateSurface,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFFCE7F3),
    error = ErrorCoral,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = HubRose,
    onPrimary = Color(0xFF2B071C),
    primaryContainer = Color(0xFF4A1335),
    onPrimaryContainer = Color(0xFFFCE7F3),
    secondary = HubLavender,
    onSecondary = Color(0xFF240B3B),
    secondaryContainer = DarkCardElevated,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = HubBlush,
    onTertiary = Color(0xFF2B0912),
    background = DarkBg,
    onBackground = DarkTextPrimary,
    surface = DarkCard,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = Color(0xFF331838),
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
