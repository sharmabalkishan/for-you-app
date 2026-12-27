package com.example.data.repository

import com.example.core.DiscoveryCatalog
import com.example.core.DiscoveryRead
import com.example.core.DiscoveryReadPolicy
import com.example.core.PostAccessPolicy
import com.example.core.PostLinks
import com.example.data.model.DirectoryEntry
import com.example.data.model.Post
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Read-only, screen-scoped Explore data. Reuse the existing query shapes; never fetch friends' posts here. */
class DiscoveryRepository(private val db: FirebaseFirestore) {
    private val auth = FirebaseAuth.getInstance()
    private fun directory() = db.collection("directory")
    private fun publicPosts() = db.collection("posts").whereEqualTo("audience", "public")
    private fun privateList(uid: String, name: String) = db.collection("users").document(uid).collection(name)
    private fun accountMatches(uid: String) = PostLinks.validId(uid) && auth.currentUser?.uid == uid

    private fun <T> confirmed(uid: String, query: Query, decode: (QuerySnapshot) -> T): Flow<DiscoveryRead<T>> =
        query.snapshots(MetadataChanges.INCLUDE)
            .map<QuerySnapshot, DiscoveryRead<T>> { snapshot ->
                if (!accountMatches(uid)) DiscoveryRead.Failed
                else DiscoveryReadPolicy.snapshot(snapshot.metadata.isFromCache, snapshot.metadata.hasPendingWrites()) { decode(snapshot) }
            }.onStart { emit(DiscoveryRead.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(DiscoveryRead.Failed)
            }

    fun observe(uid: String, media: Boolean): Flow<DiscoveryRead<DiscoveryCatalog>> {
        if (!accountMatches(uid)) return flowOf(DiscoveryRead.Failed)
        val people = confirmed(uid, directory()) { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                runCatching { doc.toObject(DirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .getOrNull()?.takeIf { entry -> entry.userId == doc.id && PostLinks.validId(entry.userId) }
            }
        }
        val blocked = confirmed(uid, privateList(uid, "blockedUsers")) { it.documents.map { doc -> doc.id }.toSet() }
        val posts: Flow<DiscoveryRead<List<Post>>> = if (media) confirmed(uid, publicPosts()) { snapshot ->
            snapshot.documents.mapNotNull { doc ->
                runCatching { doc.toObject(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .getOrNull()?.takeIf(PostAccessPolicy::validMediaRecord)
            }
        } else flowOf(DiscoveryRead.Confirmed(emptyList()))
        val hidden: Flow<DiscoveryRead<Set<String>>> = if (media)
            confirmed(uid, privateList(uid, "hiddenPosts")) { it.documents.map { doc -> doc.id }.toSet() }
        else flowOf(DiscoveryRead.Confirmed(emptySet()))
        return combine(people, posts, blocked, hidden) { a, b, c, d ->
            if (!accountMatches(uid)) DiscoveryRead.Failed else DiscoveryReadPolicy.catalog(a, b, c, d)
        }
    }

    /** An explicit pull/Retry actually rechecks the exact server queries. No writes or friend-query fan-out. */
    suspend fun refresh(uid: String, media: Boolean): Boolean {
        if (!accountMatches(uid)) return false
        return try {
            withTimeoutOrNull(DiscoveryReadPolicy.READ_TIMEOUT_MS) {
                coroutineScope {
                    val queries = mutableListOf<Query>(directory(), privateList(uid, "blockedUsers"))
                    if (media) { queries.add(publicPosts()); queries.add(privateList(uid, "hiddenPosts")) }
                    val reads = queries.map { query -> async {
                        val snapshot = query.get(Source.SERVER).await()
                        !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites()
                    } }
                    reads.map { it.await() }.all { it } && accountMatches(uid)
                }
            } == true
        } catch (error: CancellationException) { throw error }
          catch (_: Exception) { false }
    }
}
