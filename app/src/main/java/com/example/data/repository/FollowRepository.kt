package com.example.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/** Directional social graph; never modifies legacy friendships, chats, or audience permissions. */
class FollowRepository(private val db: FirebaseFirestore) {
    private fun edge(uid: String, field: String, other: String) =
        db.collection("users").document(uid).collection(field).document(other)

    fun ids(uid: String, field: String): Flow<Set<String>?> =
        db.collection("users").document(uid).collection(field).snapshots()
            .map { it.documents.map { doc -> doc.id }.toSet() as Set<String>? }.catch { if(it is CancellationException)throw it;android.util.Log.w("FollowRepository","Connection list unavailable",it);emit(null) }

    /** One listener shared by following navigation and post activity; null timestamps are not eligible. */
    fun followingEdges(uid: String): Flow<Map<String, com.google.firebase.Timestamp?>> =
        db.collection("users").document(uid).collection("following").snapshots().map { snap ->
            snap.documents.associate { doc ->
                doc.id to doc.getTimestamp("createdAt", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.NONE)
            }
        }

    fun relationship(viewer: String, target: String): Flow<String?> =
        combine(edge(viewer, "following", target).snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE), edge(target, "followRequests", viewer).snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE)) { follows, request ->
            (if(follows.metadata.isFromCache||request.metadata.isFromCache) "unavailable" else if (follows.exists()) "following" else if (request.exists()) "requested" else "none") as String?
        }.catch { if(it is CancellationException)throw it;android.util.Log.w("FollowRepository","Relationship unavailable",it);emit("unavailable") }

    private suspend fun safe(action: suspend () -> Unit): Result<Unit> = try {
        action(); Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    suspend fun follow(from: String, to: String, privateProfile: Boolean): Result<Unit> = safe {
        require(from != to)
        val following = edge(from, "following", to)
        val follower = edge(to, "followers", from)
        val request = edge(to, "followRequests", from)
        val activity = db.runTransaction { tx ->
            if (tx.get(following).exists()) return@runTransaction null
            if (privateProfile) {
                if (tx.get(request).exists()) return@runTransaction null
                tx.set(request, mapOf("createdAt" to FieldValue.serverTimestamp()))
                "follow_request"
            } else {
                val pending = tx.get(request).exists()
                val data = mapOf("createdAt" to FieldValue.serverTimestamp())
                tx.set(following, data); tx.set(follower, data)
                if (pending) tx.delete(request)
                "follow"
            }
        }.await()
        activity?.let { ActivityNotificationWriter.emit(db, to, from, it, from) }
    }

    suspend fun remove(from: String, to: String): Result<Unit> = safe {
        val following = edge(from, "following", to)
        val follower = edge(to, "followers", from)
        val request = edge(to, "followRequests", from)
        db.runTransaction { tx ->
            val hasEdge = tx.get(following).exists()
            val pending = tx.get(request).exists()
            if (hasEdge) { tx.delete(following); tx.delete(follower) }
            if (pending) tx.delete(request)
            Unit
        }.await()
    }

    suspend fun respond(owner: String, requester: String, accept: Boolean): Result<Unit> = safe {
        val req = edge(owner, "followRequests", requester)
        val outgoing = edge(requester, "following", owner)
        val incoming = edge(owner, "followers", requester)
        val accepted = db.runTransaction { tx ->
            if (!tx.get(req).exists()) return@runTransaction false
            val exists = tx.get(outgoing).exists()
            if (accept && !exists) {
                val data = mapOf("createdAt" to FieldValue.serverTimestamp())
                tx.set(outgoing, data); tx.set(incoming, data)
            }
            tx.delete(req)
            accept && !exists
        }.await()
        if (accepted) ActivityNotificationWriter.emit(db, requester, owner, "follow_accepted", owner)
    }
}
