package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BabyAiDarkColorScheme = darkColorScheme(
    primary = AuroraViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2D1E66),
    onPrimaryContainer = Color(0xFFE7DDFF),
    secondary = SapphireBlue,
    onSecondary = Color(0xFF032336),
    secondaryContainer = Color(0xFF103452),
    onSecondaryContainer = Color(0xFFCFEFFF),
    tertiary = OfflineTeal,
    onTertiary = Color(0xFF042622),
    tertiaryContainer = Color(0xFF0E3B36),
    onTertiaryContainer = Color(0xFFBDFBF1),
    background = MidnightCanvas,
    onBackground = MidnightText,
    surface = MidnightSurface,
    onSurface = MidnightText,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = MidnightTextMuted,
    surfaceContainerLowest = Color(0xFF080A19),
    surfaceContainerLow = MidnightSurface,
    surfaceContainer = MidnightCard,
    surfaceContainerHigh = MidnightCardHigh,
    surfaceContainerHighest = Color(0xFF2B346E),
    outline = MidnightOutline,
    outlineVariant = Color(0xFF222A57),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3E0013)
)

private val BabyAiLightColorScheme = lightColorScheme(
    primary = AuroraVioletDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEBE4FF),
    onPrimaryContainer = Color(0xFF2B0F6E),
    secondary = SapphireBlueDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF3FF),
    onSecondaryContainer = Color(0xFF00324D),
    tertiary = OfflineTealDeep,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF003730),
    background = MistCanvas,
    onBackground = MistText,
    surface = MistSurface,
    onSurface = MistText,
    surfaceVariant = MistCard,
    onSurfaceVariant = MistTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFF),
    surfaceContainer = MistCard,
    surfaceContainerHigh = MistCardHigh,
    surfaceContainerHighest = Color(0xFFD5DCFA),
    outline = MistOutline,
    outlineVariant = Color(0xFFDFE5FA),
    error = Color(0xFFBE123C),
    onError = Color.White
)

val BabyAiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BabyAiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BabyAiDarkColorScheme else BabyAiLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BabyAiTypography,
        shapes = BabyAiShapes,
        content = content
    )
}
