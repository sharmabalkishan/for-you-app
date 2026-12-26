package com.example.core

import com.example.data.model.ChatThread

/** A notification/route is an identifier, never evidence of conversation membership. */
object ChatRoutePolicy {
    fun validKeys(chatId: String, viewer: String, peer: String): Boolean =
        viewer != peer && PostLinks.validId(chatId) && PostLinks.validId(viewer) && PostLinks.validId(peer)

    fun matches(chat: ChatThread?, chatId: String, viewer: String, peer: String): Boolean =
        validKeys(chatId, viewer, peer) && chat != null && chat.id == chatId &&
            chat.participantUids.size == 2 && chat.participantUids.toSet() == setOf(viewer, peer)
}
