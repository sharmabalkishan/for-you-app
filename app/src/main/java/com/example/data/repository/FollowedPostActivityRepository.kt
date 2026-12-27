package com.example.data.repository

import com.example.core.FollowedPostActivity
import com.example.core.ActivityRead
import com.example.core.ActivitySyncPolicy
import com.google.firebase.firestore.MetadataChanges
import com.example.data.model.AppNotification
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

/** Private, monotonic read/dismiss tombstones. No writes merely for receiving posts. */
class FollowedPostActivityRepository(private val db: FirebaseFirestore) {
    private fun collection(uid: String) = db.collection("users").document(uid).collection("followedPostActivity")
    private fun recent(uid: String) = collection(uid).whereGreaterThanOrEqualTo(
        "postCreatedAt", Timestamp(Date(System.currentTimeMillis() - FollowedPostActivity.WINDOW_MILLIS))
    )
    fun observe(uid: String): Flow<Map<String, String>> = recent(uid).snapshots().map { snap ->
        snap.documents.mapNotNull { doc ->
            doc.getString("state")?.takeIf { it in listOf(FollowedPostActivity.READ, FollowedPostActivity.DISMISSED) }
                ?.let { doc.id to it }
        }.toMap()
    }
    fun observeConfirmed(uid:String,generation:Int):Flow<ActivityRead<Map<String,String>>> =
        recent(uid).snapshots(MetadataChanges.INCLUDE).map{snap->
            val confirmed=!snap.metadata.isFromCache&&!snap.metadata.hasPendingWrites()
            val values=if(confirmed)snap.documents.mapNotNull{doc->
                doc.getString("state")?.takeIf{it in listOf(FollowedPostActivity.READ,FollowedPostActivity.DISMISSED)}?.let{doc.id to it}
            }.toMap() else emptyMap()
            ActivitySyncPolicy.snapshot(generation,confirmed,values)
        }
    suspend fun refresh(uid: String) { recent(uid).get(Source.SERVER).await() }
    suspend fun mark(uid: String, items: List<AppNotification>, dismiss: Boolean) {
        val desired = if (dismiss) FollowedPostActivity.DISMISSED else FollowedPostActivity.READ
        items.asSequence().filter { FollowedPostActivity.isDerived(it, uid) && it.createdAt != null }
            .distinctBy { it.targetId }.toList().chunked(100).forEach { chunk ->
                // Read all documents before any writes. A concurrent dismissal must not be resurrected by mark-read.
                db.runTransaction { tx ->
                    val refs = chunk.map { collection(uid).document(it.targetId) }
                    val previous = refs.map { tx.get(it) }
                    refs.forEachIndexed { index, ref ->
                        val old = previous[index]
                        val state = old.getString("state")
                        if (state != FollowedPostActivity.DISMISSED && state != desired) {
                            tx.set(ref, mapOf(
                                "postCreatedAt" to (old.getTimestamp("postCreatedAt") ?: requireNotNull(chunk[index].createdAt)),
                                "state" to desired, "updatedAt" to FieldValue.serverTimestamp()
                            ))
                        }
                    }
                    Unit
                }.await()
            }
    }
}
