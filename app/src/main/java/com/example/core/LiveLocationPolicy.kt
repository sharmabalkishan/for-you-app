package com.example.core

/** Shared point freshness is bounded independently of local UI navigation and server listener timing. */
object LiveLocationPolicy {
    const val HOUR_MS = 3_600_000L
    const val FRESH_MS = 90_000L

    fun visible(sessionId: String, latitudeE3: Int, longitudeE3: Int, start: Long?, update: Long?, now: Long): Boolean =
        start != null && update != null && sessionId.isNotBlank() &&
            latitudeE3 in -90_000..90_000 && longitudeE3 in -180_000..180_000 &&
            update >= start && now >= update && now < start + HOUR_MS && now < update + FRESH_MS
}
