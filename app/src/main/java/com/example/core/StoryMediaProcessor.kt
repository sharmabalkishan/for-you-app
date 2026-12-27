package com.example.core

import android.content.Context
import android.graphics.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.SpeedChangeEffect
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
    val scale: Float = 1f, val angle: Float = 0f, val color: Int = Color.WHITE, val pill: Boolean = true, val font: Int = 0, val alignment: Int = 1)
data class StoryInkPoint(val x:Float,val y:Float)
data class StoryStroke(val points:List<StoryInkPoint>,val color:Int,val width:Float,val brush:String="pen")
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
    private fun canvas(src: Bitmap?, w: Int, h: Int, fill: Boolean, overlays: List<StoryOverlay>, gradient: Pair<Int,Int>, zoom: Float, dx: Float, dy: Float, transparent: Boolean = false, strokes:List<StoryStroke> = emptyList(), tone:Int=0): Bitmap {
        val result = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val c = Canvas(result)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if(!transparent) {
            p.shader = LinearGradient(0f,0f,w.toFloat(),h.toFloat(),gradient.first,gradient.second,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w.toFloat(),h.toFloat(),p); p.shader = null
        }
        if (src != null) {
            p.colorFilter = when(tone){1->ColorMatrixColorFilter(ColorMatrix(floatArrayOf(1.08f,0f,0f,0f,0f,0f,1f,0f,0f,0f,0f,0f,.88f,0f,0f,0f,0f,0f,1f,0f)));2->ColorMatrixColorFilter(ColorMatrix(floatArrayOf(.88f,0f,0f,0f,0f,0f,1f,0f,0f,0f,0f,0f,1.08f,0f,0f,0f,0f,0f,1f,0f)));3->ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(0f)});else->null}
            // A deliberately tiny background texture yields soft bokeh without a costly blur pass.
            val tiny = Bitmap.createScaledBitmap(src, 12, 12, true)
            drawFit(c,tiny,w,h,true,p); if(tiny !== src) tiny.recycle()
            c.drawColor(0x55000000); drawFit(c,src,w,h,fill,p,zoom,dx,dy)
        }
        p.colorFilter=null
        strokes.take(50).forEach { s ->
            val pts=s.points.take(400)
            if(pts.isNotEmpty()){
                val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND;strokeWidth=s.width.coerceIn(.002f,.08f)*w;color=s.color}
                val path=Path().apply{moveTo(pts.first().x*w,pts.first().y*h);pts.drop(1).forEach{lineTo(it.x*w,it.y*h)}}
                if(s.brush=="highlight")ink.alpha=100
                if(s.brush=="neon"){ink.strokeWidth*=2.4f;ink.alpha=100;c.drawPath(path,ink);ink.strokeWidth/=2.4f;ink.color=Color.WHITE}
                if(pts.size==1)c.drawPoint(pts.first().x*w,pts.first().y*h,ink) else c.drawPath(path,ink)
            }
        }
        overlays.take(12).forEach { o ->
            val (x,y) = StorySpec.clampOverlay(o.x,o.y)
            p.typeface = when(o.font){3->Typeface.create("sans-serif-condensed",Typeface.BOLD);4->Typeface.create("cursive",Typeface.NORMAL);5->Typeface.create("sans-serif-light",Typeface.ITALIC);else->Typeface.create(when(o.font){1->Typeface.SERIF;2->Typeface.MONOSPACE;else->Typeface.SANS_SERIF},Typeface.BOLD)}
            p.textSize = (w*.055f*o.scale.coerceIn(.5f,2.5f))
            val maxWidth = w*.83f
            val lines = o.text.take(120).split("\n").flatMap { line -> line.chunked(24) }.take(6)
            val widest = lines.maxOfOrNull { p.measureText(it) } ?: 1f
            if(widest > maxWidth) p.textSize *= maxWidth/widest
            val lineHeight = p.textSize * 1.24f
            val width = lines.maxOfOrNull { p.measureText(it) } ?: 0f
            val halfW = min(w*.44f, width/2 + w*.025f)
            val halfH = lineHeight * lines.size / 2 + w*.015f
            val rad=Math.toRadians(o.angle.toDouble())
            val rotatedW=(abs(cos(rad))*halfW+abs(sin(rad))*halfH).toFloat()
            val rotatedH=(abs(sin(rad))*halfW+abs(cos(rad))*halfH).toFloat()
            val shrink=min(1f,min(w*.44f/max(1f,rotatedW),h*.335f/max(1f,rotatedH)))
            val rw=rotatedW*shrink;val rh=rotatedH*shrink
            val cx = (x*w).coerceIn(rw+w*.055f, max(rw+w*.055f,w-rw-w*.055f))
            val cy = (y*h).coerceIn(h*.14f+rh,max(h*.14f+rh,h*.82f-rh))
            c.save(); c.translate(cx,cy); c.rotate(o.angle);c.scale(shrink,shrink)
            if(o.pill) { p.color = 0xB8000000.toInt(); c.drawRoundRect(-halfW,-halfH,halfW,halfH,18f,18f,p) }
            p.color = o.color; p.textAlign = when(o.alignment){0->Paint.Align.LEFT;2->Paint.Align.RIGHT;else->Paint.Align.CENTER}
            val textX=when(o.alignment){0->-width/2;2->width/2;else->0f}
            lines.forEachIndexed { i, line -> c.drawText(line,textX,(i-(lines.size-1)/2f)*lineHeight-p.ascent()/2,p) }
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
    suspend fun photo(ctx: Context, uri: Uri?, fill: Boolean, overlays: List<StoryOverlay>, gradient: Pair<Int,Int>, zoom: Float, dx: Float, dy: Float, hd: Boolean, strokes:List<StoryStroke> = emptyList(), tone:Int=0): PreparedStory = withContext(Dispatchers.IO) {
        val w = if(hd) 1080 else 720; val h = if(hd) 1920 else 1280
        val media = cache(ctx,".jpg"); val thumb = cache(ctx,".jpg")
        try {
            val src = uri?.let { decode(ctx,it) }
            val output = try { canvas(src,w,h,fill,overlays,gradient,zoom,dx,dy,strokes=strokes,tone=tone) } finally { src?.recycle() }
            try { jpeg(output,media); val t = Bitmap.createScaledBitmap(output,360,640,true); try { jpeg(t,thumb) } finally { t.recycle() } } finally { output.recycle() }
            PreparedStory(media,thumb,if(uri==null) "text" else "image",5,w,h)
        } catch(e: Throwable) { media.delete(); thumb.delete(); throw e }
    }
    private fun volumeEffect(gain:Float):AudioProcessor=GainProcessor(object:GainProcessor.GainProvider{
        override fun getGainFactorAtSamplePosition(samplePosition:Long,sampleRate:Int):Float=ReelEditPolicy.gain(gain)
        override fun isUnityUntil(samplePosition:Long,sampleRate:Int):Long=C.TIME_UNSET
    })
    /** Read the actual source without modifying the user's file. */
    suspend fun photoPoster(ctx:Context,uri:Uri):Bitmap=withContext(Dispatchers.IO){
        val source=decode(ctx,uri)
        try {
            val factor=min(1f,640f/max(source.width,source.height))
            val scaled=Bitmap.createScaledBitmap(source,max(1,(source.width*factor).toInt()),max(1,(source.height*factor).toInt()),true)
            // If the dimensions didn't change, return an independent bitmap.
            if(scaled===source) source.copy(Bitmap.Config.ARGB_8888,false) else scaled
        }finally{source.recycle()}
    }

    /** Normalize a still image to a short-lived JPEG; Media3 generates a playable MP4. */
    suspend fun photoReel(ctx:Context,uri:Uri,settings:ReelEditSettings,overlays:List<StoryOverlay>):PreparedStory {
        val edits=ReelEditPolicy.photoEdits(settings)
        val source=cache(ctx,".jpg")
        try{
            withContext(Dispatchers.IO){
                val bitmap=decode(ctx,uri)
                try{source.outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.JPEG,95,it))}}
                finally{bitmap.recycle()}
            }
            return video(ctx,Uri.fromFile(source),edits.fill,false,overlays=overlays,tone=edits.tone,
                trimLengthMs=edits.lengthMs,originalAudioGain=0f,
                replacementAudio=if(edits.audioMode==ReelAudioMode.REPLACE)Uri.parse(edits.audioUri)else null,
                replacementAudioStartMs=edits.audioStartMs,replacementAudioGain=edits.audioGain,
                stillPhoto=true)
        }finally{source.delete()}
    }
    suspend fun video(ctx: Context, uri: Uri, fill: Boolean, hd: Boolean, overlays: List<StoryOverlay> = emptyList(), strokes:List<StoryStroke> = emptyList(), tone:Int=0, trimStartMs:Long=0L, trimLengthMs:Long=15_000L,
        speed:Float=1f,originalAudioGain:Float=1f,replacementAudio:Uri?=null,replacementAudioStartMs:Long=0L,replacementAudioGain:Float=1f,preserveAspect:Boolean=false,stillPhoto:Boolean=false): PreparedStory {
        require(ReelEditPolicy.supportedSpeed(speed)){"Unsupported clip speed"}
        require(!stillPhoto||speed==1f){"Still photos have a duration, not a speed"}
        data class SourceInfo(val duration:Long,val width:Int,val height:Int,val start:Int,val end:Int,val hasAudio:Boolean)
        val source = withContext(Dispatchers.IO) {
            if(stillPhoto){
                val frame=decode(ctx,uri)
                try { return@withContext SourceInfo(ReelEditPolicy.MAX_OUTPUT_MS,frame.width,frame.height,
                    frame.getPixel(0,0),frame.getPixel(frame.width-1,frame.height-1),false) }
                finally{frame.recycle()}
            }
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx,uri)
                val duration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val rawW=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val rawH=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val rotation=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                val startMs=ReelEditPolicy.window(duration,trimStartMs,trimLengthMs,speed).startMs
                val frame=if(Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(startMs*1000L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,24,24)else null
                val start=frame?.getPixel(0,0)?:0xFF2C2926.toInt()
                val end=frame?.getPixel(frame.width-1,frame.height-1)?:0xFF56504D.toInt()
                frame?.recycle()
                SourceInfo(duration,if(rotation%180!=0)rawH else rawW,if(rotation%180!=0)rawW else rawH,start,end,r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO).equals("yes",true))
            } finally { r.release() }
        }
        val duration=source.duration
        require(duration > 0 && source.width > 0 && source.height > 0) { "Invalid video" }
        val (w,h) = if(preserveAspect) CarouselMediaPolicy.videoDimensions(source.width,source.height)
            else if(hd) 1080 to 1920 else 720 to 1280
        val clip=ReelEditPolicy.window(duration,trimStartMs,trimLengthMs,speed)
        val start=clip.startMs;val end=clip.endMs
        val keepOriginalAudio=!stillPhoto&&replacementAudio==null&&ReelEditPolicy.gain(originalAudioGain)>0f
        val replacementWindow=if(replacementAudio!=null)withContext(Dispatchers.IO){
            val r=MediaMetadataRetriever()
            try {
                r.setDataSource(ctx,replacementAudio)
                require(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO).equals("yes",true)){"Choose an audio file"}
                val audioDuration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L
                ReelEditPolicy.audioWindow(audioDuration,replacementAudioStartMs,clip.outputMs)?:error("Selected audio is shorter than the clip")
            }finally{r.release()}
        }else null
        val output = cache(ctx,".mp4").also { it.delete() }; val thumb=cache(ctx,".jpg")
        val overlayBitmap = if(overlays.isEmpty()&&strokes.isEmpty()&&fill) null else withContext(Dispatchers.Default) {
            val top=canvas(null,w,h,false,overlays,Color.TRANSPARENT to Color.TRANSPARENT,1f,0f,0f,true,strokes=strokes)
            if(fill)top else {
                val bg=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                val c=Canvas(bg);val paint=Paint(Paint.ANTI_ALIAS_FLAG)
                paint.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),source.start,source.end,Shader.TileMode.CLAMP)
                val ratio=min(w.toFloat()/source.width,h.toFloat()/source.height)
                val fw=source.width*ratio;val fh=source.height*ratio
                val left=(w-fw)/2;val topY=(h-fh)/2
                c.drawRect(0f,0f,w.toFloat(),topY,paint)
                c.drawRect(0f,topY+fh,w.toFloat(),h.toFloat(),paint)
                c.drawRect(0f,topY,left,topY+fh,paint)
                c.drawRect(left+fw,topY,w.toFloat(),topY+fh,paint)
                paint.shader=null;c.drawBitmap(top,0f,0f,paint);top.recycle();bg
            }
        }
        try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { cont ->
                    val item = MediaItem.Builder().setUri(uri).apply{
                        if(stillPhoto)setMimeType(MimeTypes.IMAGE_JPEG).setImageDurationMs(clip.outputMs)
                        else setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build())
                    }.build()
                    val presentation=Presentation.createForWidthAndHeight(w,h,if(fill) Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP else Presentation.LAYOUT_SCALE_TO_FIT)
                    val videoEffects=mutableListOf<androidx.media3.common.Effect>()
                    val audioProcessors=mutableListOf<AudioProcessor>()
                    if(speed!=1f){
                        // Media3 1.8 synchronized speed effects. Use video-only effect for muted/silent/replaced clips.
                        if(keepOriginalAudio&&source.hasAudio){
                            val provider=object:SpeedProvider{
                                override fun getSpeed(timeUs:Long)=speed
                                override fun getNextSpeedChangeTimeUs(timeUs:Long)=C.TIME_UNSET
                            }
                            val pair=Effects.createExperimentalSpeedChangingEffect(provider)
                            audioProcessors.add(pair.first);videoEffects.add(pair.second)
                        }else videoEffects.add(SpeedChangeEffect(speed))
                    }
                    if(keepOriginalAudio&&source.hasAudio&&ReelEditPolicy.gain(originalAudioGain)<1f)
                        audioProcessors.add(volumeEffect(originalAudioGain))
                    videoEffects.add(presentation)
                    when(tone){
                        1->videoEffects.add(androidx.media3.effect.RgbAdjustment.Builder().setRedScale(1.08f).setBlueScale(.88f).build())
                        2->videoEffects.add(androidx.media3.effect.RgbAdjustment.Builder().setRedScale(.88f).setBlueScale(1.08f).build())
                        3->videoEffects.add(androidx.media3.effect.RgbFilter.createGrayscaleFilter())
                        4->videoEffects.add(androidx.media3.effect.RgbAdjustment.Builder().setRedScale(1.15f).setGreenScale(.91f).setBlueScale(1.03f).build())
                        5->videoEffects.add(androidx.media3.effect.RgbAdjustment.Builder().setRedScale(.87f).setGreenScale(1.12f).setBlueScale(.91f).build())
                    }
                    if(overlayBitmap!=null) videoEffects.add(OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(overlayBitmap))))
                    val edited=EditedMediaItem.Builder(item).setFrameRate(30).setRemoveAudio(!keepOriginalAudio).setEffects(Effects(audioProcessors,videoEffects)).build()
                    val composition=if(replacementAudio!=null&&replacementWindow!=null){
                        val audioItem=MediaItem.Builder().setUri(replacementAudio).setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(replacementWindow.first).setEndPositionMs(replacementWindow.second).build()).build()
                        val audioEffects=if(ReelEditPolicy.gain(replacementAudioGain)<1f)listOf(volumeEffect(replacementAudioGain))else emptyList()
                        val audioEdited=EditedMediaItem.Builder(audioItem).setRemoveVideo(true).setEffects(Effects(audioEffects,emptyList())).build()
                        Composition.Builder(EditedMediaItemSequence.Builder(edited).build(),EditedMediaItemSequence.Builder(audioEdited).build()).build()
                    }else null
                    val transformer=Transformer.Builder(ctx).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .addListener(object: Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) { if(cont.isActive) cont.resume(Unit) }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) { if(cont.isActive) cont.resumeWithException(exportException) }
                        }).build()
                    cont.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() } }
                    try { if(composition!=null)transformer.start(composition,output.absolutePath)else transformer.start(edited,output.absolutePath) } catch(e: Exception) { if(cont.isActive) cont.resumeWithException(e) }
                }
            }
            return withContext(Dispatchers.IO) {
                require(output.length() in 1..StorySpec.MAX_VIDEO_BYTES) { "Video exceeds 15 MB. Try standard quality." }
                val retriever=MediaMetadataRetriever()
                try {
                    retriever.setDataSource(output.absolutePath)
                    val actual = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: error("Video export failed")
                    require(actual in 1..15_100L) { "Video exceeds 15 seconds" }
                    if(stillPhoto||speed!=1f||replacementAudio!=null)require(abs(actual-clip.outputMs)<=600L){"Edited duration did not match the selected clip"}
                    val outputHasAudio=retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO).equals("yes",true)
                    if(replacementAudio!=null)require(outputHasAudio){"Selected audio could not be exported"}
                    if(!keepOriginalAudio&&replacementAudio==null)require(!outputHasAudio){"Muted clip still has audio"}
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
