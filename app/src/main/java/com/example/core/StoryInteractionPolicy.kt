package com.example.core

/** Null is unknown/unconfirmed, never an unliked story. */
data class StoryHeartRead(val liked:Boolean?,val generation:Long)
enum class StoryHeartPhase { WRITING, CONFIRMING, REFRESHING, RETRY }
data class StoryHeartAction(val desired:Boolean?,val generation:Long,val phase:StoryHeartPhase)
data class StoryHeartControl(val liked:Boolean,val busy:Boolean,val retry:Boolean,val enabled:Boolean)

object StoryInteractionPolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=20_000L
    fun busy(action:StoryHeartAction?):Boolean=action!=null&&action.phase!=StoryHeartPhase.RETRY
    fun desired(read:StoryHeartRead,generation:Long,action:StoryHeartAction?):Boolean? =
        if(action==null&&read.generation==generation)read.liked?.not() else null
    fun confirmed(read:StoryHeartRead,generation:Long,desired:Boolean?):Boolean =
        read.generation==generation&&read.liked!=null&&(desired==null||read.liked==desired)
    fun control(read:StoryHeartRead,action:StoryHeartAction?,ready:Boolean):StoryHeartControl {
        val busy=busy(action)
        val optimistic=action?.takeIf{it.phase==StoryHeartPhase.WRITING||it.phase==StoryHeartPhase.CONFIRMING}?.desired
        val retry=action?.phase==StoryHeartPhase.RETRY||(!busy&&read.liked==null)
        return StoryHeartControl(optimistic?:read.liked?:false,busy,retry,ready&&!busy)
    }
}
