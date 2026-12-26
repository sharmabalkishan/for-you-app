package com.example.data.repository

import android.util.LruCache
import com.example.core.FeedMediaPolicy
import com.example.core.PostLinks
import com.example.core.ProfileAnalyticsPolicy
import com.example.data.model.Post
import com.google.firebase.Timestamp
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import java.util.Date
import java.util.UUID

data class ProfileAnalytics(val views: Long, val reach: Long)

/** One qualifying public view per post/viewer/UTC day, one opaque reach key per author/viewer.
 * No new backend, no PII in dashboard documents, no historical backfill.
 */
class ProfileAnalyticsRepository(private val db: FirebaseFirestore) {
    companion object {
        private val workers = Semaphore(2)
        // Only a network optimization; the transaction and rules are the deduplication authority.
        private val done = LruCache<String, Boolean>(1024)
        private val failures = LruCache<String, Long>(256)
    }
    suspend fun record(uid: String, post: Post) {
        if (uid == post.authorId || post.audience != "public" || !PostLinks.validId(post.id) ||
            !PostLinks.validId(post.authorId) || !FeedMediaPolicy.hasSupportedMedia(post.mediaType, post.mediaUrls)) return
        val date = ProfileAnalyticsPolicy.dayStart(System.currentTimeMillis())
        val dayKey = date.toString()
        val dayStart = Timestamp(Date(date))
        val key = "$uid/${post.id}/$dayKey"
        workers.withPermit {
            if (done.get(key) == true || System.currentTimeMillis() - (failures.get(key) ?: 0L) < 60_000L) return@withPermit
            val ref = db.collection("posts").document(post.id)
            val mark = ref.collection("dailyAnalyticsViewers").document(uid)
            val author = db.collection("users").document(post.authorId)
            val mapping = author.collection("analyticsViewerKeys").document(uid)
            val daily = author.collection("analyticsDays").document(dayKey)
            try {
                db.runTransaction { tx ->
                    val watched = tx.get(mark)
                    if ((watched.getTimestamp("dayStart")?.toDate()?.time ?: -1L) >= date) return@runTransaction true
                    val current = tx.get(ref)
                    if (!current.exists() || current.getString("audience") != "public" || current.getString("authorId") != post.authorId)
                        return@runTransaction false
                    val existing = tx.get(mapping)
                    val token = existing.getString("token") ?: UUID.randomUUID().toString()
                    val reach = author.collection("analyticsReach").document(token)
                    val event = mapOf("dayKey" to dayKey, "dayStart" to dayStart, "token" to token)
                    tx.set(mark, event)
                    tx.set(daily, mapOf("dayStart" to dayStart, "views" to FieldValue.increment(1L), "lastPostId" to post.id), SetOptions.merge())
                    if (!existing.exists()) tx.set(mapping, mapOf("token" to token))
                    tx.set(reach, mapOf("lastSeenAt" to FieldValue.serverTimestamp(), "lastPostId" to post.id, "dayKey" to dayKey))
                    true
                }.await().let { if (it) done.put(key, true) }
            } catch (e: CancellationException) { throw e }
              catch (_: Exception) { failures.put(key, System.currentTimeMillis()) }
        }
    }

    suspend fun load(uid: String): ProfileAnalytics {
        val author = db.collection("users").document(uid)
        val cutoff = Timestamp(Date(ProfileAnalyticsPolicy.windowStart(System.currentTimeMillis())))
        val days = author.collection("analyticsDays").whereGreaterThanOrEqualTo("dayStart", cutoff).get(Source.SERVER).await()
        val reach = author.collection("analyticsReach").whereGreaterThanOrEqualTo("lastSeenAt", cutoff)
            .count().get(AggregateSource.SERVER).await().count
        return ProfileAnalytics(days.documents.sumOf { it.getLong("views") ?: 0L }, reach)
    }
}
