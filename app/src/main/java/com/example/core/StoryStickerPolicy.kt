package com.example.core

import com.example.data.model.StoryInteractiveSticker
import com.example.data.model.StoryStickerResponse
import com.example.data.model.StoryStickerStats
import java.net.URI

object StoryStickerPolicy {
    val responseKinds=setOf("poll","quiz","question","slider")
    val kinds=responseKinds+setOf("countdown","link")
    private const val MAX_COUNTDOWN_MS=7L*24*60*60*1000
    fun safeHttps(raw:String):String? = try {
        val value=raw.trim()
        val uri=URI(value)
        value.takeIf{value.length<=250 && uri.scheme.equals("https",true) && !uri.host.isNullOrBlank() && uri.userInfo==null && uri.port in listOf(-1,443)}
    }catch(_:Exception){null}
    fun valid(sticker:StoryInteractiveSticker,now:Long?=null):Boolean {
        if(sticker.kind !in kinds || sticker.prompt.isBlank() || sticker.prompt.length>100)return false
        if(sticker.kind in setOf("poll","quiz")){
            if(sticker.options.size !in 2..4 || sticker.options.any{it.isBlank()||it.length>45} || sticker.options.distinct().size!=sticker.options.size)return false
            if(sticker.kind=="quiz" && sticker.correctIndex !in sticker.options.indices)return false
            if(sticker.kind=="poll" && sticker.correctIndex!=-1)return false
        }else if(sticker.options.isNotEmpty() || sticker.correctIndex!=-1)return false
        if(sticker.kind=="link"){if(safeHttps(sticker.url)==null)return false}else if(sticker.url.isNotEmpty())return false
        return if(sticker.kind=="countdown")sticker.endsAtMillis>0 && (now==null || (sticker.endsAtMillis>now && sticker.endsAtMillis-now<=MAX_COUNTDOWN_MS))
            else sticker.endsAtMillis==0L
    }
    fun validResponse(sticker:StoryInteractiveSticker,response:StoryStickerResponse):Boolean =
        response.kind==sticker.kind && when(sticker.kind){
            "poll","quiz"->response.optionIndex in sticker.options.indices && response.text.isEmpty() && response.sliderValue==0
            "question"->response.optionIndex==-1 && response.text.isNotBlank() && response.text.length<=250 && response.sliderValue==0
            "slider"->response.optionIndex==-1 && response.text.isEmpty() && response.sliderValue in 0..100
            else->false
        }
    fun nextStats(before:StoryStickerStats,response:StoryStickerResponse):StoryStickerStats = before.copy(
        total=before.total+1,
        option0=before.option0+(if(response.optionIndex==0)1 else 0),
        option1=before.option1+(if(response.optionIndex==1)1 else 0),
        option2=before.option2+(if(response.optionIndex==2)1 else 0),
        option3=before.option3+(if(response.optionIndex==3)1 else 0),
        sliderSum=before.sliderSum+(if(response.kind=="slider")response.sliderValue else 0)
    )
    fun percentage(stats:StoryStickerStats,index:Int):Int =
        if(stats.total<=0)0 else (100.0*stats.option(index).coerceAtLeast(0L)/stats.total).toInt().coerceIn(0,100)
    fun countdown(end:Long,now:Long):String {
        val seconds=((end-now).coerceAtLeast(0L)+999L)/1000L
        if(seconds==0L)return "Ended"
        return "%02d:%02d:%02d".format(java.util.Locale.ROOT,seconds/3600,(seconds%3600)/60,seconds%60)
    }
}
