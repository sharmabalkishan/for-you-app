package com.example.core

import org.junit.Assert.*
import org.junit.Test

class StoryDeliveryPolicyTest {
    @Test fun partialShareRetryPreservesPayloadAndOnlyUnconfirmedTarget(){
        var next=0
        val first=StoryDeliveryPolicy.newDelivery("story_1",StoryDeliveryKind.SHARE," hello ",setOf("bob","alice")){"id_"+(++next)}
        val second=StoryDeliveryPolicy.finish(StoryDeliveryPolicy.confirm(first,"alice"))
        assertEquals(StoryDeliveryPhase.RETRY,second.phase)
        val retry=StoryDeliveryPolicy.retry(second)!!
        assertEquals(first.targets,retry.targets)
        assertEquals("hello",retry.note)
        assertEquals(first.targets.filter{it.uid=="bob"},StoryDeliveryPolicy.pending(retry))
        assertEquals(StoryDeliveryPhase.COMPLETE,StoryDeliveryPolicy.finish(StoryDeliveryPolicy.confirm(retry,"bob")).phase)
    }
    @Test fun reactionRetryDoesNotLoseMarkerConfirmationOrGenerateAnotherDmId(){
        val first=StoryDeliveryPolicy.newDelivery("s",StoryDeliveryKind.REACTION,"❤️",setOf("author")){"reaction_1"}
        val saved=StoryDeliveryPolicy.finish(first.copy(reactionSaved=true))
        assertEquals(StoryDeliveryPhase.RETRY,saved.phase)
        val retry=StoryDeliveryPolicy.retry(saved)!!
        assertTrue(retry.reactionSaved)
        assertEquals("reaction_1",StoryDeliveryPolicy.pending(retry).single().messageId)
        assertEquals(StoryDeliveryPhase.COMPLETE,StoryDeliveryPolicy.finish(StoryDeliveryPolicy.confirm(retry,"author")).phase)
        val withoutDm=StoryDeliveryPolicy.newDelivery("s",StoryDeliveryKind.REACTION,"🔥",emptySet()){"unused"}
        assertEquals(StoryDeliveryPhase.RETRY,StoryDeliveryPolicy.finish(withoutDm).phase)
        assertEquals(StoryDeliveryPhase.COMPLETE,StoryDeliveryPolicy.finish(withoutDm.copy(reactionSaved=true)).phase)
    }
    @Test fun replyRetryCannotAcknowledgeAnUnselectedRecipientOrChangeTheId(){
        val job=StoryDeliveryPolicy.newDelivery("s",StoryDeliveryKind.REPLY,"hi",setOf("author")){"stable"}
        assertEquals(job,StoryDeliveryPolicy.confirm(job,"unknown"))
        val retry=StoryDeliveryPolicy.retry(StoryDeliveryPolicy.finish(job))!!
        assertEquals("stable",retry.targets.single().messageId)
        assertNull(StoryDeliveryPolicy.retry(job))
        val complete=StoryDeliveryPolicy.finish(StoryDeliveryPolicy.confirm(retry,"author"))
        assertNull(StoryDeliveryPolicy.retry(complete))
    }
    @Test(expected=IllegalArgumentException::class)
    fun recipientsAreBounded(){
        StoryDeliveryPolicy.newDelivery("s",StoryDeliveryKind.SHARE,"", (1..21).map{"u"+it}.toSet()){"id"}
    }
    @Test(expected=IllegalArgumentException::class)
    fun blankReplyRejected(){
        StoryDeliveryPolicy.newDelivery("s",StoryDeliveryKind.REPLY," ",setOf("author")){"id"}
    }
}
