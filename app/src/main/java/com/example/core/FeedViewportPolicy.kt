package com.example.core

data class VisibleFeedItem(val id: String, val offset: Int, val size: Int)

/** Choose one sufficiently visible video card; empty/offscreen cards never autoplay. */
object FeedViewportPolicy {
    fun select(items: List<VisibleFeedItem>, start: Int, end: Int): String? {
        if (end <= start) return null
        return items.mapNotNull { item ->
            if (item.size <= 0) return@mapNotNull null
            val visible = (minOf(end, item.offset + item.size) - maxOf(start, item.offset)).coerceAtLeast(0)
            val portion = visible.toFloat() / minOf(item.size, end - start)
            if (portion >= .60f) item.id to visible else null
        }.maxByOrNull { it.second }?.first
    }
}
