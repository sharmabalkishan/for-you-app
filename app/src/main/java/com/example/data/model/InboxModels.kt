package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep @IgnoreExtraProperties
data class InboxPreference(
    @DocumentId val id: String = "",
    val pinned: Boolean = false,
    val general: Boolean = false,
    val markedUnread: Boolean = false,
    val hiddenAt: Timestamp? = null,
    val declinedRequest:Boolean=false
)

@Keep @IgnoreExtraProperties
data class InboxNote(
    @DocumentId val id: String = "",
    val text: String = "",
    val track: String = "",
    val artist: String = "",
    val state: String = "draft",
    val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val audience:String="friends"
) {
    fun active(now: Long) = state == "active" && (expiresAt?.toDate()?.time ?: 0L) > now
}

object InboxPolicy {
    val mediaTypes=setOf("photo","video","gif","meme","shared_post","story_reply","story_share")
    fun other(chat:ChatThread,uid:String):String?=
        if(chat.participantUids.size==2&&chat.participantUids.toSet().size==2&&uid in chat.participantUids)
            chat.participantUids.firstOrNull{it!=uid&&it.isNotBlank()} else null
    fun incoming(chat:ChatThread,uid:String)=chat.status=="request"&&chat.requestedBy!=uid&&chat.requestedBy in chat.participantUids
    fun active(chat:ChatThread,uid:String)=chat.status=="active"||(chat.status=="request"&&chat.requestedBy==uid)
    fun declined(chat:ChatThread,uid:String,preference:InboxPreference)=incoming(chat,uid)&&preference.declinedRequest
    fun unread(chat: ChatThread, uid: String, preference: InboxPreference): Long =
        maxOf((chat.unreadCounts[uid] ?: 0L).coerceAtLeast(0L), if (uid in chat.unreadBy || preference.markedUnread) 1L else 0L)

    fun visible(chat: ChatThread, preference: InboxPreference): Boolean =
        (preference.hiddenAt?.toDate()?.time ?: Long.MIN_VALUE) < (chat.updatedAt?.toDate()?.time ?: 0L)

    fun allowed(chat:ChatThread,uid:String,preference:InboxPreference,blocked:Set<String>):Boolean {
        val peer=other(chat,uid)?:return false
        if(peer in blocked||chat.id.isBlank())return false
        // Empty requests created when opening a profile aren't delivered messages.
        if(incoming(chat,uid)&&chat.lastSenderId.isBlank()&&chat.lastMessage.isBlank()&&!preference.declinedRequest)return false
        return declined(chat,uid,preference)||visible(chat,preference)
    }
    fun preview(chat: ChatThread, uid: String, preference: InboxPreference): String {
        val n = unread(chat, uid, preference)
        return if (n >= 4) "4+ new messages" else if (n > 1) "$n new messages"
        else if (chat.lastMessage.isBlank()) "Start a conversation"
        else (if (chat.lastSenderId == uid) "You: " else "") + chat.lastMessage
    }
    fun hasMedia(chat:ChatThread):Boolean{
        if(chat.lastMessageType.isNotBlank()&&chat.lastMessageTypeAt!=null&&chat.lastMessageTypeAt==chat.updatedAt)return chat.lastMessageType in mediaTypes
        // Legacy rows have no typed preview. Only known exact application-generated previews qualify.
        val text=chat.lastMessage.lowercase()
        return text in setOf("sent a photo","shared a video","sent a gif","sent a meme","shared a post","sent a clip","shared a story","replied to your story")||
            text.startsWith("sent a clip by @")
    }
    fun matches(chat:ChatThread,entry:DirectoryEntry?,query:String):Boolean{
        val q=query.trim().removePrefix("@")
        return q.isBlank()||entry?.fullName?.contains(q,true)==true||entry?.username?.contains(q,true)==true||chat.lastMessage.contains(q,true)
    }
    data class Counts(val primary:Long=0,val general:Long=0,val requests:Int=0,val requestUnread:Long=0){
        val total:Int get()=(primary.coerceAtMost(9999)+general.coerceAtMost(9999)+requestUnread.coerceAtMost(9999)).coerceAtMost(9999).toInt()
    }
    fun counts(chats:List<ChatThread>,uid:String,prefs:Map<String,InboxPreference>,blocked:Set<String>):Counts{
        var primary=0L;var general=0L;var requests=0;var requestUnread=0L
        chats.distinctBy{it.id}.forEach{chat->
            val p=prefs[chat.id]?:InboxPreference(id=chat.id)
            if(!allowed(chat,uid,p,blocked)||declined(chat,uid,p))return@forEach
            val n=unread(chat,uid,p).coerceAtMost(9999)
            if(incoming(chat,uid)){requests++;requestUnread+=maxOf(n,1)}
            else if(active(chat,uid)){if(p.general)general+=n else primary+=n}
        }
        return Counts(primary,general,requests,requestUnread)
    }
}
