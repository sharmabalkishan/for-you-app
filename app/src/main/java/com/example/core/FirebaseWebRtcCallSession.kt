package com.example.core

import android.content.Context
import com.example.data.repository.CallSignalingRepository
import com.example.data.repository.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Connects the peer-to-peer voice-only engine to Firebase Firestore signaling.
 * Firestore stores only SDP/ICE metadata; voice media remains peer-to-peer.
 */
class FirebaseWebRtcCallSession private constructor(
    private val callId: String,
    private val myUid: String,
    private val isCaller: Boolean,
    private val signaling: CallSignalingRepository,
    private val scope: CoroutineScope,
    private val client: WebRtcCallClient,
    private val onState: (String) -> Unit,
    private val onError: (String) -> Unit
) {
    private val seenSignalIds = mutableSetOf<String>()
    private val pendingCandidates = mutableListOf<String>()
    private var remoteDescriptionReady = false
    private var signalsJob: Job? = null
    private var callStateJob: Job? = null
    private var closed = false

    fun connect() {
        check(!closed) { "Call session has ended." }
        if (signalsJob != null) return
        signalsJob = scope.launch {
            signaling.observeSignals(callId)
                .catch { error ->
                    reportError(error.localizedMessage ?: "Could not listen for voice-call signals. Check Firestore access and internet.")
                }
                .collect { signals ->
                    signals.filter { it.senderId != myUid && seenSignalIds.add(it.id) }
                        .forEach(::handleSignal)
                }
        }
        callStateJob = scope.launch {
            signaling.observeCall(callId)
                .catch { error ->
                    reportError(error.localizedMessage ?: "Could not monitor voice-call status.")
                }
                .collect { call ->
                when (call?.status) {
                    "ringing" -> if (isCaller) reportState("ringing")
                    "accepted" -> reportState("accepted")
                    "rejected" -> {
                        close()
                        reportState("rejected")
                    }
                    "cancelled", "ended" -> {
                        close()
                        reportState("ended")
                    }
                }
            }
        }
        if (isCaller) client.createOffer()
    }

    private fun handleSignal(signal: CallSignal) {
        if (closed) return
        try {
            when (signal.type) {
                "offer" -> if (!isCaller) {
                    client.acceptOffer(signal.payload) {
                        scope.launch {
                            remoteDescriptionReady = true
                            flushCandidates()
                        }
                    }
                }
                "answer" -> if (isCaller) {
                    client.acceptAnswer(signal.payload) {
                        scope.launch {
                            remoteDescriptionReady = true
                            flushCandidates()
                        }
                    }
                }
                "candidate" -> if (remoteDescriptionReady) {
                    client.addRemoteCandidate(signal.payload)
                } else {
                    pendingCandidates.add(signal.payload)
                }
            }
        } catch (error: Exception) {
            reportError(error.localizedMessage ?: "Could not process call signaling.")
        }
    }

    private fun flushCandidates() {
        if (!remoteDescriptionReady || closed) return
        val queued = pendingCandidates.toList()
        pendingCandidates.clear()
        queued.forEach { payload ->
            runCatching { client.addRemoteCandidate(payload) }
                .onFailure { reportError(it.localizedMessage ?: "Could not add network candidate.") }
        }
    }

    private fun reportState(value: String) {
        scope.launch(Dispatchers.Main.immediate) { onState(value) }
    }

    private fun reportError(value: String) {
        scope.launch(Dispatchers.Main.immediate) { onError(value) }
    }

    fun setMuted(muted: Boolean) = client.setMuted(muted)

    fun close() {
        if (closed) return
        closed = true
        signalsJob?.cancel()
        signalsJob = null
        callStateJob?.cancel()
        callStateJob = null
        pendingCandidates.clear()
        client.close()
    }

    companion object {
        suspend fun create(
            context: Context,
            callId: String,
            myUid: String,
            isCaller: Boolean,
            signaling: CallSignalingRepository,
            scope: CoroutineScope,
            onState: (String) -> Unit,
            onError: (String) -> Unit = {}
        ): FirebaseWebRtcCallSession {
            // WebRTC can emit ICE candidates immediately after SDP callbacks. Serialize
            // Firestore writes so concurrent coroutines cannot reorder offer/answer and
            // candidate signaling or overwhelm the signaling path on slower networks.
            val signalWriteMutex = Mutex()
            val client = WebRtcCallClient.create(
                context = context,
                onSignal = { type, payload ->
                    scope.launch {
                        runCatching {
                            signalWriteMutex.withLock { signaling.sendSignal(callId, type, payload) }
                        }
                            .onFailure { scope.launch(Dispatchers.Main.immediate) {
                                onError(it.localizedMessage ?: "Could not send call signal to Firebase.")
                            } }
                    }
                },
                onState = { state -> scope.launch(Dispatchers.Main.immediate) { onState(state) } },
                role = if (isCaller) "caller" else "answerer"
            )
            return FirebaseWebRtcCallSession(
                callId, myUid, isCaller, signaling, scope, client, onState, onError
            )
        }
    }
}
