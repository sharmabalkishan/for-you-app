package com.example.core
import org.junit.Assert.*
import org.junit.Test

class PostLikePolicyTest {
    @Test fun doubleTapNeverUnlikesOrWritesWhenUnknown(){
        assertNull(PostLikePolicy.desired(PostLikeRead(null,1),"u",true))
        assertNull(PostLikePolicy.desired(PostLikeRead(setOf("u"),1),"u",true))
        assertEquals(true,PostLikePolicy.desired(PostLikeRead(emptySet(),1),"u",true))
        assertEquals(false,PostLikePolicy.desired(PostLikeRead(setOf("u"),1),"u",false))
    }
    @Test fun optimisticDisplayLocksEveryCopyOfCard(){
        val read=PostLikeRead(emptySet(),1)
        val action=PostLikeAction(true,5,1,PostLikePhase.WRITING)
        val c=PostLikePolicy.control(read,action,"u",4,false)
        assertTrue(c.liked);assertEquals(5L,c.count);assertFalse(c.enabled)
        assertFalse(PostLikePolicy.control(read,action.copy(phase=PostLikePhase.CONFIRMING),"u",4,false).enabled)
    }
    @Test fun retryAndAcknowledgementNeverUseUnknownOrOlderReads(){
        val unknown=PostLikeRead(null,2)
        val action=PostLikeAction(true,5,2,PostLikePhase.RETRY)
        assertTrue(PostLikePolicy.control(unknown,action,"u",4,true).retry)
        assertFalse(PostLikePolicy.acknowledged(unknown,action,"u"))
        assertFalse(PostLikePolicy.acknowledged(PostLikeRead(setOf("u"),1),action,"u"))
        assertTrue(PostLikePolicy.acknowledged(PostLikeRead(setOf("u"),2),action,"u"))
    }
    @Test fun countCannotUnderflowOrOverflow(){
        assertEquals(0L,PostLikePolicy.optimisticCount(0,false))
        assertEquals(Long.MAX_VALUE,PostLikePolicy.optimisticCount(Long.MAX_VALUE,true))
    }
}
