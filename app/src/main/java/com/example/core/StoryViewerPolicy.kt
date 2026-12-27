package com.example.core

import kotlin.math.abs

enum class StoryGesture { PREVIOUS, NEXT, PREVIOUS_AUTHOR, NEXT_AUTHOR, CLOSE, INSIGHTS, HOLD }

object StoryViewerPolicy {
    const val LOAD_TIMEOUT_MS = 18_000L

    fun canAdvance(ready:Boolean,paused:Boolean,failed:Boolean):Boolean = ready && !paused && !failed

    /** Advance only by elapsed foreground playback time, not by an assumed frame interval. */
    fun photoProgress(previous:Float,elapsedMs:Long,durationSec:Int):Float {
        val start=if(previous.isFinite())previous.coerceIn(0f,1f) else 0f
        return (start + elapsedMs.coerceAtLeast(0L).toDouble() / (durationSec.coerceAtLeast(1)*1000.0)).toFloat().coerceIn(0f,1f)
    }

    fun videoProgress(positionMs:Long,durationMs:Long):Float =
        if(durationMs<=0L)0f else (positionMs.toDouble()/durationMs).toFloat().coerceIn(0f,1f)

    /** A pending auto-advance from the previous story cannot skip the newly selected one. */
    fun isCurrent(renderedIndex:Int,selectedIndex:Int,leaving:Boolean):Boolean =
        renderedIndex==selectedIndex && !leaving

    // All distances are density-independent; a long press never advances the story.
    fun gesture(dx:Float,dy:Float,xFraction:Float,durationMs:Long,peakTravel:Float):StoryGesture = when {
        abs(dx)>=64f && abs(dx)>abs(dy) -> if(dx<0)StoryGesture.NEXT_AUTHOR else StoryGesture.PREVIOUS_AUTHOR
        dy>=72f && abs(dy)>abs(dx) -> StoryGesture.CLOSE
        dy<=-72f && abs(dy)>abs(dx) -> StoryGesture.INSIGHTS
        durationMs>=300L || peakTravel>=24f -> StoryGesture.HOLD
        xFraction<.5f -> StoryGesture.PREVIOUS
        else -> StoryGesture.NEXT
    }
    fun groupedOrder(size:Int,authors:List<String>):List<Int> =
        if(authors.size!=size || authors.any{it.isBlank()}) (0 until size).toList()
        else (0 until size).groupBy{authors[it]}.values.flatten()
    fun authorRange(authors:List<String>,size:Int,index:Int):IntRange {
        if(size<=0 || index !in 0 until size)return IntRange.EMPTY
        if(authors.size!=size || authors[index].isBlank())return index..index
        var first=index;var last=index
        while(first>0 && authors[first-1]==authors[index])first--
        while(last<size-1 && authors[last+1]==authors[index])last++
        return first..last
    }
    fun authorTarget(authors:List<String>,size:Int,index:Int,delta:Int):Int? {
        val range=authorRange(authors,size,index)
        if(range.isEmpty())return null
        if(delta>0)return (range.last+1).takeIf{it<size}
        if(range.first==0)return null
        return authorRange(authors,size,range.first-1).first
    }
}
