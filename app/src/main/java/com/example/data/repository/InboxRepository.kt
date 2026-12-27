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

    /** Owner reads include recoverable private drafts, but never display them as published notes. */
    fun ownNote(uid: String): Flow<UiState<InboxNote?>> {
        fun confirmed(collection: String): Flow<InboxNote?> =
            db.collection(collection).document(uid).snapshots(MetadataChanges.INCLUDE)
                .filter { !it.metadata.isFromCache && !it.metadata.hasPendingWrites() }
                .map { it.toObject(InboxNote::class.java) }
        return combine<InboxNote?, InboxNote?, UiState<InboxNote?>>(confirmed("inboxNotes"), confirmed("inboxNoteDrafts")) { active, staged ->
            val now = Timestamp.now()
            val draft = staged?.takeIf {
                it.state == "draft" && InboxNotePolicy.canResumePrivateDraft(it.createdAt, now)
            }
            // Editing an existing active note never briefly unpublishes it.
            // A pending draft is recoverable when there is no active note.
            val note = active?.takeIf { it.active(now.toDate().time) }
                ?: draft ?: active?.takeIf { it.state == "draft" && InboxNotePolicy.canResume(it.createdAt, now) }
            UiState.Success(note)
        }.catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(ChatSyncPolicy.failure(error, "Your note")))
        }
    }

    fun notes(uid: String, friends: Set<String>): Flow<List<InboxNote>> {
        val peerFlows = friends.filter { it != uid }.sorted().take(24).map(::note)
        if (peerFlows.isEmpty()) return flowOf(emptyList())
        return combine(peerFlows) { values ->
            values.filterNotNull().distinctBy { it.id }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }

    suspend fun publish(uid: String, text: String, track: String, artist: String, audience: String = "friends") {
        val desired = InboxNotePolicy.draft(text, track, artist, audience)
        val ref = db.collection("inboxNotes").document(uid)
        val draftRef = db.collection("inboxNoteDrafts").document(uid)
        fun matches(data: DocumentSnapshot): Boolean =
            data.getString("text") == desired.text &&
                data.getString("track") == desired.track &&
                data.getString("artist") == desired.artist &&
                data.getString("audience") == desired.audience

        // Stage privately so an interrupted edit does not delete the currently public note.
        db.runTransaction { tx ->
            val old = tx.get(draftRef)
            val sameDraft = old.getString("state") == "draft" && matches(old) &&
                InboxNotePolicy.canResumePrivateDraft(old.getTimestamp("createdAt"), Timestamp.now())
            if (!sameDraft) tx.set(draftRef, mapOf(
                "text" to desired.text, "track" to desired.track, "artist" to desired.artist,
                "audience" to desired.audience, "state" to "draft",
                "createdAt" to FieldValue.serverTimestamp()
            ))
            Unit
        }.await()
        // Firestore validates the private draft and consumes it in the same atomic write.
        db.runTransaction { tx ->
            val staged = tx.get(draftRef)
            val existing = tx.get(ref)
            if (!staged.exists()) {
                check(existing.getString("state") == "active" && matches(existing) &&
                    InboxNotePolicy.canResumePrivateDraft(existing.getTimestamp("createdAt"), Timestamp.now())) {
                    "Note changed or was removed on another device. Refresh and try again."
                }
            } else {
                val created = staged.getTimestamp("createdAt") ?: error("Note timestamp not ready")
                check(staged.getString("state") == "draft" && matches(staged)) {
                    "Note changed on another device. Refresh and try again."
                }
                check(InboxNotePolicy.canResumePrivateDraft(created, Timestamp.now())) {
                    "Draft expired. Tap Share again to create a new one."
                }
                tx.set(ref, mapOf(
                    "text" to desired.text, "track" to desired.track, "artist" to desired.artist,
                    "audience" to desired.audience, "state" to "active", "createdAt" to created,
                    "expiresAt" to InboxNotePolicy.expiry(created)
                ))
                tx.delete(draftRef)
            }
            Unit
        }.await()
    }

    suspend fun removeNote(uid: String) {
        // Atomically remove the active note and any staged edit; an interrupted writer cannot resurrect it.
        db.batch().delete(db.collection("inboxNotes").document(uid))
            .delete(db.collection("inboxNoteDrafts").document(uid)).commit().await()
    }
}
