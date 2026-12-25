package com.example.core

import android.content.Context
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Minimal peer-to-peer audio engine. Signaling is supplied by CallSignalingRepository;
 * media remains on the direct peer connection. STUN-only connectivity is best effort.
 */
class WebRtcCallClient(
    context: Context,
    private val onSignal: (type: String, payload: String) -> Unit,
    private val onState: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioModule = JavaAudioDeviceModule.builder(appContext).createAudioDeviceModule()
    private val factory: PeerConnectionFactory
    private val peer: PeerConnection
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private val seenCandidates = mutableSetOf<String>()
    private var closed = false

    init {
        synchronized(WebRtcCallClient::class.java) {
            if (!initialized) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
                initialized = true
            }
        }
        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioModule)
            .createPeerConnectionFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        peer = requireNotNull(factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                onState(when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> "connected"
                    PeerConnection.IceConnectionState.DISCONNECTED -> "reconnecting"
                    PeerConnection.IceConnectionState.FAILED -> "failed:ICE connection failed. Check both phones' internet connection and retry."
                    // A local PeerConnection teardown is not proof that the other
                    // participant hung up. Firestore call status owns hang-up state.
                    PeerConnection.IceConnectionState.CLOSED -> "closed"
                    else -> "connecting"
                })
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
            override fun onIceCandidate(candidate: IceCandidate) {
                val json = JSONObject()
                    .put("sdpMid", candidate.sdpMid)
                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                    .put("candidate", candidate.sdp)
                onSignal("candidate", json.toString())
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
            override fun onAddStream(stream: org.webrtc.MediaStream) = Unit
            override fun onRemoveStream(stream: org.webrtc.MediaStream) = Unit
            override fun onDataChannel(channel: org.webrtc.DataChannel) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) = Unit
            override fun onTrack(transceiver: org.webrtc.RtpTransceiver) = Unit
        }) ?: error("Could not create WebRTC peer connection."))
        val source = factory.createAudioSource(MediaConstraints())
        val track = factory.createAudioTrack("foryou-audio", source)
        audioSource = source
        audioTrack = track
        track.setEnabled(true)
        peer.addTrack(track, listOf("foryou-stream"))
    }

    fun createOffer() {
        checkOpen()
        peer.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                peer.setLocalDescription(object : SdpObserver {
                    override fun onSetSuccess() { onSignal("offer", description.description) }
                    override fun onSetFailure(error: String) { onState("failed: $error") }
                    override fun onCreateSuccess(sdp: SessionDescription) = Unit
                    override fun onCreateFailure(error: String) = Unit
                }, description)
            }
            override fun onSetSuccess() = Unit
            override fun onCreateFailure(error: String) { onState("failed: $error") }
            override fun onSetFailure(error: String) = Unit
        }, MediaConstraints())
    }

    fun acceptOffer(sdp: String, onRemoteDescriptionSet: () -> Unit) {
        checkOpen()
        val offer = SessionDescription(SessionDescription.Type.OFFER, sdp)
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                onRemoteDescriptionSet()
                peer.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) {
                        peer.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() { onSignal("answer", description.description) }
                            override fun onSetFailure(error: String) { onState("failed: $error") }
                            override fun onCreateSuccess(sdp: SessionDescription) = Unit
                            override fun onCreateFailure(error: String) = Unit
                        }, description)
                    }
                    override fun onSetSuccess() = Unit
                    override fun onCreateFailure(error: String) { onState("failed: $error") }
                    override fun onSetFailure(error: String) = Unit
                }, MediaConstraints())
            }
            override fun onSetFailure(error: String) { onState("failed: $error") }
            override fun onCreateSuccess(sdp: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = Unit
        }, offer)
    }

    fun acceptAnswer(sdp: String, onRemoteDescriptionSet: () -> Unit) {
        checkOpen()
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() = onRemoteDescriptionSet()
            override fun onSetFailure(error: String) { onState("failed: $error") }
            override fun onCreateSuccess(sdp: SessionDescription) = Unit
            override fun onCreateFailure(error: String) = Unit
        }, SessionDescription(SessionDescription.Type.ANSWER, sdp))
    }

    fun addRemoteCandidate(payload: String) {
        checkOpen()
        val json = JSONObject(payload)
        val candidate = IceCandidate(
            json.getString("sdpMid"),
            json.getInt("sdpMLineIndex"),
            json.getString("candidate")
        )
        val key = "${candidate.sdpMid}:${candidate.sdpMLineIndex}:${candidate.sdp}"
        if (seenCandidates.add(key)) peer.addIceCandidate(candidate)
    }

    fun setMuted(muted: Boolean) {
        if (!closed) audioTrack?.setEnabled(!muted)
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { audioTrack?.setEnabled(false); audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { peer.close(); peer.dispose() }
        runCatching { factory.dispose() }
        runCatching { audioModule.release() }
    }

    private fun checkOpen() = check(!closed) { "Call has already ended." }

    companion object {
        @Volatile private var initialized = false
    }
}
