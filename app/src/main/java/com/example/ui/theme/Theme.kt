package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun appearanceColorScheme() = lightColorScheme(
    primary = AppearancePrimaryPink,
    onPrimary = Color.White,
    primaryContainer = AppearanceLightPink,
    onPrimaryContainer = AppearanceDarkText,
    secondary = AppearanceDeepPink,
    onSecondary = Color.White,
    secondaryContainer = AppearanceSurfaceVariant,
    onSecondaryContainer = AppearanceDarkText,
    tertiary = AppAppearance.accentFor(Color(0xFFD96D9A)),
    onTertiary = Color.White,
    background = AppearanceBackground,
    onBackground = AppearanceDarkText,
    surface = AppearanceCard,
    onSurface = AppearanceDarkText,
    surfaceVariant = AppearanceSurfaceVariant,
    onSurfaceVariant = AppearanceSecondaryText,
    outline = AppearanceBorder,
    outlineVariant = AppearanceBorder,
    error = SoftLoveDangerRed,
    onError = Color.White
)

val SoftLoveShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ForYouTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = appearanceColorScheme(),
        typography = AppTypography,
        shapes = SoftLoveShapes,
        content = content
    )
}
