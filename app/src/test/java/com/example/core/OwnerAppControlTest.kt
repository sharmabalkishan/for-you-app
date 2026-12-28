package com.example.core

import org.junit.Assert.*
import org.junit.Test

class OwnerAppControlTest {
    @Test fun safeDefaultsDoNotChangeExistingUse() {
        val settings = OwnerAppSettings()
        assertEquals("soft_love", settings.defaultTheme)
        assertEquals("", settings.notice)
        assertTrue(settings.startupUpdateEnabled)
    }
    @Test fun onlyKnownThemesAndBoundedTextAccepted() {
        assertNull(OwnerAppControl.validate(0, "x".repeat(241), "ocean", true))
        assertNull(OwnerAppControl.validate(1, "notice", "unknown", true))
        assertNull(OwnerAppControl.validate(-1, "", "classic", true))
        assertEquals(OwnerAppSettings(2, "Hi", "sage", false), OwnerAppControl.validate(2, " Hi ", "sage", false))
    }
}
