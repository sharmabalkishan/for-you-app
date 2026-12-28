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
    @Test fun customThemesAndBrandAreValidated() {
        val t=OwnerCustomTheme("custom_abcdef123456","Ocean evening","#F0F4F8","#FFFFFF","#284B63","#172B3A","#DCE8F2")
        val accepted=OwnerAppControl.validate(2,"",t.id,true,listOf(t),"My Brand","Tagline")
        assertEquals(t.id,accepted?.defaultTheme)
        assertEquals("My Brand",accepted?.brandName)
        assertNull(OwnerAppControl.validate(3,"",t.id,true,listOf(t.copy(accent="#FFFFFF"))))
        assertNull(OwnerAppControl.validate(3,"",t.id,true,listOf(t,t)))
        assertNull(OwnerAppControl.validate(3,"",t.id,true,listOf(t), "x".repeat(29)))
        assertNull(OwnerAppControl.validate(3,"","soft_love",true,brandLogo="https://external.example/image"))
    }
}
