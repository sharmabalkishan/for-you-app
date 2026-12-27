package com.example.core

import java.net.URI

/**
 * Existing Firestore posts use photo/video + mediaUrls. A multi-photo post is
 * still "photo" so older clients can read it. Managed carousels have their
 * own ordered-kind and exact slot validation. This validates references, not remote bytes.
 */
object FeedMediaPolicy {
    fun hasSupportedMedia(post: com.example.data.model.Post): Boolean =
        if (post.mediaType == CarouselMediaPolicy.TYPE) CarouselMediaPolicy.validRecord(post.id,post.mediaUrls,post.mediaKinds)
        else post.mediaKinds.isEmpty() && hasSupportedMedia(post.mediaType,post.mediaUrls)

    fun hasSupportedMedia(mediaType: String, urls: List<String>): Boolean = when (mediaType) {
        "photo", "image" -> urls.size in 1..3 && urls.all { validReference(it, "image") }
        "video" -> urls.size == 1 && validReference(urls.single(), "video")
        else -> false
    }

    fun validReference(value: String, kind: String): Boolean {
        if (value.isBlank() || value.length > 350_000 || value.any { it.isWhitespace() }) return false
        if (value.startsWith("https://foryou.invalid/post-carousel/")) return false // exact slots require a Post record
        if (value.startsWith("https://foryou.invalid/post-video/")) return kind=="video" && PostVideoReference.id(value)!=null
        if (value.startsWith("https://")) {
            val uri = runCatching { URI(value) }.getOrNull() ?: return false
            return !uri.host.isNullOrBlank() && uri.userInfo == null
        }
        val comma = value.indexOf(',')
        if (comma < 0) return false
        val header = value.substring(0, comma)
        if (!header.startsWith("data:$kind/") || !header.endsWith(";base64")) return false
        val payload = value.substring(comma + 1)
        return payload.isNotEmpty() && payload.length % 4 == 0 &&
            payload.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' || it == '=' }
    }
}
