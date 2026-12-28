package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** For You's clean inbox palette; preserving the default inbox while following the selected app palette. */
object InboxTheme {
    val Background get() = AppAppearance.backgroundFor(Color(0xFFFFFFFF))
    val Primary get() = AppAppearance.inkFor(Color(0xFF111111))
    val Secondary get() = AppAppearance.mutedFor(Color(0xFF737373))
    val Pill get() = AppAppearance.tintFor(Color(0xFFF2F2F2))
    val Selected get() = AppAppearance.tintFor(Color(0xFFFFEAF0))
    val Accent get() = AppAppearance.accentFor(Color(0xFFCB3664))
    val Unread = Color(0xFF0095F6)
    val Alert = Color(0xFFFF3040)
    val Hairline get() = AppAppearance.borderFor(Color(0xFFEFEFEF))
    val StoryRing get() = if (AppAppearance.selected == AppearanceTheme.SOFT_LOVE) listOf(Color(0xFFEFAD61),Color(0xFFD94D7D),Color(0xFF8C63BC)) else listOf(AppearancePrimaryPink, AppearanceDeepPink, AppearanceLightPink)
    val SeenRing get() = AppAppearance.borderFor(Color(0xFFDBDBDB))
    val Avatar = 56.dp
    val Gutter = 16.dp
}
