package com.example.core

import com.example.data.model.AppNotification

/** A cached, pending or obsolete snapshot cannot confirm an empty activity list. */
data class ActivityRead<T>(val generation:Int=-1,val value:T?=null,val failed:Boolean=false) {
    fun current(expected:Int):T?=value.takeIf{generation==expected&&!failed}
}
data class ActivitySyncStatus(val ready:Boolean=false,val loading:Boolean=true,val error:String?=null)
object ActivitySyncPolicy {
    const val READ_TIMEOUT_MS=12_000L
    const val WRITE_TIMEOUT_MS=18_000L
    fun <T> snapshot(gen:Int,confirmed:Boolean,value:T)=ActivityRead(gen,if(confirmed)value else null)
    fun status(raw:ActivityRead<List<AppNotification>>,markers:ActivityRead<Map<String,String>>,enabled:Boolean,
        generation:Int,timedOut:Boolean):ActivitySyncStatus{
        val ready=raw.current(generation)!=null&&(!enabled||markers.current(generation)!=null)
        if(ready)return ActivitySyncStatus(ready=true,loading=false)
        val failed=(raw.generation==generation&&raw.failed)||(enabled&&markers.generation==generation&&markers.failed)
        return if(failed||timedOut)ActivitySyncStatus(false,false,"Couldn't confirm activity. Check your connection and retry.")
        else ActivitySyncStatus()
    }
    // A recreated event with a deterministic ID must not be mutated by an old action.
    fun sameEvent(expected:AppNotification,actual:AppNotification):Boolean =
        expected.id==actual.id&&expected.recipientId==actual.recipientId&&expected.actorId==actual.actorId&&
            expected.type==actual.type&&expected.targetId==actual.targetId&&expected.eventId==actual.eventId&&
            expected.createdAt!=null&&expected.createdAt==actual.createdAt
}
