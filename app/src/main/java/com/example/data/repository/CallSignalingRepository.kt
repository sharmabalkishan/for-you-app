package com.example.data.repository

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Firestore is used only for WebRTC voice-call setup/signaling. Audio travels
 * peer-to-peer; no media is uploaded to Firestore or a paid relay.
 */
data class CallSession(
    val id: String = "",
    val chatId: String = "",
    val callerId: String = "",
    val receiverId: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "audio",
    val status: String = "ringing"
)

data class CallSignal(
    val id: String = "",
    val senderId: String = "",
    val type: String = "",
    val payload: String = ""
)

class CallSignalingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val callPushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun uid(): String = auth.currentUser?.uid
        ?: throw IllegalStateException("Please sign in before calling.")

    fun observeIncomingCalls(myUid: String): Flow<List<CallSession>> =
        db.collection("calls")
            .whereArrayContains("participantUids", myUid)
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { doc ->
                doc.toObject(CallSession::class.java)?.copy(id = doc.id)
            }.filter { it.receiverId == myUid && it.status == "ringing" } }

    fun observeCall(callId: String): Flow<CallSession?> =
        db.collection("calls").document(callId).snapshots().map { snap ->
            snap.toObject(CallSession::class.java)?.copy(id = snap.id)
        }

    fun observeSignals(callId: String): Flow<List<CallSignal>> =
        db.collection("calls").document(callId).collection("signals")
            .whereArrayContains("participantUids", uid())
            .snapshots()
            .map { snap -> snap.documents.mapNotNull { doc ->
                doc.toObject(CallSignal::class.java)?.copy(id = doc.id)
            } }

    suspend fun startCall(chatId: String, receiverId: String, callType: String): String {
        require(callType == "audio") { "Only voice calls are supported." }
        val callerId = uid()
        require(receiverId.isNotBlank() && receiverId != callerId) { "Invalid call recipient." }
        val callId = "call_${UUID.randomUUID().toString().replace("-", "")}"
        db.collection("calls").document(callId).set(
            mapOf(
                "chatId" to chatId,
                "callerId" to callerId,
                "receiverId" to receiverId,
                "participantUids" to listOf(callerId, receiverId),
                "callType" to callType,
                "status" to "ringing",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        // Never block the caller UI on the push gateway. The Firestore call document
        // is already live; the receiver observes it in realtime while push is best-effort.
        callPushScope.launch { runCatching { sendIncomingCallPush(callId) } }
        return callId
    }

    private suspend fun sendIncomingCallPush(callId: String) {
        val user = auth.currentUser ?: return
        val idToken = user.getIdToken(false).await().token ?: return
        withContext(Dispatchers.IO) {
            val connection = (URL("https://jazewxhaendzxqqnnxyb.supabase.co/functions/v1/send-call-push")
                .openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8_000
                readTimeout = 8_000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $idToken")
                setRequestProperty("Content-Type", "application/json")
            }
            try {
                val body = JSONObject().put("callId", callId).toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
                stream?.use { input -> while (input.read() != -1) { /* drain response */ } }
            } finally { connection.disconnect() }
        }
    }

    suspend fun sendSignal(callId: String, type: String, payload: String) {
        require(type in setOf("offer", "answer", "candidate")) { "Invalid call signal." }
        require(payload.isNotBlank() && payload.length <= 20_000) { "Call signal is too large." }
        val senderId = uid()
        val call = db.collection("calls").document(callId).get().await()
        val participants = call.get("participantUids") as? List<*>
            ?: throw IllegalStateException("Call session not found.")
        require(senderId in participants.filterIsInstance<String>()) { "You are not a participant in this call." }
        db.collection("calls").document(callId).collection("signals").document()
            .set(
                mapOf(
                    "senderId" to senderId,
                    "participantUids" to participants,
                    "type" to type,
                    "payload" to payload,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun updateStatus(callId: String, status: String) {
        require(status in setOf("accepted", "rejected", "cancelled", "ended")) { "Invalid call state." }
        db.collection("calls").document(callId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
    }
}
