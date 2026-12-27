package com.example.core
import org.junit.Assert.*
import org.junit.Test

class SavedPostPolicyTest {
    @Test fun unknownIsNotUnsavedAndRetryOnlyReads(){
        val unknown=SavedPostRead(null,2)
        assertNull(SavedPostPolicy.desired(unknown,"p"))
        assertNull(SavedPostPolicy.displayIds(unknown,emptyMap()))
        assertFalse(SavedPostPolicy.control(unknown,"p",null,false,false).enabled)
        val timedOut=SavedPostPolicy.control(unknown,"p",null,true,false)
        assertTrue(timedOut.enabled);assertTrue(timedOut.retry)
        assertFalse(SavedPostPolicy.control(unknown,"p",null,true,true).enabled)
    }
    @Test fun everyCardAndSettingsShareOptimisticState(){
        val read=SavedPostRead(setOf("old"),2)
        val add=SavedPostAction(true,2,SavedPostPhase.WRITING)
        val remove=SavedPostAction(false,2,SavedPostPhase.CONFIRMING)
        assertEquals(true,SavedPostPolicy.desired(read,"new"))
        assertEquals(false,SavedPostPolicy.desired(read,"old"))
        val control=SavedPostPolicy.control(read,"new",add,false,false)
        assertTrue(control.saved);assertFalse(control.enabled);assertTrue(control.busy)
        assertFalse(SavedPostPolicy.control(read,"old",remove,false,false).saved)
        assertEquals(setOf("new"),SavedPostPolicy.displayIds(read,mapOf("new" to add,"old" to remove)))
    }
    @Test fun staleCacheAndWrongMembershipCannotConfirm(){
        val pending=SavedPostAction(true,4,SavedPostPhase.CONFIRMING)
        assertFalse(SavedPostPolicy.acknowledged(SavedPostRead(setOf("p"),3),"p",pending))
        assertFalse(SavedPostPolicy.acknowledged(SavedPostRead(null,4),"p",pending))
        assertFalse(SavedPostPolicy.acknowledged(SavedPostRead(emptySet(),4),"p",pending))
        assertTrue(SavedPostPolicy.acknowledged(SavedPostRead(setOf("p"),4),"p",pending))
        val retry=pending.copy(desired=null,generation=5,phase=SavedPostPhase.RETRY)
        assertFalse(SavedPostPolicy.acknowledged(SavedPostRead(setOf("p"),4),"p",retry))
        assertTrue(SavedPostPolicy.acknowledged(SavedPostRead(emptySet(),5),"p",retry))
        assertEquals(emptySet<String>(),SavedPostPolicy.displayIds(SavedPostRead(emptySet(),5),mapOf("p" to retry)))
    }
    @Test fun repeatedAbsoluteTargetIsNoOp(){
        assertFalse(SavedPostPolicy.needsWrite(true,true))
        assertFalse(SavedPostPolicy.needsWrite(false,false))
        assertTrue(SavedPostPolicy.needsWrite(false,true))
        assertTrue(SavedPostPolicy.needsWrite(true,false))
    }
}
