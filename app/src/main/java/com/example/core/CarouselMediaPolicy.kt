package com.example.core

import com.example.data.model.Post
import kotlin.math.roundToInt

/** Ordered, immutable private-storage slots. Never put a signed URL in a post or DM. */
object CarouselMediaPolicy {
    const val TYPE = "carousel"
    const val MAX_ITEMS = 10
    const val MAX_TOTAL_BYTES = 45L * 1024 * 1024
    private const val PREFIX = "https://foryou.invalid/post-carousel/"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,128}")
    data class Slot(val postId: String, val index: Int)

    fun validKinds(kinds: List<String>): Boolean =
        kinds.size in 2..MAX_ITEMS && kinds.all { it == "image" || it == "video" }

    fun ref(postId: String, index: Int): String {
        require(idPattern.matches(postId) && index in 0 until MAX_ITEMS)
        return "$PREFIX$postId/$index"
    }
    fun parse(reference: String): Slot? {
        if (!reference.startsWith(PREFIX)) return null
        val parts = reference.removePrefix(PREFIX).split('/')
        val index = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return if (parts.size == 2 && idPattern.matches(parts[0]) && index in 0 until MAX_ITEMS &&
            parts[1] == index.toString()) Slot(parts[0], index) else null
    }
    fun validRecord(postId: String, urls: List<String>, kinds: List<String>): Boolean =
        idPattern.matches(postId) && validKinds(kinds) && urls.size == kinds.size &&
            urls.indices.all { urls[it] == ref(postId,it) }

    fun kindAt(post: Post, index: Int): String? = when {
        index !in post.mediaUrls.indices -> null
        post.mediaType == TYPE -> post.mediaKinds.getOrNull(index)?.takeIf { it == "image" || it == "video" }
        post.mediaType == "video" -> "video"
        post.mediaType in listOf("photo","image") -> "image"
        else -> null
    }
    fun hasVideo(post: Post) = post.mediaUrls.indices.any { kindAt(post,it) == "video" }
    /** Only the settled video page of the sole visible, unobscured card may own a player. */
    fun shouldPlay(kind: String?, activeCard: Boolean, settled: Boolean, page: Int, settledPage: Int) =
        kind == "video" && activeCard && settled && page == settledPage

    /** Match source aspect; standard-quality short media stays within the free relay budget. */
    fun videoDimensions(width: Int, height: Int, limit: Int = 1280): Pair<Int,Int> {
        require(width > 0 && height > 0 && limit >= 2)
        val scale = minOf(1.0, limit.toDouble() / maxOf(width,height))
        fun even(value: Int) = ((value * scale / 2.0).roundToInt() * 2).coerceIn(2, limit - limit % 2)
        return even(width) to even(height)
    }
}
