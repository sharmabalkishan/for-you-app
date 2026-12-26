package com.example.data.repository

import android.util.Log
import com.example.core.ActivityPolicy
import com.example.core.PostLinks
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/** Best-effort only after the underlying action has committed. Rules verify the action document. */
internal object ActivityNotificationWriter {
    suspend fun emit(db: FirebaseFirestore, recipient: String, actor: String, type: String, target: String,
                     event: String = target, actorName: String = "", actorPhoto: String = "") {
        if (recipient == actor || !listOf(recipient, actor, target, event).all(PostLinks::validId)) return
        try {
            val profile = if (actorName.isBlank()) db.collection("directory").document(actor).get().await() else null
            val name = (actorName.ifBlank { profile?.getString("fullName").orEmpty() }).ifBlank { "Someone" }.take(80)
            val photo = if (profile != null) profile.getString("photoUrl").orEmpty() else actorPhoto
            val action = when (type) {
                "follow" -> "started following you"
                "follow_request" -> "requested to follow you"
                "follow_accepted" -> "accepted your follow request"
                "post_like" -> "liked your post"
                "post_comment" -> "commented on your post"
                "comment_reply" -> "replied to your comment"
                "comment_like" -> "liked your comment"
                else -> return
            }
            val id = ActivityPolicy.eventId(type, recipient, actor, target, event)
            db.collection("users").document(recipient).collection("notifications").document(id)
                .set(mapOf("recipientId" to recipient, "actorId" to actor, "actorName" to name,
                    "actorPhotoUrl" to photo.takeIf { it.length <= 350_000 }.orEmpty(), "type" to type,
                    "message" to "$name $action", "targetId" to target, "eventId" to event,
                    "read" to false, "createdAt" to FieldValue.serverTimestamp())).await()
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.d("Activity", "Activity write skipped or deferred: $type", e) }
    }
}
