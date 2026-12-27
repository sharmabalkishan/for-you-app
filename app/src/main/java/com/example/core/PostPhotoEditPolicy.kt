package com.example.core

import kotlin.math.roundToInt

/** Non-destructive settings applied to the retained, initially compressed photo. */
enum class PostPhotoTone(val label: String) {
    ORIGINAL("Original"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("Mono"),
    FADE("Fade")
}

data class PostPhotoEdits(
    val quarterTurns: Int = 0,
    val tone: PostPhotoTone = PostPhotoTone.ORIGINAL
) {
    init { require(quarterTurns in 0..3) }
    val rotationDegrees: Float get() = quarterTurns * 90f
    val isOriginal: Boolean get() = quarterTurns == 0 && tone == PostPhotoTone.ORIGINAL
    fun rotateClockwise() = copy(quarterTurns = (quarterTurns + 1) % 4)
}

/** Same color transform used for the preview JPEG and uploaded JPEG, without network access. */
object PostPhotoTonePolicy {
    fun apply(argb: Int, tone: PostPhotoTone): Int {
        if (tone == PostPhotoTone.ORIGINAL) return argb
        val r = (argb ushr 16) and 255
        val g = (argb ushr 8) and 255
        val b = argb and 255
        val rgb = when (tone) {
            PostPhotoTone.WARM -> rgb(channel(r * 1.10f + 4), channel(g * 1.01f), channel(b * .89f))
            PostPhotoTone.COOL -> rgb(channel(r * .91f), channel(g * 1.01f), channel(b * 1.11f + 4))
            PostPhotoTone.MONO -> {
                val luminance = channel(.2126f * r + .7152f * g + .0722f * b)
                rgb(luminance, luminance, luminance)
            }
            PostPhotoTone.FADE -> rgb(channel(r * .84f + 22f), channel(g * .84f + 22f), channel(b * .84f + 22f))
            PostPhotoTone.ORIGINAL -> error("Handled above")
        }
        return (argb and 0xff000000.toInt()) or rgb
    }

    /** Bulk transform avoids allocating a per-pixel object in the Android renderer. */
    fun applyInPlace(pixels: IntArray, tone: PostPhotoTone) {
        if (tone == PostPhotoTone.ORIGINAL) return
        for (i in pixels.indices) pixels[i] = apply(pixels[i], tone)
    }

    private fun rgb(r: Int, g: Int, b: Int) = (r shl 16) or (g shl 8) or b

    private fun channel(value: Float): Int = value.roundToInt().coerceIn(0, 255)
}
