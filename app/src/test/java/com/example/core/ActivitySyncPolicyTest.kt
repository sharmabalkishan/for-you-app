package com.example.core

import com.example.data.model.AppNotification
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class ActivitySyncPolicyTest {
    private val event=AppNotification(id="notice",recipientId="me",actorId="peer",type="post_like",
        targetId="post",eventId="post",createdAt=Timestamp(1,0))
    private val raw=ActivitySyncPolicy.snapshot(1,true,listOf(event))
    private val markers=ActivitySyncPolicy.snapshot(1,true,emptyMap<String,String>())
    @Test fun cacheAndOldGenerationDoNotConfirmEmptyActivity(){
        val unknown=ActivitySyncPolicy.snapshot(1,false,emptyList<AppNotification>())
        assertNull(unknown.current(1))
        assertTrue(ActivitySyncPolicy.status(unknown,markers,true,1,false).loading)
        assertFalse(ActivitySyncPolicy.status(raw,markers,true,2,false).ready)
        val empty=ActivitySyncPolicy.snapshot(1,true,emptyList<AppNotification>())
        assertTrue(ActivitySyncPolicy.status(empty,markers,true,1,false).ready)
    }
    @Test fun markerFailureAndTimeoutProvideRetry(){
        val missing=ActivityRead<Map<String,String>>(1,failed=true)
        assertNotNull(ActivitySyncPolicy.status(raw,missing,true,1,false).error)
        assertTrue(ActivitySyncPolicy.status(raw,missing,false,1,false).ready)
        assertNotNull(ActivitySyncPolicy.status(ActivityRead(),markers,true,1,true).error)
        assertFalse(ActivitySyncPolicy.status(ActivityRead(),markers,true,1,true).loading)
    }
    @Test fun readIsIdempotentButRecreatedEventsAreNotTheSame(){
        assertTrue(ActivitySyncPolicy.sameEvent(event,event.copy(read=true)))
        assertFalse(ActivitySyncPolicy.sameEvent(event,event.copy(createdAt=Timestamp(2,0))))
        assertFalse(ActivitySyncPolicy.sameEvent(event,event.copy(recipientId="else")))
        assertFalse(ActivitySyncPolicy.sameEvent(event,event.copy(eventId="other")))
    }
}
