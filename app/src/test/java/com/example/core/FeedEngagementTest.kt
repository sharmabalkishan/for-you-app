package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class FeedEngagementTest {
    @Test fun formatsActualCountsWithoutInflation() {
        assertEquals("0", FeedEngagement.compact(-1))
        assertEquals("524", FeedEngagement.compact(524))
        assertEquals("1.3K", FeedEngagement.compact(1393))
        assertEquals("41K", FeedEngagement.compact(41000))
        assertEquals("999K", FeedEngagement.compact(999999))
        assertEquals("1.2M", FeedEngagement.compact(1250000))
        assertEquals("999T+", FeedEngagement.compact(Long.MAX_VALUE))
    }
}
