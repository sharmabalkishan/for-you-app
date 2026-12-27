package com.example.core

import com.example.data.model.pairDocId
import java.security.MessageDigest

object ChatPushPolicy {
    const val MAX_ATTEMPTS=6
    const val MAX_AGE_MS=24L*60*60*1000
    private val chatIdPattern=Regex("[A-Za-z0-9_-]{1,180}")
    fun validJob(uid:String,chatId:String,messageId:String)=PostLinks.validId(uid)&&chatIdPattern.matches(chatId)&&PostLinks.validId(messageId)
    fun acceptsRecipient(uid:String,sender:String,chatId:String,recipient:String?,messageId:String):Boolean{
        if(!validJob(uid,chatId,messageId)||!PostLinks.validId(sender)||sender==uid)return false
        // Explicit recipient for current relay. Older relay messages lacked this field;
        // only the existing canonical two-user chat ID can establish this fallback.
        return if(!recipient.isNullOrBlank())recipient==uid else chatId==pairDocId(uid,sender)
    }
    fun key(vararg values:String):String=MessageDigest.getInstance("SHA-256")
        .digest(values.joinToString("\u0000").toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it.toInt() and 0xff)}
    fun retryable(code:Int)=code==408||code==429||code in 500..599
    fun canRetry(attempt:Int,created:Long,now:Long)=attempt+1<MAX_ATTEMPTS&&now-created in 0L until MAX_AGE_MS
}
