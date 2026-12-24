package com.example.core

import android.content.Context
import com.example.data.repository.CallSignalingRepository
import com.example.data.repository.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Connects the peer-to-peer WebRTC engine to Firebase Firestore signaling.
 * Firestore stores only SDP/ICE metadata; call media remains peer-to-peer.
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
            signaling.observeSignals(callId).collect { signals ->
                signals.filter { it.senderId != myUid && seenSignalIds.add(it.id) }
                    .forEach(::handleSignal)
            }
        }
        // Stop the peer connection when the other participant rejects/ends the call.
        callStateJob = scope.launch {
            signaling.observeCall(callId).collect { call ->
                when (call?.status) {
                    "rejected", "cancelled", "ended" -> {
                        close()
                        onRemoteEnded(call.status)
                    }
                }
            }
        }
        if (isCaller) client.createOffer()
    }

    private fun onRemoteEnded(status: String) {
        // ICE callbacks can arrive on WebRTC's worker thread; the caller owns UI dispatch.
        onState(if (status == "rejected") "rejected" else "ended")
    }

    private fun handleSignal(signal: CallSignal) {
        if (closed) return
        try {
            when (signal.type) {
                "offer" -> if (!isCaller) {
                    client.acceptOffer(signal.payload)
                    remoteDescriptionReady = true
                    flushCandidates()
                }
                "answer" -> if (isCaller) {
                    client.acceptAnswer(signal.payload)
                    remoteDescriptionReady = true
                    flushCandidates()
                }
                "candidate" -> if (remoteDescriptionReady) {
                    client.addRemoteCandidate(signal.payload)
                } else {
                    pendingCandidates.add(signal.payload)
                }
            }
        } catch (error: Exception) {
            onError(error.localizedMessage ?: "Could not process call signaling.")
        }
    }

    private fun flushCandidates() {
        pendingCandidates.toList().forEach { payload ->
            runCatching { client.addRemoteCandidate(payload) }
                .onFailure { onError(it.localizedMessage ?: "Could not add network candidate.") }
        }
        pendingCandidates.clear()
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
        fun create(
            context: Context,
            callId: String,
            myUid: String,
            isCaller: Boolean,
            signaling: CallSignalingRepository,
            scope: CoroutineScope,
            onState: (String) -> Unit,
            onError: (String) -> Unit = {}
        ): FirebaseWebRtcCallSession {
            val client = WebRtcCallClient(
                context = context,
                onSignal = { type, payload ->
                    scope.launch {
                        runCatching { signaling.sendSignal(callId, type, payload) }
                            .onFailure { onError(it.localizedMessage ?: "Could not send call signal to Firebase.") }
                    }
                },
                onState = onState
            )
            return FirebaseWebRtcCallSession(
                callId, myUid, isCaller, signaling, scope, client, onState, onError
            )
        }
    }
}
