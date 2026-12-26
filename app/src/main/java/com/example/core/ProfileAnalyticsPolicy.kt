package com.example.core

/** UTC calendar days, independent of device timezone. The rules use server UTC. */
object ProfileAnalyticsPolicy {
    const val DAY_MS = 86_400_000L
    const val DWELL_MS = 1_000L
    fun dayStart(epochMs: Long): Long = Math.floorDiv(epochMs, DAY_MS) * DAY_MS
    fun windowStart(epochMs: Long): Long = dayStart(epochMs) - 29L * DAY_MS
    fun qualifies(offset: Int, size: Int, viewportStart: Int, viewportEnd: Int): Boolean {
        if (size <= 0 || viewportEnd <= viewportStart) return false
        val visible = (minOf(offset.toLong() + size, viewportEnd.toLong()) - maxOf(offset, viewportStart)).coerceAtLeast(0)
        return visible * 2 >= minOf(size.toLong(), viewportEnd.toLong() - viewportStart)
    }
}
