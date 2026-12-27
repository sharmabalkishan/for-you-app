package com.example.core

import java.util.Locale
import kotlin.math.round

/** One-time foreground location. Do not store precise fix when the user was promised approximation. */
object LocationSharePolicy {
    const val MAX_FIX_AGE_MS = 30_000L
    fun approximate(latitude: Double, longitude: Double): Pair<Double, Double>? {
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        return round(latitude * 1000.0) / 1000.0 to round(longitude * 1000.0) / 1000.0
    }

    fun label(lat: Double, lng: Double): String =
        String.format(Locale.US, "%.3f, %.3f", lat, lng)
}
