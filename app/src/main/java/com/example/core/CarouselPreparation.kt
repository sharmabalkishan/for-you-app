package com.example.core

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CarouselInput(val uri: Uri, val kind: String)
data class PreparedCarouselItem(val kind: String, val file: File)

/** Prepare only selected local media; no source scraping or external media generation. */
object CarouselPreparation {
    fun selection(context: Context, uris: List<Uri>): List<CarouselInput> {
        require(uris.size in 2..CarouselMediaPolicy.MAX_ITEMS && uris.distinct().size == uris.size) {
            "Choose 2–10 different photos or videos."
        }
        return uris.map { uri ->
            val type = context.contentResolver.getType(uri).orEmpty()
            val kind = when {
                type.startsWith("image/") -> "image"
                type.startsWith("video/") -> "video"
                else -> error("This media type is not supported.")
            }
            CarouselInput(uri,kind)
        }
    }
    private fun photo(context:Context,uri:Uri):File {
        val resolver=context.contentResolver
        var bitmap=if(Build.VERSION.SDK_INT>=28){
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)){decoder,info,_->
                val scale=min(1f,1080f/max(info.size.width,info.size.height))
                decoder.setTargetSize(max(1,(info.size.width*scale).toInt()),max(1,(info.size.height*scale).toInt()))
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }else{
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
            require(bounds.outWidth>0&&bounds.outHeight>0){"Unsupported photo"}
            var sample=1
            while(max(bounds.outWidth,bounds.outHeight)/sample>2160)sample*=2
            resolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}
                ?:error("Could not read photo")
        }
        val output=File.createTempFile("carousel_",".jpg",context.cacheDir)
        try{
            if(Build.VERSION.SDK_INT<28){
                val orientation=runCatching{resolver.openInputStream(uri)?.use{ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)}}.getOrNull()
                val matrix=Matrix().apply{when(orientation){
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL->setScale(-1f,1f)
                    ExifInterface.ORIENTATION_ROTATE_180->setRotate(180f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL->setScale(1f,-1f)
                    ExifInterface.ORIENTATION_TRANSPOSE->{setRotate(90f);postScale(-1f,1f)}
                    ExifInterface.ORIENTATION_ROTATE_90->setRotate(90f)
                    ExifInterface.ORIENTATION_TRANSVERSE->{setRotate(-90f);postScale(-1f,1f)}
                    ExifInterface.ORIENTATION_ROTATE_270->setRotate(-90f)
                }}
                if(!matrix.isIdentity){
                    val rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,matrix,true)
                    if(rotated!==bitmap){bitmap.recycle();bitmap=rotated}
                }
                val scale=min(1f,1080f/max(bitmap.width,bitmap.height))
                if(scale<1f){
                    val scaled=Bitmap.createScaledBitmap(bitmap,max(1,(bitmap.width*scale).toInt()),max(1,(bitmap.height*scale).toInt()),true)
                    if(scaled!==bitmap){bitmap.recycle();bitmap=scaled}
                }
            }
            var quality=88
            do{output.outputStream().use{check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,it))};quality-=8}
            while(output.length()>2L*1024*1024&&quality>=56)
            require(output.length() in 1..2L*1024*1024){"Photo exceeds 2 MB"}
            return output
        }catch(e:Throwable){output.delete();throw e}finally{bitmap.recycle()}
    }
    suspend fun prepare(context: Context, items: List<CarouselInput>, progress: (Float)->Unit): List<PreparedCarouselItem> {
        require(CarouselMediaPolicy.validKinds(items.map { it.kind }))
        val result = mutableListOf<PreparedCarouselItem>()
        var pendingPhoto:File?=null
        try {
            items.forEachIndexed { index,item ->
                val file = if(item.kind=="video") {
                    val clip = StoryMediaProcessor.video(context,item.uri,fill=true,hd=false,preserveAspect=true)
                    clip.thumbnail.delete()
                    clip.media
                } else withContext(Dispatchers.IO) {
                    photo(context,item.uri).also { pendingPhoto=it }
                }
                result.add(PreparedCarouselItem(item.kind,file))
                pendingPhoto=null
                val max = if(item.kind=="video") 15L*1024*1024 else 2L*1024*1024
                require(file.length() in 1..max) { "Media item ${index+1} is too large." }
                require(result.sumOf { it.file.length() } <= CarouselMediaPolicy.MAX_TOTAL_BYTES) {
                    "Carousel exceeds 45 MB. Select fewer or shorter clips."
                }
                progress((index+1).toFloat()/items.size)
            }
            return result
        } catch (e: Throwable) {
            pendingPhoto?.delete()
            result.forEach { it.file.delete() }
            throw e
        }
    }
}
