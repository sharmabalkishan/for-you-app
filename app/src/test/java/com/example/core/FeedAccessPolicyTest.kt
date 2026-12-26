package com.example.core

import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedAccessPolicyTest {
    private val edge = Friendship(id="alice_bob",participantUids=listOf("alice","bob"))
    private val request = FriendRequest(id="req_alice_bob",status="accepted",participantUids=listOf("alice","bob"))
    @Test fun onlyCanonicalAcceptedUnblockedPair() {
        assertEquals(setOf("bob"),FeedAccessPolicy.verifiedFriends("alice",listOf(edge),listOf(request),emptySet()))
        assertEquals(emptySet<String>(),FeedAccessPolicy.verifiedFriends("alice",listOf(edge),listOf(request.copy(status="pending")),emptySet()))
        assertEquals(emptySet<String>(),FeedAccessPolicy.verifiedFriends("alice",listOf(edge.copy(id="fake")),listOf(request),emptySet()))
        assertEquals(emptySet<String>(),FeedAccessPolicy.verifiedFriends("alice",listOf(edge),listOf(request),setOf("bob")))
        assertEquals(emptySet<String>(),FeedAccessPolicy.verifiedFriends("alice",listOf(edge),emptyList(),emptySet()))
    }
}
