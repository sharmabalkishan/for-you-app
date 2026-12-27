package com.example.core

import org.junit.Assert.*
import org.junit.Test

class StoryViewerPolicyTest {
    @Test fun tapHoldAndSwipeDoNotConflict() {
        assertEquals(StoryGesture.PREVIOUS,StoryViewerPolicy.gesture(0f,0f,.15f,100,1f))
        assertEquals(StoryGesture.NEXT,StoryViewerPolicy.gesture(0f,0f,.85f,100,1f))
        assertEquals(StoryGesture.HOLD,StoryViewerPolicy.gesture(1f,2f,.85f,500,2f))
        assertEquals(StoryGesture.HOLD,StoryViewerPolicy.gesture(0f,0f,.8f,100,40f))
        assertEquals(StoryGesture.NEXT_AUTHOR,StoryViewerPolicy.gesture(-80f,2f,.8f,500,80f))
        assertEquals(StoryGesture.CLOSE,StoryViewerPolicy.gesture(2f,90f,.5f,400,90f))
        assertEquals(StoryGesture.INSIGHTS,StoryViewerPolicy.gesture(2f,-90f,.5f,400,90f))
    }
    @Test fun playbackWaitsForMediaAndDoesNotAdvanceWhilePausedOrFailed() {
        assertFalse(StoryViewerPolicy.canAdvance(false,false,false))
        assertFalse(StoryViewerPolicy.canAdvance(true,true,false))
        assertFalse(StoryViewerPolicy.canAdvance(true,false,true))
        assertTrue(StoryViewerPolicy.canAdvance(true,false,false))
    }
    @Test fun photoClockUsesElapsedTimeAndClampsInvalidValues() {
        assertEquals(.25f,StoryViewerPolicy.photoProgress(.2f,250L,5),.0001f)
        assertEquals(.25f,StoryViewerPolicy.photoProgress(.25f,-50L,5),.0001f)
        assertEquals(1f,StoryViewerPolicy.photoProgress(.9f,5000L,5),.0001f)
        assertEquals(.5f,StoryViewerPolicy.photoProgress(Float.NaN,500L,0),.0001f)
    }
    @Test fun videoClockAndOldNavigationEventsRemainBounded() {
        assertEquals(.5f,StoryViewerPolicy.videoProgress(2500L,5000L),.0001f)
        assertEquals(0f,StoryViewerPolicy.videoProgress(2500L,-1L),.0001f)
        assertEquals(1f,StoryViewerPolicy.videoProgress(8000L,5000L),.0001f)
        assertTrue(StoryViewerPolicy.isCurrent(1,1,false))
        assertFalse(StoryViewerPolicy.isCurrent(1,2,false))
        assertFalse(StoryViewerPolicy.isCurrent(1,1,true))
    }
    @Test fun groupsOnlyTheSelectedAuthorsSegments() {
        assertEquals(listOf(0,2,1,3),StoryViewerPolicy.groupedOrder(4,listOf("a","b","a","c")))
        val authors=listOf("a","a","b","b","c")
        assertEquals(2..3,StoryViewerPolicy.authorRange(authors,5,3))
        assertEquals(0,StoryViewerPolicy.authorTarget(authors,5,3,-1))
        assertEquals(4,StoryViewerPolicy.authorTarget(authors,5,2,1))
        assertNull(StoryViewerPolicy.authorTarget(authors,5,4,1))
        assertEquals(1..1,StoryViewerPolicy.authorRange(emptyList(),2,1))
    }
}
