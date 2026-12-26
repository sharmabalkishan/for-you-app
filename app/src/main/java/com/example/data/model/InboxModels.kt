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
    val hiddenAt: Timestamp? = null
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
    fun unread(chat: ChatThread, uid: String, preference: InboxPreference): Long =
        maxOf(chat.unreadCounts[uid] ?: 0L, if (uid in chat.unreadBy || preference.markedUnread) 1L else 0L)

    fun visible(chat: ChatThread, preference: InboxPreference): Boolean =
        (preference.hiddenAt?.toDate()?.time ?: Long.MIN_VALUE) < (chat.updatedAt?.toDate()?.time ?: 0L)

    fun preview(chat: ChatThread, uid: String, preference: InboxPreference): String {
        val n = unread(chat, uid, preference)
        return if (n >= 4) "4+ new messages" else if (n > 1) "$n new messages"
        else if (chat.lastMessage.isBlank()) "Start a conversation"
        else (if (chat.lastSenderId == uid) "You: " else "") + chat.lastMessage
    }
}
