package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** For You's clean inbox palette; scoped to inbox, not the app-wide theme. */
object InboxTheme {
    val Background = Color(0xFFFFFFFF)
    val Primary = Color(0xFF111111)
    val Secondary = Color(0xFF737373)
    val Pill = Color(0xFFF2F2F2)
    val Selected = Color(0xFFFFEAF0)
    val Accent = Color(0xFFCB3664)
    val Unread = Color(0xFF0095F6)
    val Alert = Color(0xFFFF3040)
    val Hairline = Color(0xFFEFEFEF)
    val StoryRing = listOf(Color(0xFFEFAD61),Color(0xFFD94D7D),Color(0xFF8C63BC))
    val SeenRing = Color(0xFFDBDBDB)
    val Avatar = 56.dp
    val Gutter = 16.dp
}
