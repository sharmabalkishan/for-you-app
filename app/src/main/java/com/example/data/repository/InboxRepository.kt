package com.example.data.repository

import com.example.data.model.InboxNote
import com.example.data.model.InboxNotePolicy
import com.example.data.model.NoteRead
import com.example.data.model.NoteReadStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.data.model.InboxPreference
import com.example.data.model.InboxSourceSnapshot
import com.example.data.model.InboxSyncPolicy
import com.google.firebase.firestore.MetadataChanges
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

    fun observeInboxPreferences(uid:String):Flow<InboxSourceSnapshot<Map<String,InboxPreference>>> =
        db.collection("users").document(uid).collection("inboxPreferences").snapshots(MetadataChanges.INCLUDE).map{snap->
            InboxSourceSnapshot(snap.toObjects(InboxPreference::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE).associateBy{it.id},
                !snap.metadata.isFromCache&&!snap.metadata.hasPendingWrites())
        }

    suspend fun refresh(uid:String){
        db.collection("users").document(uid).collection("inboxPreferences").get(Source.SERVER).await()
    }

    suspend fun preference(uid: String, chatId: String, fields: Map<String, Any>) {
        require(fields.isNotEmpty()&&fields.keys.all{it in InboxSyncPolicy.preferenceFields})
        val chat=db.collection("chats").document(chatId)
        val pref=db.collection("users").document(uid).collection("inboxPreferences").document(chatId)
        // Server transaction, not an offline queued write. Only the changed preference fields merge.
        db.runTransaction{tx->
            val thread=tx.get(chat)
            val members=thread.get("participantUids") as? List<*>
            check(members!=null&&members.size==2&&uid in members){"Chat unavailable"}
            if("declinedRequest" in fields){
                check(thread.getString("status")=="request"&&thread.getString("requestedBy")!=uid){"Request no longer pending"}
            }
            tx.set(pref,fields,SetOptions.merge())
            Unit
        }.await()
    }

    private fun note(uid:String,owner:Boolean):Flow<NoteRead> =
        db.collection("inboxNotes").document(uid).snapshots(MetadataChanges.INCLUDE).map{snap->
            val confirmed=!snap.metadata.isFromCache&&!snap.metadata.hasPendingWrites()
            InboxNotePolicy.read(confirmed,if(confirmed)snap.toObject(InboxNote::class.java) else null)
        }.retryWhen{cause,attempt->
            if(cause is CancellationException)throw cause
            val denied=cause is FirebaseFirestoreException&&cause.code==FirebaseFirestoreException.Code.PERMISSION_DENIED
            // Denied peer reads are normal for expired/restricted/draft notes. Never retain content.
            emit(NoteRead(if(denied&&!owner)NoteReadStatus.RESTRICTED else NoteReadStatus.FAILED))
            delay((30_000L*(attempt+1)).coerceAtMost(120_000L))
            true
        }.onStart{emit(NoteRead())}

    fun notesConfirmed(uid:String,peers:Set<String>):Flow<Map<String,NoteRead>>{
        val ids=(listOf(uid)+peers.sorted().take(24)).distinct()
        return combine(ids.map{note(it,it==uid)}){values->ids.zip(values).toMap()}
    }

    suspend fun confirmedNote(uid:String):InboxNote? =
        db.collection("inboxNotes").document(uid).get(Source.SERVER).await().toObject(InboxNote::class.java)

    // Both steps use server transactions. A concurrent edit on another device must not
    // be silently overwritten or activated as if it were this client's draft.
    suspend fun publish(uid:String,text:String,track:String,artist:String,audience:String,expected:InboxNote?) {
        val body=text.trim().take(60);val song=track.trim().take(100);val by=artist.trim().take(100)
        require(body.isNotBlank()||song.isNotBlank())
        require(audience in setOf("friends","mutual_followers"))
        val ref=db.collection("inboxNotes").document(uid)
        db.runTransaction{tx->
            val previous=tx.get(ref).toObject(InboxNote::class.java)
            check(InboxNotePolicy.sameVersion(expected,previous)){"Note changed. Refresh before editing."}
            tx.set(ref,mapOf("text" to body,"track" to song,"artist" to by,"audience" to audience,
                "state" to "draft","createdAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
        val draft=confirmedNote(uid)?:error("Note draft unavailable")
        check(draft.state=="draft"&&InboxNotePolicy.samePayload(draft,body,song,by,audience)){"Note changed. Refresh."}
        db.runTransaction{tx->
            val current=tx.get(ref).toObject(InboxNote::class.java)
            check(InboxNotePolicy.sameVersion(draft,current)){"Note changed. Refresh."}
            val created=draft.createdAt?:error("Note timestamp not ready")
            tx.update(ref,mapOf("state" to "active","expiresAt" to Timestamp(created.seconds+86400,created.nanoseconds)))
            Unit
        }.await()
    }

    suspend fun removeNote(uid:String,expected:InboxNote) {
        val ref=db.collection("inboxNotes").document(uid)
        db.runTransaction{tx->
            val current=tx.get(ref).toObject(InboxNote::class.java)
            check(InboxNotePolicy.sameVersion(expected,current)){"Note changed. Refresh."}
            tx.delete(ref)
            Unit
        }.await()
    }
}
