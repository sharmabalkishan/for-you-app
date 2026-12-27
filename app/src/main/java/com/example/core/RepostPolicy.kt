package com.example.core

/** A repost marker can be a legacy uncounted marker; null means no server confirmation. */
data class RepostRead(val markers:Map<String,Boolean>?,val generation:Long)
enum class RepostPhase { WRITING, CONFIRMING, RETRY }
data class RepostAction(val desired:Boolean?,val count:Long?,val generation:Long,val phase:RepostPhase)
data class RepostControl(val reposted:Boolean,val count:Long,val enabled:Boolean,val retry:Boolean,val busy:Boolean)

object RepostPolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=20_000L
    const val PROFILE_LIMIT=50
    fun desired(read:RepostRead,id:String):Boolean?=read.markers?.let{id !in it}
    fun pending(action:RepostAction)=action.phase!=RepostPhase.RETRY
    fun acknowledged(read:RepostRead,id:String,action:RepostAction):Boolean {
        val actual=read.markers?.containsKey(id)?:return false
        return read.generation>=action.generation&&(action.desired==null||actual==action.desired)
    }
    fun optimisticCount(read:RepostRead,id:String,count:Long,desired:Boolean):Long {
        val value=count.coerceAtLeast(0L)
        return when{
            desired&&read.markers?.containsKey(id)==false->if(value==Long.MAX_VALUE)value else value+1L
            !desired&&read.markers?.get(id)==true->(value-1L).coerceAtLeast(0L)
            else->value
        }
    }
    fun control(read:RepostRead,id:String,action:RepostAction?,count:Long,isPublic:Boolean,timedOut:Boolean,refreshing:Boolean):RepostControl {
        val actual=read.markers?.containsKey(id)
        val stored=count.coerceAtLeast(0L)
        if(!isPublic)return RepostControl(false,stored,false,false,false)
        if(action!=null&&pending(action))return RepostControl(action.desired==true,action.count?:stored,false,false,true)
        if(refreshing)return RepostControl(actual==true,stored,false,false,true)
        if(action?.phase==RepostPhase.RETRY)return RepostControl(actual==true,stored,true,true,false)
        if(actual==null)return RepostControl(false,stored,timedOut,timedOut,!timedOut)
        return RepostControl(actual,stored,true,false,false)
    }
    /** Own Profile shares the pending membership but never invents a confirmed list from cache. */
    fun displayIds(read:RepostRead,actions:Map<String,RepostAction>):Set<String>? {
        val ids=read.markers?.keys?:return null
        return ids.toMutableSet().apply{
            actions.forEach{(id,action)->
                if(pending(action))when(action.desired){
                    true->add(id)
                    false->remove(id)
                    null->Unit
                }
            }
        }
    }
}
