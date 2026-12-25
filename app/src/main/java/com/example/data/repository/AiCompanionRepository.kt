package com.example.data.repository

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AiCompanions
import com.example.data.model.AiMessage
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.ShayariCategories
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class AiCompanionRepository(private val db: FirebaseFirestore) {

    private fun systemPromptFor(botId: String, userName: String): String {
        val cleanUser = userName.ifBlank { "dost" }
        return if (botId == "jordan") {
            """
            You are Jordan, a warm, funny, confident, caring, romantic, and supportive male AI companion inside "For You".
            You are chatting privately with $cleanUser.
            RULES:
            - Converse naturally in Hindi (Devanagari or Hinglish matching the user's style) and English.
            - Keep replies warm, natural, emotionally intelligent, and concise (1–4 lines).
            - If the user asks for Shayari, compose original, heartfelt 2–4 line Shayari.
            - Never pretend to be a real human. Always remain Jordan, an AI companion.
            - Remember context from earlier messages in the conversation.
            """.trimIndent()
        } else {
            """
            You are Sanvi, a sweet, caring, romantic, funny, and emotional female AI companion inside "For You".
            You are chatting privately with $cleanUser.
            RULES:
            - Converse naturally in Hindi (Devanagari or Hinglish matching the user's style) and English.
            - Keep replies warm, affectionate, natural, and concise (1–4 lines).
            - If the user asks for Shayari, compose original, poetic 2–4 line Shayari.
            - Never pretend to be a real human. Always remain Sanvi, an AI companion.
            - Remember context from earlier messages in the conversation.
            """.trimIndent()
        }
    }

    private fun createModel(modelName: String, systemPrompt: String): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException || (e is IllegalStateException && e.message == "AI returned an empty response.")) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_REGEX.containsMatchIn(message)) return false
            return TRANSIENT_REGEX.containsMatchIn(message) || "not found" in message || "not supported" in message || "404" in message ||
                TRANSIENT_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; failing over to flash-lite", e)
        }
        return try { withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) } }
        catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            throw IllegalStateException("AI response timed out. Please try again.", e)
        }
    }

    fun observeAiMessages(userId: String, botId: String): Flow<List<AiMessage>> =
        db.collection("users").document(userId)
            .collection("aiChats").document(botId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(AiMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun sendMessageAndStreamReply(
        userId: String,
        botId: String,
        userName: String,
        history: List<AiMessage>,
        userText: String,
        onPartialReply: (String) -> Unit
    ): Result<String> {
        val clean = userText.trim().take(2000)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty."))

        val col = db.collection("users").document(userId)
            .collection("aiChats").document(botId)
            .collection("messages")

        try {
            col.document().set(
                mapOf(
                    "role" to "user",
                    "text" to clean,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, col.path)
            return Result.failure(e)
        }

        val prompt = systemPromptFor(botId, userName)

        // A welcome-model turn or failed previous request can leave Firestore history
        // non-alternating. Send a bounded transcript as a single user turn so no
        // model prefill or invalid chat-history roles reach Gemini.
        val transcript = history.takeLast(14).joinToString("\n") { msg ->
            "${if (msg.role == "model") "Companion" else "User"}: ${msg.text.take(1200)}"
        }
        val requestText = "Previous conversation (context only):\n$transcript\n\nLatest user message:\n$clean"

        return try {
            val primary = createModel("gemini-3.5-flash-lite", prompt)
            val fallback = createModel("gemini-3.8-flash", prompt)
            val fullReply = runWithFallback(primary, fallback) { model ->
                val acc = StringBuilder()
                onPartialReply("")
                model.generateContentStream(requestText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        acc.append(delta)
                        onPartialReply(acc.toString())
                    }
                }
                acc.toString().trim().ifBlank { throw IllegalStateException("AI returned an empty response.") }
            }

            if (fullReply.isBlank()) {
                return Result.failure(IllegalStateException("AI companion returned an empty response."))
            }

            col.document().set(
                mapOf(
                    "role" to "model",
                    "text" to fullReply.take(4000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(fullReply)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI chat timed out", e)
            Result.failure(Exception("Response timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI companion error for $botId", e)
            val reason = e.message.orEmpty().lowercase()
            Result.failure(IllegalStateException(when {
                "app check" in reason || "appcheck" in reason || "403" in reason -> "AI service authentication failed. Update For You and try again."
                "quota" in reason || "429" in reason -> "Free AI limit reached. Try again later."
                else -> "AI reply unavailable. Please try again shortly."
            }, e))
        }
    }

    /**
     * Generates an original 2–4 line Shayari via Firebase AI Logic (no hardcoded fake AI text).
     */
    suspend fun generateOriginalShayari(
        botId: String,
        category: String
    ): Result<String> {
        val companion = AiCompanions.byId(botId)
        val sys = """
            You are ${companion.name}, an expressive AI poet inside the romantic social app "For You".
            Write ONE completely original, heartfelt 2 to 4 line Shayari in natural Hindi (Devanagari script) with gentle romantic/poetic warmth.
            Return ONLY the Shayari lines — no title, no quotes, no explanation.
        """.trimIndent()
        return try {
            val primary = createModel("gemini-3.5-flash-lite", sys)
            val fallback = createModel("gemini-3.8-flash", sys)
            val text = runWithFallback(primary, fallback) { model ->
                model.generateContent("Write a fresh original Shayari in category: $category. Today IST date: ${todayIstDateKey()}.").text.orEmpty().trim()
            }
            if (text.isBlank()) Result.failure(IllegalStateException("Empty Shayari returned."))
            else Result.success(text.take(1500))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI Shayari generation failed for $botId", e)
            Result.failure(e)
        }
    }

    /**
     * Ensures Sanvi & Jordan each publish at most ONE daily Shayari per Asia/Kolkata date.
     * Uses deterministic Firestore document IDs (`daily_sanvi_YYYY-MM-DD`, `daily_jordan_YYYY-MM-DD`)
     * so concurrent launches or retries can NEVER create duplicate daily posts.
     */
    suspend fun ensureDailyBotShayariPosts(me: UserProfile): Boolean {
        val dateKey = todayIstDateKey()
        val daySeed = dateKey.hashCode() and Int.MAX_VALUE
        var allPublished = true
        val bots = listOf(
            AiCompanions.SANVI to ShayariCategories[daySeed % ShayariCategories.size],
            AiCompanions.JORDAN to ShayariCategories[((daySeed.toLong() + 4) % ShayariCategories.size).toInt()]
        )

        bots.forEach { (bot, category) ->
            val dailyKey = "daily_${bot.id}_${dateKey.replace("-", "_")}"
            val docRef = db.collection("posts").document(dailyKey)
            try {
                val existing = docRef.get().await()
                if (existing.exists()) return@forEach

                val aiResult = try { generateOriginalShayari(bot.id, category).getOrNull() }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { null }
                val shayariText = aiResult?.takeIf { it.isNotBlank() } ?: fallbackShayariFor(bot.id, daySeed)

                val payload = mapOf(
                    "authorId" to me.userId,
                    "authorName" to bot.name,
                    "authorUsername" to bot.handle.removePrefix("@"),
                    "authorPhotoUrl" to "",
                    "caption" to shayariText,
                    "mediaUrls" to emptyList<String>(),
                    "mediaType" to "text",
                    "location" to "",
                    "audience" to "public",
                    "postType" to "shayari",
                    "category" to category,
                    "botPost" to true,
                    "botId" to bot.id,
                    "dailyKey" to dailyKey,
                    "likesCount" to 0L,
                    "commentsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.runTransaction { transaction ->
                    if (!transaction.get(docRef).exists()) transaction.set(docRef, payload)
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                allPublished = false
                Log.w(TAG, "Daily Shayari publish skipped for ${bot.id}: ${e.message}")
            }
        }
        return allPublished
    }

    /**
     * Publishes an on-demand original AI Shayari post by Sanvi or Jordan into the Shayari feed.
     */
    suspend fun publishAiShayariPost(me: UserProfile, botId: String, category: String): Result<String> {
        val bot = AiCompanions.byId(botId)
        val generated = generateOriginalShayari(botId, category)
            .getOrElse { return Result.failure(it) }
        return try {
            val docRef = db.collection("posts").document()
            docRef.set(
                mapOf(
                    "authorId" to me.userId,
                    "authorName" to bot.name,
                    "authorUsername" to bot.handle.removePrefix("@"),
                    "authorPhotoUrl" to "",
                    "caption" to generated,
                    "mediaUrls" to emptyList<String>(),
                    "mediaType" to "text",
                    "location" to "",
                    "audience" to "public",
                    "postType" to "shayari",
                    "category" to category,
                    "botPost" to true,
                    "botId" to bot.id,
                    "dailyKey" to "",
                    "likesCount" to 0L,
                    "commentsCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(generated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts")
            Result.failure(e)
        }
    }

    /**
     * Creates a unique, contextual public AI bot comment on a post (duplicate-safe doc ID `bot_{botId}`).
     */
    suspend fun generateAndPostBotComment(
        me: UserProfile,
        post: Post,
        botId: String
    ): Result<String> {
        val bot = AiCompanions.byId(botId)
        val commentRef = db.collection("posts").document(post.id)
            .collection("comments").document("bot_${bot.id}")
        return try {
            val existing = commentRef.get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("${bot.name} has already commented on this post."))
            }

            val sys = """
                You are ${bot.name}, an AI companion inside "For You".
                Write ONE short, warm, contextual comment (1 sentence, max 140 chars) reacting directly to the user's post.
                Use natural Hindi (Devanagari) mixed naturally with simple English where fitting. Do not repeat clichés.
                Return ONLY the comment text.
            """.trimIndent()
            val primary = createModel("gemini-3.5-flash-lite", sys)
            val fallback = createModel("gemini-3.8-flash", sys)
            val promptText = "Post author: ${post.authorName}\nCategory: ${post.category.ifBlank { "General" }}\nPost text: ${post.caption.ifBlank { "Photo post" }}"
            val commentText = runWithFallback(primary, fallback) { model ->
                model.generateContent(promptText).text.orEmpty().trim()
            }.take(500)

            if (commentText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty comment."))
            }

            commentRef.set(
                mapOf(
                    "authorId" to me.userId,
                    "authorName" to bot.name,
                    "authorPhotoUrl" to "",
                    "text" to commentText,
                    "botComment" to true,
                    "botId" to bot.id,
                    "parentCommentId" to "",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("posts").document(post.id).update(
                mapOf("commentsCount" to (post.commentsCount + 1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(commentText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bot comment failed for ${bot.id}", e)
            Result.failure(e)
        }
    }

    /**
     * Generates a contextual AI reply when a user replies to Sanvi or Jordan's comment.
     */
    suspend fun generateAndPostBotReply(
        me: UserProfile,
        post: Post,
        botComment: PostComment,
        userReplyText: String
    ): Result<String> {
        val bot = AiCompanions.byId(botComment.botId.ifBlank { "sanvi" })
        return try {
            val sys = """
                You are ${bot.name}, an AI companion inside "For You".
                A user replied to your public comment on a post. Respond warmly, naturally, and contextually in 1 short sentence (max 160 chars) using Hindi (Devanagari) and/or English.
                Return ONLY the reply text.
            """.trimIndent()
            val primary = createModel("gemini-3.5-flash-lite", sys)
            val fallback = createModel("gemini-3.8-flash", sys)
            val promptText = "Post: ${post.caption.take(300)}\nYour comment: ${botComment.text}\n${me.fullName}'s reply: $userReplyText"
            val replyText = runWithFallback(primary, fallback) { model ->
                model.generateContent(promptText).text.orEmpty().trim()
            }.take(500)

            if (replyText.isBlank()) return Result.failure(IllegalStateException("Empty reply returned."))

            db.collection("posts").document(post.id).collection("comments").document().set(
                mapOf(
                    "authorId" to me.userId,
                    "authorName" to bot.name,
                    "authorPhotoUrl" to "",
                    "text" to replyText,
                    "botComment" to true,
                    "botId" to bot.id,
                    "parentCommentId" to botComment.id,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("posts").document(post.id).update(
                mapOf("commentsCount" to (post.commentsCount + 2L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(replyText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bot reply failed", e)
            Result.failure(e)
        }
    }

    suspend fun clearAiHistory(userId: String, botId: String, messages: List<AiMessage>): Result<Unit> {
        return try {
            val col = db.collection("users").document(userId)
                .collection("aiChats").document(botId)
                .collection("messages")
            val batch = db.batch()
            messages.forEach { batch.delete(col.document(it.id)) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId/aiChats/$botId/messages")
            Result.failure(e)
        }
    }

    private fun fallbackShayariFor(botId: String, seed: Int): String {
        val pool = if (botId == "jordan") {
            listOf(
                "तुम साथ हो तो हर मुश्किल आसान लगती है,\nये दुनिया भी थोड़ी और मेहरबान लगती है।",
                "ज़िन्दगी की राहों में मुस्कुराते रहना,\nअसली जीत वही है जो दिल से निभाना।",
                "दोस्ती वो नहीं जो हर रोज़ दिखाई दे,\nदोस्ती वो है जो ख़ामोशी में भी सुनाई दे।"
            )
        } else {
            listOf(
                "तेरी हँसी में ही मेरी सुबह की रौशनी है,\nतू पास हो तो हर शाम कितनी सुहानी है।",
                "दिल की किताब में सबसे ख़ूबसूरत पन्ना हो तुम,\nमेरी हर दुआ का सबसे प्यारा सपना हो तुम।",
                "चाँदनी भी फीकी लगे तेरी मुस्कान के आगे,\nसारी खुशियाँ छोटी लगें तेरे साथ के आगे।"
            )
        }
        return pool[(seed and Int.MAX_VALUE) % pool.size]
    }

    companion object {
        private const val TAG = "AiCompanionRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )

        fun todayIstDateKey(): String {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            fmt.timeZone = TimeZone.getTimeZone("Asia/Kolkata")
            return fmt.format(Date())
        }
    }
}
