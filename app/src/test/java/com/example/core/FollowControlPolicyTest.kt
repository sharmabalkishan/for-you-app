package com.example.core
import org.junit.Assert.*
import org.junit.Test

class FollowControlPolicyTest {
    @Test fun onlyConfirmedRelationshipCanWrite(){
        assertNull(FollowControlPolicy.next(null,false))
        assertNull(FollowControlPolicy.next("unavailable",false))
        assertEquals("following",FollowControlPolicy.next("none",false))
        assertEquals("requested",FollowControlPolicy.next("none",true))
        assertEquals("none",FollowControlPolicy.next("requested",true))
        assertEquals("none",FollowControlPolicy.next("following",false))
    }
    @Test fun pendingActionsDoNotPermitDuplicateWrites(){
        val read=FollowRead("none",1)
        val pending=FollowAction("requested",FollowPhase.WRITING,1)
        assertEquals("Requested",FollowControlPolicy.control(read,pending,false).label)
        assertFalse(FollowControlPolicy.control(read,pending,false).enabled)
        assertFalse(FollowControlPolicy.control(FollowRead("unavailable",1),pending.copy(phase=FollowPhase.CONFIRMING),true).enabled)
        assertTrue(FollowControlPolicy.control(read,pending.copy(phase=FollowPhase.RETRY),false).retry)
    }
    @Test fun unknownAndTimedOutStatesNeverPretendToBeFollow(){
        assertFalse(FollowControlPolicy.control(FollowRead(null,3),null,false).enabled)
        assertTrue(FollowControlPolicy.control(FollowRead(null,3),null,true).retry)
        assertTrue(FollowControlPolicy.control(FollowRead("unavailable",3),null,false).retry)
        assertEquals("Following",FollowControlPolicy.control(FollowRead("following",3),null,false).label)
        assertEquals("Follow",FollowControlPolicy.control(FollowRead("none",3),null,false).label)
    }
    @Test fun staleGenerationsAndWrongStatesCannotAcknowledge(){
        val action=FollowAction("following",FollowPhase.RETRY,4)
        assertFalse(FollowControlPolicy.acknowledged(FollowRead("following",3),action))
        assertFalse(FollowControlPolicy.acknowledged(FollowRead("requested",4),action))
        assertFalse(FollowControlPolicy.acknowledged(FollowRead("unavailable",4),action))
        assertTrue(FollowControlPolicy.canAutoReconcile(FollowRead("following",4),action))
        assertTrue(FollowControlPolicy.acknowledged(FollowRead("none",5),action.copy(expected=null,generation=5)))
    }
}
