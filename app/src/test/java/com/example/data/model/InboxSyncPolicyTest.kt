package com.example.data.model

import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class InboxSyncPolicyTest {
    private val request=ChatThread(id="request",participantUids=listOf("me","peer"),status="request",
        requestedBy="peer",lastMessage="Hi",lastSenderId="peer",unreadCounts=mapOf("me" to 3L),updatedAt=Timestamp(100,0))
    private val active=request.copy(id="active",status="active")
    private fun <T> read(value:T,g:Int=1,confirmed:Boolean=true)=InboxSourceRead<T>().reduce(InboxSourceEvent(g,InboxSourceSnapshot(value,confirmed)))
    private fun view(chats:InboxSourceRead<List<ChatThread>>,prefs:InboxSourceRead<Map<String,InboxPreference>>,g:Int=1,pending:Map<String,InboxPreferenceAction> = emptyMap())=
        InboxSyncPolicy.view(chats,prefs,pending,g,null)

    @Test fun unknownPrivatePreferencesNeverBecomeDefaultUnread(){
        val cached=read(listOf(request),confirmed=false)
        val unknown=read(emptyMap<String,InboxPreference>(),confirmed=false)
        assertFalse(view(cached,unknown).ready)
        assertEquals(0,view(read(listOf(request)),unknown).counts("me",emptySet()).total)
        val declined=read(mapOf("request" to InboxPreference(declinedRequest=true)))
        assertTrue(view(read(listOf(request)),declined).fresh)
        assertEquals(0,view(read(listOf(request)),declined).counts("me",emptySet()).total)
        assertEquals(3,view(read(listOf(request)),read(emptyMap<String,InboxPreference>())).counts("me",emptySet()).total)
    }
    @Test fun cacheAndRefreshRetainLastConfirmedPrivacyUntilNewConfirmation(){
        val chats=read(listOf(request))
        val prefs=read(mapOf("request" to InboxPreference(declinedRequest=true)))
        val refreshed=prefs.reduce(InboxSourceEvent(2,InboxSourceSnapshot(emptyMap(),false)))
        val stale=view(chats,refreshed,2)
        assertTrue(stale.ready);assertFalse(stale.fresh);assertEquals(0,stale.counts("me",emptySet()).total)
        assertEquals(refreshed,refreshed.reduce(InboxSourceEvent(1,InboxSourceSnapshot(emptyMap(),true))))
        val verified=refreshed.reduce(InboxSourceEvent(2,InboxSourceSnapshot(emptyMap(),true)))
        val next=view(read(listOf(request),2),verified,2)
        assertTrue(next.fresh);assertEquals(3,next.counts("me",emptySet()).total)
        val empty=view(read(emptyList<ChatThread>(),2),verified,2)
        assertTrue(empty.ready);assertEquals(0,empty.counts("me",emptySet()).total)
    }
    @Test fun optimisticPatchPreservesConcurrentSettingsAndRollsBack(){
        val base=InboxPreference(id="active",markedUnread=true)
        val action=InboxPreferenceAction(base.copy(general=true),setOf("general"),null,1)
        val concurrent=base.copy(pinned=true)
        val projected=action.project(concurrent)
        assertTrue(projected.pinned);assertTrue(projected.markedUnread);assertTrue(projected.general)
        assertFalse(action.acknowledged(concurrent));assertTrue(action.acknowledged(projected))
        val chats=read(listOf(active));val prefs=read(mapOf("active" to concurrent))
        val optimistic=view(chats,prefs,pending=mapOf("active" to action))
        assertEquals(3L,optimistic.counts("me",emptySet()).general)
        assertEquals(3L,view(chats,prefs).counts("me",emptySet()).primary)
    }
    @Test fun hideAcknowledgesServerTimestampNotClientEstimate(){
        val prior=Timestamp(90,0)
        val base=InboxPreference(hiddenAt=prior,pinned=true)
        val action=InboxPreferenceAction(base.copy(hiddenAt=Timestamp(110,0)),setOf("hiddenAt"),prior,1)
        assertFalse(action.acknowledged(base));assertFalse(action.acknowledged(InboxPreference()))
        assertTrue(action.acknowledged(base.copy(hiddenAt=Timestamp(120,0))))
        assertTrue(action.project(base).pinned)
    }
}
