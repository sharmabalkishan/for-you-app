package com.example.core

import com.example.data.model.pairDocId

/** Alert-only identity and freshness checks. Never changes the signaling session or audio. */
object IncomingCallAlertPolicy {
    const val MAX_AGE_MS=75_000L
    const val ALERT_TIMEOUT_MS=60_000L
    fun validRecipient(uid:String,caller:String,chat:String,call:String,recipient:String?):Boolean =
        PostLinks.validId(uid)&&PostLinks.validId(caller)&&uid!=caller&&PostLinks.validId(chat)&&
            PostLinks.validId(call)&&call.startsWith("call_")&&
            (if(recipient.isNullOrBlank())chat==pairDocId(uid,caller) else recipient==uid)
    fun fresh(created:Long,now:Long):Boolean = created>0L&&now-created in -5_000L..MAX_AGE_MS
    fun matchesSession(uid:String,caller:String,chat:String,receiver:String,actualCaller:String,actualChat:String,
        participants:List<String>,kind:String,status:String,created:Long,now:Long):Boolean =
        receiver==uid&&actualCaller==caller&&actualChat==chat&&participants.size==2&&
            participants.toSet()==setOf(uid,caller)&&kind=="audio"&&status=="ringing"&&fresh(created,now)
    fun callerName(name:String?,title:String?,body:String?):String =
        sequenceOf(name,title?.takeUnless{it.equals("Incoming voice call",true)||it.equals("For You",true)},
            body?.takeIf{it.endsWith(" is calling you",true)}?.dropLast(" is calling you".length))
            .map{it.orEmpty().trim()}.firstOrNull{it.isNotBlank()}?.take(100)?:"For You contact"
}
