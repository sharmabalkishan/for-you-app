package com.example.core
import org.junit.Assert.*
import org.junit.Test

class RepostPolicyTest {
    @Test fun unknownNeverAuthorizesARepostAndNonPublicIsDisabled(){
        val read=RepostRead(null,2)
        assertNull(RepostPolicy.desired(read,"p"))
        assertNull(RepostPolicy.displayIds(read,emptyMap()))
        assertFalse(RepostPolicy.control(read,"p",null,4,true,false,false).enabled)
        assertTrue(RepostPolicy.control(read,"p",null,4,true,true,false).retry)
        assertFalse(RepostPolicy.control(RepostRead(emptyMap(),2),"p",null,4,false,true,false).enabled)
    }
    @Test fun duplicateControlsAndOwnGridSharePendingMembership(){
        val read=RepostRead(mapOf("old" to true),3)
        val add=RepostAction(true,5,3,RepostPhase.WRITING)
        val remove=RepostAction(false,3,3,RepostPhase.CONFIRMING)
        assertEquals(true,RepostPolicy.desired(read,"new"))
        val control=RepostPolicy.control(read,"new",add,4,true,false,false)
        assertTrue(control.reposted);assertEquals(5L,control.count);assertFalse(control.enabled)
        assertFalse(RepostPolicy.control(read,"old",remove,4,true,false,false).reposted)
        assertEquals(setOf("new"),RepostPolicy.displayIds(read,mapOf("new" to add,"old" to remove)))
    }
    @Test fun legacyUncountedRemovalDoesNotDecrementAnyoneElsesCount(){
        val read=RepostRead(mapOf("legacy" to false,"counted" to true),1)
        assertEquals(7L,RepostPolicy.optimisticCount(read,"legacy",7,false))
        assertEquals(6L,RepostPolicy.optimisticCount(read,"counted",7,false))
        assertEquals(8L,RepostPolicy.optimisticCount(read,"new",7,true))
        assertEquals(0L,RepostPolicy.optimisticCount(read,"counted",0,false))
        assertEquals(Long.MAX_VALUE,RepostPolicy.optimisticCount(read,"new",Long.MAX_VALUE,true))
    }
    @Test fun staleOrUnknownReadsDoNotAcknowledgeAndRetryIsReadOnly(){
        val action=RepostAction(true,5,4,RepostPhase.CONFIRMING)
        assertFalse(RepostPolicy.acknowledged(RepostRead(mapOf("p" to true),3),"p",action))
        assertFalse(RepostPolicy.acknowledged(RepostRead(null,4),"p",action))
        assertFalse(RepostPolicy.acknowledged(RepostRead(emptyMap(),4),"p",action))
        assertTrue(RepostPolicy.acknowledged(RepostRead(mapOf("p" to true),4),"p",action))
        val retry=action.copy(desired=null,generation=5,phase=RepostPhase.RETRY)
        assertTrue(RepostPolicy.control(RepostRead(emptyMap(),5),"p",retry,4,true,false,false).retry)
        assertFalse(RepostPolicy.control(RepostRead(emptyMap(),5),"p",retry,4,true,false,true).enabled)
        assertTrue(RepostPolicy.acknowledged(RepostRead(emptyMap(),5),"p",retry))
    }
}
