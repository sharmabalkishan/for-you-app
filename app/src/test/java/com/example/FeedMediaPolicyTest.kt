package com.example

import com.example.core.FeedMediaPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMediaPolicyTest {
    @Test fun acceptsLegacyPhotoAndPhotoCarousel() {
        assertTrue(FeedMediaPolicy.hasSupportedMedia("photo", listOf("https://example.com/a.jpg")))
        assertTrue(FeedMediaPolicy.hasSupportedMedia("photo", listOf("data:image/jpeg;base64,YWJj", "https://example.com/b.jpg")))
    }

    @Test fun acceptsSingleHostedVideo() {
        assertTrue(FeedMediaPolicy.hasSupportedMedia("video", listOf("https://example.com/a.mp4")))
    }

    @Test fun rejectsTextAndMissingOrMalformedReferences() {
        assertFalse(FeedMediaPolicy.hasSupportedMedia("text", listOf("https://example.com/a.jpg")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo", emptyList()))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo", listOf("https://example.com/a.jpg", "")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo", listOf("http://example.com/a.jpg")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo", listOf("data:video/mp4;base64,YWJj")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo", listOf("data:image/jpeg;base64,")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("video", listOf("https://example.com/a.mp4", "https://example.com/b.mp4")))
    }
}
