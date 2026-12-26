package com.example.data.repository

import com.example.data.model.InboxNote
import com.example.data.model.InboxPreference
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

class InboxRepository(private val db: FirebaseFirestore) {
    fun preferences(uid: String): Flow<Map<String, InboxPreference>> =
        db.collection("users").document(uid).collection("inboxPreferences").snapshots()
            .map { it.toObjects(InboxPreference::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).associateBy { p -> p.id } }

    suspend fun refresh(uid:String){
        db.collection("users").document(uid).collection("inboxPreferences").get(Source.SERVER).await()
    }

    suspend fun preference(uid: String, chatId: String, fields: Map<String, Any>) {
        db.collection("users").document(uid).collection("inboxPreferences").document(chatId)
            .set(fields, SetOptions.merge()).await()
    }

    private fun note(uid: String): Flow<InboxNote?> =
        db.collection("inboxNotes").document(uid).snapshots().map { it.toObject(InboxNote::class.java) }
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) throw cause
                // An expired or revoked note is not readable. Emit absence and
                // retry lazily while the inbox is visible; no duplicate listener.
                emit(null); delay((15_000L * (attempt + 1)).coerceAtMost(120_000L)); true
            }

    fun notes(uid: String, friends: Set<String>): Flow<List<InboxNote>> =
        combine((listOf(uid) + friends.sorted().take(24)).distinct().map(::note)) { values ->
            values.filterNotNull().distinctBy { it.id }.sortedByDescending{it.createdAt?.toDate()?.time?:0L}
        }

    suspend fun publish(uid: String, text: String, track: String, artist: String, audience:String="friends") {
        require(text.isNotBlank() || track.isNotBlank())
        require(audience in setOf("friends","mutual_followers"))
        val ref = db.collection("inboxNotes").document(uid)
        ref.set(mapOf("text" to text.trim().take(60), "track" to track.trim().take(100),
            "artist" to artist.trim().take(100), "audience" to audience, "state" to "draft", "createdAt" to FieldValue.serverTimestamp())).await()
        db.runTransaction { tx ->
            val data = tx.get(ref)
            val created = data.getTimestamp("createdAt") ?: error("Note timestamp not ready")
            check(data.getString("state") == "draft")
            tx.update(ref, mapOf("state" to "active", "expiresAt" to Timestamp(created.seconds + 86400, created.nanoseconds)))
        }.await()
    }

    suspend fun removeNote(uid: String) {
        db.collection("inboxNotes").document(uid).delete().await()
    }
}
