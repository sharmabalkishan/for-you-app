package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class AppearanceThemeTest {
    @Test fun stableIdsRoundTripAndUnknownPreferencesFallBackToOriginal() {
        assertEquals(6, AppearanceTheme.entries.size)
        assertEquals(6, AppearanceTheme.entries.map { it.id }.distinct().size)
        AppearanceTheme.entries.forEach { assertEquals(it, AppearanceTheme.fromId(it.id)) }
        assertEquals(AppearanceTheme.SOFT_LOVE, AppearanceTheme.fromId(null))
        assertEquals(AppearanceTheme.SOFT_LOVE, AppearanceTheme.fromId("removed_theme"))
        assertEquals(SoftLoveBackground, AppearanceTheme.SOFT_LOVE.palette.background)
        assertEquals(SoftLoveDeepPink, AppearanceTheme.SOFT_LOVE.palette.accent)
    }

    @Test fun eachNewThemeHasDistinctBackgroundAndReadableText() {
        assertEquals(6, AppearanceTheme.entries.map { it.palette.background }.distinct().size)
        assertEquals(6, AppearanceTheme.entries.map { it.palette.accent }.distinct().size)
        AppearanceTheme.entries.filterNot { it == AppearanceTheme.SOFT_LOVE }.forEach {
            val p = it.palette
            assertTrue(it.label, contrast(p.ink, p.background) >= 4.5)
            assertTrue(it.label, contrast(p.ink, p.card) >= 4.5)
            assertTrue(it.label, contrast(Color.White, p.primary) >= 4.5)
            assertTrue(it.label, contrast(p.accent, p.card) >= 4.5)
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + .05) / (minOf(l1, l2) + .05)
    }
}
