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

/** A cache or local pending write is useful for compatibility, not an authoritative inbox read. */
data class InboxSourceSnapshot<T>(val value:T,val confirmed:Boolean)
data class InboxSourceEvent<T>(val generation:Int,val snapshot:InboxSourceSnapshot<T>?=null,val failed:Boolean=false)
data class InboxSourceRead<T>(val latest:T?=null,val verified:T?=null,val generation:Int=0,val fresh:Boolean=false,val failed:Boolean=false){
    fun reduce(event:InboxSourceEvent<T>):InboxSourceRead<T>{
        if(event.generation<generation)return this
        val snap=event.snapshot
        return InboxSourceRead(snap?.value?:latest,if(snap!=null&&snap.confirmed)snap.value else verified,
            event.generation,snap?.confirmed==true,event.failed)
    }
}
data class InboxPreferenceAction(val desired:InboxPreference,val fields:Set<String>,val previousHiddenAt:Timestamp?,val generation:Int){
    fun project(base:InboxPreference):InboxPreference=base.copy(
        pinned=if("pinned" in fields)desired.pinned else base.pinned,
        general=if("general" in fields)desired.general else base.general,
        markedUnread=if("markedUnread" in fields)desired.markedUnread else base.markedUnread,
        hiddenAt=if("hiddenAt" in fields)desired.hiddenAt else base.hiddenAt,
        declinedRequest=if("declinedRequest" in fields)desired.declinedRequest else base.declinedRequest)
    fun acknowledged(actual:InboxPreference):Boolean=fields.all{field->when(field){
        "pinned"->actual.pinned==desired.pinned
        "general"->actual.general==desired.general
        "markedUnread"->actual.markedUnread==desired.markedUnread
        "declinedRequest"->actual.declinedRequest==desired.declinedRequest
        "hiddenAt"->actual.hiddenAt!=null&&actual.hiddenAt!=previousHiddenAt
        else->false
    }}
}
data class InboxViewState(val chats:List<ChatThread>?=null,val preferences:Map<String,InboxPreference>?=null,
    val fresh:Boolean=false,val issue:String?=null){
    val ready:Boolean get()=chats!=null&&preferences!=null
    fun counts(uid:String,blocked:Set<String>):InboxPolicy.Counts =
        if(!ready)InboxPolicy.Counts() else InboxPolicy.counts(chats.orEmpty(),uid,preferences.orEmpty(),blocked)
}
object InboxSyncPolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=18_000L
    val preferenceFields=setOf("pinned","general","markedUnread","hiddenAt","declinedRequest")
    fun view(chats:InboxSourceRead<List<ChatThread>>,prefs:InboxSourceRead<Map<String,InboxPreference>>,
        pending:Map<String,InboxPreferenceAction>,generation:Int,issue:String?):InboxViewState{
        val fresh=chats.fresh&&prefs.fresh&&chats.generation==generation&&prefs.generation==generation
        val data=prefs.verified?.let{confirmed->
            confirmed+pending.mapValues{(id,action)->action.project(confirmed[id]?:InboxPreference(id=id))}
        }
        val problem=if(fresh)null else if(chats.failed||prefs.failed)"Could not sync inbox. Retry." else issue
        return InboxViewState(chats.verified,data,fresh,problem)
    }
}

/** Only a server snapshot may expose a note or confirm that the owner's note is absent. */
enum class NoteReadStatus { LOADING, CONFIRMED, RESTRICTED, FAILED }
data class NoteRead(val status:NoteReadStatus=NoteReadStatus.LOADING,val note:InboxNote?=null){
    val confirmed:Boolean get()=status==NoteReadStatus.CONFIRMED
    fun visible(now:Long):InboxNote?=note?.takeIf{confirmed&&it.active(now)}
}
object InboxNotePolicy {
    const val READ_TIMEOUT_MS=10_000L
    fun read(confirmed:Boolean,note:InboxNote?)=if(confirmed)NoteRead(NoteReadStatus.CONFIRMED,note) else NoteRead()
    fun accessible(note:InboxNote,viewer:String,friends:Set<String>,mutual:Set<String>,blocked:Set<String>,now:Long):Boolean =
        note.active(now)&&note.id !in blocked&&(note.id==viewer||
            (note.audience=="friends"&&note.id in friends)||(note.audience=="mutual_followers"&&note.id in mutual))
    fun sameVersion(expected:InboxNote?,actual:InboxNote?):Boolean =
        expected==actual && (expected==null||expected.createdAt!=null)
    fun samePayload(note:InboxNote,text:String,track:String,artist:String,audience:String):Boolean =
        note.text==text&&note.track==track&&note.artist==artist&&note.audience==audience
}
