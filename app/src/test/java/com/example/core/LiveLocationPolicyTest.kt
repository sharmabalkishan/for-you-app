package com.example.core

import org.junit.Assert.*
import org.junit.Test

class LiveLocationPolicyTest {
    @Test fun boundedExpiryAndFreshness() {
        assertTrue(LiveLocationPolicy.visible("s",28612,77220,1000,1000,90_999))
        assertFalse(LiveLocationPolicy.visible("s",28612,77220,1000,1000,91_000))
        assertTrue(LiveLocationPolicy.visible("s",28612,77220,1000,3_600_000,3_600_999))
        assertFalse(LiveLocationPolicy.visible("s",28612,77220,1000,3_600_000,3_601_000))
    }
    @Test fun invalidPointIsNeverDisplayed() {
        assertFalse(LiveLocationPolicy.visible("",28612,77220,1000,1000,1000))
        assertFalse(LiveLocationPolicy.visible("s",90001,77220,1000,1000,1000))
        assertFalse(LiveLocationPolicy.visible("s",28612,77220,null,1000,1000))
        assertFalse(LiveLocationPolicy.visible("s",28612,77220,1000,1100,1000))
    }
}
