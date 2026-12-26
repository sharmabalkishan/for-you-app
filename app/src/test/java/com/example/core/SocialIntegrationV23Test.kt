package com.example.core

import com.example.data.model.ChatThread
import com.example.data.model.Post
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test
import java.util.Date

class SocialIntegrationV23Test {
    private val base = "https://social.example.com"
    private val now = 1_800_000_000_000L
    private fun post(id: String = "post_1", audience: String = "public") = Post(
        id = id, authorId = "alice", authorUsername = "alice", audience = audience,
        mediaType = "photo", mediaUrls = listOf("https://example.com/image.jpg"),
        createdAt = Timestamp(Date(now - 1000))
    )
    @Test fun canonicalAndLegacyLinksResolveExactlyOneDestination() {
        for (kind in SocialLinkKind.entries) {
            val expected = SocialLink(kind, "item_1")
            assertEquals(expected, SocialLinks.parse(SocialLinks.url(kind, "item_1", base), base))
            assertEquals(expected, SocialLinks.parse("foryou://${kind.appHost}/item_1", base))
            assertEquals(expected, SocialLinks.parse("https://for-you-f6027.web.app/${kind.path}/item_1", base))
        }
        assertEquals(SocialLink(SocialLinkKind.POST, "post_1"), SocialLinks.parse("$base/post/post_1", base))
        assertNull(SocialLinks.parse("$base/p/post_1/extra", base))
    }

    @Test fun ambiguousOrUntrustedLinksNeverResolve() {
        listOf("http://social.example.com/p/a",
            "https://social.example.com.evil.example/p/a",
            "https://social.example.com@evil.example/p/a",
            "https://guest@social.example.com/p/a",
            "https://social.example.com:444/p/a",
            "$base/p/a%2Fb", "$base/p/%2E%2E", "$base/p/",
            "$base/p/a.b", "foryou://unknown/abc",
            "foryou://story/abc/def", "$base/p/" + "x".repeat(129)).forEach {
            assertNull(it, SocialLinks.parse(it, base))
        }
    }
    @Test fun feedProfileDmAndClipsUseConsistentMediaAndAudienceGates() {
        val public = post()
        val friends = post("friends_1", "friends")
        val private = post("private_1", "private")
        assertTrue(PostAccessPolicy.accessible(public, "bob", emptySet(), emptySet()))
        assertFalse(PostAccessPolicy.accessible(friends, "bob", emptySet(), emptySet()))
        assertTrue(PostAccessPolicy.accessible(friends, "bob", setOf("alice"), emptySet()))
        assertFalse(PostAccessPolicy.accessible(private, "bob", setOf("alice"), emptySet()))
        assertTrue(PostAccessPolicy.accessible(private, "alice", emptySet(), emptySet()))
        assertFalse(PostAccessPolicy.sharedPreview(private, "alice", emptySet(), emptySet()))
        assertFalse(PostAccessPolicy.sharedPreview(public, "bob", emptySet(), setOf("alice")))
        assertFalse(DiscoveryPolicy.visible(public, "bob", emptySet(), setOf(public.id), emptySet()))
        assertTrue(PostAccessPolicy.sharedPreview(public, "bob", emptySet(), emptySet()))
        val invalid = listOf(public.copy(mediaType="text"), public.copy(mediaUrls=emptyList()),
            public.copy(mediaUrls=listOf("http://example.com/image.jpg")), public.copy(id="bad/path"),
            public.copy(authorId=""), public.copy(audience="unknown"))
        invalid.forEach {
            assertFalse(PostAccessPolicy.accessible(it, "alice", setOf("alice"), emptySet()))
            assertFalse(DiscoveryPolicy.visible(it, "bob", setOf("alice"), emptySet(), emptySet()))
            assertFalse(PostAccessPolicy.sharedPreview(it, "bob", setOf("alice"), emptySet()))
        }
        val video = public.copy(id="clip_1", mediaType="video", mediaUrls=listOf("https://example.com/clip.mp4"))
        assertEquals(listOf(video), DiscoveryPolicy.clips(listOf(video, public, video.copy(id="bad", mediaUrls=emptyList())),
            DiscoveryPolicy.ClipMode.FOLLOWING, "bob", emptySet(), emptySet(), emptySet(), emptySet(), setOf("alice")))
    }
    @Test fun notificationCannotRestoreARevokedOrHiddenPost() {
        val public = post()
        val followed = mapOf("alice" to Timestamp(Date(now - 2000)))
        fun project(p: Post, blocked: Set<String> = emptySet(), hidden: Set<String> = emptySet()) =
            FollowedPostActivity.build("bob", listOf(p), followed, emptySet(), blocked, hidden, emptyMap(), now)
        val notice = project(public).single()
        assertEquals(ActivityPolicy.Destination.POST, ActivityPolicy.destination(notice))
        assertEquals(public.id, notice.targetId)
        assertTrue(project(public.copy(audience="private")).isEmpty())
        assertTrue(project(public, blocked=setOf("alice")).isEmpty())
        assertTrue(project(public, hidden=setOf(public.id)).isEmpty())
        assertTrue(project(public.copy(mediaUrls=emptyList())).isEmpty())
    }
    @Test fun incomingRouteMustMatchTheActualTwoPersonConversation() {
        val chat = ChatThread(id="alice_bob", participantUids=listOf("alice","bob"))
        assertTrue(ChatRoutePolicy.matches(chat,chat.id,"bob","alice"))
        assertFalse(ChatRoutePolicy.matches(chat,chat.id,"bob","carol"))
        assertFalse(ChatRoutePolicy.matches(chat,chat.id,"carol","alice"))
        assertFalse(ChatRoutePolicy.matches(chat,"other","bob","alice"))
        assertFalse(ChatRoutePolicy.matches(chat.copy(participantUids=listOf("bob","bob")),chat.id,"bob","alice"))
        assertFalse(ChatRoutePolicy.matches(chat.copy(participantUids=listOf("alice","bob","carol")),chat.id,"bob","alice"))
        assertFalse(ChatRoutePolicy.matches(null,chat.id,"bob","alice"))
        assertFalse(ChatRoutePolicy.validKeys("bad/id","bob","alice"))
        assertFalse(ChatRoutePolicy.validKeys(chat.id,"bob","bob"))
    }
}
