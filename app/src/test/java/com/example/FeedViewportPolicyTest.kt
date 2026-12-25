package com.example

import com.example.core.FeedViewportPolicy
import com.example.core.VisibleFeedItem
import org.junit.Assert.*
import org.junit.Test

class FeedViewportPolicyTest {
    @Test fun offscreenAndSliversDoNotPlay() {
        assertNull(FeedViewportPolicy.select(listOf(VisibleFeedItem("past", -500, 400), VisibleFeedItem("sliver", 780, 400)), 0, 800))
    }
    @Test fun choosesOnlyMostVisibleVideo() {
        assertEquals("second", FeedViewportPolicy.select(listOf(VisibleFeedItem("first", -100, 300), VisibleFeedItem("second", 200, 400)), 0, 800))
    }
    @Test fun handlesTallCardsAndEmptyViewport() {
        assertEquals("tall", FeedViewportPolicy.select(listOf(VisibleFeedItem("tall", -150, 1200)), 0, 800))
        assertNull(FeedViewportPolicy.select(emptyList(), 0, 0))
    }
}
