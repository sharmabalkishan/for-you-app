package com.example.core

/** Compact count labels using the actual stored count. Truncation never rounds up. */
object FeedEngagement {
    fun compact(count: Long): String {
        val value = count.coerceAtLeast(0L)
        val units = listOf(1_000_000_000_000L to "T", 1_000_000_000L to "B", 1_000_000L to "M", 1_000L to "K")
        val (unit, suffix) = units.firstOrNull { value >= it.first } ?: return value.toString()
        val whole = value / unit
        // Keep the largest values readable on small screens.
        if (whole >= 1000L) return "999T+"
        val tenth = (value % unit) / (unit / 10L)
        return if (whole < 100L && tenth > 0L) "$whole.$tenth$suffix" else "$whole$suffix"
    }
}
