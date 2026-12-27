package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.InboxSourceSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.example.data.model.Post
import com.example.data.model.StoryV2
import com.example.data.model.pairDocId
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to chat.")

    fun observeChats(userId: String): Flow<List<ChatThread>> =
        db.collection("chats")
            .whereArrayContains("participantUids", userId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }

    fun observeInboxChats(userId:String):Flow<InboxSourceSnapshot<List<ChatThread>>> =
        db.collection("chats").whereArrayContains("participantUids",userId).snapshots(MetadataChanges.INCLUDE).map{snap->
            InboxSourceSnapshot(snap.toObjects(ChatThread::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedByDescending{it.updatedAt?.toDate()?.time?:0L},!snap.metadata.isFromCache&&!snap.metadata.hasPendingWrites())
        }

    suspend fun refreshInbox(uid:String){
        require(requireUserId()==uid)
        db.collection("chats").whereArrayContains("participantUids",uid).get(Source.SERVER).await()
    }

    fun observeChat(chatId: String): Flow<ChatThread?> =
        db.collection("chats").document(chatId)
            .snapshots()
            .map { snap ->
                snap.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    /**
     * Streams messages for a chat with client-side chronological ordering (avoids composite index lag)
     * and configurable pagination window (returns the latest [pageLimit] messages).
     */
    fun observeMessageHistory(chatId:String):Flow<List<ChatMessage>> =
        db.collection("chats").document(chatId).collection("messages").snapshots()
            .map{snap->snap.toObjects(ChatMessage::class.java,DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy{it.createdAt?.toDate()?.time?:Long.MAX_VALUE}}

    fun observeMessages(chatId:String,userId:String,pageLimit:Int=50):Flow<List<ChatMessage>> =
        observeMessageHistory(chatId).map{it.takeLast(pageLimit.coerceAtLeast(1))}

    fun observeMessageCount(chatId: String, userId: String): Flow<Int> =
        db.collection("chats").document(chatId).collection("messages")
            .snapshots()
            .map { it.size() }

    suspend fun ensureChat(otherUid: String, isFriend: Boolean): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if(uid==otherUid||!com.example.core.PostLinks.validId(otherUid))return Result.failure(IllegalArgumentException("Invalid chat recipient"))
        val chatId = pairDocId(uid, otherUid)
        return try {
            val ref = db.collection("chats").document(chatId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "participantUids" to listOf(uid, otherUid),
                        "lastMessage" to "",
                        "lastSenderId" to "",
                        "theme" to "Soft Love",
                        "status" to if (isFriend) "active" else "request",
                        "requestedBy" to uid,
                        "unreadBy" to emptyList<String>(),
                        "unreadCounts" to mapOf(uid to 0L, otherUid to 0L),
                        "mutedBy" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatId: String,
        otherUid: String,
        type: String,
        text: String,
        mediaUrl: String = "",
        clientMessageId: String = "",
        mediaSizeBytes: Long = 0L,
        durationSeconds: Long = 0L,
        lat: Double? = null,
        lng: Double? = null,
        locationLabel: String = "",
        gameType: String = "",
        gameSessionId: String = "",
        gameStatus: String = "",
        replyToMessageId: String = "",
        replyToText: String = ""
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val chatRef = db.collection("chats").document(chatId)
            // Use sanitized clientMessageId as doc ID to guarantee idempotent duplicate prevention on retry
            val safeDocId = clientMessageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(120)
            val msgRef = if (safeDocId.isNotBlank()) {
                chatRef.collection("messages").document(safeDocId)
            } else {
                chatRef.collection("messages").document()
            }

            val payload = mutableMapOf<String, Any>(
                "senderId" to uid,
                "receiverId" to otherUid,
                "participantUids" to listOf(uid, otherUid),
                "type" to type,
                "text" to text.take(2000),
                "deliveredBy" to listOf(uid),
                "readBy" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (safeDocId.isNotBlank()) payload["clientMessageId"] = safeDocId
            if (mediaUrl.isNotBlank()) payload["mediaUrl"] = mediaUrl.take(350_000)
            if (mediaSizeBytes > 0L) payload["mediaSizeBytes"] = mediaSizeBytes
            if (durationSeconds > 0L) payload["durationSeconds"] = durationSeconds
            if (lat != null) payload["lat"] = lat
            if (lng != null) payload["lng"] = lng
            if (locationLabel.isNotBlank()) payload["locationLabel"] = locationLabel.take(160)
            if (gameType.isNotBlank()) payload["gameType"] = gameType.take(40)
            if (gameSessionId.isNotBlank()) payload["gameSessionId"] = gameSessionId.take(128)
            if (gameStatus.isNotBlank()) payload["gameStatus"] = gameStatus.take(30)
            if (replyToMessageId.isNotBlank()) payload["replyToMessageId"] = replyToMessageId.take(128)
            if (replyToText.isNotBlank()) payload["replyToText"] = replyToText.take(240)

            val preview = when (type) {
                "photo" -> "Sent a photo"
                "video" -> "Shared a video"
                "gif" -> "Sent a GIF"
                "location" -> "Shared a location"
                "meme" -> "Sent a meme"
                "game_invite" -> "Game invite: $text"
                else -> text.take(120)
            }
            // Stable message ID + atomic message/preview/counter: a retry can't double-increment unread.
            val committed=db.runTransaction{tx->
                val thread=tx.get(chatRef)
                val previous=tx.get(msgRef)
                val members=thread.get("participantUids") as? List<*>
                check(members?.toSet()==setOf(uid,otherUid)&&uid!=otherUid){"Chat is unavailable"}
                if(previous.exists()){
                    check(previous.getString("senderId")==uid&&previous.getString("receiverId")==otherUid){"Message ID already used"}
                    return@runTransaction false
                }
                tx.set(msgRef,payload)
                tx.update(chatRef,mapOf(
                    "lastMessage" to preview,"lastMessageType" to type,"lastMessageTypeAt" to FieldValue.serverTimestamp(),"lastSenderId" to uid,
                    "unreadBy" to FieldValue.arrayUnion(otherUid),
                    "unreadCounts.$otherUid" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
                true
            }.await()

            // Push delivery is best-effort and only attempted for a new committed message.
            try {
                if(committed)sendPushNotification(chatId, msgRef.id)
            } catch (e: CancellationException){throw e} catch (_: Exception) {
                // The Firestore message remains sent; push can be retried independently.
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun sharePost(chatId: String, otherUid: String, post: Post, note: String = ""): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        if (post.audience == "private") return Result.failure(IllegalArgumentException("Private posts cannot be shared."))
        if (!com.example.core.PostAccessPolicy.validMediaRecord(post)) return Result.failure(IllegalArgumentException("Post unavailable."))
        return try {
            val chatRef = db.collection("chats").document(chatId)
            val message = chatRef.collection("messages").document()
            // Resolve every shared card from live authorized data. Do not persist raw
            // media or captions that could remain after an audience change.
            val publicPreview = post.audience == "public"
            val shared = mapOf(
                "postId" to post.id, "authorId" to post.authorId,
                "authorHandle" to (if (publicPreview) "@${post.authorUsername}" else ""),
                "authorAvatarUrl" to "",
                "thumbnailUrl" to "",
                "captionPreview" to "",
                "mediaType" to if (post.mediaType == "video") "video" else "image"
            )
            val batch = db.batch()
            batch.set(message, mapOf("messageId" to message.id, "senderId" to uid,
                "receiverId" to otherUid, "participantUids" to listOf(uid, otherUid),
                "type" to "shared_post", "text" to note.take(2000), "sharedPost" to shared,
                "deliveredBy" to listOf(uid), "readBy" to listOf(uid), "createdAt" to FieldValue.serverTimestamp()))
            val preview = if(post.mediaType == "video") {
                if(publicPreview && post.authorUsername.isNotBlank()) "Sent a clip by @"+post.authorUsername.take(60) else "Sent a clip"
            } else if(post.mediaType=="carousel") "Shared a carousel" else "Shared a post"
            batch.update(chatRef, mapOf("lastMessage" to preview, "lastMessageType" to "shared_post", "lastMessageTypeAt" to FieldValue.serverTimestamp(), "lastSenderId" to uid,
                "unreadBy" to FieldValue.arrayUnion(otherUid), "unreadCounts.$otherUid" to FieldValue.increment(1L),
                "updatedAt" to FieldValue.serverTimestamp()))
            batch.commit().await()
            try { sendPushNotification(chatId, message.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            Result.success(Unit)
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages"); Result.failure(e) }
    }

    // Story-only path: a retry uses the exact same recipient/message ID and a
    // successful transaction writes the message, inbox preview and unread count together.
    suspend fun sendStory(otherUid:String,story:StoryV2,note:String,reply:Boolean,isFriend:Boolean,
        clientMessageId:String="story_"+UUID.randomUUID().toString(),notificationScope:CoroutineScope?=null):Result<Unit> {
        val uid=try{requireUserId()}catch(e:Exception){return Result.failure(e)}
        if(uid==otherUid||!com.example.core.PostLinks.validId(otherUid)||!com.example.core.PostLinks.validId(clientMessageId))
            return Result.failure(IllegalArgumentException("Invalid story delivery"))
        val chatId=pairDocId(uid,otherUid)
        return try{
            val chatRef=db.collection("chats").document(chatId)
            val message=chatRef.collection("messages").document(clientMessageId)
            val type=if(reply)"story_reply" else "story_share"
            val preview=if(reply)"Replied to your story" else "Shared a story"
            val committed=db.runTransaction{tx->
                val thread=tx.get(chatRef)
                if(thread.exists()){
                    check((thread.get("participantUids") as? List<*>)?.toSet()==setOf(uid,otherUid)){"Chat unavailable"}
                    val previous=tx.get(message)
                    if(previous.exists()){
                        check(previous.getString("senderId")==uid&&previous.getString("receiverId")==otherUid&&
                            previous.getString("type")==type&&previous.getString("storyShare.storyId")==story.id&&
                            previous.getString("storyShare.storyAuthorId")==story.authorId){"Message ID already used"}
                        // Reconcile even if the original story expired or the message was edited.
                        return@runTransaction false
                    }
                }
                check(story.isActive()&&(if(reply)story.allowReplies&&otherUid==story.authorId&&note.isNotBlank() else story.allowShare)){"Story unavailable"}
                val metadata=mapOf("storyId" to story.id,"storyAuthorId" to story.authorId,"storyAuthorName" to "",
                    "storyExpiresAt" to (story.expiresAt?:error("Expired story")),"audience" to story.audience)
                val payload=mapOf("messageId" to message.id,"senderId" to uid,"receiverId" to otherUid,
                    "participantUids" to listOf(uid,otherUid),"type" to type,"text" to note.take(2000),"storyShare" to metadata,
                    "deliveredBy" to listOf(uid),"readBy" to listOf(uid),"createdAt" to FieldValue.serverTimestamp())
                if(thread.exists()){
                    tx.update(chatRef,mapOf("lastMessage" to preview,"lastMessageType" to type,"lastMessageTypeAt" to FieldValue.serverTimestamp(),
                        "lastSenderId" to uid,"unreadBy" to FieldValue.arrayUnion(otherUid),"unreadCounts.$otherUid" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()))
                }else{
                    // Create the thread only if its first story message is authorized too.
                    // A missing parent cannot authorize a child read; the unique ID is used
                    // for create and the unchanged rules reject overwriting orphaned messages.
                    tx.set(chatRef,mapOf("participantUids" to listOf(uid,otherUid),"theme" to "Soft Love","status" to if(isFriend)"active" else "request",
                        "requestedBy" to uid,"lastMessage" to preview,"lastMessageType" to type,"lastMessageTypeAt" to FieldValue.serverTimestamp(),
                        "lastSenderId" to uid,"unreadBy" to listOf(otherUid),"unreadCounts" to mapOf(uid to 0L,otherUid to 1L),
                        "mutedBy" to emptyList<String>(),"createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp()))
                }
                tx.set(message,payload)
                true
            }.await()
            // Push transport is best-effort, not the Firestore delivery receipt.
            // In the account controller it runs independently of the UI send state.
            if(committed){
                if(notificationScope!=null)notificationScope.launch{
                    try{if(auth.currentUser?.uid==uid)sendPushNotification(chatId,message.id)}
                    catch(e:CancellationException){throw e}catch(_:Exception){}
                }else try{sendPushNotification(chatId,message.id)}catch(e:CancellationException){throw e}catch(_:Exception){}
            }
            Result.success(Unit)
        }catch(e:CancellationException){throw e}catch(e:Exception){
            Result.failure(e)
        }
    }

    private suspend fun sendPushNotification(chatId: String, messageId: String) {
        val user = auth.currentUser ?: return
        val idToken = user.getIdToken(false).await().token ?: return
        withContext(Dispatchers.IO) {
            val connection = (URL("https://jazewxhaendzxqqnnxyb.supabase.co/functions/v1/send-chat-push")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $idToken")
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                val body = JSONObject()
                    .put("chatId", chatId)
                    .put("messageId", messageId)
                    .toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
                stream?.use { input -> while (input.read() != -1) { /* drain response */ } }
            } finally {
                connection.disconnect()
            }
        }
    }

    suspend fun markChatRead(chat: ChatThread, shareReadReceipt: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val hasUnreadCount = (chat.unreadCounts[uid] ?: 0L) > 0L
        if (uid !in chat.unreadBy && !hasUnreadCount) return Result.success(Unit)
        return try {
            val updates = mutableMapOf<String, Any>(
                "unreadBy" to FieldValue.arrayRemove(uid), "unreadCounts.$uid" to 0L
            )
            if (shareReadReceipt) updates["readAt.$uid"] = FieldValue.serverTimestamp()
            val ref=db.collection("chats").document(chat.id)
            db.runTransaction{tx->
                val latest=tx.get(ref)
                // A newer incoming message must not be cleared by an older read snapshot.
                val raw=latest.get("unreadCounts") as? Map<*,*>
                val current=(raw?.get(uid) as? Number)?.toLong()?:0L
                if(latest.getTimestamp("updatedAt")==chat.updatedAt&&current==(chat.unreadCounts[uid]?:0L)){
                    tx.update(ref,updates)
                }
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val clean = newText.trim().take(2000)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty."))
        return try {
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(mapOf("text" to clean, "edited" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(mapOf("text" to "This message was deleted", "deleted" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun markMessagesDeliveredAndRead(
        chatId: String,
        myUid: String,
        messages: List<ChatMessage>,
        sendReadReceipts: Boolean = true
    ) {
        val pending = messages.filter {
            it.id.isNotBlank() &&
                it.senderId != myUid &&
                (myUid !in it.deliveredBy || (sendReadReceipts && myUid !in it.readBy))
        }.takeLast(30)
        if (pending.isEmpty()) return
        try {
            val batch = db.batch()
            val col = db.collection("chats").document(chatId).collection("messages")
            pending.forEach { msg ->
                val ref = col.document(msg.id)
                val nextDelivered = (msg.deliveredBy + myUid).distinct().take(2)
                if (sendReadReceipts) {
                    val nextRead = (msg.readBy + myUid).distinct().take(2)
                    batch.update(
                        ref,
                        mapOf(
                            "deliveredBy" to nextDelivered,
                            "readBy" to nextRead
                        )
                    )
                } else {
                    batch.update(ref, mapOf("deliveredBy" to nextDelivered))
                }
            }
            batch.commit().await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun markChatMessagesDeliveredOnly(chats: List<ChatThread>, myUid: String) {
        chats.filter { myUid in it.unreadBy }.take(5).forEach { chat ->
            try {
                val snap = db.collection("chats").document(chat.id).collection("messages")
                    .whereArrayContains("participantUids", myUid)
                    .get().await()
                val msgs = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.senderId != myUid && myUid !in it.deliveredBy }
                    .takeLast(15)
                if (msgs.isNotEmpty()) {
                    val batch = db.batch()
                    val col = db.collection("chats").document(chat.id).collection("messages")
                    msgs.forEach { msg ->
                        batch.update(col.document(msg.id), "deliveredBy", (msg.deliveredBy + myUid).distinct().take(2))
                    }
                    batch.commit().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    suspend fun reactToMessage(chatId: String, messageId: String, emoji: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val allowed = setOf("❤️", "😍", "😂", "🥹", "🔥", "👍", "😘", "💋")
        if (emoji != null && emoji !in allowed) return Result.failure(IllegalArgumentException("Invalid reaction"))
        return try {
            val ref = db.collection("chats").document(chatId).collection("messages").document(messageId)
            if (emoji == null) ref.update("reactions.$uid", FieldValue.delete()).await()
            else ref.update("reactions.$uid", emoji).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun updateChatTheme(chatId: String, themeLabel: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("chats").document(chatId).update(
                mapOf("theme" to themeLabel, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun toggleMuteChat(chat: ChatThread): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val next = if (uid in chat.mutedBy) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            db.collection("chats").document(chat.id).update("mutedBy", next).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/${chat.id}")
            Result.failure(e)
        }
    }

    suspend fun acceptMessageRequest(chatId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val uid=requireUserId()
            val ref=db.collection("chats").document(chatId)
            val pref=db.collection("users").document(uid).collection("inboxPreferences").document(chatId)
            db.runTransaction{tx->
                val current=tx.get(ref)
                if(current.getString("status")=="active")return@runTransaction Unit
                check(current.getString("status")=="request"&&current.getString("requestedBy")!=uid){"Only the recipient may accept a request"}
                tx.update(ref,mapOf("status" to "active","updatedAt" to FieldValue.serverTimestamp()))
                tx.set(pref,mapOf("declinedRequest" to false,"general" to false),SetOptions.merge())
                Unit
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun deleteChat(chatId: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("chats").document(chatId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun updateGameInviteStatus(chatId: String, messageId: String, status: String): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update("gameStatus", status).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(e)
        }
    }
}
