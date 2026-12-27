package com.example.data.repository

import com.example.core.OperationType
import com.example.core.ActivitySyncPolicy
import com.example.core.ActivityRead
import com.example.core.handleFirestoreError
import com.example.data.model.AiCompanions
import com.example.data.model.AppNotification
import com.example.data.model.BlockedUser
import com.example.data.model.DirectoryEntry
import com.example.data.model.FavoriteMeme
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.core.FeedMediaPolicy
import com.example.core.ManagedUploadPolicy
import com.example.core.ManagedResetPlan
import com.example.core.ManagedResetResult
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.Story
import com.example.data.model.UserPresence
import com.example.data.model.UserProfile
import com.example.data.model.generateFriendCode
import com.example.data.model.pairDocId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

sealed interface CommentStreamState {
    data object Loading:CommentStreamState
    data class Data(val comments:List<PostComment>,val fromCache:Boolean):CommentStreamState
    data class Failure(val accessDenied:Boolean):CommentStreamState
}

class SocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    val firestoreDb: FirebaseFirestore
        get() = db

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to continue.")

    // --- Profile & Directory ---

    fun observeProfile(userId: String): Flow<UserProfile?> =
        db.collection("users").document(userId)
            .snapshots()
            .map { snap ->
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeDirectory(): Flow<List<DirectoryEntry>> =
        db.collection("directory")
            .snapshots()
            .map { snap ->
                snap.toObjects(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun getDirectoryEntry(userId: String): DirectoryEntry? =
        try {
            db.collection("directory").document(userId).get().await()
                .toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "directory/$userId")
            null
        }

    suspend fun completeInitialProfile(
        fullName: String,
        username: String,
        gender: String,
        bio: String,
        location: String,
        maritalStatus: String,
        dateOfBirth: String,
        photoUrl: String
    ): Result<UserProfile> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanName = fullName.trim().take(80)
        val cleanUser = username.trim().lowercase().replace(Regex("[^a-z0-9._]"), "").take(40)
            .ifBlank { "user${uid.take(6)}" }
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Full name is required."))
        if (cleanUser.length < 2) return Result.failure(IllegalArgumentException("Username must be at least 2 characters."))

        return try {
            val email = auth.currentUser?.email.orEmpty()
            val existingUser = db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val friendCode = existingUser?.friendCode?.ifBlank { generateFriendCode() } ?: generateFriendCode()

            val userMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "fullName" to cleanName,
                "username" to cleanUser,
                "gender" to if (gender == "Girl") "Girl" else "Boy",
                "friendCode" to friendCode,
                "bio" to bio.trim().take(300),
                "maritalStatus" to maritalStatus.ifBlank { "Single" }.take(40),
                "location" to location.trim().take(100),
                "dateOfBirth" to dateOfBirth.trim().take(30),
                "photoUrl" to photoUrl.take(350_000),
                "privateProfile" to (existingUser?.privateProfile ?: false),
                "voiceOpenEnabled" to (existingUser?.voiceOpenEnabled ?: true),
                "voicePostTapEnabled" to (existingUser?.voicePostTapEnabled ?: true),
                "notificationsEnabled" to (existingUser?.notificationsEnabled ?: true),
                "aiInitialized" to true,
                "profileCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val dirMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "fullName" to cleanName,
                "username" to cleanUser,
                "usernameLower" to cleanUser.lowercase(),
                "fullNameLower" to cleanName.lowercase(),
                "gender" to if (gender == "Girl") "Girl" else "Boy",
                "friendCode" to friendCode,
                "photoUrl" to photoUrl.take(350_000),
                "bio" to bio.trim().take(300),
                "maritalStatus" to maritalStatus.ifBlank { "Single" }.take(40),
                "location" to location.trim().take(100),
                "online" to true,
                "privateProfile" to (existingUser?.privateProfile ?: false),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val oldHandle=existingUser?.username.orEmpty()
            if(oldHandle!=cleanUser){
                for(field in listOf("usernameLower","username")){
                    val matches=db.collection("directory").whereEqualTo(field,cleanUser).get(com.google.firebase.firestore.Source.SERVER).await()
                    check(matches.documents.none{it.id!=uid}){"This username is already taken."}
                }
            }
            val userRef=db.collection("users").document(uid)
            val dirRef=db.collection("directory").document(uid)
            val claim=db.collection("profileHandles").document(cleanUser)
            val oldClaim=oldHandle.takeIf{it!=cleanUser&&com.example.core.ProfileLinks.validHandle(it)}?.let{db.collection("profileHandles").document(it)}
            db.runTransaction{tx->
                val next=tx.get(claim)
                val previous=oldClaim?.let{tx.get(it)}
                if(oldHandle!=cleanUser){
                    check(com.example.core.ProfileLinks.validHandle(cleanUser)){"Invalid username"}
                    check(!next.exists()||next.getString("ownerId")==uid){"This username is already taken."}
                    if(!next.exists())tx.set(claim,mapOf("ownerId" to uid,"createdAt" to FieldValue.serverTimestamp()))
                    if(previous?.getString("ownerId")==uid&&oldClaim!=null)tx.delete(oldClaim)
                }
                if(existingUser==null){
                    userMap["email"]=email.take(160);userMap["createdAt"]=FieldValue.serverTimestamp()
                    dirMap["postsCount"]=0L;dirMap["friendsCount"]=0L;dirMap["createdAt"]=FieldValue.serverTimestamp()
                    tx.set(userRef,userMap);tx.set(dirRef,dirMap)
                }else{
                    tx.update(userRef,userMap.apply{remove("userId");remove("friendCode")})
                    tx.update(dirRef,dirMap.apply{remove("userId");remove("friendCode")})
                }
                Unit
            }.await()

            // Initialize welcome Roman Hinglish AI messages once (never duplicate)
            if (existingUser?.aiInitialized != true) {
                initializeAiCompanions(uid, cleanName)
            }

            val updated = db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(userId = uid, fullName = cleanName, username = cleanUser, gender = gender, friendCode = friendCode, profileCompleted = true)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    internal suspend fun initializeAiCompanions(uid: String, firstName: String) {
        val name = firstName.split(" ").firstOrNull().orEmpty().ifBlank { "yaar" }
        AiCompanions.ALL.forEach { companion ->
            val ref = db.collection("users").document(uid)
                .collection("aiChats").document(companion.id)
                .collection("messages").document("welcome_${companion.id}")
            val text = if (companion.id == "sanvi") {
                "Hey $name! Main Sanvi hoon, tumhari AI dost. Kaisa chal raha hai din? Kuch bhi share karna ho toh bina tension bolo!"
            } else {
                "Yo $name! Main Jordan hoon, tumhara AI buddy. Full chill mood mein baat karte hain — batao kya scene hai aaj?"
            }
            ref.set(
                mapOf(
                    "role" to "model",
                    "text" to text,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updatePreferences(
        voiceOpenEnabled: Boolean? = null,
        voicePostTapEnabled: Boolean? = null,
        voiceScheduleEnabled: Boolean? = null,
        voiceMuted: Boolean? = null,
        notificationsEnabled: Boolean? = null,
        privateProfile: Boolean? = null,
        showOnline: Boolean? = null,
        showLastSeen: Boolean? = null,
        showReadReceipts: Boolean? = null,
        newPostActivityEnabled: Boolean? = null
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            voiceOpenEnabled?.let { updates["voiceOpenEnabled"] = it }
            voicePostTapEnabled?.let { updates["voicePostTapEnabled"] = it }
            voiceScheduleEnabled?.let { updates["voiceScheduleEnabled"] = it }
            voiceMuted?.let { updates["voiceMuted"] = it }
            notificationsEnabled?.let { updates["notificationsEnabled"] = it }
            privateProfile?.let { updates["privateProfile"] = it }
            showOnline?.let { updates["showOnline"] = it }
            showLastSeen?.let { updates["showLastSeen"] = it }
            showReadReceipts?.let { updates["showReadReceipts"] = it }
            newPostActivityEnabled?.let { updates["newPostActivityEnabled"] = it }
            val user = db.collection("users").document(uid)
            val directory = db.collection("directory").document(uid)
            val presence = db.collection("userPresence").document(uid)
            if (privateProfile == null && showOnline == null && showLastSeen == null) {
                user.update(updates).await()
                return Result.success(Unit)
            }
            db.runTransaction { tx ->
                val before = tx.get(user)
                check(before.exists())
                val presenceBefore = if (showOnline != null || showLastSeen != null) tx.get(presence) else null
                tx.update(user, updates)
                val directoryPatch = mutableMapOf<String, Any>()
                privateProfile?.let { directoryPatch["privateProfile"] = it }
                if (showOnline != null) directoryPatch["online"] = showOnline
                if (showLastSeen == false) directoryPatch["lastSeenAt"] = FieldValue.delete()
                if (directoryPatch.isNotEmpty()) {
                    directoryPatch["updatedAt"] = FieldValue.serverTimestamp()
                    tx.update(directory, directoryPatch)
                }
                if (presenceBefore != null) {
                    val effectiveOnline = showOnline ?: before.getBoolean("showOnline") ?: true
                    val effectiveLastSeen = showLastSeen ?: before.getBoolean("showLastSeen") ?: true
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid, "online" to (effectiveOnline && (showOnline == true || (presenceBefore.getBoolean("online") ?: false))),
                        "showOnline" to effectiveOnline, "showLastSeen" to effectiveLastSeen,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!effectiveLastSeen) payload["lastSeenAt"] = FieldValue.delete()
                    tx.set(presence, payload, SetOptions.merge())
                }
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setOnlinePresence(online: Boolean, showOnline: Boolean = true, showLastSeen: Boolean = true): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            val user = db.collection("users").document(uid)
            val directory = db.collection("directory").document(uid)
            val presence = db.collection("userPresence").document(uid)
            // Read preferences inside the transaction so a concurrent privacy change cannot be overwritten.
            db.runTransaction { tx ->
                val profile = tx.get(user)
                if (!profile.exists()) return@runTransaction Unit
                val visibleOnline = profile.getBoolean("showOnline") ?: showOnline
                val visibleLastSeen = profile.getBoolean("showLastSeen") ?: showLastSeen
                val visible = online && visibleOnline
                val lastSeen = if (visibleLastSeen) FieldValue.serverTimestamp() else FieldValue.delete()
                tx.update(directory, mapOf("online" to visible, "lastSeenAt" to lastSeen,
                    "updatedAt" to FieldValue.serverTimestamp()))
                val payload = mutableMapOf<String, Any>("userId" to uid, "online" to visible,
                    "showOnline" to visibleOnline, "showLastSeen" to visibleLastSeen,
                    "lastSeenAt" to lastSeen, "updatedAt" to FieldValue.serverTimestamp())
                if (!online) { payload["typingInChatId"] = ""; payload["typingUntilMillis"] = 0L }
                tx.set(presence, payload, SetOptions.merge())
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Presence", "Presence sync deferred", e)
            Result.failure(e)
        }
    }

    suspend fun setTypingState(chatId: String?) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val active = !chatId.isNullOrBlank()
            // Typing must never publish an online flag or last-seen timestamp.
            // The lifecycle presence writer owns those fields.
            db.collection("userPresence").document(uid).update(
                mapOf("typingInChatId" to (chatId ?: ""),
                    "typingUntilMillis" to if (active) System.currentTimeMillis() + 5_500L else 0L,
                    "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.d("Presence", "Typing sync deferred", e)
        }
    }

    fun observeUserPresence(userId: String): Flow<UserPresence?> =
        db.collection("userPresence").document(userId)
            .snapshots()
            .map { snap ->
                snap.toObject(UserPresence::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    // --- Friend Requests & Friendships ---

    fun observeFriendRequests(userId: String): Flow<List<FriendRequest>> =
        db.collection("friendRequests")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeFriendships(userId: String): Flow<List<Friendship>> =
        db.collection("friendships")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun sendFriendRequest(me: UserProfile, target: DirectoryEntry): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (uid == target.userId) return Result.failure(IllegalArgumentException("Cannot add yourself."))
        return try {
            val friendship = db.collection("friendships").whereArrayContains("participantUids", uid).get(Source.SERVER).await()
            if (friendship.documents.any { (it.get("participantUids") as? List<*>)?.contains(target.userId) == true }) {
                return Result.failure(IllegalStateException("You are already friends."))
            }
            val reqId = "req_${pairDocId(uid, target.userId)}"
            val existing = db.collection("friendRequests").document(reqId).get().await()
                .toObject(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (existing?.status == "pending") {
                return Result.failure(IllegalStateException("Friend request already pending."))
            }
            val payload = mapOf(
                "fromUid" to uid,
                "toUid" to target.userId,
                "fromName" to me.fullName.take(80),
                "fromUsername" to me.username.take(40),
                "fromPhotoUrl" to me.photoUrl.take(350_000),
                "toName" to target.fullName.take(80),
                "toUsername" to target.username.take(40),
                "toPhotoUrl" to target.photoUrl.take(350_000),
                "status" to "pending",
                "participantUids" to listOf(uid, target.userId),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Terminal requests may not be overwritten under the existing rules.
            // Only remove an old terminal request when the user explicitly sends a new one.
            if (existing != null) db.collection("friendRequests").document(reqId).delete().await()
            db.collection("friendRequests").document(reqId).set(payload).await()
            sendNotification(
                recipientId = target.userId,
                actor = me,
                type = "friend_request",
                message = "${me.fullName} sent you a friend request",
                targetId = reqId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "friendRequests")
            Result.failure(e)
        }
    }

    suspend fun respondFriendRequest(
        request: FriendRequest,
        accept: Boolean,
        me: UserProfile
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val newStatus = if (accept) "accepted" else "rejected"
            require(request.toUid == uid && request.status == "pending") { "Request is no longer pending." }
            val batch = db.batch()
            batch.update(db.collection("friendRequests").document(request.id),
                mapOf("status" to newStatus, "updatedAt" to FieldValue.serverTimestamp()))
            if (accept) {
                val fId = pairDocId(request.fromUid, request.toUid)
                val existingFriends = db.collection("friendships").whereArrayContains("participantUids", uid).get(Source.SERVER).await()
                if (existingFriends.documents.none { (it.get("participantUids") as? List<*>)?.contains(request.fromUid) == true }) {
                    batch.set(db.collection("friendships").document(fId), mapOf(
                        "participantUids" to listOf(request.fromUid, request.toUid),
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
                }
            }
            batch.commit().await()
            if (accept) {
                try {
                    sendNotification(
                        recipientId = request.fromUid, actor = me, type = "friend_accepted",
                        message = "${me.fullName} accepted your friend request", targetId = uid
                    )
                } catch (e: CancellationException) { throw e } catch (_: Exception) { /* Friendship already committed. */ }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friendRequests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("friendRequests").document(requestId).update(
                mapOf("status" to "cancelled", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "friendRequests/$requestId")
            Result.failure(e)
        }
    }

    suspend fun removeFriend(friendUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            // Delete only the explicit pair's friendship documents, including any legacy ID.
            val matches = db.collection("friendships").whereArrayContains("participantUids", uid)
                .get(Source.SERVER).await().documents.filter {
                    val participants = it.get("participantUids") as? List<*>
                    participants?.size == 2 && participants.contains(friendUid)
                }
            val acceptedRequests = db.collection("friendRequests").whereArrayContains("participantUids", uid)
                .get(Source.SERVER).await().documents.filter { doc ->
                    val participants = doc.get("participantUids") as? List<*>
                    participants?.size == 2 && participants.contains(friendUid) && doc.getString("status") == "accepted"
                }
            if (matches.isNotEmpty() || acceptedRequests.isNotEmpty()) {
                val batch = db.batch()
                matches.forEach { batch.delete(it.reference) }
                acceptedRequests.forEach { batch.update(it.reference, mapOf("status" to "unfriended", "updatedAt" to FieldValue.serverTimestamp())) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "friendships")
            Result.failure(e)
        }
    }

    // --- Posts, Likes, Comments, Saved/Hidden ---

    private fun decodePost(doc: DocumentSnapshot): Post? = try {
        doc.toObject(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.takeIf(com.example.core.PostAccessPolicy::validMediaRecord)
    } catch (_: Exception) {
        // A malformed legacy document must not break the whole feed, profile or chat.
        android.util.Log.w("Feed", "Skipping malformed post")
        null
    }

    fun observePublicPosts(): Flow<List<Post>> =
        db.collection("posts").whereEqualTo("audience","public").snapshots().map { snap ->
            snap.documents.mapNotNull(::decodePost)
        }

    private fun friendPostQuery(author: String): Query =
        db.collection("posts").whereEqualTo("audience","friends").whereEqualTo("authorId",author)

    // Query each verified author separately so a revoked/blocked relationship
    // cannot cause every friend's feed (or the public feed) to disappear.
    fun observeFriendsPosts(authors: Set<String>): Flow<List<Post>> =
        if(authors.isEmpty()) flowOf(emptyList()) else combine(authors.sorted().map { uid ->
            friendPostQuery(uid).snapshots().map { snap ->
                snap.documents.mapNotNull(::decodePost)
            }.catch { error ->
                if(error is CancellationException) throw error
                if((error as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) emit(emptyList())
                else throw error
            }
        }) { groups -> groups.flatMap { it } }

    fun observeMyPosts(userId: String): Flow<List<Post>> =
        db.collection("posts")
            .whereEqualTo("authorId", userId)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull(::decodePost)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createPost(
        me: UserProfile,
        caption: String,
        mediaDataUris: List<String>,
        mediaType: String,
        location: String,
        audience: String,
        postType: String = "post",
        category: String = "",
        taggedUserIds:List<String> = emptyList(),
        managedVideoId:String="",
        managedVideoCover:String="",
        mediaKinds:List<String> = emptyList()
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val cleanCaption = caption.trim().take(2000)
        // Do not turn a missing/failed media upload into a text-only post.
        val valid = if(mediaType=="carousel")
            com.example.core.CarouselMediaPolicy.validRecord(managedVideoId,mediaDataUris,mediaKinds)
        else mediaKinds.isEmpty() && mediaType in listOf("photo","video") && FeedMediaPolicy.hasSupportedMedia(mediaType,mediaDataUris)
        if (!valid) {
            return Result.failure(IllegalArgumentException("Attach valid photo or video media before publishing."))
        }
        val cleanPostType = if (postType == "shayari") "shayari" else "post"
        return try {
            val ref = if(managedVideoId.isBlank())db.collection("posts").document() else db.collection("posts").document(managedVideoId)
            if(managedVideoId.isNotBlank()&&mediaType!="carousel")
                require(mediaType=="video"&&mediaDataUris==listOf(com.example.core.PostVideoReference.of(managedVideoId)))
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "authorName" to me.fullName.take(80),
                "authorUsername" to me.username.take(40),
                "authorPhotoUrl" to me.photoUrl.take(350_000),
                "caption" to cleanCaption,
                "mediaUrls" to mediaDataUris,
                "mediaType" to mediaType,
                "location" to location.trim().take(120),
                "audience" to audience.lowercase().let { if (it in listOf("public", "friends", "private")) it else "friends" },
                "postType" to cleanPostType,
                "category" to if (cleanPostType == "shayari") category.trim().take(40) else "",
                "botPost" to false,
                "botId" to "",
                "dailyKey" to "",
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val tags=taggedUserIds.filter{com.example.core.PostLinks.validId(it)&&it!=uid}.distinct().take(5)
            if(tags.isNotEmpty())payload["taggedUserIds"]=tags
            if(mediaType=="carousel")payload["mediaKinds"]=mediaKinds
            if(managedVideoCover.isNotBlank()){
                require(managedVideoId.isNotBlank()&&mediaType=="video"&&managedVideoCover.startsWith("data:image/jpeg;base64,")&&managedVideoCover.length<=com.example.core.ReelCover.MAX_DATA_URI_CHARS&&FeedMediaPolicy.validReference(managedVideoCover,"image"))
                payload["thumbnailUrl"]=managedVideoCover
            }
            if(managedVideoId.isBlank())ref.set(payload).await()
            else {
                val batch=db.batch()
                batch.set(ref,payload)
                batch.update(db.collection("postVideoUploads").document(managedVideoId),"state","active")
                batch.commit().await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts")
            Result.failure(e)
        }
    }

    suspend fun createManagedVideoPost(me:UserProfile,id:String,prepared:com.example.core.PreparedStory,caption:String,
        location:String,audience:String,postType:String,category:String,tags:List<String>,coverDataUri:String="",progress:(Float)->Unit):Result<String>{
        val uid=try{requireUserId()}catch(e:Exception){return Result.failure(e)}
        return try {
            check(uid==me.userId)
            require(prepared.type=="video"&&prepared.media.length() in 1..com.example.data.model.StorySpec.MAX_VIDEO_BYTES)
            val marker=db.collection("postVideoUploads").document(id)
            require(com.example.core.PostLinks.validId(id))
            val existing=marker.get(Source.SERVER).await()
            if(existing.exists()){
                check(existing.getString("authorId")==uid&&!existing.contains("mediaKinds")){"Wrong upload draft."}
                if(existing.getString("state")=="active")return Result.success(id)
                check(existing.getString("state")=="draft"){"Upload was cancelled. Reset it first."}
            }else marker.set(mapOf("authorId" to uid,"state" to "draft","createdAt" to FieldValue.serverTimestamp())).await()
            val cover=coverDataUri.ifBlank{
                try{com.example.core.ReelCover.fromThumbnail(prepared.thumbnail)}catch(e:CancellationException){throw e}catch(_:Exception){""}
            }
            com.example.core.StoryMediaClient.uploadPostVideo(id,prepared.media,progress)
            createPost(me,caption,listOf(com.example.core.PostVideoReference.of(id)),"video",location,audience,postType,category,tags,id,cover)
        }catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
    }
    /** Upload all exact private slots before atomically activating the post and its draft.
     * A failed or interrupted upload retains the immutable draft for retry/explicit cleanup. */
    suspend fun createManagedCarouselPost(me:UserProfile,id:String,items:List<com.example.core.PreparedCarouselItem>,caption:String,
        location:String,audience:String,postType:String,category:String,tags:List<String>,progress:(Float)->Unit):Result<String>{
        val uid=try{requireUserId()}catch(e:Exception){return Result.failure(e)}
        return try {
            check(uid==me.userId)
            val kinds=items.map{it.kind}
            val policy=com.example.core.CarouselMediaPolicy
            require(policy.validKinds(kinds)&&com.example.core.PostLinks.validId(id))
            require(items.all { it.file.isFile && it.file.length() in 1..(if(it.kind=="video")15L*1024*1024 else 2L*1024*1024) })
            require(items.sumOf{it.file.length()}<=policy.MAX_TOTAL_BYTES)
            val marker=db.collection("postVideoUploads").document(id)
            val existing=marker.get(Source.SERVER).await()
            if(existing.exists()){
                check(existing.getString("authorId")==uid&&existing.get("mediaKinds")==kinds){"Upload selection changed. Reset the draft first."}
                if(existing.getString("state")=="active")return Result.success(id)
                check(existing.getString("state")=="draft"){"Upload cannot be resumed. Reset the draft first."}
            } else marker.set(mapOf("authorId" to uid,"state" to "draft","createdAt" to FieldValue.serverTimestamp(),"mediaKinds" to kinds)).await()
            val refs=kinds.indices.map{policy.ref(id,it)}
            items.forEachIndexed{index,item->
                com.example.core.StoryMediaClient.uploadCarouselSlot(id,index,item.file){progress((index+it)/items.size)}
            }
            com.example.core.StoryMediaClient.verifyCarousel(id)
            createPost(me,caption,refs,"carousel",location,audience,postType,category,tags,managedVideoId=id,mediaKinds=kinds)
        }catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
    }
    fun observeManagedVideoUploads(uid:String):Flow<List<com.example.data.model.ManagedVideoUpload>> =
        db.collection("postVideoUploads").whereEqualTo("authorId",uid).limit(100).snapshots()
            .map{it.toObjects(com.example.data.model.ManagedVideoUpload::class.java)}
    /** An acknowledgement may be lost after a successful atomic publication. Always inspect
     * the original marker on the server before rebuilding/replacing the draft. */
    suspend fun managedUploadPublished(id:String,carousel:Boolean):Boolean {
        val uid=requireUserId()
        require(com.example.core.PostLinks.validId(id))
        val doc=db.collection("postVideoUploads").document(id).get(Source.SERVER).await()
        if(!doc.exists())return false
        check(doc.getString("authorId")==uid&&doc.contains("mediaKinds")==carousel){"Wrong upload draft."}
        return doc.getString("state")=="active"
    }

    suspend fun abandonManagedVideo(id:String):ManagedResetResult {
        val uid=requireUserId()
        require(com.example.core.PostLinks.validId(id))
        val marker=db.collection("postVideoUploads").document(id)
        // Transaction retries if a concurrent publisher changed the marker. Only one wins.
        val (plan,carousel)=db.runTransaction { tx ->
            val data=tx.get(marker)
            if(data.exists())check(data.getString("authorId")==uid)
            val next=ManagedUploadPolicy.resetPlan(data.exists(),data.getString("state"),
                data.getTimestamp("cancelledAt")?.toDate()?.time,System.currentTimeMillis())
            if(next==ManagedResetPlan.LOCK_CANCEL)tx.update(marker,mapOf("state" to "cancelling","cancelledAt" to FieldValue.serverTimestamp()))
            next to data.contains("mediaKinds")
        }.await()
        return when(plan){
            ManagedResetPlan.CLEAR->ManagedResetResult.CLEARED
            ManagedResetPlan.KEEP_PUBLISHED->ManagedResetResult.ALREADY_PUBLISHED
            ManagedResetPlan.LOCK_CANCEL,ManagedResetPlan.WAIT->ManagedResetResult.CLEANUP_PENDING
            ManagedResetPlan.REMOVE->{
                if(carousel)com.example.core.StoryMediaClient.removeCarousel(id)
                else com.example.core.StoryMediaClient.removePostVideo(id)
                marker.delete().await()
                ManagedResetResult.CLEARED
            }
            ManagedResetPlan.INVALID->error("Unknown upload state. Retry from media storage settings.")
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val ref=db.collection("posts").document(postId)
            val post=ref.get().await().toObject(Post::class.java)
            val carousel=post!=null&&post.mediaType=="carousel"&&com.example.core.CarouselMediaPolicy.validRecord(postId,post.mediaUrls,post.mediaKinds)
            val managed=carousel||post?.mediaUrls?.firstOrNull()?.let{com.example.core.PostVideoReference.id(it)}==postId
            if(managed){
                val batch=db.batch();batch.delete(ref)
                batch.update(db.collection("postVideoUploads").document(postId),"state","deleting")
                batch.commit().await()
            }else ref.delete().await()
            if(managed){
                try{if(carousel)com.example.core.StoryMediaClient.removeCarousel(postId)else com.example.core.StoryMediaClient.removePostVideo(postId)
                    db.collection("postVideoUploads").document(postId).delete().await()}
                catch(e:CancellationException){throw e}catch(_:Exception){android.util.Log.w("PostMedia","Deleted post; private media cleanup needs retry")}
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "posts/$postId")
            Result.failure(e)
        }
    }

    fun observePostById(postId: String): Flow<Post?> {
        require(com.example.core.PostLinks.validId(postId))
        return db.collection("posts").document(postId).snapshots().map { snap ->
            decodePost(snap)
        }
    }

    fun observePostLikes(postId: String): Flow<Set<String>> =
        db.collection("posts").document(postId).collection("likes")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }
            .catch { if(it is CancellationException) throw it; emit(emptySet()) }

    /** Unlike the legacy list flow, unknown is never represented as confirmed empty. */
    fun observeConfirmedPostLikes(postId:String):Flow<Set<String>?> =
        db.collection("posts").document(postId).collection("likes").snapshots(MetadataChanges.INCLUDE)
            .map { snap -> if(snap.metadata.isFromCache||snap.metadata.hasPendingWrites())null else snap.documents.map{it.id}.toSet() }
            .catch { if(it is CancellationException)throw it;android.util.Log.w("SocialRepository","Could not sync likes",it);emit(null) }

    suspend fun toggleLike(post: Post, me: UserProfile, currentlyLiked: Boolean): Result<Boolean> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val postRef = db.collection("posts").document(post.id)
            val likeRef = postRef.collection("likes").document(uid)
            val nowLiked = db.runTransaction { txn ->
                val likeSnap = txn.get(likeRef)
                val postSnap = txn.get(postRef)
                val currentCount = (postSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                if (likeSnap.exists() == !currentlyLiked) return@runTransaction !currentlyLiked
                if (likeSnap.exists()) {
                    txn.delete(likeRef)
                    txn.update(
                        postRef,
                        mapOf(
                            "likesCount" to (currentCount - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    false
                } else {
                    txn.set(
                        likeRef,
                        mapOf(
                            "userId" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    txn.update(
                        postRef,
                        mapOf(
                            "likesCount" to currentCount + 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()

            if (nowLiked && post.authorId != uid) {
                withTimeoutOrNull(5_000L) {
                    ActivityNotificationWriter.emit(db, post.authorId, uid, "post_like", post.id,
                        actorName = me.fullName, actorPhoto = me.photoUrl)
                }
            }
            Result.success(nowLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/likes")
            Result.failure(e)
        }
    }

    fun observePostReactions(postId: String): Flow<Map<String, String>> =
        db.collection("posts").document(postId).collection("reactions")
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { doc ->
                (doc.getString("emoji")?.let { doc.id to it })
            }.toMap() }
            .catch { if(it is CancellationException) throw it; emit(emptyMap()) }

    suspend fun reactToPost(post: Post, me: UserProfile, emoji: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val allowed = setOf("❤️", "😍", "😂", "🥹", "🔥", "👏", "💯", "✨")
        if (emoji != null && emoji !in allowed) return Result.failure(IllegalArgumentException("Invalid reaction"))
        return try {
            val ref = db.collection("posts").document(post.id).collection("reactions").document(uid)
            if (emoji == null) ref.delete().await()
            else ref.set(mapOf(
                "userId" to uid,
                "emoji" to emoji,
                "actorName" to me.fullName.take(80),
                "createdAt" to FieldValue.serverTimestamp()
            )).await()
            if (post.authorId != uid && emoji != null) {
                sendNotification(post.authorId, me, "like", "${me.fullName} reacted $emoji to your post", post.id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/${post.id}/reactions")
            Result.failure(e)
        }
    }

    suspend fun recordPostShare(postId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val post = db.collection("posts").document(postId)
            val marker = post.collection("shares").document(uid)
            db.runTransaction { tx ->
                if (!tx.get(marker).exists()) {
                    val data = tx.get(post)
                    check(data.exists())
                    tx.set(marker, mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    tx.update(post, mapOf("shareCount" to ((data.getLong("shareCount") ?: 0L) + 1L), "updatedAt" to FieldValue.serverTimestamp()))
                }
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/$postId/shares")
            Result.failure(e)
        }
    }

    fun observeCommentLiked(postId: String, commentId: String, uid: String): Flow<Boolean> =
        db.collection("posts").document(postId).collection("comments").document(commentId)
            .collection("likes").document(uid).snapshots().map { it.exists() }.catch { emit(false) }

    suspend fun setCommentLike(postId: String, commentId: String, liked: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val comment = db.collection("posts").document(postId).collection("comments").document(commentId)
            val marker = comment.collection("likes").document(uid)
            val recipient = db.runTransaction { tx ->
                val previous = tx.get(marker).exists()
                val commentData = tx.get(comment)
                check(commentData.exists())
                if (previous != liked) {
                    val count = commentData.getLong("likesCount") ?: 0L
                    if (liked) tx.set(marker, mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    else tx.delete(marker)
                    tx.update(comment, "likesCount", (count + if (liked) 1L else -1L).coerceAtLeast(0L))
                }
                if (liked && !previous) commentData.getString("authorId") else null
            }.await()
            recipient?.let { ActivityNotificationWriter.emit(db, it, uid, "comment_like", postId, commentId) }
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/$postId/comments/$commentId/likes")
            Result.failure(e)
        }
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val post = db.collection("posts").document(postId)
            val comment = post.collection("comments").document(commentId)
            db.runTransaction { tx ->
                val pd = tx.get(post)
                val cd = tx.get(comment)
                if (!cd.exists()) return@runTransaction Unit
                check(pd.getString("authorId") == uid || cd.getString("authorId") == uid)
                tx.delete(comment)
                tx.update(post, mapOf("commentsCount" to ((pd.getLong("commentsCount") ?: 0L) - 1L).coerceAtLeast(0L),
                    "commentMutationId" to commentId, "updatedAt" to FieldValue.serverTimestamp()))
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts/$postId/comments/$commentId")
            Result.failure(e)
        }
    }

    fun observeComments(postId: String): Flow<List<PostComment>> =
        db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.catch { if(it is CancellationException) throw it; emit(emptyList()) }

    /** Sheet-specific stream: cache and listener errors are not equivalent to a confirmed empty thread. */
    fun observeCommentStream(postId:String):Flow<CommentStreamState> =
        db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt",Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.INCLUDE)
            .map { snap ->
                CommentStreamState.Data(snap.toObjects(PostComment::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),snap.metadata.isFromCache) as CommentStreamState
            }.onStart { emit(CommentStreamState.Loading) }.catch { error ->
                if(error is CancellationException)throw error
                emit(CommentStreamState.Failure(error is FirebaseFirestoreException && error.code in setOf(FirebaseFirestoreException.Code.PERMISSION_DENIED,FirebaseFirestoreException.Code.UNAUTHENTICATED)))
            }

    suspend fun addComment(
        post: Post,
        me: UserProfile,
        text: String,
        parentCommentId: String = ""
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val clean = text.trim().take(600)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Comment cannot be empty."))
        return try {
            val postRef = db.collection("posts").document(post.id)
            val commentRef = postRef.collection("comments").document()
            PostCommentWrites.create(db, postRef, commentRef,
                mapOf(
                    "authorId" to uid,
                    "authorName" to me.fullName.take(80),
                    "authorPhotoUrl" to me.photoUrl.take(350_000),
                    "text" to clean,
                    "botComment" to false,
                    "botId" to "",
                    "parentCommentId" to parentCommentId.trim().take(128),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            // The reply's actual parent is checked by rules; a failed notification must not fail the comment.
            val parentAuthor = if (com.example.core.PostLinks.validId(parentCommentId)) {
                try { postRef.collection("comments").document(parentCommentId).get().await().getString("authorId") }
                catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            } else null
            if (parentAuthor != null && parentAuthor != uid) {
                ActivityNotificationWriter.emit(db, parentAuthor, uid, "comment_reply", post.id, commentRef.id,
                    me.fullName, me.photoUrl)
            }
            if (post.authorId != uid && post.authorId != parentAuthor) {
                ActivityNotificationWriter.emit(db, post.authorId, uid, "post_comment", post.id, commentRef.id,
                    me.fullName, me.photoUrl)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts/${post.id}/comments")
            Result.failure(e)
        }
    }

    fun observeSavedPostIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("savedPosts")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }

    /** Only a server-confirmed snapshot may authorize a bookmark change. */
    fun observeConfirmedSavedPostIds(userId:String):Flow<Set<String>?> =
        db.collection("users").document(userId).collection("savedPosts").snapshots(MetadataChanges.INCLUDE)
            .map { snap -> if(snap.metadata.isFromCache||snap.metadata.hasPendingWrites())null else snap.documents.map{it.id}.toSet() }
            .catch { if(it is CancellationException)throw it;android.util.Log.w("SocialRepository","Could not sync saved posts",it);emit(null) }

    // Listen to the user's like document for each accessible post. This works with
    // legacy nested likes, without a collection-group index or new database schema.
    fun observeLikedPostIds(userId: String, postIds: Set<String>): Flow<Set<String>> {
        if (postIds.isEmpty()) return flowOf(emptySet())
        return combine(postIds.map { postId ->
            db.collection("posts").document(postId).collection("likes").document(userId)
                .snapshots().map { if (it.exists()) postId else null }
                .catch { if(it is CancellationException) throw it; emit(null) }
        }) { values -> values.filterNotNull().toSet() }
    }

    suspend fun refreshHome(userId: String, friendAuthors: Set<String>) {
        kotlinx.coroutines.supervisorScope {
            val queries = listOf(
                db.collection("posts").whereEqualTo("audience", "public"),
                db.collection("posts").whereEqualTo("authorId", userId),
                db.collection("stories").whereIn("audience", listOf("public", "friends")),
                db.collection("friendships").whereArrayContains("participantUids", userId),
                db.collection("friendRequests").whereArrayContains("participantUids", userId),
                db.collection("users").document(userId).collection("savedPosts"),
                db.collection("users").document(userId).collection("hiddenPosts")
            )
            val failures=queries.mapIndexed{index,query->async{
                try{query.get(Source.SERVER).await();null}catch(e:CancellationException){throw e}catch(e:Exception){android.util.Log.w("HomeRefresh","Query $index failed",e);e}
            }}.map{it.await()}
            // Optional collections must not cancel an otherwise successful public/own refresh.
            failures.take(2).filterNotNull().firstOrNull()?.let{throw it}
            // Revocation can race the already-observed friend state. Do not fail the public refresh.
            for (author in friendAuthors.sorted()) {
                try { friendPostQuery(author).get(Source.SERVER).await() }
                catch (e: FirebaseFirestoreException) { if(e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e }
            }
        }
    }

    /** Force fresh snapshots for discovery, without writing data or refreshing unrelated bot jobs. */
    suspend fun refreshDiscovery(userId:String,friendAuthors:Set<String>) {
        require(requireUserId()==userId)
        kotlinx.coroutines.supervisorScope {
            val privateUser=db.collection("users").document(userId)
            val queries=listOf(
                db.collection("posts").whereEqualTo("audience","public"),
                db.collection("posts").whereEqualTo("authorId",userId),
                db.collection("directory"),
                privateUser.collection("hiddenPosts"),
                privateUser.collection("blockedUsers"),
                privateUser.collection("following")
            )
            val failures=queries.mapIndexed{index,query->async{
                try{query.get(Source.SERVER).await();null}catch(e:CancellationException){throw e}catch(e:Exception){android.util.Log.w("DiscoveryRefresh","Query $index failed",e);e}
            }}.map{it.await()}
            failures.take(3).filterNotNull().firstOrNull()?.let{throw it}
            for(author in friendAuthors.sorted()){
                try{friendPostQuery(author).get(Source.SERVER).await()}
                catch(e:FirebaseFirestoreException){if(e.code!=FirebaseFirestoreException.Code.PERMISSION_DENIED)throw e}
            }
        }
    }

    fun observeHiddenPostIds(userId: String): Flow<Set<String>> =
        db.collection("users").document(userId).collection("hiddenPosts")
            .snapshots()
            .map { snap -> snap.documents.map { it.id }.toSet() }

    /** Absolute, idempotent target; the existing rules allow create/delete, not overwrite. */
    suspend fun setSavedPost(userId:String,postId:String,desired:Boolean):Result<Unit> {
        val uid = try {
            require(requireUserId()==userId){"Account changed. Sign in again."}
            require(com.example.core.PostLinks.validId(postId)){"Invalid post."}
            userId
        } catch (e: Exception) { return Result.failure(e) }
        return try {
            val ref=db.collection("users").document(uid).collection("savedPosts").document(postId)
            db.runTransaction { tx ->
                val exists=tx.get(ref).exists()
                if(com.example.core.SavedPostPolicy.needsWrite(exists,desired)){
                    if(desired)tx.set(ref,mapOf("postId" to postId,"createdAt" to FieldValue.serverTimestamp()))
                    else tx.delete(ref)
                }
                Unit
            }.await()
            Result.success(Unit)
        } catch(e:CancellationException){throw e}
        catch(e:Exception){
            handleFirestoreError(e,OperationType.WRITE,"users/$uid/savedPosts/$postId")
            Result.failure(e)
        }
    }

    suspend fun toggleSavePost(postId:String,currentlySaved:Boolean):Result<Unit> {
        val uid=try{requireUserId()}catch(e:Exception){return Result.failure(e)}
        return setSavedPost(uid,postId,!currentlySaved)
    }

    suspend fun hidePost(postId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("hiddenPosts").document(postId)
                .set(mapOf("postId" to postId, "createdAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/hiddenPosts/$postId")
            Result.failure(e)
        }
    }

    // --- Stories (24h expiry) ---

    fun observeLegacyStory(storyId: String,serverConfirmedOnly:Boolean=false): Flow<Story?> =
        if (!com.example.core.PostLinks.validId(storyId)) flowOf(null)
        else db.collection("stories").document(storyId).snapshots(if(serverConfirmedOnly)MetadataChanges.INCLUDE else MetadataChanges.EXCLUDE)
            .filter{!serverConfirmedOnly || (!it.metadata.isFromCache && !it.metadata.hasPendingWrites())}.map { doc ->
            try { doc.toObject(Story::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            catch (_: Exception) { null }
        }

    fun observeActiveStories(): Flow<List<Story>> =
        db.collection("stories")
            .whereIn("audience", listOf("public", "friends"))
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.documents.mapNotNull { doc ->
                    try { doc.toObject(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    catch (e: Exception) { android.util.Log.w("Stories", "Skipping malformed story document", e); null }
                }.filter { it.expiresAtMillis > now }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    suspend fun createStory(
        me: UserProfile,
        mediaDataUri: String,
        caption: String,
        audience: String = "friends"
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            require(mediaDataUri.length <= 350_000) { "Story image is too large. Choose a smaller image." }
            val expiresAt = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
            db.collection("stories").document().set(
                mapOf(
                    "authorId" to uid,
                    "authorName" to me.fullName.take(80),
                    "authorUsername" to me.username.take(40),
                    "authorPhotoUrl" to me.photoUrl.take(350_000),
                    "mediaUrl" to mediaDataUri,
                    "caption" to caption.trim().take(300),
                    "audience" to if (audience == "public") "public" else "friends",
                    "expiresAtMillis" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "stories")
            Result.failure(e)
        }
    }

    fun observeLegacyStoryReaction(storyId:String,uid:String):Flow<String?> =
        db.collection("stories").document(storyId).collection("reactions").document(uid).snapshots()
            .map { (it.getString("emoji") ?: "") as String? }
            .catch { if(it is CancellationException)throw it;emit(null) }
    suspend fun removeLegacyStoryReaction(storyId:String):Result<Unit> {
        return try {
            val uid=requireUserId()
            db.collection("stories").document(storyId).collection("reactions").document(uid).delete().await()
            Result.success(Unit)
        }catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
    }

    suspend fun reactToStory(story: Story, actor: UserProfile, emoji: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (story.id.isBlank() || emoji !in listOf("❤️", "😍", "😂", "🔥", "👏")) {
            return Result.failure(IllegalArgumentException("Invalid story reaction"))
        }
        return try {
            db.collection("stories").document(story.id)
                .collection("reactions").document(uid)
                .set(mapOf(
                    "userId" to uid,
                    "emoji" to emoji,
                    "actorName" to actor.fullName.take(80),
                    "actorPhotoUrl" to actor.photoUrl.take(350_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )).await()
            if (story.authorId != uid) {
                sendNotification(story.authorId, actor, "story_reaction", "${actor.fullName} reacted $emoji to your story", story.id)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stories/${story.id}/reactions/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("stories").document(storyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "stories/$storyId")
            Result.failure(e)
        }
    }

    // --- Notifications ---

    fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        db.collection("users").document(userId).collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeConfirmedActivity(userId:String,generation:Int):Flow<ActivityRead<List<AppNotification>>> =
        db.collection("users").document(userId).collection("notifications")
            .orderBy("createdAt",Query.Direction.DESCENDING).snapshots(MetadataChanges.INCLUDE).map{snap->
                val confirmed=!snap.metadata.isFromCache&&!snap.metadata.hasPendingWrites()
                ActivitySyncPolicy.snapshot(generation,confirmed,if(confirmed)snap.toObjects(AppNotification::class.java) else emptyList())
            }

    // User-initiated transactions affect only selected, confirmed event versions.
    // Missing rows are reconciled; a newly recreated event at the same ID is not changed.
    suspend fun updateConfirmedActivity(userId:String,items:List<AppNotification>,clear:Boolean){
        require(requireUserId()==userId)
        val collection=db.collection("users").document(userId).collection("notifications")
        items.filter{it.recipientId==userId&&com.example.core.PostLinks.validId(it.id)}
            .distinctBy{it.id}.chunked(100).forEach{chunk->
                db.runTransaction{tx->
                    val refs=chunk.map{collection.document(it.id)}
                    val rows=refs.map{tx.get(it)}
                    rows.forEachIndexed{index,row->
                        if(row.exists()){
                            val actual=row.toObject(AppNotification::class.java)?:error("Activity unavailable")
                            check(ActivitySyncPolicy.sameEvent(chunk[index],actual)){"Activity changed. Refresh."}
                            if(clear)tx.delete(refs[index]) else if(!actual.read)tx.update(refs[index],"read",true)
                        }
                    }
                    Unit
                }.await()
            }
    }

    suspend fun refreshNotifications(userId: String) {
        db.collection("users").document(userId).collection("notifications")
            .orderBy("createdAt", Query.Direction.DESCENDING).get(Source.SERVER).await()
    }

    suspend fun refreshFollowedActivity(userId: String, friendAuthors: Set<String>) {
        require(requireUserId() == userId)
        kotlinx.coroutines.coroutineScope {
            val user = db.collection("users").document(userId)
            val queries = listOf(db.collection("posts").whereEqualTo("audience", "public"),
                user.collection("following"), user.collection("blockedUsers"), user.collection("hiddenPosts"))
            queries.map { async { it.get(Source.SERVER).await() } }.forEach { it.await() }
            for (author in friendAuthors) {
                try { friendPostQuery(author).get(Source.SERVER).await() }
                catch (e: FirebaseFirestoreException) { if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e }
            }
        }
    }

    suspend fun sendNotification(
        recipientId: String,
        actor: UserProfile,
        type: String,
        message: String,
        targetId: String = ""
    ) {
        if (recipientId == actor.userId || recipientId.isBlank()) return
        try {
            db.collection("users").document(recipientId).collection("notifications").document().set(
                mapOf(
                    "recipientId" to recipientId,
                    "actorId" to actor.userId,
                    "actorName" to actor.fullName.take(80),
                    "actorPhotoUrl" to actor.photoUrl.take(350_000),
                    "type" to type,
                    "message" to message.take(240),
                    "targetId" to targetId.take(128),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$recipientId/notifications")
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("notifications").document(notificationId)
                .update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications/$notificationId")
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            notifications.filter { !it.read && it.recipientId == uid }.distinctBy { it.id }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    batch.update(db.collection("users").document(uid).collection("notifications").document(item.id), "read", true)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications")
            Result.failure(e)
        }
    }

    suspend fun clearAllNotifications(notifications: List<AppNotification>): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            notifications.filter { it.recipientId == uid }.distinctBy { it.id }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { item ->
                    batch.delete(db.collection("users").document(uid).collection("notifications").document(item.id))
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/notifications")
            Result.failure(e)
        }
    }

    // --- Block & Report ---

    fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> =
        db.collection("users").document(userId).collection("blockedUsers")
            .snapshots()
            .map { snap ->
                snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun blockUser(blockedUid: String, blockedName: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            require(uid != blockedUid && com.example.core.PostLinks.validId(blockedUid))
            val mine = db.collection("users").document(uid)
            val theirs = db.collection("users").document(blockedUid)
            val block = mine.collection("blockedUsers").document(blockedUid)
            // Block and remove both reciprocal follow pairs/pending requests atomically.
            // This also removes new-post activity for both accounts without publishing block lists.
            db.runTransaction { tx ->
                val already = tx.get(block)
                if (!already.exists()) tx.set(block, mapOf("blockedUid" to blockedUid,
                    "blockedName" to blockedName.take(80), "createdAt" to FieldValue.serverTimestamp()))
                tx.delete(mine.collection("following").document(blockedUid))
                tx.delete(theirs.collection("followers").document(uid))
                tx.delete(theirs.collection("following").document(uid))
                tx.delete(mine.collection("followers").document(blockedUid))
                tx.delete(mine.collection("followRequests").document(blockedUid))
                tx.delete(theirs.collection("followRequests").document(uid))
                Unit
            }.await()
            removeFriend(blockedUid)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/blockedUsers/$blockedUid")
            Result.failure(e)
        }
    }

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("blockedUsers").document(blockedUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid/blockedUsers/$blockedUid")
            Result.failure(e)
        }
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("reports").document().set(
                mapOf(
                    "reporterId" to uid,
                    "targetType" to targetType,
                    "targetId" to targetId.take(160),
                    "reason" to reason.trim().ifBlank { "Inappropriate content" }.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    // --- Favorite Custom Meme Stickers ---

    fun observeFavoriteMemes(userId: String): Flow<List<FavoriteMeme>> =
        db.collection("users").document(userId).collection("favoriteMemes")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(FavoriteMeme::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun saveFavoriteMeme(title: String, category: String, mediaDataUri: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("users").document(uid).collection("favoriteMemes").document().set(
                mapOf(
                    "ownerId" to uid,
                    "title" to title.trim().ifBlank { "My Meme" }.take(80),
                    "category" to category.take(40),
                    "mediaUrl" to mediaDataUri.take(350_000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/favoriteMemes")
            Result.failure(e)
        }
    }
}
