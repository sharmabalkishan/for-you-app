package com.example.core

import com.example.data.model.AppNotification
import com.example.data.model.Post
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class FollowedPostActivityTest {
    private val now = 1_800_000_000_000L
    private fun ts(ms: Long) = Timestamp(Date(ms))
    private val follows = mapOf("alice" to ts(now - 10_000), "bob" to ts(now - 10_000),
        "carol" to ts(now - 10_000), "old" to ts(now - FollowedPostActivity.WINDOW_MILLIS - 10_000), "pending" to null)
    private fun post(id: String, actor: String = "alice", time: Long = now - 1000) = Post(
        id = id, authorId = actor, authorName = actor.replaceFirstChar { it.uppercase() },
        mediaType = "photo", mediaUrls = listOf("https://example.com/photo.jpg"), audience = "public", createdAt = ts(time))
    private fun project(posts: List<Post>, markers: Map<String,String> = emptyMap(), followed: Map<String,Timestamp?> = follows) =
        FollowedPostActivity.build("me", posts, followed, setOf("bob"), setOf("carol"), setOf("hidden"), markers, now)

    @Test fun eligibleOnlyAfterFollowAndWithinWindow() {
        val items = listOf(post("yes"), post("before", time=now-20_000),
            post("future",time=now+1000),post("old","old",now-FollowedPostActivity.WINDOW_MILLIS-1000),
            post("pending","pending"),post("stranger","no_follow"),post("mine","me"),
            post("hidden"),post("blocked","carol"),
            post("private").copy(audience="private"),post("notFriend").copy(audience="friends"),
            post("friend","bob").copy(audience="friends"),post("text").copy(mediaType="text"),
            post("broken").copy(mediaUrls=emptyList()),post("unknown").copy(createdAt=null))
        assertEquals(setOf("yes","friend"),project(items).map { it.targetId }.toSet())
    }
    @Test fun duplicateAndReadDismissalAreStable() {
        val posts = listOf(post("first"),post("first"),post("second"))
        val items = project(posts,mapOf("first" to FollowedPostActivity.READ,"second" to FollowedPostActivity.DISMISSED))
        assertEquals(1,items.size)
        assertTrue(items.single().read)
        assertTrue(FollowedPostActivity.isDerived(items.single(),"me"))
        assertFalse(FollowedPostActivity.isDerived(items.single(),"other"))
        assertEquals(items.single().id, project(listOf(post("first"))).single().id)
        assertEquals(ActivityPolicy.Destination.POST, ActivityPolicy.destination(items.single()))
        assertTrue(project(posts, followed=emptyMap()).isEmpty())
    }
    @Test fun mergesWithoutLegacyNewPostDuplicates() {
        val projected = project(listOf(post("first")))
        val old = AppNotification(id="old_like",recipientId="me",actorId="alice",type="like",
            targetId="first",createdAt=ts(now-5_000))
        val legacyNew = old.copy(id="old_post",type="new_post")
        assertEquals(listOf(projected.single().id,"old_like"),
            FollowedPostActivity.merge(listOf(old,legacyNew),projected).map { it.id })
    }
}
