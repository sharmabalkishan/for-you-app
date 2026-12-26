package com.example.core

/** Clip boundaries are shared by the UI preview and actual export. */
object StoryClipTrim {
    fun window(durationMs:Long,startMs:Long,lengthMs:Long):Pair<Long,Long> {
        if(durationMs<=0L)return 0L to 0L
        val minLength=minOf(durationMs,1000L)
        val start=startMs.coerceIn(0L,durationMs-minLength)
        val maxLength=minOf(15_000L,durationMs-start)
        return start to (start+lengthMs.coerceIn(minLength,maxLength))
    }
}
