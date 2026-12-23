package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

object MediaUtils {
    private const val DATA_URI_PREFIX = "data:image/jpeg;base64,"

    suspend fun compressUriToDataUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 640,
        quality: Int = 72,
        rotationDegrees: Float = 0f
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected image."))

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sampleSize = 1
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            while (maxSide / sampleSize > maxDimension * 2) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            var bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                ?: return@withContext Result.failure(IllegalStateException("Unsupported image format."))

            val scale = min(1f, maxDimension.toFloat() / max(bitmap.width, bitmap.height).toFloat())
            if (scale < 1f || rotationDegrees != 0f) {
                val matrix = Matrix().apply {
                    if (scale < 1f) postScale(scale, scale)
                    if (rotationDegrees != 0f) postRotate(rotationDegrees)
                }
                val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                if (transformed !== bitmap) bitmap.recycle()
                bitmap = transformed
            }

            var currentQuality = quality
            val out = ByteArrayOutputStream()
            do {
                out.reset()
                bitmap.compress(Bitmap.CompressFormat.JPEG, currentQuality, out)
                currentQuality -= 10
            } while (out.size() > 140_000 && currentQuality >= 30)

            bitmap.recycle()
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            Result.success("$DATA_URI_PREFIX$encoded")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeDataUri(dataUri: String?): Bitmap? {
        if (dataUri.isNullOrBlank() || !dataUri.startsWith("data:image/")) return null
        return try {
            val comma = dataUri.indexOf(',')
            if (comma < 0) return null
            val b64 = dataUri.substring(comma + 1)
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun createCameraImageUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "fy_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun formatRelativeTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "just now"
        val diff = System.currentTimeMillis() - timestampMillis
        if (diff < 0L) return "just now"
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMillis))
        }
    }

    fun formatClockTime(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return ""
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampMillis))
    }

    fun formatDateHeader(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "Today"
        val today = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())
        val target = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(timestampMillis))
        return if (today == target) {
            "Today"
        } else {
            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(timestampMillis))
        }
    }
}
