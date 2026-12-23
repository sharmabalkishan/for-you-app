package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SoftLoveColorScheme = lightColorScheme(
    primary = SoftLovePrimaryPink,
    onPrimary = Color.White,
    primaryContainer = SoftLoveLightPink,
    onPrimaryContainer = SoftLoveDarkText,
    secondary = SoftLoveDeepPink,
    onSecondary = Color.White,
    secondaryContainer = SoftLoveSurfaceVariant,
    onSecondaryContainer = SoftLoveDarkText,
    tertiary = Color(0xFFD96D9A),
    onTertiary = Color.White,
    background = SoftLoveBackground,
    onBackground = SoftLoveDarkText,
    surface = SoftLoveCard,
    onSurface = SoftLoveDarkText,
    surfaceVariant = SoftLoveSurfaceVariant,
    onSurfaceVariant = SoftLoveSecondaryText,
    outline = SoftLoveBorder,
    outlineVariant = SoftLoveBorder,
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
        colorScheme = SoftLoveColorScheme,
        typography = AppTypography,
        shapes = SoftLoveShapes,
        content = content
    )
}
