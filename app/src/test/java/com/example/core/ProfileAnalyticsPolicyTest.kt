package com.example.core
import org.junit.Assert.*
import org.junit.Test

class ProfileAnalyticsPolicyTest {
    @Test fun utcDaysAndInclusiveWindow() {
        val day=ProfileAnalyticsPolicy.DAY_MS
        assertEquals(9*day,ProfileAnalyticsPolicy.dayStart(10*day-1))
        assertEquals(10*day,ProfileAnalyticsPolicy.dayStart(10*day))
        assertEquals(11*day,ProfileAnalyticsPolicy.windowStart(40*day+100))
    }
    @Test fun viewportHalfOfCardOrViewport() {
        assertFalse(ProfileAnalyticsPolicy.qualifies(-51,100,0,100))
        assertTrue(ProfileAnalyticsPolicy.qualifies(-50,100,0,100))
        assertTrue(ProfileAnalyticsPolicy.qualifies(-500,1000,0,100))
        assertFalse(ProfileAnalyticsPolicy.qualifies(80,100,0,100))
        assertFalse(ProfileAnalyticsPolicy.qualifies(0,0,0,100))
        assertFalse(ProfileAnalyticsPolicy.qualifies(0,100,0,0))
    }
}