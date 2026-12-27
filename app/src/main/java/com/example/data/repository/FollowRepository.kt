package com.example.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.tasks.await

sealed interface ConnectionListState {
    data object Loading:ConnectionListState
    data class Data(val ids:Set<String>,val confirmed:Boolean):ConnectionListState
    data class Failure(val accessDenied:Boolean):ConnectionListState
}

/** Directional social graph; never modifies legacy friendships, chats, or audience permissions. */
class FollowRepository(private val db: FirebaseFirestore) {
    private fun edge(uid: String, field: String, other: String) =
        db.collection("users").document(uid).collection(field).document(other)

    fun connectionList(uid:String,field:String):Flow<ConnectionListState> {
        require(field in setOf("followers","following","followRequests"))
        return db.collection("users").document(uid).collection(field).snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                ConnectionListState.Data(snapshot.documents.map{it.id}.toSet(),
                    !snapshot.metadata.isFromCache&&!snapshot.metadata.hasPendingWrites()) as ConnectionListState
            }.onStart{emit(ConnectionListState.Loading)}.catch{error->
                if(error is CancellationException)throw error
                android.util.Log.w("FollowRepository","Connection list unavailable",error)
                emit(ConnectionListState.Failure(error is FirebaseFirestoreException &&
                    error.code in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED,FirebaseFirestoreException.Code.UNAUTHENTICATED)))
            }
    }

    /** Counts only claim zero when the server has actually confirmed an empty list. */
    fun ids(uid:String,field:String):Flow<Set<String>?> =
        connectionList(uid,field).map{state->(state as? ConnectionListState.Data)?.takeIf{it.confirmed}?.ids}

    /** One listener shared by following navigation and post activity; null timestamps are not eligible. */
    fun followingEdges(uid: String): Flow<Map<String, com.google.firebase.Timestamp?>> =
        db.collection("users").document(uid).collection("following").snapshots().map { snap ->
            snap.documents.associate { doc ->
                doc.id to doc.getTimestamp("createdAt", com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.NONE)
            }
        }

    fun relationship(viewer: String, target: String): Flow<String?> =
        combine(edge(viewer, "following", target).snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE), edge(target, "followRequests", viewer).snapshots(com.google.firebase.firestore.MetadataChanges.INCLUDE)) { follows, request ->
            (if(follows.metadata.isFromCache||request.metadata.isFromCache||follows.metadata.hasPendingWrites()||request.metadata.hasPendingWrites()) null else if (follows.exists()) "following" else if (request.exists()) "requested" else "none") as String?
        }.catch { if(it is CancellationException)throw it;android.util.Log.w("FollowRepository","Relationship unavailable",it);emit("unavailable") }

    private suspend fun safe(action: suspend () -> Unit): Result<Unit> = try {
        action(); Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }

    private data class FollowWrite(val relationship:String,val activity:String?)

    /** Resolve current privacy on the server in the same transaction, not from a stale directory card. */
    suspend fun requestFollow(from:String,to:String):Result<String> {
        return try {
            require(from!=to)
            val following=edge(from,"following",to)
            val follower=edge(to,"followers",from)
            val request=edge(to,"followRequests",from)
            val target=db.collection("directory").document(to)
            val committed=db.runTransaction{tx->
                if(tx.get(following).exists())return@runTransaction FollowWrite("following",null)
                val profile=tx.get(target)
                require(profile.exists()){"Profile unavailable"}
                val privateProfile=profile.getBoolean("privateProfile")?:false
                val pending=tx.get(request).exists()
                if(privateProfile){
                    if(!pending)tx.set(request,mapOf("createdAt" to FieldValue.serverTimestamp()))
                    FollowWrite("requested",if(pending)null else "follow_request")
                }else{
                    val data=mapOf("createdAt" to FieldValue.serverTimestamp())
                    tx.set(following,data);tx.set(follower,data)
                    if(pending)tx.delete(request)
                    FollowWrite("following","follow")
                }
            }.await()
            // A delayed notification must not indefinitely hold an already committed follow action.
            committed.activity?.let{type->withTimeoutOrNull(5_000L){ActivityNotificationWriter.emit(db,to,from,type,from)}}
            Result.success(committed.relationship)
        }catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun follow(from:String,to:String,privateProfile:Boolean):Result<Unit> =
        requestFollow(from,to).map{Unit}

    suspend fun remove(from: String, to: String): Result<Unit> = safe {
        require(from!=to)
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
        if (accepted) withTimeoutOrNull(5_000L){ActivityNotificationWriter.emit(db, requester, owner, "follow_accepted", owner)}
    }
}
