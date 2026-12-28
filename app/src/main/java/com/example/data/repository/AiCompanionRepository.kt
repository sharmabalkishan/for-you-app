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
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.FirebaseAI
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.ai.GenerativeModel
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

    @Volatile private var preferAiIntegrity = false

    private fun createModel(modelName: String, systemPrompt: String, app: FirebaseApp, limitedUse: Boolean): GenerativeModel =
        FirebaseAI.getInstance(app, GenerativeBackend.googleAI(), limitedUse).generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPrompt) }
        )

    // Same application ID, Firebase project, certificate and accounts. This
    // internal SDK instance is isolated to AI requests, so the default
    // reCAPTCHA provider used by the rest of For You is never replaced.
    private fun aiIntegrityApp(): FirebaseApp = synchronized(AI_APP_LOCK) {
        val main = FirebaseApp.getInstance()
        FirebaseApp.getApps(main.applicationContext).firstOrNull { it.name == AI_INTEGRITY_APP }
            ?: FirebaseApp.initializeApp(main.applicationContext, main.options, AI_INTEGRITY_APP).also {
                FirebaseAppCheck.getInstance(it).installAppCheckProviderFactory(
                    PlayIntegrityAppCheckProviderFactory.getInstance()
                )
            }
    }

    private suspend fun <T> generateWithVerifiedRetry(systemPrompt: String, block: suspend (GenerativeModel) -> T): T {
        val main = FirebaseApp.getInstance()
        check(FirebaseAuth.getInstance(main).currentUser != null) { "AI requires a signed-in For You account" }
        suspend fun generate(app: FirebaseApp, limited: Boolean = false): T {
            val primary = createModel("gemini-3.5-flash-lite", systemPrompt, app, limited)
            val fallback = createModel("gemini-3.8-flash", systemPrompt, app, limited)
            return runWithFallback(primary, fallback, block)
        }
        val firstIsIntegrity = !BuildConfig.DEBUG && preferAiIntegrity
        val firstApp = if (firstIsIntegrity) aiIntegrityApp() else main
        try {
            return generate(firstApp)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = AiFailurePolicy.classify(e)
            if (!failure.canRefreshAuth) throw e
            Log.w(TAG, "AI auth rejected: ${failure.code}; attempting one verified retry")
            val retryApp = if (!BuildConfig.DEBUG && !firstIsIntegrity) aiIntegrityApp() else main
            // The SDK normally obtains tokens itself. On an auth failure only,
            // check the real provider result so an invalid placeholder cannot
            // be mistaken for a verified token. Never print or persist it.
            try {
                withTimeout(20_000L) {
                    FirebaseAppCheck.getInstance(retryApp).getAppCheckToken(retryApp === firstApp).await()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                throw AiVerificationException(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw AiVerificationException(e)
            }
            val useLimited = AiFailurePolicy.requiresLimitedUse(e)
            val result = generate(retryApp, useLimited)
            preferAiIntegrity = retryApp !== main
            return result
        }
    }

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
            Log.w(TAG, "Primary model timed out; trying fallback")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure: ${AiFailurePolicy.classify(e).code}; trying fallback")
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
        onPartialReply: (String) -> Unit,
        onReplySaved: (String,String) -> Unit = {_,_->}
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
            val fullReply = generateWithVerifiedRetry(prompt) { model ->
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

            val replyRef=col.document()
            val savedText=fullReply.take(4000)
            replyRef.set(
                mapOf(
                    "role" to "model",
                    "text" to savedText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Notification failure must never turn a successfully saved reply into a failed chat.
            runCatching{onReplySaved(replyRef.id,savedText)}
            Result.success(fullReply)
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "AI chat timed out")
            Result.failure(Exception("Response timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = if (e is AiVerificationException) AiFailureKind.APP_CHECK else AiFailurePolicy.classify(e)
            Log.w(TAG, "AI companion request rejected: ${failure.code}")
            Result.failure(IllegalStateException(failure.display))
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
            val text = generateWithVerifiedRetry(sys) { model ->
                model.generateContent("Write a fresh original Shayari in category: $category. Today IST date: ${todayIstDateKey()}.").text.orEmpty().trim()
            }
            if (text.isBlank()) Result.failure(IllegalStateException("Empty Shayari returned."))
            else Result.success(text.take(1500))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI Shayari generation failed: ${AiFailurePolicy.classify(e).code}")
            Result.failure(e)
        }
    }

    /**
     * Media-only feed policy: do not auto-publish standalone bot text posts.
     * Historical posts and AI conversation behavior remain unchanged.
     */
    suspend fun ensureDailyBotShayariPosts(me: UserProfile): Boolean = true

    /**
     * A generated Shayari must be attached to a photo in the ordinary composer.
     * Do not bypass the media-required repository/rule boundary.
     */
    suspend fun publishAiShayariPost(me: UserProfile, botId: String, category: String): Result<String> =
        Result.failure(IllegalStateException("Choose a photo and add your Shayari in the post composer."))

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
            val promptText = "Post author: ${post.authorName}\nCategory: ${post.category.ifBlank { "General" }}\nPost text: ${post.caption.ifBlank { "Photo post" }}"
            val commentText = generateWithVerifiedRetry(sys) { model ->
                model.generateContent(promptText).text.orEmpty().trim()
            }.take(500)

            if (commentText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty comment."))
            }

            PostCommentWrites.create(db, db.collection("posts").document(post.id), commentRef,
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
            )
            Result.success(commentText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bot comment failed: ${AiFailurePolicy.classify(e).code}")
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
            val promptText = "Post: ${post.caption.take(300)}\nYour comment: ${botComment.text}\n${me.fullName}'s reply: $userReplyText"
            val replyText = generateWithVerifiedRetry(sys) { model ->
                model.generateContent(promptText).text.orEmpty().trim()
            }.take(500)

            if (replyText.isBlank()) return Result.failure(IllegalStateException("Empty reply returned."))

            val postRef = db.collection("posts").document(post.id)
            PostCommentWrites.create(db, postRef, postRef.collection("comments").document(),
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
            )
            Result.success(replyText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bot reply failed: ${AiFailurePolicy.classify(e).code}")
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
        private const val AI_INTEGRITY_APP = "ForYouAiIntegrity"
        private val AI_APP_LOCK = Any()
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
