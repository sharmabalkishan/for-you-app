package com.example.data.repository

import com.example.data.model.*
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import java.util.Date

class StoryV2Repository(private val db: FirebaseFirestore) {
    private val stories = db.collection("storiesV2")
    private val _recordedSeenIds=MutableStateFlow<Set<String>>(emptySet())
    val recordedSeenIds=_recordedSeenIds.asStateFlow()
    private fun Query.liveStories(): Flow<List<StoryV2>> = snapshots().map { snapshot ->
        snapshot.documents.mapNotNull { document ->
            try { document.toObject(StoryV2::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            catch (_: Exception) { null }
        }.filter { it.isActive() }
    }
    private fun Query.recoverStories(): Flow<List<StoryV2>> = liveStories().catch { e ->
        if (e is CancellationException) throw e
        android.util.Log.w("StoryV2", "Story listener unavailable", e)
        emit(emptyList())
    }
    private fun active(): Query = stories.whereEqualTo("state", "active")
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTray(uid: String, friends: Set<String>, following:Set<String> = emptySet()): Flow<List<StoryV2>> {
        val public = active().whereEqualTo("audience", "public").orderBy("expiresAt", Query.Direction.DESCENDING).limit(60).recoverStories()
        val own = active().whereEqualTo("authorId", uid).orderBy("expiresAt", Query.Direction.DESCENDING).limit(60).recoverStories()
        val perFriend = friends.sorted().take(50).map { author ->
            val regular = active().whereEqualTo("authorId", author).whereEqualTo("audience", "followers").orderBy("expiresAt", Query.Direction.DESCENDING).limit(20).recoverStories()
            val close = db.collection("users").document(author).collection("closeFriends").document(uid)
                .snapshots().flatMapLatest { member ->
                    if (member.exists()) active().whereEqualTo("authorId", author).whereEqualTo("audience", "close_friends").orderBy("expiresAt", Query.Direction.DESCENDING).limit(20).recoverStories()
                    else flowOf(emptyList())
                }.catch { e -> if (e is CancellationException) throw e; emit(emptyList()) }
            combine(regular, close) { a, b -> a + b }
        }
        val perFollow=following.filter{it!=uid}.sorted().take(50).map{author->
            active().whereEqualTo("authorId",author).whereEqualTo("audience","followers_only").orderBy("expiresAt",Query.Direction.DESCENDING).limit(20).recoverStories()
        }
        return combine(listOf(public, own) + perFriend + perFollow) { lists ->
            lists.flatMap { it }.distinctBy { it.id }.filter { it.isActive() }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeForProfile(viewer:String,author:String,isFriend:Boolean,isFollowing:Boolean=false):Flow<List<StoryV2>> {
        val base=active().whereEqualTo("authorId",author)
        if(viewer==author)return base.orderBy("expiresAt",Query.Direction.DESCENDING).limit(60).liveStories()
        val public=base.whereEqualTo("audience","public").orderBy("expiresAt",Query.Direction.DESCENDING).limit(20).liveStories()
        val sources=mutableListOf(public)
        if(isFollowing)sources.add(base.whereEqualTo("audience","followers_only").orderBy("expiresAt",Query.Direction.DESCENDING).limit(20).liveStories())
        if(isFriend){
            sources.add(base.whereEqualTo("audience","followers").orderBy("expiresAt",Query.Direction.DESCENDING).limit(20).liveStories())
            sources.add(db.collection("users").document(author).collection("closeFriends").document(viewer).snapshots().flatMapLatest{member->
                if(member.exists())base.whereEqualTo("audience","close_friends").orderBy("expiresAt",Query.Direction.DESCENDING).limit(20).liveStories() else flowOf(emptyList())
            })
        }
        return combine(sources){lists->lists.flatMap{it}.distinctBy{it.id}.sortedBy{it.createdAt?.seconds?:0}}
    }
    fun observeStory(id: String): Flow<StoryV2?> = if(!com.example.core.PostLinks.validId(id))flowOf(null) else stories.document(id).snapshots().map {
        if (it.exists()) it.toObject(StoryV2::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) else null
    }.catch { e -> if (e is CancellationException) throw e; emit(null) }

    // Viewer metadata must be server-confirmed before requesting protected media.
    // Metadata changes are included so identical cached/server documents still resolve loading.
    fun observeViewerStory(id:String):Flow<StoryV2?> =
        if(!com.example.core.PostLinks.validId(id))flowOf(null) else stories.document(id)
            .snapshots(MetadataChanges.INCLUDE)
            .filter{!it.metadata.isFromCache && !it.metadata.hasPendingWrites()}
            .map{if(it.exists())it.toObject(StoryV2::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)else null}
            .catch{e->if(e is CancellationException)throw e;emit(null)}
    suspend fun getStory(id: String): StoryV2? = try {
        stories.document(id).get(Source.SERVER).await().toObject(StoryV2::class.java)?.takeIf { it.isActive() }
    } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
    suspend fun createDraft(id: String, me: UserProfile, mediaType: String, fit: String, audience: String,
        share: Boolean, reshare: Boolean, width: Int, height: Int, seconds: Int, mentioned: List<String> = emptyList(), repost: String = "", allowReplies: Boolean = true, sticker:StoryInteractiveSticker?=null) {
        require(sticker==null || com.example.core.StoryStickerPolicy.valid(sticker,System.currentTimeMillis())){"Invalid interactive sticker."}
        val ref = stories.document(id)
        val existing = ref.get(Source.SERVER).await()
        if (existing.exists()) {
            check(existing.getString("authorId") == me.userId && existing.getString("state") == "draft") { "This story is already published." }
            return
        }
        ref.set(mapOf<String,Any>("authorId" to me.userId, "authorName" to me.fullName.take(80),
            "authorUsername" to me.username.take(40), "authorAvatar" to me.photoUrl.take(150000),
            "mediaType" to mediaType, "fitMode" to fit, "audience" to audience,
            "allowShare" to share, "allowReshare" to reshare, "mentionedUserIds" to mentioned.distinct().take(15),
            "repostStoryId" to repost, "width" to width, "height" to height, "durationSec" to seconds,
            "state" to "draft", "viewCount" to 0L, "shareCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp()).toMutableMap().apply {
                if(!allowReplies) put("allowReplies",false)
                if(sticker!=null){put("interactiveSticker",sticker.toFields());put("stickerStats",StoryStickerStats().toFields())}
            }).await()
    }
    suspend fun publish(id: String) {
        val ref = stories.document(id)
        db.runTransaction { transaction ->
            val draft = transaction.get(ref)
            val created = draft.getTimestamp("createdAt") ?: error("Draft is not ready.")
            check(draft.getString("state") == "draft")
            transaction.update(ref, mapOf("state" to "active", "expiresAt" to Timestamp(created.seconds + 86400L, created.nanoseconds)))
        }.await()
    }
    private fun rememberSeen(id:String){_recordedSeenIds.update{(it+id).toList().takeLast(500).toSet()}}
    suspend fun recordView(story: StoryV2, me: UserProfile) {
        if (story.authorId == me.userId) return
        check(story.isActive()){"Story expired"}
        val ref = stories.document(story.id)
        val view = ref.collection("views").document(me.userId)
        db.runTransaction { txn ->
            val current=txn.get(ref).toObject(StoryV2::class.java)?:error("Story unavailable")
            check(current.isActive()&&current.authorId==story.authorId&&current.authorId!=me.userId){"Story unavailable"}
            val old = txn.get(view)
            if (!old.exists()) {
                txn.set(view, mapOf("viewerId" to me.userId, "viewerName" to me.fullName.take(80),
                    "viewerAvatar" to me.photoUrl.take(150000), "viewedAt" to FieldValue.serverTimestamp(), "reaction" to ""))
                txn.update(ref, "viewCount", FieldValue.increment(1L))
            }
        }.await()
        // Only publish local seen state after the server transaction succeeds.
        rememberSeen(story.id)
    }
    suspend fun react(story: StoryV2, me: UserProfile, emoji: String) {
        check(story.authorId!=me.userId&&story.isActive()&&(emoji.isEmpty()||emoji in com.example.core.StoryDeliveryPolicy.emojis))
        if(story.id !in recordedSeenIds.value)recordView(story,me)
        val ref=stories.document(story.id);val view=ref.collection("views").document(me.userId)
        db.runTransaction{tx->
            val current=tx.get(ref).toObject(StoryV2::class.java)?:error("Story unavailable")
            check(current.isActive()&&current.authorId==story.authorId&&current.authorId!=me.userId)
            val marker=tx.get(view);check(marker.exists()){"View not confirmed"}
            if(marker.getString("reaction")!=emoji)tx.update(view,"reaction",emoji)
            Unit
        }.await()
    }
    // Heart likes are independent of emoji reactions and visible only to the viewer and author.
    fun observeLiked(storyId:String,uid:String):Flow<Boolean?> =
        if(!com.example.core.PostLinks.validId(storyId))flowOf(null) else stories.document(storyId).collection("views").document(uid).snapshots(MetadataChanges.INCLUDE)
            .map { doc ->
                if(doc.metadata.isFromCache||doc.metadata.hasPendingWrites())null
                else {if(doc.exists())rememberSeen(storyId);doc.getBoolean("liked")==true}
            }
            .catch { if(it is CancellationException)throw it;emit(null) }
    suspend fun setLiked(story:StoryV2,me:UserProfile,liked:Boolean) {
        check(story.authorId!=me.userId && story.isActive())
        if(story.id !in recordedSeenIds.value)recordView(story,me)
        // An absolute, server-side mutation cannot queue a blind toggle offline.
        val ref=stories.document(story.id);val view=ref.collection("views").document(me.userId)
        db.runTransaction{tx->
            val current=tx.get(ref).toObject(StoryV2::class.java)?:error("Story unavailable")
            check(current.isActive()&&current.authorId==story.authorId&&current.authorId!=me.userId)
            val marker=tx.get(view)
            check(marker.exists()){"View not confirmed"}
            if((marker.getBoolean("liked")==true)!=liked)tx.update(view,"liked",liked)
            Unit
        }.await()
    }
    fun observeComments(storyId:String):Flow<List<StoryV2Comment>> =
        stories.document(storyId).collection("comments").orderBy("createdAt", Query.Direction.DESCENDING).limit(100)
            .snapshots().map { it.toObjects(StoryV2Comment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    suspend fun addComment(story:StoryV2,me:UserProfile,text:String,commentId:String) {
        val clean=text.trim()
        check(story.isActive() && story.allowReplies && clean.isNotEmpty() && clean.length<=500)
        require(com.example.core.PostLinks.validId(commentId))
        val ref=stories.document(story.id).collection("comments").document(commentId)
        db.runTransaction { tx ->
            if(!tx.get(ref).exists())tx.set(ref,mapOf("authorId" to me.userId,"text" to clean,"createdAt" to FieldValue.serverTimestamp()))
        }.await()
    }
    suspend fun deleteComment(storyId:String,commentId:String) {
        stories.document(storyId).collection("comments").document(commentId).delete().await()
    }
    fun observeStickerResponse(storyId:String,uid:String):Flow<StoryStickerResponse?> =
        stories.document(storyId).collection("stickerResponses").document(uid).snapshots().map {
            it.toObject(StoryStickerResponse::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    fun observeStickerResponses(storyId:String):Flow<List<StoryStickerResponse>> =
        stories.document(storyId).collection("stickerResponses").orderBy("createdAt",Query.Direction.DESCENDING).limit(300)
            .snapshots().map { it.toObjects(StoryStickerResponse::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
    suspend fun submitStickerResponse(story:StoryV2,me:UserProfile,option:Int=-1,text:String="",slider:Int=0) {
        val ref=stories.document(story.id)
        val marker=ref.collection("stickerResponses").document(me.userId)
        db.runTransaction { tx ->
            val current=tx.get(ref).toObject(StoryV2::class.java) ?: error("Story unavailable")
            check(current.isActive()&&current.authorId!=me.userId){"Story unavailable"}
            val sticker=current.interactiveSticker ?: error("Sticker unavailable")
            val stats=current.stickerStats ?: error("Sticker unavailable")
            val old=tx.get(marker)
            if(old.exists())return@runTransaction Unit
            val response=StoryStickerResponse(viewerId=me.userId,kind=sticker.kind,optionIndex=option,text=text.trim(),sliderValue=slider)
            require(com.example.core.StoryStickerPolicy.validResponse(sticker,response)){"Invalid response"}
            tx.set(marker,mapOf("viewerId" to me.userId,"kind" to response.kind,"optionIndex" to option,
                "text" to response.text,"sliderValue" to slider,"createdAt" to FieldValue.serverTimestamp()))
            tx.update(ref,"stickerStats",com.example.core.StoryStickerPolicy.nextStats(stats,response).toFields())
            Unit
        }.await()
    }
    suspend fun confirmedSeen(storyId:String,uid:String):Boolean? = try {
        val marker=stories.document(storyId).collection("views").document(uid).get(Source.SERVER).await()
        if(marker.metadata.isFromCache||marker.metadata.hasPendingWrites())null
        else marker.exists().also{if(it)rememberSeen(storyId)}
    } catch(e:CancellationException){throw e}catch(_:Exception){null}
    suspend fun seen(storyId:String,uid:String):Boolean=confirmedSeen(storyId,uid)==true
    fun observeViews(storyId: String): Flow<List<StoryV2View>> =
        stories.document(storyId).collection("views").orderBy("viewedAt", Query.Direction.DESCENDING).limit(300)
            .snapshots().map { it.toObjects(StoryV2View::class.java) }
    fun closeFriends(uid: String): Flow<Set<String>> = db.collection("users").document(uid).collection("closeFriends")
        .snapshots().map { it.documents.map { d -> d.id }.toSet() }
    suspend fun setCloseFriend(uid: String, friendId: String, selected: Boolean) {
        val ref = db.collection("users").document(uid).collection("closeFriends").document(friendId)
        if (selected) ref.set(mapOf("createdAt" to FieldValue.serverTimestamp())).await() else ref.delete().await()
    }
    fun muted(uid: String): Flow<Set<String>> = db.collection("users").document(uid).collection("mutedStoryUsers")
        .snapshots().map { it.documents.map { d -> d.id }.toSet() }
    suspend fun mute(uid: String, author: String, value: Boolean) {
        val ref = db.collection("users").document(uid).collection("mutedStoryUsers").document(author)
        if (value) ref.set(mapOf("createdAt" to FieldValue.serverTimestamp())).await() else ref.delete().await()
    }
    suspend fun recordShare(story: StoryV2, uid: String) {
        val ref=stories.document(story.id); val marker=ref.collection("shares").document(uid)
        db.runTransaction { tx ->
            val current=tx.get(ref); val old=tx.get(marker)
            if(!old.exists() && current.getBoolean("allowShare")==true) {
                tx.set(marker,mapOf("sharedAt" to FieldValue.serverTimestamp()))
                tx.update(ref,"shareCount",FieldValue.increment(1L))
            }
        }.await()
    }
    private val archives=db.collection("storyArchiveV2")
    fun observeArchive(uid:String):Flow<List<StoryArchiveEntry>> =
        archives.whereEqualTo("authorId",uid).limit(100).snapshots()
            .map { it.toObjects(StoryArchiveEntry::class.java) }
    suspend fun saveArchive(storyId:String) {
        val story=stories.document(storyId).get(Source.SERVER).await().toObject(StoryV2::class.java)
            ?: error("Story unavailable")
        check(story.isActive()){"Story expired"}
        val created=story.createdAt ?: error("Story unavailable")
        val ref=archives.document(storyId)
        val existing=ref.get(Source.SERVER).await()
        if(existing.getString("state")=="active")return
        if(!existing.exists())ref.set(mapOf("authorId" to story.authorId,"authorName" to story.authorName,
            "mediaType" to story.mediaType,"audience" to story.audience,"state" to "draft",
            "originalCreatedAt" to created,"expiresAt" to Timestamp(created.seconds+30L*86400L,created.nanoseconds),
            "createdAt" to FieldValue.serverTimestamp())).await()
        com.example.core.StoryMediaClient.createArchive(storyId)
        ref.update("state","active").await()
    }
    suspend fun deleteArchive(id:String) {
        com.example.core.StoryMediaClient.deleteArchive(id)
        archives.document(id).delete().await()
    }
    private val highlights=db.collection("storyHighlightsV2")
    suspend fun saveHighlight(story: StoryV2, album:String="Highlights") {
        val ref=highlights.document(story.id)
        val existing=ref.get(Source.SERVER).await()
        if(existing.getString("state")=="active"){renameHighlight(story.id,album);return}
        if(!existing.exists())ref.set(mapOf("authorId" to story.authorId,"authorName" to story.authorName,
            "mediaType" to story.mediaType,"audience" to story.audience,"state" to "draft","createdAt" to FieldValue.serverTimestamp(),"album" to album.trim().take(40))).await()
        com.example.core.StoryMediaClient.createHighlight(story.id)
        ref.update(mapOf("state" to "active","album" to album.trim().take(40))).await()
    }
    suspend fun highlightFromArchive(item:StoryArchiveEntry,album:String) {
        check(item.available()){"Archive expired"}
        val ref=highlights.document(item.id)
        val existing=ref.get(Source.SERVER).await()
        if(existing.getString("state")=="active"){renameHighlight(item.id,album);return}
        if(!existing.exists())ref.set(mapOf("authorId" to item.authorId,"authorName" to item.authorName,
            "mediaType" to item.mediaType,"audience" to item.audience,"state" to "draft",
            "createdAt" to FieldValue.serverTimestamp(),"album" to album.trim().take(40))).await()
        com.example.core.StoryMediaClient.highlightFromArchive(item.id)
        ref.update(mapOf("state" to "active","album" to album.trim().take(40))).await()
    }
    suspend fun renameHighlight(id:String,album:String) {
        require(album.isNotBlank()&&album.trim().length<=40)
        highlights.document(id).update("album",album.trim()).await()
    }
    fun observeHighlights(uid:String,author:String,isFriend:Boolean,isFollowing:Boolean=false):Flow<List<StoryHighlight>> {
        fun listen(query:Query)=query.snapshots().map{it.toObjects(StoryHighlight::class.java)}.catch{e->if(e is CancellationException)throw e;emit(emptyList())}
        val base=highlights.whereEqualTo("authorId",author).whereEqualTo("state","active").limit(30)
        if(uid==author)return listen(base)
        val public=listen(base.whereEqualTo("audience","public"))
        val sources=mutableListOf(public)
        if(isFollowing)sources.add(listen(base.whereEqualTo("audience","followers_only")))
        if(isFriend){
            sources.add(listen(base.whereEqualTo("audience","followers")))
            sources.add(db.collection("users").document(author).collection("closeFriends").document(uid).snapshots().flatMapLatest{if(it.exists())listen(base.whereEqualTo("audience","close_friends"))else flowOf(emptyList())}.catch{e->if(e is CancellationException)throw e;emit(emptyList())})
        }
        return combine(sources){lists->lists.flatMap{it}.distinctBy{it.id}}
    }
    fun observeHighlight(id:String):Flow<StoryHighlight?> = highlights.document(id).snapshots().map{it.toObject(StoryHighlight::class.java)}.catch{e->if(e is CancellationException)throw e;emit(null)}
    suspend fun deleteHighlight(id:String) {
        try{com.example.core.StoryMediaClient.deleteHighlight(id)}catch(e:CancellationException){throw e}catch(_:Exception){}
        highlights.document(id).delete().await()
    }
    suspend fun delete(id: String) { stories.document(id).delete().await() }
}
