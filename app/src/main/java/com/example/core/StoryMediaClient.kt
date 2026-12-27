package com.example.core

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object StoryMediaClient {
    private const val ENDPOINT = "https://jazewxhaendzxqqnnxyb.supabase.co/functions/v1/story-media-v2"
    private suspend fun request(id: String, action: String, part: String = "media", file: File? = null, progress: (Float)->Unit = {}): JSONObject {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        val token=FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token ?: error("Sign in again")
        val appCheck = try { FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token } catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){null}
        return withContext(Dispatchers.IO) {
            val c=(URL("$ENDPOINT?action=$action&id=$id&part=$part").openConnection() as HttpURLConnection)
            try {
                c.requestMethod="POST"; c.connectTimeout=15000; c.readTimeout=60000
                c.setRequestProperty("Authorization","Bearer $token")
                if(!appCheck.isNullOrBlank()) c.setRequestProperty("X-Firebase-AppCheck",appCheck)
                if(file!=null) {
                    c.doOutput=true; c.setFixedLengthStreamingMode(file.length()); c.setRequestProperty("Content-Type",if(file.extension=="mp4") "video/mp4" else "image/jpeg")
                    file.inputStream().use { input -> c.outputStream.use { out ->
                        val b=ByteArray(65536); var written=0L
                        while(true) { val n=input.read(b); if(n<0) break; out.write(b,0,n); written+=n; withContext(Dispatchers.Main) { progress(written.toFloat()/file.length()) } }
                    } }
                }
                val status=c.responseCode
                val body=(if(status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                check(status in 200..299) { when(status){
                    401->"Media authentication failed. Sign in again and retry."
                    403,404,410->"Media unavailable or access denied."
                    409->"Media upload incomplete, changed, full or awaiting cleanup. Retry or reset the draft."
                    413->"Media exceeds upload limits."
                    else->"Media service failed ($status). Retry."
                } }
                JSONObject(body)
            } finally { c.disconnect() }
        }
    }
    suspend fun upload(id:String, prepared:PreparedStory, progress:(Float)->Unit) {
        request(id,"upload","media",prepared.media) { progress(it*.9f) }
        request(id,"upload","thumbnail",prepared.thumbnail) { progress(.9f+it*.1f) }
    }
    suspend fun url(id:String, thumbnail:Boolean=false): String = request(id,"read",if(thumbnail) "thumbnail" else "media").getString("url")
    suspend fun uploadPostVideo(id:String,file:File,progress:(Float)->Unit={}) {request(id,"post_upload","media",file,progress)}
    suspend fun resolvePostVideo(reference:String):String {
        CarouselMediaPolicy.parse(reference)?.let { return request(it.postId,"carousel_read","slot-"+it.index).getString("url") }
        val id=PostVideoReference.id(reference)?:return reference
        return request(id,"post_read").getString("url")
    }
    suspend fun removePostVideo(id:String){request(id,"post_delete")}
    suspend fun uploadCarouselSlot(id:String,index:Int,file:File,progress:(Float)->Unit={}) {
        require(index in 0 until CarouselMediaPolicy.MAX_ITEMS)
        request(id,"carousel_upload","slot-"+index,file,progress)
    }
    suspend fun resolveCarouselMedia(reference:String):String {
        val slot=CarouselMediaPolicy.parse(reference)?:error("Invalid carousel reference")
        return request(slot.postId,"carousel_read","slot-"+slot.index).getString("url")
    }
    suspend fun verifyCarousel(id:String){request(id,"carousel_verify")}
    suspend fun removeCarousel(id:String){request(id,"carousel_delete")}
    suspend fun createArchive(id:String){request(id,"archive_create")}
    suspend fun archiveUrl(id:String,thumbnail:Boolean=false):String=request(id,"archive_read",if(thumbnail)"thumbnail" else "media").getString("url")
    suspend fun deleteArchive(id:String){request(id,"archive_delete")}
    suspend fun highlightFromArchive(id:String){request(id,"highlight_from_archive")}
    suspend fun createHighlight(id:String){request(id,"highlight_create")}
    suspend fun highlightUrl(id:String,thumbnail:Boolean=false):String=request(id,"highlight_read",if(thumbnail)"thumbnail" else "media").getString("url")
    suspend fun deleteHighlight(id:String){request(id,"highlight_delete")}
    suspend fun delete(id:String) { request(id,"delete") }
}
