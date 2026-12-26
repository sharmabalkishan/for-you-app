package com.example.data.model

import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class InboxPolicyV20Test {
    private fun thread(id:String="chat",peer:String="peer",status:String="active",requester:String="peer",text:String="Hi",sender:String="peer",unread:Long=0,type:String="")=
        ChatThread(id=id,participantUids=listOf("me",peer),status=status,requestedBy=requester,lastMessage=text,lastMessageType=type,lastMessageTypeAt=if(type.isNotBlank())Timestamp(100,0)else null,lastSenderId=sender,unreadCounts=mapOf("me" to unread),updatedAt=Timestamp(100,0))
    @Test fun pendingHiddenDeclinedAndBlockedDontLeakIntoBadge(){
        val chats=listOf(thread("primary",unread=3),thread("general"),thread("request",status="request"),
            thread("empty",status="request",text="",sender=""),thread("declined",status="request",unread=8),
            thread("blocked",peer="blocked",unread=99),thread("hidden",unread=7))
        val prefs=mapOf("general" to InboxPreference(general=true,markedUnread=true),
            "declined" to InboxPreference(declinedRequest=true),"hidden" to InboxPreference(hiddenAt=Timestamp(101,0)))
        val count=InboxPolicy.counts(chats,"me",prefs,setOf("blocked"))
        assertEquals(3L,count.primary);assertEquals(1L,count.general);assertEquals(1,count.requests);assertEquals(5,count.total)
        assertTrue(InboxPolicy.declined(chats[4],"me",prefs.getValue("declined")))
        assertFalse(InboxPolicy.declined(thread("accepted"),"me",InboxPreference(declinedRequest=true)))
    }
    @Test fun mediaFilterUnderstandsTypedMetadataAndLegacyPreview(){
        assertTrue(InboxPolicy.hasMedia(thread(type="shared_post",text="look")))
        assertFalse(InboxPolicy.hasMedia(thread(type="text",text="video please")))
        assertTrue(InboxPolicy.hasMedia(thread(text="Sent a clip by @example")))
        assertFalse(InboxPolicy.hasMedia(thread(text="I like video games")))
    }
    @Test fun requestIdentityAndReadStateAreBounded(){
        assertFalse(InboxPolicy.allowed(thread().copy(participantUids=listOf("me","me")),"me",InboxPreference(),emptySet()))
        assertFalse(InboxPolicy.incoming(thread(status="request",requester="me"),"me"))
        assertEquals(0L,InboxPolicy.unread(thread(unread=-5),"me",InboxPreference()))
        assertEquals(1L,InboxPolicy.unread(thread(),"me",InboxPreference(markedUnread=true)))
        assertTrue(InboxPolicy.matches(thread(),DirectoryEntry(username="alice")," @ali "))
    }
}
