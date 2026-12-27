package com.example.core

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PostPhotoEditor {
    private const val MAX_DIMENSION = 720
    private const val MAX_JPEG_BYTES = 140_000

    /** Edits start from the retained baseline, never from a previously filtered JPEG. */
    suspend fun render(originalDataUri: String, edits: PostPhotoEdits): String =
        withContext(Dispatchers.IO) {
            if (edits.isOriginal) return@withContext originalDataUri
            var bitmap = MediaUtils.decodeDataUri(originalDataUri)
                ?: error("Could not read this photo.")
            try {
                require(bitmap.width in 1..MAX_DIMENSION && bitmap.height in 1..MAX_DIMENSION) {
                    "Photo is too large to edit. Select it again."
                }
                if (edits.rotationDegrees != 0f) {
                    val matrix = Matrix().apply { postRotate(edits.rotationDegrees) }
                    val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    if (rotated !== bitmap) bitmap.recycle()
                    bitmap = rotated
                }
                if (edits.tone != PostPhotoTone.ORIGINAL) {
                    val width = bitmap.width
                    val height = bitmap.height
                    val pixels = IntArray(width * height)
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    PostPhotoTonePolicy.applyInPlace(pixels, edits.tone)
                    val filtered = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
                    bitmap.recycle()
                    bitmap = filtered
                }
                val out = ByteArrayOutputStream()
                for (quality in 72 downTo 32 step 10) {
                    out.reset()
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) { "Could not export this photo." }
                    if (out.size() <= MAX_JPEG_BYTES) {
                        return@withContext "data:image/jpeg;base64," +
                            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    }
                }
                error("Edited photo exceeds the upload limit. Choose another photo.")
            } finally {
                bitmap.recycle()
            }
        }
}
