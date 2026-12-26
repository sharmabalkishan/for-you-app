package com.example.core

import com.example.data.model.AppNotification
import org.junit.Assert.*
import org.junit.Test

class ActivityPolicyTest {
    @Test fun stableEventIdAndIndividualReplyIdentity() {
        val id = ActivityPolicy.eventId("comment_reply", "alice", "bob", "post", "comment1")
        assertEquals(id, ActivityPolicy.eventId("comment_reply", "alice", "bob", "post", "comment1"))
        assertNotEquals(id, ActivityPolicy.eventId("comment_reply", "alice", "bob", "post", "comment2"))
        assertTrue(id.matches(Regex("act_[0-9a-f]{64}")))
    }
    @Test fun activityRoutesValidateTarget() {
        val item = AppNotification(type = "comment_like", targetId = "post1", actorId = "bob")
        assertEquals(ActivityPolicy.Destination.POST, ActivityPolicy.destination(item))
        assertEquals(ActivityPolicy.Destination.UNAVAILABLE, ActivityPolicy.destination(item.copy(targetId = "../post")))
        assertEquals(ActivityPolicy.Destination.FOLLOW_REQUESTS, ActivityPolicy.destination(item.copy(type = "follow_request")))
        assertEquals(ActivityPolicy.Destination.PROFILE, ActivityPolicy.destination(item.copy(type = "follow")))
    }
    @Test fun activityVisibilityIsRecipientScopedAndDeduped() {
        val item = AppNotification(id = "n1", recipientId = "alice", actorId = "bob")
        val all = listOf(item, item, item.copy(id="n2", actorId="blocked"), item.copy(id="n3", recipientId="carol"))
        assertEquals(listOf(item), ActivityPolicy.visible(all, "alice", setOf("blocked")))
    }
}
