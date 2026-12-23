package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Soft Love exact brand palette
val SoftLoveBackground = Color(0xFFFFF1F5)
val SoftLoveCard = Color(0xFFFFFFFF)
val SoftLovePrimaryPink = Color(0xFFF47FA6)
val SoftLoveDeepPink = Color(0xFFE95D91)
val SoftLoveLightPink = Color(0xFFFFD6E4)
val SoftLoveDarkText = Color(0xFF462638)
val SoftLoveSecondaryText = Color(0xFF927E89)
val SoftLoveBorder = Color(0xFFF6DCE6)
val SoftLoveSurfaceVariant = Color(0xFFFFE6EE)
val SoftLoveOnlineGreen = Color(0xFF34C759)
val SoftLoveDangerRed = Color(0xFFD93F5C)

// Chat theme palettes
val ChatPurpleBg = Color(0xFFF5EEFF)
val ChatPurpleBubble = Color(0xFF9A66E8)
val ChatBlueBg = Color(0xFFEEF6FF)
val ChatBlueBubble = Color(0xFF4D96F2)
val ChatDarkBg = Color(0xFF1D1520)
val ChatDarkBubble = Color(0xFFC85B85)
val ChatDarkIncoming = Color(0xFF2E2232)
val ChatClassicBg = Color(0xFFF6F6F6)
val ChatClassicBubble = Color(0xFF5A6778)

val SoftLoveGradient = Brush.linearGradient(
    colors = listOf(SoftLovePrimaryPink, SoftLoveDeepPink)
)

val SoftLoveBgGradient = Brush.verticalGradient(
    colors = listOf(Color(0xFFFFF5F8), SoftLoveBackground, Color(0xFFFFE5EE))
)

val SoftLoveStoryRing = Brush.sweepGradient(
    colors = listOf(SoftLoveDeepPink, SoftLovePrimaryPink, Color(0xFFFFAFC8), SoftLoveDeepPink)
)
