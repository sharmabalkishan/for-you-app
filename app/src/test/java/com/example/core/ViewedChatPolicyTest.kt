package com.example.core

import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.InboxPolicy
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class ViewedChatPolicyTest {
    private val chat = ChatThread(lastMessage="Hello", lastSenderId="peer", updatedAt=Timestamp(200,0), lastMessageTypeAt=Timestamp(200,0))
    private val message = ChatMessage(id="new", senderId="peer", text="Hello", createdAt=Timestamp(200,0))

    @Test fun waitsForMatchingHistory() {
        assertFalse(InboxPolicy.hasViewedLatest(chat, null))
        assertFalse(InboxPolicy.hasViewedLatest(chat, message.copy(createdAt=Timestamp(199,0))))
        assertFalse(InboxPolicy.hasViewedLatest(chat, message.copy(senderId="other")))
        assertTrue(InboxPolicy.hasViewedLatest(chat, message))
    }

    @Test fun legacyMetadataUpdatesDoNotPreventSeen() {
        val legacy = chat.copy(lastMessageTypeAt=null, updatedAt=Timestamp(250,0))
        assertTrue(InboxPolicy.hasViewedLatest(legacy, message))
        assertFalse(InboxPolicy.hasViewedLatest(legacy, message.copy(text="old")))
    }
}
