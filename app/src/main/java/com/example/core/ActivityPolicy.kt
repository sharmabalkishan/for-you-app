package com.example.core

import com.example.data.model.AppNotification
import java.security.MessageDigest

/** One stable notification per actor, recipient and logical event, not per delivery attempt. */
object ActivityPolicy {
    enum class Destination { POST, PROFILE, FOLLOW_REQUESTS, FRIEND_REQUESTS, STORY, GAME, UNAVAILABLE }
    fun destination(item: AppNotification): Destination = when (item.type) {
        "like", "comment", "post_like", "post_comment", "comment_like", "comment_reply", "new_post" ->
            if (PostLinks.validId(item.targetId)) Destination.POST else Destination.UNAVAILABLE
        "follow", "follow_accepted", "friend_accepted" ->
            if (PostLinks.validId(item.actorId)) Destination.PROFILE else Destination.UNAVAILABLE
        "follow_request" -> Destination.FOLLOW_REQUESTS
        "friend_request" -> Destination.FRIEND_REQUESTS
        "story_reply", "story_reaction" -> if (PostLinks.validId(item.targetId)) Destination.STORY else Destination.UNAVAILABLE
        "game_invite" -> if (PostLinks.validId(item.targetId)) Destination.GAME else Destination.UNAVAILABLE
        else -> Destination.UNAVAILABLE
    }
    fun eventId(type: String, recipient: String, actor: String, target: String, event: String): String {
        val input = listOf(type, recipient, actor, target, event).joinToString("\u0000")
        return "act_" + MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }
    fun visible(items: List<AppNotification>, uid: String, blocked: Set<String>): List<AppNotification> =
        items.filter { it.recipientId == uid && it.actorId != uid && it.actorId !in blocked && PostLinks.validId(it.id) }
            .distinctBy { it.id }
}
