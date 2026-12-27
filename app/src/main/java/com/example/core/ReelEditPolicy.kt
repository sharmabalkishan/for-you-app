package com.example.core

import kotlin.math.ceil
import kotlin.math.floor

enum class ReelAudioMode { ORIGINAL, MUTED, REPLACE }
enum class ReelTextPosition(val y:Float) { TOP(.25f), CENTER(.48f), BOTTOM(.72f) }

data class ReelEditSettings(
    val startMs:Long=0L,
    val lengthMs:Long=15_000L,
    val speed:Float=1f,
    val tone:Int=0,
    val fill:Boolean=true,
    val text:String="",
    val textPosition:ReelTextPosition=ReelTextPosition.BOTTOM,
    val textColor:Int=-1,
    val textPill:Boolean=true,
    val font:Int=0,
    val audioMode:ReelAudioMode=ReelAudioMode.ORIGINAL,
    val audioUri:String="",
    val audioStartMs:Long=0L,
    val audioGain:Float=1f
)

data class ReelClipWindow(val startMs:Long,val endMs:Long,val outputMs:Long,val maxSourceLengthMs:Long)

object ReelEditPolicy {
    const val MAX_OUTPUT_MS=15_000L
    const val DEFAULT_PHOTO_DURATION_MS=5_000L
    /** A still source has no native timeline or sound: duration belongs to the clip. */
    fun photoSettings()=ReelEditSettings(lengthMs=DEFAULT_PHOTO_DURATION_MS,audioMode=ReelAudioMode.MUTED)
    fun photoDuration(durationMs:Long)=durationMs.coerceIn(1_000L,MAX_OUTPUT_MS)
    fun photoEdits(settings:ReelEditSettings)=settings.copy(
        startMs=0L,lengthMs=photoDuration(settings.lengthMs),speed=1f,
        audioMode=if(settings.audioMode==ReelAudioMode.ORIGINAL)ReelAudioMode.MUTED else settings.audioMode
    )
    fun sourceType(mime:String?):String?=when{
        mime?.startsWith("image/",ignoreCase=true)==true->"reel_photo"
        mime?.startsWith("video/",ignoreCase=true)==true->"video"
        else->null
    }
    val speeds=listOf(.5f,1f,1.5f,2f)
    val filters=listOf("Natural","Amber","Cool","Mono","Rose","Forest")
    fun supportedSpeed(speed:Float)=speed in speeds
    fun window(durationMs:Long,startMs:Long,lengthMs:Long,speed:Float):ReelClipWindow {
        require(supportedSpeed(speed)){"Unsupported clip speed"}
        val cap=floor(MAX_OUTPUT_MS*speed.toDouble()).toLong()
        if(durationMs<=0L)return ReelClipWindow(0L,0L,0L,cap)
        val minSource=minOf(durationMs,ceil(1000.0*speed).toLong())
        val start=startMs.coerceIn(0L,durationMs-minSource)
        val length=lengthMs.coerceIn(minSource,minOf(durationMs-start,cap))
        return ReelClipWindow(start,start+length,ceil(length/speed.toDouble()).toLong(),cap)
    }
    fun gain(value:Float):Float = if(value.isFinite())value.coerceIn(0f,1f) else 1f
    fun audioWindow(durationMs:Long,startMs:Long,outputMs:Long):Pair<Long,Long>? {
        if(outputMs<=0L||durationMs<outputMs)return null
        val start=startMs.coerceIn(0L,durationMs-outputMs)
        return start to start+outputMs
    }
    fun ready(durationMs:Long,audioDurationMs:Long,settings:ReelEditSettings):Boolean {
        if(durationMs<=0L||!supportedSpeed(settings.speed))return false
        val clip=window(durationMs,settings.startMs,settings.lengthMs,settings.speed)
        return settings.audioMode!=ReelAudioMode.REPLACE ||
            (settings.audioUri.isNotBlank() && audioWindow(audioDurationMs,settings.audioStartMs,clip.outputMs)!=null)
    }
}
