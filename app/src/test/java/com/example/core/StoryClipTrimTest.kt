package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class StoryClipTrimTest {
    @Test fun selectsMiddleSegment() {
        assertEquals(20_000L to 35_000L, StoryClipTrim.window(90_000L,20_000L,60_000L))
    }
    @Test fun nearEndAndShortVideo() {
        assertEquals(9000L to 10000L, StoryClipTrim.window(10000L,30000L,15000L))
        assertEquals(0L to 700L, StoryClipTrim.window(700L,100L,15000L))
    }
    @Test fun invalidAndMinimum() {
        assertEquals(0L to 0L, StoryClipTrim.window(0L,20L,15L))
        assertEquals(0L to 1000L, StoryClipTrim.window(20000L,-1L,0L))
    }
}
