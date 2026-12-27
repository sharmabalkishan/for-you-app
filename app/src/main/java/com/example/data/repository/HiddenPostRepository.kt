package com.example.data.repository

import com.example.core.PostLinks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class HiddenPostMarker(val postId: String, val hiddenAtMillis: Long)

/** A hidden marker belongs to the owner. Removing it never alters the underlying post. */
class HiddenPostRepository(private val db: FirebaseFirestore) {
    private fun markers(uid: String): com.google.firebase.firestore.CollectionReference {
        require(FirebaseAuth.getInstance().currentUser?.uid == uid) { "Sign in to manage hidden posts." }
        return db.collection("users").document(uid).collection("hiddenPosts")
    }

    fun observe(uid: String): Flow<List<HiddenPostMarker>> =
        markers(uid).snapshots().map { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                if (!PostLinks.validId(doc.id)) null else HiddenPostMarker(
                    doc.id, doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L)
            }.sortedByDescending { it.hiddenAtMillis }
        }

    suspend fun restore(uid: String, postId: String): Result<Unit> = try {
        require(PostLinks.validId(postId)) { "Invalid post." }
        markers(uid).document(postId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
