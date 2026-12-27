package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Keeps photo selection local until Save, with bounded memory and no storage permission. */
object ProfilePhotoPreparer {
    suspend fun prepare(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth in 1..65536 && bounds.outHeight in 1..65536) {
            "Choose a supported image."
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1280) sample *= 2
        val decoded = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not open photo. Choose it again.")
        var rotated = decoded
        var cropped = decoded
        var scaled = decoded
        try {
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                }
            }.getOrNull()
            val transform = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> transform.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> transform.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> transform.setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { transform.setRotate(90f); transform.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> transform.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { transform.setRotate(-90f); transform.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> transform.setRotate(-90f)
            }
            if (!transform.isIdentity) {
                rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true)
            }
            val side = minOf(rotated.width, rotated.height)
            cropped = Bitmap.createBitmap(rotated, (rotated.width - side) / 2, (rotated.height - side) / 2, side, side)
            val size = minOf(side, 320)
            scaled = Bitmap.createScaledBitmap(cropped, size, size, true)
            val output = ByteArrayOutputStream()
            var quality = 82
            do {
                output.reset()
                check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "Could not prepare photo." }
                quality -= 10
            } while (output.size() > 140000 && quality >= 32)
            check(output.size() <= 140000) { "Photo is too large. Choose another image." }
            "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } finally {
            listOf(decoded, rotated, cropped, scaled).distinct().forEach { if (!it.isRecycled) it.recycle() }
        }
    }
}
