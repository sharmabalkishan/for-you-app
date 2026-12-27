package com.example.data.repository

import com.example.core.LocationSharePolicy
import com.example.core.LiveLocationPolicy
import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToInt

/** Session location is not a chat message or history. Only the latest approximate point is stored. */
@Keep @IgnoreExtraProperties
data class LiveLocationPoint(
    val sessionId: String = "",
    val ownerUid: String = "",
    val recipientUid: String = "",
    val latitudeE3: Int = 0,
    val longitudeE3: Int = 0,
    val startedAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val latitude get() = latitudeE3 / 1000.0
    val longitude get() = longitudeE3 / 1000.0

    fun visible(nowMillis: Long): Boolean = LiveLocationPolicy.visible(sessionId, latitudeE3, longitudeE3,
        startedAt?.toDate()?.time, updatedAt?.toDate()?.time, nowMillis)
}

class LiveLocationRepository(private val db: FirebaseFirestore) {
    private fun ref(chatId: String, ownerUid: String) =
        db.collection("chats").document(chatId).collection("liveLocations").document(ownerUid)

    private fun coordinates(lat: Double, lng: Double): Map<String, Int> {
        val value = requireNotNull(LocationSharePolicy.approximate(lat, lng))
        return mapOf("latitudeE3" to (value.first * 1000.0).roundToInt(),
            "longitudeE3" to (value.second * 1000.0).roundToInt())
    }

    // A recipient never receives a cached point without current server authorization.
    fun observePeer(chatId: String, owner: String, recipient: String): Flow<LiveLocationPoint?> =
        ref(chatId, owner).snapshots(MetadataChanges.INCLUDE).map { snap ->
            if (snap.metadata.isFromCache) null else snap.toObject(LiveLocationPoint::class.java)
                ?.takeIf { it.ownerUid == owner && it.recipientUid == recipient }
        }.retryWhen { failure, attempt ->
            if (failure is CancellationException) throw failure
            emit(null)
            delay((15_000L * (attempt + 1)).coerceAtMost(120_000L))
            true
        }

    suspend fun start(chatId: String, owner: String, peer: String, session: String, lat: Double, lng: Double, consent: () -> Boolean) {
        val doc = ref(chatId, owner)
        // A transaction fails offline instead of queueing a new consented share
        // which could surface unexpectedly when the device reconnects.
        db.runTransaction { tx ->
            tx.get(doc)
            check(consent()) { "Location sharing stopped" }
            tx.set(doc, coordinates(lat, lng) + mapOf(
                "ownerUid" to owner, "recipientUid" to peer, "sessionId" to session,
                "startedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp()
            ))
            Unit
        }.await()
    }

    suspend fun update(chatId: String, owner: String, session: String, lat: Double, lng: Double, consent: () -> Boolean) {
        val doc = ref(chatId, owner)
        db.runTransaction { tx ->
            val old = tx.get(doc)
            check(consent() && old.exists() && old.getString("sessionId") == session) { "Location share ended" }
            tx.update(doc, coordinates(lat, lng) + mapOf("updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
    }

    // Never delete a newer share created by this account on another device.
    suspend fun stop(chatId: String, owner: String, session: String) {
        val doc = ref(chatId, owner)
        db.runTransaction { tx ->
            val current = tx.get(doc)
            if (current.exists() && current.getString("sessionId") == session) tx.delete(doc)
            Unit
        }.await()
    }
}
