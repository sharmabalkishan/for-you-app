package com.example.core

import com.example.data.model.AppNotification
import com.example.data.model.Post
import com.google.firebase.Timestamp

/** A read-time projection of the existing, accessible feed. No publisher fan-out. */
object FollowedPostActivity {
    const val WINDOW_MILLIS = 7L * 24 * 60 * 60 * 1000
    const val READ = "read"
    const val DISMISSED = "dismissed"

    fun id(uid: String, postId: String, authorId: String): String =
        "np_" + ActivityPolicy.eventId("new_post", uid, authorId, postId, postId).removePrefix("act_")

    fun isDerived(item: AppNotification, uid: String): Boolean =
        item.type == "new_post" && item.recipientId == uid &&
            PostLinks.validId(item.targetId) && PostLinks.validId(item.actorId) &&
            item.id == id(uid, item.targetId, item.actorId)

    fun build(
        uid: String,
        posts: List<Post>,
        followed: Map<String, Timestamp?>,
        friendIds: Set<String>,
        blocked: Set<String>,
        hidden: Set<String>,
        markers: Map<String, String>,
        nowMillis: Long
    ): List<AppNotification> = posts.asSequence()
        .filter { p ->
            val posted = p.createdAt
            val followedAt = followed[p.authorId]
            p.authorId != uid && PostLinks.validId(p.authorId) && PostLinks.validId(p.id) &&
                p.authorId !in blocked && p.id !in hidden && posted != null && followedAt != null &&
                posted > followedAt && posted.toDate().time in (nowMillis - WINDOW_MILLIS)..nowMillis &&
                (p.audience == "public" || (p.audience == "friends" && p.authorId in friendIds)) &&
                markers[p.id] != DISMISSED && FeedMediaPolicy.hasSupportedMedia(p.mediaType, p.mediaUrls)
        }
        .distinctBy { it.id }
        .map { p ->
            val name = p.authorName.trim().ifBlank { p.authorUsername }.ifBlank { "A followed account" }.take(80)
            AppNotification(
                id = id(uid, p.id, p.authorId), recipientId = uid, actorId = p.authorId,
                actorName = name, actorPhotoUrl = p.authorPhotoUrl, type = "new_post",
                message = "$name shared a new post", targetId = p.id,
                read = markers[p.id] == READ, createdAt = p.createdAt, eventId = p.id
            )
        }.sortedByDescending { it.createdAt }.toList()

    fun merge(stored: List<AppNotification>, projected: List<AppNotification>): List<AppNotification> =
        (stored.filter { it.type != "new_post" } + projected)
            .distinctBy { it.id }.sortedByDescending { it.createdAt }
}
