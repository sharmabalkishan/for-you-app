package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.FeedMediaPolicy
import com.example.data.model.Post
import com.example.ui.components.MediaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/** Small, per-process cache. Only composed grid cells request a frame; never create players for them. */
private object ProfileFrames {
    private val workers = Semaphore(2)
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val misses = LruCache<String, Long>(64)
    suspend fun frame(url: String, cacheDir: File): Bitmap? = withContext(Dispatchers.IO) {
        workers.withPermit {
            val carousel=com.example.core.CarouselMediaPolicy.parse(url)!=null
            if (!carousel&&!FeedMediaPolicy.validReference(url, "video")) return@withPermit null
            val key = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
            val managed=carousel||com.example.core.PostVideoReference.id(url)!=null
            if(!managed)cache.get(key)?.let { return@withPermit it }
            if (!managed && System.currentTimeMillis() - (misses.get(key) ?: 0L) < 60_000L) return@withPermit null
            var temp: File? = null
            val retriever = MediaMetadataRetriever()
            try {
                if (url.startsWith("https://")) retriever.setDataSource(com.example.core.StoryMediaClient.resolvePostVideo(url), emptyMap<String, String>())
                else {
                    temp = File.createTempFile("profile-frame-", ".mp4", cacheDir)
                    temp.writeBytes(Base64.decode(url.substringAfter(','), Base64.DEFAULT))
                    retriever.setDataSource(temp.absolutePath)
                }
                val raw = if (Build.VERSION.SDK_INT >= 27)
                    retriever.getScaledFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320)
                else retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                val frame = raw?.let {
                    val ratio = minOf(1f, 320f / maxOf(it.width, it.height))
                    if (ratio == 1f) it else Bitmap.createScaledBitmap(it, (it.width * ratio).toInt().coerceAtLeast(1), (it.height * ratio).toInt().coerceAtLeast(1), true).also { scaled -> if (scaled !== it) it.recycle() }
                }
                if (frame != null && !managed) cache.put(key, frame) else if(frame==null&&!managed)misses.put(key, System.currentTimeMillis())
                frame
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { if(!managed) misses.put(key, System.currentTimeMillis()); null }
            finally { runCatching { retriever.release() }; temp?.delete() }
        }
    }
}

@Composable
internal fun ProfileVideoThumbnail(post: Post, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val url = post.mediaUrls.firstOrNull().orEmpty()
    val supplied = post.thumbnailUrl.takeIf { FeedMediaPolicy.validReference(it, "image") }
    var suppliedFailed by remember(supplied) { mutableStateOf(false) }
    val useFrame = supplied == null || suppliedFailed
    val frame by produceState<Bitmap?>(null, url, useFrame) {
        value = null
        if (useFrame) value = ProfileFrames.frame(url, context.cacheDir)
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            !useFrame && supplied != null && supplied.startsWith("data:image/") ->
                MediaImage(supplied, "Video thumbnail", Modifier.fillMaxSize())
            !useFrame && supplied != null ->
                AsyncImage(supplied, "Video thumbnail", Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { suppliedFailed = true })
            frame != null -> Image(frame!!.asImageBitmap(), "Video thumbnail", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else -> Icon(Icons.Filled.PlayCircleOutline, "Video preview", tint = Color.White, modifier = Modifier.size(32.dp))
        }
    }
}
