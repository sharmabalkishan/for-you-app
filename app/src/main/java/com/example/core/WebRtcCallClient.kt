package com.example.core

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Base64
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.RTCStatsCollectorCallback
import org.webrtc.RTCStatsReport
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Minimal peer-to-peer audio engine. Signaling is supplied by CallSignalingRepository;
 * media remains on the peer connection configured with short-lived Metered ICE/TURN credentials.
 */
class WebRtcCallClient private constructor(
    context: Context,
    private val onSignal: (type: String, payload: String) -> Unit,
    private val onState: (String) -> Unit,
    private val isCaller: Boolean,
    iceServers: List<PeerConnection.IceServer>
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val previousAudioMode = audioManager.mode
    private val previousSpeakerphoneState = audioManager.isSpeakerphoneOn
    private val previousCommunicationDevice =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) audioManager.communicationDevice else null
    private val audioModule: JavaAudioDeviceModule
    private val factory: PeerConnectionFactory
    private val peer: PeerConnection
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var audioTransceiver: RtpTransceiver? = null
    private val seenCandidates = mutableSetOf<String>()
    @Volatile private var closed = false
    private val statsHandler = Handler(Looper.getMainLooper())
    private val statsRunnable = object : Runnable {
        override fun run() {
            if (closed) return
            runCatching {
                peer.getStats(object : RTCStatsCollectorCallback {
                    override fun onStatsDelivered(report: RTCStatsReport) {
                        if (closed) return
                        val interesting = report.statsMap.values.filter { stat ->
                            stat.type == "inbound-rtp" ||
                                stat.type == "outbound-rtp" ||
                                stat.type == "media-source" ||
                                stat.type == "candidate-pair" ||
                                stat.type == "transport"
                        }
                        interesting.forEach { stat ->
                            val fields = stat.members
                                .filterKeys { it in setOf(
                                    "kind", "mediaType", "packetsSent", "bytesSent",
                                    "packetsReceived", "bytesReceived", "audioLevel",
                                    "totalAudioEnergy", "totalSamplesDuration", "state", "nominated",
                                    "selected", "currentRoundTripTime",
                                    "availableOutgoingBitrate", "dtlsState"
                                ) }
                                .entries
                                .joinToString(" ") { "${it.key}=${it.value}" }
                            Log.i("ForYouVoiceStats", "${stat.type} $fields")
                        }
                        if (interesting.isEmpty()) {
                            Log.i("ForYouVoiceStats", "No RTP/transport stats reported yet")
                        }
                    }
                })
            }.onFailure { Log.w("ForYouVoiceStats", "getStats failed", it) }
            if (!closed) statsHandler.postDelayed(this, 5_000L)
        }
    }

    init {
        // Route both capture and playout through Android's in-call audio path.
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        // Android 12+ requires communication-device routing for reliable call
        // output selection. Fall back to the legacy speakerphone switch on older OSes.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            val speaker = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            }
            if (speaker != null) audioManager.setCommunicationDevice(speaker)
        } else {
            @Suppress("DEPRECATION")
            run { audioManager.isSpeakerphoneOn = true }
        }
        // Use WebRTC's Android VoIP capture default (VOICE_COMMUNICATION).
        // Android tunes this source for two-way voice and can apply the device's
        // communication capture path. Avoid forcing raw MIC on OEM devices.
        // Keep one echo/noise-processing path: platform AEC/NS, without also
        // forcing legacy goog* processing constraints on the WebRTC audio source.
        audioModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()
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
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        peer = requireNotNull(factory.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                if (closed) return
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
                if (closed) return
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
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                (receiver.track() as? AudioTrack)?.apply {
                    setEnabled(true)
                    setVolume(1.0)
                }
            }
            override fun onTrack(transceiver: org.webrtc.RtpTransceiver) {
                // Explicitly enable the incoming audio track so remote playout is
                // not dependent on an implicit transceiver default.
                (transceiver.receiver.track() as? AudioTrack)?.apply {
                    setEnabled(true)
                    setVolume(1.0)
                }
            }
        }) ?: error("Could not create WebRTC peer connection."))
        // Let the configured Android VoIP audio device module own capture
        // processing; do not stack legacy software AEC/NS/AGC constraints on top.
        val source = factory.createAudioSource(MediaConstraints())
        val track = factory.createAudioTrack("foryou-audio", source)
        audioSource = source
        audioTrack = track
        check(track.state() == MediaStreamTrack.State.LIVE &&
            setAndVerifyMicrophoneEnabled(true, track::setEnabled, track::enabled)) {
            "Could not initialize the local microphone track."
        }
        track.setVolume(1.0)
        // The caller creates the offered audio m-line. The answerer deliberately
        // waits for setRemoteDescription(offer): libwebrtc then creates/associates
        // the receiver transceiver for that exact m-line. Attaching the answerer's
        // microphone to that negotiated transceiver avoids a detached local
        // transceiver (a common Unified Plan one-way-audio failure mode).
        if (isCaller) {
            audioTransceiver = requireNotNull(peer.addTransceiver(
                track,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV,
                    listOf("foryou-stream")
                )
            )) { "Could not create caller audio transceiver." }
            // addTransceiver(track, ...) already installs the caller track.
            // Do not replace it again or change the sender wrapper ownership.
        }
        // Periodic RTP/ICE telemetry distinguishes microphone capture, network
        // delivery, and remote playout failures without logging IPs or credentials.
        statsHandler.post(statsRunnable)
    }

    fun createOffer() {
        checkOpen()
        peer.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                if (closed) return
                logAudioDirection("offer", description.description)
                peer.setLocalDescription(object : SdpObserver {
                    override fun onSetSuccess() { if (!closed) onSignal("offer", description.description) }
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
                if (closed) return
                // Use the transceiver created/associated by libwebrtc for the
                // incoming offer's audio m-line. Do not attach the microphone to
                // a pre-created local transceiver that may not be the negotiated
                // m-line on every Unified Plan implementation.
                // getTransceivers() disposes wrappers returned by its previous
                // invocation in this WebRTC SDK. Snapshot it once and reuse it.
                val negotiatedTransceivers = peer.transceivers
                val negotiatedAudio = negotiatedTransceivers.firstOrNull {
                    it.receiver.track() is AudioTrack
                }
                if (negotiatedAudio == null) {
                    onState("failed:Remote offer did not create an audio transceiver.")
                    return
                }
                if (closed) return
                val localTrack = audioTrack
                // setEnabled returns whether the state changed, not whether an
                // already-enabled track is valid. A deliberately muted live track
                // is also valid; never override the user's mute choice on answer.
                if (localTrack == null || localTrack.state() != MediaStreamTrack.State.LIVE) {
                    onState("failed:Local microphone track is unavailable.")
                    return
                }
                negotiatedAudio.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
                val sender = negotiatedAudio.sender
                val attached = sender.setTrack(localTrack, false)
                if (!attached || sender.track()?.id() != localTrack.id()) {
                    onState("failed:Could not attach the microphone to the negotiated audio sender.")
                    return
                }
                audioTransceiver = negotiatedAudio
                Log.i("ForYouVoice", "Answerer microphone attached to negotiated audio m-line; enabled=" +
                    localTrack.enabled() + "; transceivers=" + negotiatedTransceivers.size)
                onRemoteDescriptionSet()
                peer.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) {
                        if (closed) return
                        logAudioDirection("answer", description.description)
                        peer.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() { if (!closed) onSignal("answer", description.description) }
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
            override fun onSetSuccess() { if (!closed) onRemoteDescriptionSet() }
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
        if (closed) return
        val track = audioTrack ?: return
        if (!setAndVerifyMicrophoneEnabled(!muted, track::setEnabled, track::enabled)) {
            onState("failed:Could not change microphone mute state.")
        }
    }

    fun close() {
        if (closed) return
        closed = true
        statsHandler.removeCallbacks(statsRunnable)
        runCatching { audioTrack?.setEnabled(false); audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { peer.close(); peer.dispose() }
        runCatching { factory.dispose() }
        runCatching { audioModule.release() }
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                val previous = previousCommunicationDevice
                if (previous != null && audioManager.availableCommunicationDevices.any { it.id == previous.id }) {
                    audioManager.setCommunicationDevice(previous)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                run { audioManager.isSpeakerphoneOn = previousSpeakerphoneState }
            }
            audioManager.mode = previousAudioMode
        }
    }

    // Log only the negotiated audio direction, never raw SDP or ICE data.
    private fun logAudioDirection(type: String, sdp: String) {
        val audioSection = sdp.lineSequence().dropWhile { !it.startsWith("m=audio ") }
            .drop(1).takeWhile { !it.startsWith("m=") }
        val direction = audioSection.map { it.trim() }.firstOrNull {
            it in setOf("a=sendrecv", "a=sendonly", "a=recvonly", "a=inactive")
        } ?: "default"
        Log.i("ForYouVoice", "$type audio direction=$direction")
    }

    private fun checkOpen() = check(!closed) { "Call has already ended." }

    companion object {
        @Volatile private var initialized = false
        private val callAudioFocusListener = AudioManager.OnAudioFocusChangeListener { }
        @Volatile private var callAudioFocusRequest: android.media.AudioFocusRequest? = null

        fun acquireCallAudioFocus(context: Context) {
            val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val request = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(callAudioFocusListener)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .build()
                callAudioFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    callAudioFocusListener,
                    AudioManager.STREAM_VOICE_CALL,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                )
            }
        }

        fun releaseCallAudioFocus(context: Context) {
            val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                callAudioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
                callAudioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(callAudioFocusListener)
            }
        }

        suspend fun create(
            context: Context,
            onSignal: (type: String, payload: String) -> Unit,
            onState: (String) -> Unit,
            isCaller: Boolean
        ): WebRtcCallClient {
            val iceServers = withContext(Dispatchers.IO) {
                val apiKey = String(Base64.getDecoder().decode(BuildConfig.METERED_TURN_API_KEY_BASE64), Charsets.UTF_8)
                check(apiKey.isNotBlank()) {
                    "Secure voice relay is not configured in this build. Please install the latest signed update."
                }
                val keyFingerprint = MessageDigest.getInstance("SHA-256").digest(apiKey.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }.take(12)
                val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
                val endpoint = URL(
                    "https://foryouvoice.metered.live/api/v1/turn/credentials?apiKey=$encodedKey"
                )
                val connection = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    check(status in 200..299) {
                        "Could not load voice relay servers (HTTP $status; key $keyFingerprint; ${body.take(100)}). Please retry."
                    }
                    val response = JSONArray(body)
                    buildList {
                        for (index in 0 until response.length()) {
                            val item = response.getJSONObject(index)
                            val urlValue = item.get("urls")
                            val urls = when (urlValue) {
                                is JSONArray -> (0 until urlValue.length()).map { urlValue.getString(it) }
                                else -> listOf(urlValue.toString())
                            }
                            urls.forEach { relayUrl ->
                                val builder = PeerConnection.IceServer.builder(relayUrl)
                                val username = item.optString("username")
                                val password = item.optString("credential")
                                if (username.isNotBlank()) builder.setUsername(username)
                                if (password.isNotBlank()) builder.setPassword(password)
                                add(builder.createIceServer())
                            }
                        }
                    }.also { check(it.isNotEmpty()) { "Metered returned no ICE servers." } }
                } finally {
                    connection.disconnect()
                }
            }
            return WebRtcCallClient(context, onSignal, onState, isCaller, iceServers)
        }
    }
}
