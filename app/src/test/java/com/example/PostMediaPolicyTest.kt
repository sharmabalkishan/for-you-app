package com.example

import com.example.data.model.PostMediaPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostMediaPolicyTest {
    @Test fun regularPostsNeedMedia() {
        assertFalse(PostMediaPolicy.canPublish("post", "Caption", "text", emptyList()))
        assertFalse(PostMediaPolicy.hasValidMedia("photo", listOf("")))
        assertFalse(PostMediaPolicy.hasValidMedia("photo", listOf("https://example.com/a.jpg", "")))
        assertFalse(PostMediaPolicy.hasValidMedia("video", listOf("data:image/jpeg;base64,AAAA")))
        assertTrue(PostMediaPolicy.hasValidMedia("photo", listOf("https://example.com/a.jpg", "data:image/jpeg;base64,AAAA")))
        assertTrue(PostMediaPolicy.hasValidMedia("video", listOf("https://example.com/a.mp4")))
    }
    @Test fun separateShayariRemainsAvailableButNotMedia() {
        assertTrue(PostMediaPolicy.canPublish("shayari", "Poem", "text", emptyList()))
        assertFalse(PostMediaPolicy.hasValidMedia("text", emptyList()))
    }
}
