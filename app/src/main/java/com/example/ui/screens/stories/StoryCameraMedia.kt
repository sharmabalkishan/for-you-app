package com.example.ui.screens.stories

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.PreparedStory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

internal object StoryCameraMedia {
    private fun cache(ctx:Context,ext:String):File=File.createTempFile("story_camera_",ext,File(ctx.cacheDir,"camera").apply{mkdirs()})
    private fun uri(ctx:Context,file:File)=FileProvider.getUriForFile(ctx,ctx.packageName+".fileprovider",file)
    private fun drawCrop(c:Canvas,b:Bitmap,rect:RectF){
        val factor=max(rect.width()/b.width,rect.height()/b.height)
        val x=rect.centerX()-b.width*factor/2
        val y=rect.centerY()-b.height*factor/2
        c.save();c.clipRect(rect);c.drawBitmap(b,null,RectF(x,y,x+b.width*factor,y+b.height*factor),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG));c.restore()
    }
    private fun decode(ctx:Context,u:Uri):Bitmap {
        if(Build.VERSION.SDK_INT>=28)return ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver,u)){d,i,_->
            val scale=min(1f,1440f/max(i.size.width,i.size.height))
            d.setTargetSize(max(1,(i.size.width*scale).toInt()),max(1,(i.size.height*scale).toInt()));d.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        ctx.contentResolver.openInputStream(u)?.use{BitmapFactory.decodeStream(it,null,bounds)}
        require(bounds.outWidth>0&&bounds.outHeight>0)
        var sample=1;while(max(bounds.outWidth,bounds.outHeight)/sample>1440)sample*=2
        return ctx.contentResolver.openInputStream(u)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Image unavailable")
    }
    suspend fun collage(ctx:Context,images:List<Uri>,columns:Int,rows:Int):Uri=withContext(Dispatchers.IO){
        require(columns*rows==images.size&&images.size in 2..4)
        val file=cache(ctx,".jpg");val b=Bitmap.createBitmap(1080,1920,Bitmap.Config.ARGB_8888)
        try{
            val c=Canvas(b);c.drawColor(android.graphics.Color.WHITE)
            images.forEachIndexed{i,u->
                val photo=decode(ctx,u)
                try{
                    val l=(i%columns)*1080f/columns;val t=(i/columns)*1920f/rows
                    drawCrop(c,photo,RectF(l+2,t+2,l+1080f/columns-2,t+1920f/rows-2))
                }finally{photo.recycle()}
            }
            file.outputStream().use{check(b.compress(Bitmap.CompressFormat.JPEG,86,it))}
            uri(ctx,file)
        }catch(e:Throwable){file.delete();throw e}finally{b.recycle()}
    }

    /** Short original camera clip -> actual forward/reverse MP4 (silent, no imported music). */
    suspend fun boomerang(ctx:Context,source:Uri):Uri=withContext(Dispatchers.IO){
        val w=360;val h=640;val fps=15
        val file=cache(ctx,".mp4").also{it.delete()}
        val retriever=MediaMetadataRetriever();val frames=mutableListOf<Bitmap>()
        var codec:MediaCodec?=null;var muxer:MediaMuxer?=null
        var muxStarted=false
        try{
            retriever.setDataSource(ctx,source)
            val duration=(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L).coerceAtMost(1000L)
            require(duration>=150L){"Hold the camera steady for a moment"}
            for(i in 0 until 10){
                val at=duration*1000L*i/10
                val src=if(Build.VERSION.SDK_INT>=27)retriever.getScaledFrameAtTime(at,MediaMetadataRetriever.OPTION_CLOSEST,360,640)else retriever.getFrameAtTime(at,MediaMetadataRetriever.OPTION_CLOSEST)
                if(src!=null){
                    val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    try{drawCrop(Canvas(out),src,RectF(0f,0f,w.toFloat(),h.toFloat()));frames.add(out)}finally{src.recycle()}
                }
            }
            require(frames.size>=3){"Loop capture was too short"}
            val order=frames+frames.drop(1).dropLast(1).asReversed()
            val encoder=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);codec=encoder
            val format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,w,h).apply{
                setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE,1_400_000);setInteger(MediaFormat.KEY_FRAME_RATE,fps);setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            }
            encoder.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);encoder.start()
            val writer=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);muxer=writer
            val info=MediaCodec.BufferInfo();var track=-1;var frame=0;var eos=false;var done=false
            val pixels=IntArray(w*h);val deadline=System.nanoTime()+30_000_000_000L
            while(!done){
                check(System.nanoTime()<deadline){"Loop encoding timed out"}
                if(!eos){
                    val index=encoder.dequeueInputBuffer(5_000)
                    if(index>=0){
                        val pts=frame*1_000_000L/fps
                        if(frame==order.size){encoder.queueInputBuffer(index,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);eos=true}
                        else{
                            val image=encoder.getInputImage(index)?:error("Device loop encoder unavailable")
                            order[frame].getPixels(pixels,0,w,0,0,w,h)
                            val planes=image.planes
                            require(planes.size==3)
                            for(y in 0 until h)for(x in 0 until w){
                                val px=pixels[y*w+x];val r=(px shr 16)and 255;val g=(px shr 8)and 255;val b=px and 255
                                val l=((66*r+129*g+25*b+128) shr 8)+16
                                planes[0].buffer.put(y*planes[0].rowStride+x*planes[0].pixelStride,l.coerceIn(0,255).toByte())
                                if(x%2==0&&y%2==0){
                                    val u=((-38*r-74*g+112*b+128) shr 8)+128
                                    val v=((112*r-94*g-18*b+128) shr 8)+128
                                    planes[1].buffer.put(y/2*planes[1].rowStride+x/2*planes[1].pixelStride,u.coerceIn(0,255).toByte())
                                    planes[2].buffer.put(y/2*planes[2].rowStride+x/2*planes[2].pixelStride,v.coerceIn(0,255).toByte())
                                }
                            }
                            encoder.queueInputBuffer(index,0,w*h*3/2,pts,0);frame++
                        }
                    }
                }
                val index=encoder.dequeueOutputBuffer(info,10_000)
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    check(!muxStarted);track=writer.addTrack(encoder.outputFormat);writer.start();muxStarted=true
                }else if(index>=0){
                    if(info.size>0&&(info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                        check(muxStarted);val data=encoder.getOutputBuffer(index)?:error("Loop output unavailable")
                        data.position(info.offset);data.limit(info.offset+info.size);writer.writeSampleData(track,data,info)
                    }
                    done=(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0
                    encoder.releaseOutputBuffer(index,false)
                }
            }
            writer.stop();muxStarted=false;writer.release();muxer=null
            check(file.length()>0);uri(ctx,file)
        }catch(e:Throwable){file.delete();throw e}finally{
            try{codec?.stop()}catch(_:Exception){};try{codec?.release()}catch(_:Exception){}
            try{if(muxStarted)muxer?.stop()}catch(_:Exception){};try{muxer?.release()}catch(_:Exception){}
            retriever.release();frames.forEach{it.recycle()}
        }
    }

    /** Export edited story to app-owned public gallery on Android 10+, without broad gallery permission. */
    suspend fun saveToGallery(ctx:Context,prepared:PreparedStory):Uri=withContext(Dispatchers.IO){
        require(Build.VERSION.SDK_INT>=29){"Gallery export requires Android 10 or newer"}
        val video=prepared.type=="video";val ext=if(video)"mp4" else "jpg"
        val collection=if(video)MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val values=ContentValues().apply{
            put(MediaStore.MediaColumns.DISPLAY_NAME,"ForYou_Story_${System.currentTimeMillis()}.$ext")
            put(MediaStore.MediaColumns.MIME_TYPE,if(video)"video/mp4" else "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH,if(video)"Movies/For You" else "Pictures/For You")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val resolver=ctx.contentResolver;val dest=resolver.insert(collection,values)?:error("Gallery unavailable")
        try{
            resolver.openOutputStream(dest)?.use{out->prepared.media.inputStream().use{it.copyTo(out)}}?:error("Gallery unavailable")
            resolver.update(dest,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)
            dest
        }catch(e:Throwable){resolver.delete(dest,null,null);throw e}
    }
}
