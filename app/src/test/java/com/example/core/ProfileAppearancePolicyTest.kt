package com.example.core

import kotlin.math.pow
import org.junit.Assert.*
import org.junit.Test

class ProfileAppearancePolicyTest {
    private fun luminance(argb: Long): Double {
        fun channel(shift: Int): Double {
            val v = ((argb shr shift) and 255).toDouble() / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }
    private fun contrast(a: Long, b: Long): Double {
        val x = luminance(a); val y = luminance(b)
        return (maxOf(x,y) + .05) / (minOf(x,y) + .05)
    }
    @Test fun validPalettesRoundTripAndUnknownFallsBack() {
        ProfileAppearancePolicy.entries.forEach { assertEquals(it, ProfileAppearancePolicy.fromStored(it.name)) }
        assertEquals(ProfileAppearancePolicy.ROSE, ProfileAppearancePolicy.fromStored(null))
        assertEquals(ProfileAppearancePolicy.ROSE, ProfileAppearancePolicy.fromStored("unknown"))
    }
    @Test fun profileTextAndAccentMeetNormalTextContrast() {
        ProfileAppearancePolicy.entries.forEach {
            assertTrue("${it.title}: ink on background", contrast(it.ink,it.background)>=4.5)
            assertTrue("${it.title}: ink on tint", contrast(it.ink,it.tint)>=4.5)
            assertTrue("${it.title}: accent on background", contrast(it.accent,it.background)>=4.5)
            assertTrue("${it.title}: accent on tint", contrast(it.accent,it.tint)>=4.5)
            assertTrue("${it.title}: white on accent", contrast(0xFFFFFFFF,it.accent)>=4.5)
        }
    }
}
