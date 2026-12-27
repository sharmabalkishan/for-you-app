package com.example.core

import com.example.data.model.Post
import org.junit.Assert.*
import org.junit.Test

class CarouselMediaV24Test {
    private val kinds=listOf("image","video","image")
    private val refs=kinds.indices.map { CarouselMediaPolicy.ref("post_1",it) }
    private val post=Post(id="post_1",authorId="alice",audience="public",mediaType="carousel",mediaUrls=refs,mediaKinds=kinds)
    @Test fun mixedRecordRequiresExactOrderedPrivateSlots() {
        assertTrue(FeedMediaPolicy.hasSupportedMedia(post))
        assertTrue(PostAccessPolicy.visible(post,"bob",emptySet(),emptySet(),emptySet()))
        assertEquals(kinds,refs.indices.map{CarouselMediaPolicy.kindAt(post,it)})
        assertTrue(CarouselMediaPolicy.hasVideo(post))
        assertEquals(CarouselMediaPolicy.Slot("post_1",1),CarouselMediaPolicy.parse(refs[1]))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaUrls=refs.reversed())))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(id="other")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaKinds=listOf("image","bad","video"))))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaKinds=emptyList())))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaUrls=refs.take(2))))
        assertFalse(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaType="photo")))
        assertFalse(FeedMediaPolicy.hasSupportedMedia("photo",listOf(refs.first())))
        assertNull(CarouselMediaPolicy.parse("https://foryou.invalid/post-carousel/post_1/01"))
        assertNull(CarouselMediaPolicy.parse("https://foryou.invalid/post-carousel/post_1/1?token=secret"))
        assertNull(CarouselMediaPolicy.parse("https://foryou.invalid/post-carousel/post_1/10"))
        assertNull(CarouselMediaPolicy.parse("https://foryou.invalid/post-carousel/bad/id/1"))
    }
    @Test fun tenItemsAllowedButNoSingleElevenOrText() {
        val all=List(10){if(it%2==0)"image" else "video"}
        val ten=post.copy(mediaKinds=all,mediaUrls=all.indices.map{CarouselMediaPolicy.ref(post.id,it)})
        assertTrue(FeedMediaPolicy.hasSupportedMedia(ten))
        assertFalse(CarouselMediaPolicy.validKinds(all+"image"))
        assertFalse(CarouselMediaPolicy.validKinds(listOf("image")))
        assertFalse(CarouselMediaPolicy.validKinds(listOf("image","text")))
        assertTrue(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaType="photo",mediaKinds=emptyList(),mediaUrls=listOf("https://example.com/photo.jpg"))))
        assertTrue(FeedMediaPolicy.hasSupportedMedia(post.copy(mediaType="video",mediaKinds=emptyList(),mediaUrls=listOf(PostVideoReference.of(post.id)))))
    }
    @Test fun privateFriendsAndBlockedStillUseSharedAccessPolicy() {
        assertFalse(PostAccessPolicy.sharedPreview(post.copy(audience="private"),"alice",emptySet(),emptySet()))
        assertFalse(PostAccessPolicy.accessible(post.copy(audience="friends"),"bob",emptySet(),emptySet()))
        assertTrue(PostAccessPolicy.accessible(post.copy(audience="friends"),"bob",setOf("alice"),emptySet()))
        assertFalse(PostAccessPolicy.accessible(post,"bob",setOf("alice"),setOf("alice")))
    }
    @Test fun onlySettledVisibleVideoPageOwnsPlayback() {
        assertTrue(CarouselMediaPolicy.shouldPlay("video",true,true,1,1))
        assertFalse(CarouselMediaPolicy.shouldPlay("image",true,true,1,1))
        assertFalse(CarouselMediaPolicy.shouldPlay("video",false,true,1,1))
        assertFalse(CarouselMediaPolicy.shouldPlay("video",true,false,1,1))
        assertFalse(CarouselMediaPolicy.shouldPlay("video",true,true,0,1))
        assertEquals(1280 to 720,CarouselMediaPolicy.videoDimensions(1920,1080))
        assertEquals(720 to 1280,CarouselMediaPolicy.videoDimensions(1080,1920))
        assertEquals(800 to 800,CarouselMediaPolicy.videoDimensions(800,800))
    }
}
