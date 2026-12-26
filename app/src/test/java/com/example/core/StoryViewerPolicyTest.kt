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
