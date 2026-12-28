package com.example.core

import org.junit.Assert.*
import org.junit.Test

class LiveMapPolicyTest {
    @Test fun validAndInvalidCoordinates() {
        assertTrue(LiveMapPolicy.Point(0.0,0.0).valid())
        assertTrue(LiveMapPolicy.Point(90.0,180.0).valid())
        assertFalse(LiveMapPolicy.Point(Double.NaN,0.0).valid())
        assertFalse(LiveMapPolicy.Point(0.0,181.0).valid())
    }
    @Test fun rejectExpiredStaleAndFutureShares() {
        val now = 1_000_000L
        assertTrue(LiveMapPolicy.visible(now - 20_000,now + 600_000,now))
        assertFalse(LiveMapPolicy.visible(now - 90_001,now + 600_000,now))
        assertFalse(LiveMapPolicy.visible(now - 20_000,now,now))
        assertFalse(LiveMapPolicy.visible(now + 6_000,now + 600_000,now))
        assertFalse(LiveMapPolicy.visible(now - 20_000,now + 1_000_000,now))
    }
    @Test fun mapOnlyUsesExplicitValidCoordinateAndOfficialHost() {
        assertEquals(LiveMapPolicy.WORLD,LiveMapPolicy.embed(null))
        assertEquals(LiveMapPolicy.WORLD,LiveMapPolicy.embed(LiveMapPolicy.Point(-100.0,0.0)))
        assertTrue(LiveMapPolicy.embed(LiveMapPolicy.Point(12.34,56.78)).contains("marker=12.34000%2C56.78000"))
    }
}
