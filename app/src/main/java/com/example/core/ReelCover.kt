package com.example.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

object ReelCover {
    const val MAX_DATA_URI_CHARS=160_000
    private fun encode(bitmap:Bitmap):String {
        val ratio=minOf(1f,360f/bitmap.width,640f/bitmap.height)
        val reduced=if(ratio==1f)bitmap else Bitmap.createScaledBitmap(bitmap,(bitmap.width*ratio).toInt().coerceAtLeast(1),(bitmap.height*ratio).toInt().coerceAtLeast(1),true)
        try{
            for(quality in listOf(82,70,58,46,34)){
                val bytes=ByteArrayOutputStream().use{out->check(reduced.compress(Bitmap.CompressFormat.JPEG,quality,out));out.toByteArray()}
                val data="data:image/jpeg;base64,"+Base64.encodeToString(bytes,Base64.NO_WRAP)
                if(data.length<=MAX_DATA_URI_CHARS)return data
            }
            error("Cover exceeds the size limit")
        }finally{if(reduced!==bitmap)reduced.recycle()}
    }
    suspend fun fromThumbnail(file:File):String=withContext(Dispatchers.IO){
        val bitmap=BitmapFactory.decodeFile(file.absolutePath)?:error("Cover unavailable")
        try{encode(bitmap)}finally{bitmap.recycle()}
    }
    suspend fun fromRenderedVideo(file:File,timeMs:Long):String=withContext(Dispatchers.IO){
        val r=MediaMetadataRetriever()
        try{
            r.setDataSource(file.absolutePath)
            val duration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:error("Video duration unavailable")
            val seek=timeMs.coerceIn(0L,(duration-50L).coerceAtLeast(0L))*1000L
            val bitmap=(if(Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(seek,MediaMetadataRetriever.OPTION_CLOSEST,360,640)else r.getFrameAtTime(seek,MediaMetadataRetriever.OPTION_CLOSEST))?:error("Cover frame unavailable")
            try{encode(bitmap)}finally{bitmap.recycle()}
        }finally{r.release()}
    }
}
