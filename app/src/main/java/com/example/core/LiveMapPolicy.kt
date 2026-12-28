package com.example.core

import java.util.Locale

/** Explicit, short-lived foreground location sharing. No location history. */
object LiveMapPolicy {
    const val SESSION_MS = 15 * 60_000L
    const val FRESH_MS = 90_000L
    const val POLL_MS = 20_000L
    const val WORLD = "https://www.openstreetmap.org/export/embed.html?bbox=-170%2C-60%2C170%2C75&layer=mapnik"

    data class Point(val latitude: Double, val longitude: Double) {
        fun valid() = latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0
    }

    fun visible(updatedAt: Long, expiresAt: Long, now: Long): Boolean =
        updatedAt <= now + 5_000 && updatedAt >= now - FRESH_MS && expiresAt > now &&
            expiresAt <= updatedAt + SESSION_MS

    /** Only call after an explicit request to view a location on the OSM map. */
    fun embed(point: Point?): String {
        if (point == null || !point.valid()) return WORLD
        val lat = point.latitude.coerceIn(-85.0, 85.0)
        val lon = point.longitude
        fun f(v: Double) = String.format(Locale.US, "%.5f", v)
        val box = listOf((lon - .015).coerceAtLeast(-180.0), (lat - .015).coerceAtLeast(-85.05),
            (lon + .015).coerceAtMost(180.0), (lat + .015).coerceAtMost(85.05)).joinToString("%2C"){f(it)}
        return "https://www.openstreetmap.org/export/embed.html?bbox=$box&layer=mapnik&marker=${f(lat)}%2C${f(lon)}"
    }
}
