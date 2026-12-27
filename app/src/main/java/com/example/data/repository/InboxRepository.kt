package com.example.data.repository

import com.example.data.model.InboxNote
import com.example.data.model.InboxNotePolicy
import com.example.data.model.InboxPreference
import com.example.data.model.UiState
import com.example.core.ChatSyncPolicy
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.MetadataChanges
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
        db.collection("inboxNotes").document(uid).snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                // Do not re-display cached notes without current server audience authorization.
                if (snapshot.metadata.isFromCache) null else snapshot.toObject(InboxNote::class.java)
            }
            .retryWhen { cause, attempt ->
                if (cause is CancellationException) throw cause
                // An expired or revoked note is not readable. Emit absence and
                // retry lazily while the inbox is visible; no duplicate listener.
                emit(null); delay((15_000L * (attempt + 1)).coerceAtMost(120_000L)); true
            }

    /** Unlike inaccessible peer notes, a denied owner read must not look like an empty editor. */
    fun ownNote(uid: String): Flow<UiState<InboxNote?>> =
        db.collection("inboxNotes").document(uid).snapshots(MetadataChanges.INCLUDE)
            .filter { !it.metadata.isFromCache && !it.metadata.hasPendingWrites() }
            .map<DocumentSnapshot, UiState<InboxNote?>> { UiState.Success(it.toObject(InboxNote::class.java)) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(UiState.Error(ChatSyncPolicy.failure(error, "Your note")))
            }

    fun notes(uid: String, friends: Set<String>): Flow<List<InboxNote>> {
        val peerFlows = friends.filter { it != uid }.sorted().take(24).map(::note)
        if (peerFlows.isEmpty()) return flowOf(emptyList())
        return combine(peerFlows) { values ->
            values.filterNotNull().distinctBy { it.id }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    suspend fun publish(uid: String, text: String, track: String, artist: String, audience:String="friends") {
        val draft = InboxNotePolicy.draft(text, track, artist, audience)
        val ref = db.collection("inboxNotes").document(uid)
        val cleaned = draft.text
        val title = draft.track
        val performer = draft.artist
        db.runTransaction { tx ->
            val old = tx.get(ref)
            val oldDraft = old.getString("state") == "draft"
            val sameDraft = oldDraft && InboxNotePolicy.canResume(old.getTimestamp("createdAt"), Timestamp.now()) &&
                old.getString("text") == cleaned &&
                old.getString("track") == title && old.getString("artist") == performer &&
                old.getString("audience") == audience
            // Preserve the same draft on an interrupted retry.
            if (!sameDraft) tx.set(ref, mapOf("text" to cleaned, "track" to title,
                "artist" to performer, "audience" to audience, "state" to "draft",
                "createdAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
        db.runTransaction { tx ->
            val data = tx.get(ref)
            val created = data.getTimestamp("createdAt") ?: error("Note timestamp not ready")
            check(data.getString("state") == "draft" && data.getString("text") == cleaned &&
                data.getString("track") == title && data.getString("artist") == performer &&
                data.getString("audience") == audience) { "Note changed on another device. Refresh and try again." }
            check(InboxNotePolicy.canResume(created, Timestamp.now())) { "Draft expired. Edit it or remove it to create a new note." }
            tx.update(ref, mapOf("state" to "active", "expiresAt" to InboxNotePolicy.expiry(created)))
        }.await()
    }

    suspend fun removeNote(uid: String) {
        db.collection("inboxNotes").document(uid).delete().await()
    }
}
