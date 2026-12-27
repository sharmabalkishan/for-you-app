package com.example.data.repository
import com.example.core.ProfileLinks
import com.example.core.PostLinks
import com.example.core.RepostPolicy
import com.example.data.model.Post
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await

data class RepostMediaRead(val posts:List<Post>,val pending:Int,val unavailable:Int,val limited:Boolean)
private sealed interface RepostSourceRead {
    data object Loading:RepostSourceRead
    data object Unavailable:RepostSourceRead
    data class Available(val post:Post):RepostSourceRead
}

data class ProfileEdit(val name:String,val handle:String,val gender:String,val bio:String,val marital:String,val location:String,val dob:String,val photo:String,val links:List<String>,val whatsapp:String,val category:String)

class ProfileRepository(private val db:FirebaseFirestore){
    private fun user(uid:String)=db.collection("users").document(uid)
    private fun directory(uid:String)=db.collection("directory").document(uid)
    private fun claim(handle:String)=db.collection("profileHandles").document(handle)
    private suspend fun safe(action:suspend ()->Unit):Result<Unit> = try{action();Result.success(Unit)}catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
    suspend fun edit(uid:String,edit:ProfileEdit):Result<Unit> = safe {
        val handle=ProfileLinks.handle(edit.handle)
        require(ProfileLinks.validHandle(handle)){"Username: 2–40 letters, numbers, dots or underscores."}
        val name=edit.name.trim();require(name.length in 1..80){"Enter a name, max 80 characters."}
        val links=edit.links.map{ProfileLinks.safeLink(it)?:error("Use valid https:// links.")}
        require(links.size<=3)
        val phone=ProfileLinks.phone(edit.whatsapp)?:error("Enter WhatsApp number with country code, or https://wa.me/ link.")
        val current=user(uid).get(Source.SERVER).await();check(current.exists()){"Profile unavailable. Retry."}
        val old=current.getString("username").orEmpty()
        // Check legacy directory records as well as atomic claims. Unchanged names remain editable.
        if(handle!=old){
            for(field in listOf("usernameLower","username")){
                val matches=db.collection("directory").whereEqualTo(field,handle).get(Source.SERVER).await()
                check(matches.documents.none{it.id!=uid}){"This username is already taken."}
            }
        }
        val common=mapOf<String,Any>("fullName" to name,"username" to handle,"gender" to edit.gender,"bio" to edit.bio.trim().take(300),
            "maritalStatus" to edit.marital.take(40).ifBlank{"Single"},"location" to edit.location.trim().take(100),"photoUrl" to edit.photo.take(350000),
            "links" to links,"category" to edit.category.trim().take(60),"updatedAt" to FieldValue.serverTimestamp())
        db.runTransaction{tx->
            val snap=tx.get(user(uid));check(snap.getString("username")==old){"Profile changed. Reopen Edit profile."}
            val next=tx.get(claim(handle));val prior=if(old!=handle&&ProfileLinks.validHandle(old))tx.get(claim(old))else null
            if(old!=handle){check(!next.exists()||next.getString("ownerId")==uid){"This username is already taken."}
                if(!next.exists())tx.set(claim(handle),mapOf("ownerId" to uid,"createdAt" to FieldValue.serverTimestamp()))
                if(prior?.getString("ownerId")==uid)tx.delete(claim(old))
            }
            tx.update(user(uid),common+mapOf("dateOfBirth" to edit.dob.take(30),"whatsappPhone" to phone))
            tx.update(directory(uid),common+mapOf("usernameLower" to handle,"fullNameLower" to name.lowercase()))
            Unit
        }.await()
    }
    suspend fun saveBanners(uid:String,items:List<String>):Result<Unit> = safe{
        val values=items.map{it.trim()}.filter{it.isNotEmpty()}.distinct();require(values.size<=3&&values.all{it.length<=80}){"Maximum 3 banners, 80 characters each."}
        val data=mapOf("banners" to values,"updatedAt" to FieldValue.serverTimestamp())
        db.batch().update(user(uid),data).update(directory(uid),data).commit().await()
    }
    fun observePins(uid:String):Flow<List<String>?> = db.collection("profilePins").document(uid).snapshots()
        .map { doc -> ((doc.get("postIds") as? List<*>)?.filterIsInstance<String>().orEmpty().take(3)) as List<String>? }
        .catch{if(it is CancellationException)throw it;emit(null)}
    suspend fun setPin(uid:String,post:Post,desired:Boolean):Result<Unit> = safe{
        require(post.authorId==uid && PostLinks.validId(post.id) && (!desired||post.audience=="public")){"Only your public posts can be pinned."}
        val ref=db.collection("profilePins").document(uid)
        db.runTransaction{tx->
            val current=(tx.get(ref).get("postIds") as? List<*>)?.filterIsInstance<String>().orEmpty().distinct()
            val next=if(desired)listOf(post.id)+current.filter{it!=post.id}else current.filter{it!=post.id}
            require(next.size<=3){"Unpin one of your three posts first."}
            tx.set(ref,mapOf("postIds" to next,"updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
    }
    suspend fun clearPins(uid:String):Result<Unit> = safe{
        db.collection("profilePins").document(uid).delete().await()
    }
    private fun readPosts(query:com.google.firebase.firestore.Query):Flow<List<Post>> = query.limit(100).snapshots().map{snap->snap.documents.mapNotNull{runCatching{it.toObject(Post::class.java)}.getOrNull()}}.catch{if(it is CancellationException)throw it;emit(emptyList())}
    fun observeProfilePosts(viewer:String,author:String,isFriend:Boolean):Flow<List<Post>>{
        val base=db.collection("posts").whereEqualTo("authorId",author)
        if(viewer==author)return readPosts(base)
        val public=readPosts(base.whereEqualTo("audience","public"))
        return if(isFriend)combine(public,readPosts(base.whereEqualTo("audience","friends"))){a,b->a+b}else public
    }
    fun observeTagged(uid:String,viewer:String):Flow<List<Post>>{
        val base=db.collection("posts").whereArrayContains("taggedUserIds",uid)
        // Friends-only tagged media is already supplied by the verified friend-scoped feed.
        // Never issue an unrestricted friends-only query from the profile tab.
        return combine(readPosts(base.whereEqualTo("audience","public")),readPosts(base.whereEqualTo("authorId",viewer))){a,b->(a+b).distinctBy{it.id}}
    }
    /** Both private-owner and public-profile reads reject cached or pending markers. */
    fun observeConfirmedRepostMarkers(uid:String):Flow<Map<String,Boolean>?> =
        user(uid).collection("reposts").snapshots(MetadataChanges.INCLUDE)
            .map{snap->if(snap.metadata.isFromCache||snap.metadata.hasPendingWrites())null
                else snap.documents.associate{it.id to (it.getBoolean("counted")==true)}}
            .catch{if(it is CancellationException)throw it;android.util.Log.w("ProfileRepository","Could not sync repost markers",it);emit(null)}
    fun repostIds(uid:String):Flow<Set<String>?> = observeConfirmedRepostMarkers(uid).map{it?.keys}
    /** Explicit desired state makes retries and concurrent taps idempotent. */
    suspend fun setRepost(uid:String,post:Post,desired:Boolean):Result<Unit> = safe{
        require(PostLinks.validId(post.id)&&post.audience=="public"){"Only public posts can be reposted."}
        val mark=user(uid).collection("reposts").document(post.id)
        val source=db.collection("posts").document(post.id)
        db.runTransaction{tx->
            val existing=tx.get(mark)
            if(existing.exists()==desired)return@runTransaction Unit
            // Old markers weren't counted: remove them without touching a newer user's count.
            if(!desired && existing.getBoolean("counted")!=true){
                tx.delete(mark)
                return@runTransaction Unit
            }
            val item=tx.get(source)
            check(item.exists()&&item.getString("audience")=="public"){"Post isn't available for reposting."}
            val count=(item.getLong("repostCount")?:0L).coerceAtLeast(0L)
            if(desired)tx.set(mark,mapOf("createdAt" to FieldValue.serverTimestamp(),"counted" to true))
            else tx.delete(mark)
            tx.update(source,mapOf("repostCount" to (if(desired)count+1L else (count-1L).coerceAtLeast(0L)),"updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
    }
    // Compatibility for existing callers; feed and share sheet pass an explicit desired state.
    suspend fun toggleRepost(uid:String,post:Post):Result<Unit> = safe {
        val marker=user(uid).collection("reposts").document(post.id).get().await()
        setRepost(uid,post,!marker.exists()).getOrThrow()
    }
    /** A cached source must never bypass deletion, a privacy change or a blocked-user read rule. */
    fun observeRepostMedia(ids:Set<String>):Flow<RepostMediaRead> {
        val limited=ids.size>RepostPolicy.PROFILE_LIMIT
        val flows=ids.take(RepostPolicy.PROFILE_LIMIT).map{id->
            if(!PostLinks.validId(id))flowOf<RepostSourceRead>(RepostSourceRead.Unavailable)
            else db.collection("posts").document(id).snapshots(MetadataChanges.INCLUDE)
                .map<DocumentSnapshot,RepostSourceRead>{snap->
                    if(snap.metadata.isFromCache||snap.metadata.hasPendingWrites())RepostSourceRead.Loading
                    else {
                        val post=runCatching{snap.toObject(Post::class.java)}.getOrNull()
                        if(post!=null&&post.audience=="public")RepostSourceRead.Available(post)else RepostSourceRead.Unavailable
                    }
                }.onStart{emit(RepostSourceRead.Loading)}
                .catch{error->
                    if(error is CancellationException)throw error
                    val code=(error as? FirebaseFirestoreException)?.code
                    emit(if(code==FirebaseFirestoreException.Code.PERMISSION_DENIED||code==FirebaseFirestoreException.Code.NOT_FOUND)
                        RepostSourceRead.Unavailable else RepostSourceRead.Loading)
                }
        }
        return if(flows.isEmpty())flowOf(RepostMediaRead(emptyList(),0,0,limited))
        else combine(flows){states->
            RepostMediaRead(states.filterIsInstance<RepostSourceRead.Available>().map{it.post},
                states.count{it==RepostSourceRead.Loading},states.count{it==RepostSourceRead.Unavailable},limited)
        }
    }
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observeReposts(uid:String):Flow<List<Post>> = repostIds(uid).flatMapLatest{ids->
        if(ids==null)flowOf(emptyList())else observeRepostMedia(ids).map{it.posts}
    }
    // Unique explicit post opens, not feed impressions. The viewer's own marker is private.
    suspend fun recordOpen(uid:String,post:Post):Result<Unit> = safe{
        if(uid==post.authorId||post.audience!="public")return@safe
        val ref=db.collection("posts").document(post.id);val mark=ref.collection("uniqueOpens").document(uid)
        db.runTransaction{tx->
            val existing=tx.get(mark);val data=tx.get(ref)
            if(!existing.exists()&&data.exists()&&data.getString("audience")=="public"&&data.getString("authorId")!=uid){
                tx.set(mark,mapOf("createdAt" to FieldValue.serverTimestamp()))
                tx.update(ref,mapOf("viewCount" to ((data.getLong("viewCount")?:0L)+1),"updatedAt" to FieldValue.serverTimestamp()))
            }
            Unit
        }.await()
    }
}
