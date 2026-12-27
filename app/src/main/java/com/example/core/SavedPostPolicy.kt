package com.example.core

/** Bookmarks are private to the viewer. Unknown or cached markers never authorize a write. */
data class SavedPostRead(val ids:Set<String>?,val generation:Long)
enum class SavedPostPhase { WRITING, CONFIRMING, RETRY }
data class SavedPostAction(val desired:Boolean?,val generation:Long,val phase:SavedPostPhase)
data class SavedPostControl(val saved:Boolean,val enabled:Boolean,val retry:Boolean,val busy:Boolean)

object SavedPostPolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=20_000L

    fun desired(read:SavedPostRead,id:String):Boolean?=read.ids?.let{id !in it}
    fun needsWrite(exists:Boolean,desired:Boolean)=exists!=desired
    fun acknowledged(read:SavedPostRead,id:String,action:SavedPostAction):Boolean {
        val saved=read.ids?.contains(id)?:return false
        return read.generation>=action.generation&&(action.desired==null||saved==action.desired)
    }
    fun pending(action:SavedPostAction)=action.phase!=SavedPostPhase.RETRY
    fun control(read:SavedPostRead,id:String,action:SavedPostAction?,timedOut:Boolean,refreshing:Boolean):SavedPostControl {
        val actual=read.ids?.contains(id)
        if(action!=null&&pending(action))return SavedPostControl(action.desired==true,false,false,true)
        if(refreshing)return SavedPostControl(actual==true,false,false,true)
        if(action?.phase==SavedPostPhase.RETRY)return SavedPostControl(actual==true,true,true,false)
        if(actual==null)return SavedPostControl(false,timedOut,timedOut,!timedOut)
        return SavedPostControl(actual,true,false,false)
    }

    /** Settings uses the same optimistic markers as the feed, never a fabricated empty list. */
    fun displayIds(read:SavedPostRead,actions:Map<String,SavedPostAction>):Set<String>? {
        val ids=read.ids?:return null
        return ids.toMutableSet().apply {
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
