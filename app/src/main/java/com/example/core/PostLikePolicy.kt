package com.example.core

/** Server-confirmed likes and one shared pending action per post. */
data class PostLikeRead(val ids:Set<String>?,val generation:Int)
enum class PostLikePhase { WRITING, CONFIRMING, REFRESHING, RETRY }
data class PostLikeAction(val desired:Boolean?,val count:Long?,val generation:Int,val phase:PostLikePhase)
data class PostLikeControl(val liked:Boolean,val count:Long,val enabled:Boolean,val retry:Boolean)

object PostLikePolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=20_000L
    fun liked(read:PostLikeRead,uid:String):Boolean?=read.ids?.contains(uid)
    fun control(read:PostLikeRead,action:PostLikeAction?,uid:String,storedCount:Long,timedOut:Boolean):PostLikeControl {
        val actual=liked(read,uid)
        if(action!=null){
            val pending=action.phase==PostLikePhase.WRITING||action.phase==PostLikePhase.CONFIRMING
            return PostLikeControl(if(pending)action.desired?:false else actual?:false,
                (if(pending)action.count?:storedCount else storedCount).coerceAtLeast(0L),
                action.phase==PostLikePhase.RETRY,action.phase==PostLikePhase.RETRY)
        }
        return PostLikeControl(actual?:false,storedCount.coerceAtLeast(0L),actual!=null||timedOut,actual==null&&timedOut)
    }
    fun desired(read:PostLikeRead,uid:String,onlyLike:Boolean):Boolean? {
        val current=liked(read,uid)?:return null
        return if(onlyLike){if(current)null else true}else !current
    }
    fun optimisticCount(count:Long,desired:Boolean)=if(desired)count.coerceAtLeast(0L).let{if(it==Long.MAX_VALUE)it else it+1} else (count.coerceAtLeast(0L)-1).coerceAtLeast(0L)
    fun acknowledged(read:PostLikeRead,action:PostLikeAction,uid:String):Boolean {
        val actual=liked(read,uid)?:return false
        return read.generation>=action.generation&&(action.desired==null||actual==action.desired)
    }
}
