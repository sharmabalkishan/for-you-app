package com.example.core

import org.junit.Assert.*
import org.junit.Test

class StoryInteractionPolicyTest {
    @Test fun cachedOrOldGenerationCannotToggle(){
        assertNull(StoryInteractionPolicy.desired(StoryHeartRead(null,1),1,null))
        assertNull(StoryInteractionPolicy.desired(StoryHeartRead(false,1),2,null))
        assertEquals(true,StoryInteractionPolicy.desired(StoryHeartRead(false,2),2,null))
        assertEquals(false,StoryInteractionPolicy.desired(StoryHeartRead(true,2),2,null))
    }
    @Test fun pendingHeartIsOptimisticButLocksFurtherTaps(){
        val read=StoryHeartRead(false,3)
        val action=StoryHeartAction(true,3,StoryHeartPhase.CONFIRMING)
        val control=StoryInteractionPolicy.control(read,action,true)
        assertTrue(control.liked)
        assertTrue(control.busy)
        assertFalse(control.enabled)
        assertNull(StoryInteractionPolicy.desired(read,3,action))
        assertFalse(StoryInteractionPolicy.confirmed(read,3,true))
        assertTrue(StoryInteractionPolicy.confirmed(StoryHeartRead(true,3),3,true))
    }
    @Test fun uncertainWriteRollsBackAndRequiresReadOnlyRetry(){
        val read=StoryHeartRead(false,4)
        val action=StoryHeartAction(null,5,StoryHeartPhase.RETRY)
        val control=StoryInteractionPolicy.control(read,action,true)
        assertTrue(control.retry)
        assertFalse(control.liked)
        assertTrue(control.enabled)
        assertNull(StoryInteractionPolicy.desired(read,4,action))
        assertFalse(StoryInteractionPolicy.confirmed(read,5,null))
        assertTrue(StoryInteractionPolicy.confirmed(StoryHeartRead(true,5),5,null))
    }
    @Test fun noMediaOrUnknownReadNeverEnablesBlindHeartMutation(){
        assertFalse(StoryInteractionPolicy.control(StoryHeartRead(true,0),null,false).enabled)
        assertTrue(StoryInteractionPolicy.control(StoryHeartRead(null,0),null,true).retry)
        assertNull(StoryInteractionPolicy.desired(StoryHeartRead(null,0),0,null))
    }
}
