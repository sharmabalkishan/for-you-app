package com.example.core

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.transformer.*
import com.example.data.model.StorySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.*

data class StoryOverlay(val text: String, val x: Float = .5f, val y: Float = .48f,
    val scale: Float = 1f, val angle: Float = 0f, val color: Int = Color.WHITE, val pill: Boolean = true)
data class PreparedStory(val media: File, val thumbnail: File, val type: String, val seconds: Int, val width: Int, val height: Int) {
    fun clear() { media.delete(); thumbnail.delete() }
}

@OptIn(UnstableApi::class)
object StoryMediaProcessor {
    private fun cache(ctx: Context, suffix: String) = File.createTempFile("story_", suffix, ctx.cacheDir)
    private fun decode(context: Context, uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val factor = min(1f, 1920f / max(info.size.width, info.size.height))
            decoder.setTargetSize(max(1, (info.size.width * factor).toInt()), max(1, (info.size.height * factor).toInt()))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0) { "Unsupported image" }
        var sample = 1
        while (max(options.outWidth, options.outHeight) / sample > 1920) sample *= 2
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
            ?: error("Unable to decode image")
    }
    private fun drawFit(canvas: Canvas, src: Bitmap, w: Int, h: Int, fill: Boolean, paint: Paint, zoom: Float = 1f, dx: Float = 0f, dy: Float = 0f) {
        val factor = (if (fill) max(w.toFloat()/src.width, h.toFloat()/src.height) else min(w.toFloat()/src.width, h.toFloat()/src.height)) * zoom
        val bw = src.width * factor; val bh = src.height * factor
        val left = (w - bw)/2 + dx*w; val top = (h - bh)/2 + dy*h
        canvas.drawBitmap(src, null, RectF(left, top, left+bw, top+bh), paint)
    }
    private fun canvas(src: Bitmap?, w: Int, h: Int, fill: Boolean, overlays: List<StoryOverlay>, gradient: Pair<Int,Int>, zoom: Float, dx: Float, dy: Float, transparent: Boolean = false): Bitmap {
        val result = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val c = Canvas(result)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if(!transparent) {
            p.shader = LinearGradient(0f,0f,w.toFloat(),h.toFloat(),gradient.first,gradient.second,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w.toFloat(),h.toFloat(),p); p.shader = null
        }
        if (src != null) {
            // A deliberately tiny background texture yields soft bokeh without a costly blur pass.
            val tiny = Bitmap.createScaledBitmap(src, 12, 12, true)
            drawFit(c,tiny,w,h,true,p); if(tiny !== src) tiny.recycle()
            c.drawColor(0x55000000); drawFit(c,src,w,h,fill,p,zoom,dx,dy)
        }
        overlays.take(12).forEach { o ->
            val (x,y) = StorySpec.clampOverlay(o.x,o.y)
            p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            p.textSize = (w*.055f*o.scale.coerceIn(.5f,2.5f))
            val maxWidth = w*.83f
            val lines = o.text.take(120).split("\n").flatMap { line -> line.chunked(24) }.take(6)
            val widest = lines.maxOfOrNull { p.measureText(it) } ?: 1f
            if(widest > maxWidth) p.textSize *= maxWidth/widest
            val lineHeight = p.textSize * 1.24f
            val width = lines.maxOfOrNull { p.measureText(it) } ?: 0f
            val halfW = min(w*.44f, width/2 + w*.025f)
            val halfH = lineHeight * lines.size / 2 + w*.015f
            val cx = (x*w).coerceIn(halfW+w*.055f, max(halfW+w*.055f,w-halfW-w*.055f))
            val cy = (y*h).coerceIn(h*.14f+halfH,max(h*.14f+halfH,h*.82f-halfH))
            c.save(); c.translate(cx,cy); c.rotate(o.angle)
            if(o.pill) { p.color = 0xB8000000.toInt(); c.drawRoundRect(-halfW,-halfH,halfW,halfH,18f,18f,p) }
            p.color = o.color; p.textAlign = Paint.Align.CENTER
            lines.forEachIndexed { i, line -> c.drawText(line,0f,(i-(lines.size-1)/2f)*lineHeight-p.ascent()/2,p) }
            c.restore()
        }
        return result
    }
    private fun jpeg(bitmap: Bitmap, file: File) {
        var quality = 82
        do { file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) }; quality -= 7 }
        while(file.length() > StorySpec.MAX_PHOTO_BYTES && quality >= 54)
        check(file.length() in 1..StorySpec.MAX_PHOTO_BYTES) { "Photo is too large" }
    }
    suspend fun photo(ctx: Context, uri: Uri?, fill: Boolean, overlays: List<StoryOverlay>, gradient: Pair<Int,Int>, zoom: Float, dx: Float, dy: Float, hd: Boolean): PreparedStory = withContext(Dispatchers.IO) {
        val w = if(hd) 1080 else 720; val h = if(hd) 1920 else 1280
        val media = cache(ctx,".jpg"); val thumb = cache(ctx,".jpg")
        try {
            val src = uri?.let { decode(ctx,it) }
            val output = try { canvas(src,w,h,fill,overlays,gradient,zoom,dx,dy) } finally { src?.recycle() }
            try { jpeg(output,media); val t = Bitmap.createScaledBitmap(output,360,640,true); try { jpeg(t,thumb) } finally { t.recycle() } } finally { output.recycle() }
            PreparedStory(media,thumb,if(uri==null) "text" else "image",5,w,h)
        } catch(e: Throwable) { media.delete(); thumb.delete(); throw e }
    }
    suspend fun video(ctx: Context, uri: Uri, fill: Boolean, hd: Boolean, overlays: List<StoryOverlay> = emptyList()): PreparedStory {
        val w = if(hd) 1080 else 720; val h = if(hd) 1920 else 1280
        val duration = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try { r.setDataSource(ctx,uri); r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L } finally { r.release() }
        }
        require(duration > 0) { "Invalid video" }
        val end = min(15_000L,duration)
        val output = cache(ctx,".mp4").also { it.delete() }; val thumb=cache(ctx,".jpg")
        val overlayBitmap = if(overlays.isEmpty()) null else withContext(Dispatchers.Default) {
            canvas(null,w,h,false,overlays,Color.TRANSPARENT to Color.TRANSPARENT,1f,0f,0f,true)
        }
        try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setEndPositionMs(end).build()).build()
                    val presentation=Presentation.createForWidthAndHeight(w,h,if(fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT)
                    val videoEffects=mutableListOf<androidx.media3.common.Effect>(presentation)
                    if(overlayBitmap!=null) videoEffects.add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))))
                    val edited=EditedMediaItem.Builder(item).setFrameRate(30).setEffects(Effects(emptyList(),videoEffects)).build()
                    val transformer=Transformer.Builder(ctx).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object: Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) { if(cont.isActive) cont.resume(Unit) }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if(cont.isActive) cont.resumeWithException(exportException) }
                        }).build()
                    cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() } }
                    try { transformer.start(edited,output.absolutePath) } catch(e: Exception) { if(cont.isActive) cont.resumeWithException(e) }
                }
            }
            return withContext(Dispatchers.IO) {
                require(output.length() in 1..StorySpec.MAX_VIDEO_BYTES) { "Video exceeds 15 MB. Try standard quality." }
                val retriever=MediaMetadataRetriever()
                try {
                    retriever.setDataSource(output.absolutePath)
                    val actual = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: error("Video export failed")
                    require(actual in 1..15_100L) { "Video exceeds 15 seconds" }
                    val encodedWidth=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val encodedHeight=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    val rotation=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                    val displayW=if(rotation%180!=0) encodedHeight else encodedWidth
                    val displayH=if(rotation%180!=0) encodedWidth else encodedHeight
                    require(displayW==w && displayH==h) { "Device could not export the selected story resolution" }
                    val frame=retriever.getFrameAtTime(0) ?: error("No video thumbnail")
                    val t=canvas(frame,360,640,true,emptyList(),Color.BLACK to Color.BLACK,1f,0f,0f)
                    try { jpeg(t,thumb) } finally { t.recycle(); frame.recycle() }
                    PreparedStory(output,thumb,"video",ceil(actual/1000.0).toInt().coerceIn(1,15),w,h)
                } finally { retriever.release() }
            }
        } catch(e: Throwable) { output.delete(); thumb.delete(); throw e }
        finally { overlayBitmap?.recycle() }
    }
}
