package com.example.core

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.media.MediaRecorder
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
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.StatsObserver
import org.webrtc.StatsReport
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
    iceServers: List<PeerConnection.IceServer>,
    private val role: String
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val previousAudioMode = audioManager.mode
    private val previousSpeakerphoneState = audioManager.isSpeakerphoneOn
    private val previousCommunicationDevice: AudioDeviceInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioManager.communicationDevice else null
    private val statsHandler = Handler(Looper.getMainLooper())
    private val statsPoll = object : Runnable {
        override fun run() {
            if (closed) return
            collectRtpDiagnostics()
            statsHandler.postDelayed(this, 5000L)
        }
    }
    private val audioModule: JavaAudioDeviceModule
    private val factory: PeerConnectionFactory
    private val peer: PeerConnection
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var audioTransceiver: RtpTransceiver
    private val seenCandidates = mutableSetOf<String>()
    private var closed = false

    init {
        // Establish the Android VoIP route before creating WebRTC's audio device.
        applyVoiceAudioRoute("peer-created")
        // Android's VOICE_COMMUNICATION capture source is the platform VoIP path;
        // unlike raw MIC it cooperates with the device's call-mode microphone DSP.
        audioModule = JavaAudioDeviceModule.builder(appContext)
            .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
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
                Log.i(TAG, "ICE_STATE role=$role state=$state")
                onState(when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        // Android/OEM audio routing can be reset while WebRTC starts
                        // its native audio device. Re-apply the communication route
                        // only after ICE is live, then record the actual route/volume.
                        applyVoiceAudioRoute("ice-connected")
                        statsHandler.removeCallbacks(statsPoll)
                        statsHandler.post(statsPoll)
                        "connected"
                    }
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
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<out org.webrtc.MediaStream>) {
                (receiver.track() as? AudioTrack)?.apply {
                    setEnabled(true)
                    setVolume(1.0)
                    Log.i(TAG, "REMOTE_AUDIO role=$role callback=onAddTrack enabled=${enabled()} volume=1.0")
                } ?: Log.w(TAG, "REMOTE_AUDIO role=$role callback=onAddTrack received no audio track")
            }
            override fun onTrack(transceiver: org.webrtc.RtpTransceiver) {
                // Explicitly enable the incoming audio track so remote playout is
                // not dependent on an implicit transceiver default.
                (transceiver.receiver.track() as? AudioTrack)?.apply {
                    setEnabled(true)
                    setVolume(1.0)
                    Log.i(TAG, "REMOTE_AUDIO role=$role callback=onTrack enabled=${enabled()} volume=1.0 direction=${transceiver.direction} currentDirection=${transceiver.currentDirection}")
                } ?: Log.w(TAG, "REMOTE_AUDIO role=$role callback=onTrack has no audio track direction=${transceiver.direction} currentDirection=${transceiver.currentDirection}")
            }
        }) ?: error("Could not create WebRTC peer connection."))
        // Explicitly request WebRTC voice processing as well as the Android
        // communication-mode input path. These constraints are understood by the
        // bundled WebRTC 125 engine and keep quiet uplinks from being suppressed.
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val source = factory.createAudioSource(audioConstraints)
        val track = factory.createAudioTrack("foryou-audio", source)
        audioSource = source
        audioTrack = track
        track.setEnabled(true)
        track.setVolume(1.0)
        Log.i(TAG, "LOCAL_AUDIO role=$role created enabled=${track.enabled()} mutedByDefault=false permissionGranted=true")
        // Explicitly negotiate a bidirectional audio m-line on BOTH peers.
        // This makes the answerer's microphone transmission an explicit part
        // of the negotiated session rather than relying on implicit defaults.
        // Create the SEND_RECV transceiver directly. Looking it up again in
        // peer.transceivers immediately after addTrack() is not reliable across
        // all bundled WebRTC builds and can return no match even though a sender
        // was created. addTransceiver() returns the exact transceiver we need.
        audioTransceiver = requireNotNull(
            peer.addTransceiver(
                track,
                RtpTransceiver.RtpTransceiverInit(
                    RtpTransceiver.RtpTransceiverDirection.SEND_RECV
                )
            )
        ) { "Could not create the local microphone transceiver." }
        val localSender = audioTransceiver.sender
        Log.i(TAG, "LOCAL_AUDIO role=$role addedBeforeAnswer=true enabled=${track.enabled()} senderTrackEnabled=${(localSender.track() as? AudioTrack)?.enabled()} transceiverDirection=${audioTransceiver.direction}")
    }

    private fun applyVoiceAudioRoute(reason: String) {
        // Start calls on the private earpiece route. Forcing the loudspeaker here
        // can feed the remote voice back into the microphone on devices where the
        // OEM echo canceller is ineffective, producing repeated/echoed speech.
        // Android can still select a Bluetooth communication device when paired.
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val earpiece = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val routed = earpiece != null && audioManager.setCommunicationDevice(earpiece)
            Log.i(
                TAG,
                "VOICE_ROUTE reason=$reason earpiece_available=${earpiece != null} routed=$routed " +
                    "active_device=${audioManager.communicationDevice?.type} " +
                    "voice_volume=${audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)}/${audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)} " +
                    "microphone_muted=${audioManager.isMicrophoneMute}"
            )
        } else {
            audioManager.isSpeakerphoneOn = false
            Log.i(
                TAG,
                "VOICE_ROUTE reason=$reason speakerphone=${audioManager.isSpeakerphoneOn} " +
                    "voice_volume=${audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)}/${audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)} " +
                    "microphone_muted=${audioManager.isMicrophoneMute}"
            )
        }
    }

    fun createOffer() {
        checkOpen()
        Log.i(TAG, "SDP_DIRECTION role=$role stage=before-createOffer direction=${audioTransceiver.direction} trackEnabled=${audioTrack?.enabled()}")
        peer.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription) {
                logAudioSdp("offer", description.description)
                logTransceiverDirections("offer-created")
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
        check(appContext.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { "Microphone permission is required to answer a voice call." }
        Log.i(TAG, "ANSWERER_ACCEPT role=$role recordAudioGranted=true localTrackEnabled=${audioTrack?.enabled()} before-setRemoteDescription")
        logAudioSdp("remote-offer", sdp)
        val offer = SessionDescription(SessionDescription.Type.OFFER, sdp)
        peer.setRemoteDescription(object : SdpObserver {
            override fun onSetSuccess() {
                // Bind the microphone to the audio transceiver associated with the
                // negotiated remote m-line. A pre-created transceiver can otherwise
                // remain unassociated under Unified Plan on some WebRTC implementations.
                val negotiatedAudio = peer.transceivers.firstOrNull {
                    it.mid != null && (it.receiver.track() is AudioTrack || it.sender.track() is AudioTrack)
                } ?: audioTransceiver
                audioTransceiver = negotiatedAudio
                audioTrack?.let { localTrack ->
                    localTrack.setEnabled(true)
                    audioTransceiver.sender.setTrack(localTrack, false)
                }
                audioTransceiver.setDirection(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
                Log.i(TAG, "ANSWERER_AUDIO_PRE_ANSWER role=$role permissionGranted=true localTrackEnabled=${audioTrack?.enabled()} senderTrackEnabled=${(audioTransceiver.sender.track() as? AudioTrack)?.enabled()} mid=${audioTransceiver.mid} direction=${audioTransceiver.direction} currentDirection=${audioTransceiver.currentDirection}")
                logTransceiverDirections("answer-before-create")
                onRemoteDescriptionSet()
                peer.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(description: SessionDescription) {
                        logAudioSdp("answer", description.description)
                        logTransceiverDirections("answer-created")
                        peer.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() {
                                Log.i(TAG, "ANSWERER_SDP_SET role=$role localTrackEnabled=${audioTrack?.enabled()} direction=${audioTransceiver.direction} currentDirection=${audioTransceiver.currentDirection}")
                                onSignal("answer", description.description)
                            }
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
        if (!closed) {
            audioTrack?.setEnabled(!muted)
            Log.i(TAG, "LOCAL_AUDIO mute_changed muted=$muted track_enabled=${audioTrack?.enabled()}")
        }
    }

    private fun logAudioSdp(stage: String, sdp: String) {
        val audioSection = sdp.substringAfter("m=audio", "").substringBefore("\nm=", "")
        val direction = audioSection.lineSequence().firstOrNull { it in setOf("a=sendrecv", "a=sendonly", "a=recvonly", "a=inactive") } ?: "a=sendrecv(default)"
        Log.i(TAG, "SDP_AUDIO role=$role stage=$stage direction=$direction sectionPresent=${audioSection.isNotEmpty()}")
    }

    private fun logTransceiverDirections(stage: String) {
        peer.transceivers.forEachIndexed { index, transceiver ->
            val senderAudio = transceiver.sender.track() is AudioTrack
            val receiverAudio = transceiver.receiver.track() is AudioTrack
            if (senderAudio || receiverAudio) Log.i(TAG, "TRANSCEIVER role=$role stage=$stage index=$index mid=${transceiver.mid} direction=${transceiver.direction} currentDirection=${transceiver.currentDirection} senderAudio=$senderAudio receiverAudio=$receiverAudio senderEnabled=${(transceiver.sender.track() as? AudioTrack)?.enabled()}")
        }
    }

    private fun collectRtpDiagnostics() {
        if (closed) return
        peer.getStats(object : StatsObserver {
            override fun onComplete(reports: Array<StatsReport>) {
                reports.filter {
                    it.type == "inbound-rtp" || it.type == "outbound-rtp" ||
                        it.type == "remote-inbound-rtp" || it.type == "candidate-pair" || it.type == "transport"
                }.forEach { report ->
                    val values = report.values.associate { it.name to it.value }
                    val isAudio = values["kind"] == "audio" || values["mediaType"] == "audio" || report.type == "candidate-pair" || report.type == "transport"
                    if (isAudio) Log.i(TAG, "WEBRTC_STATS role=$role type=${report.type} id=${report.id} selected=${values["selected"]} nominated=${values["nominated"]} state=${values["state"]} localCandidateId=${values["localCandidateId"]} remoteCandidateId=${values["remoteCandidateId"]} values=$values")
                }
                Log.i(TAG, "WEBRTC_STATE role=$role ice=${peer.iceConnectionState()} signaling=${peer.signalingState()} localTrackEnabled=${audioTrack?.enabled()} transceiverDirection=${audioTransceiver.direction} currentDirection=${audioTransceiver.currentDirection}")
            }
        }, null)
    }

    fun close() {
        if (closed) return
        closed = true
        statsHandler.removeCallbacks(statsPoll)
        runCatching { audioTrack?.setEnabled(false); audioTrack?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { peer.close(); peer.dispose() }
        runCatching { factory.dispose() }
        runCatching { audioModule.release() }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (previousCommunicationDevice != null && audioManager.availableCommunicationDevices.any { it.id == previousCommunicationDevice.id }) {
                    audioManager.setCommunicationDevice(previousCommunicationDevice)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            } else {
                audioManager.isSpeakerphoneOn = previousSpeakerphoneState
            }
            audioManager.mode = previousAudioMode
        }
        releaseCallAudioFocus()
    }

    private fun checkOpen() = check(!closed) { "Call has already ended." }

    companion object {
        private const val TAG = "ForYouVoice"
        @Volatile private var initialized = false

        private var callAudioManager: AudioManager? = null
        private var savedCallAudioMode: Int? = null
        private var callFocusRequest: AudioFocusRequest? = null
        private var legacyFocusListener: AudioManager.OnAudioFocusChangeListener? = null

        @Synchronized
        fun acquireCallAudioFocus(context: Context) {
            val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            callAudioManager = manager
            if (savedCallAudioMode == null) savedCallAudioMode = manager.mode
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs).setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { change -> Log.i(TAG, "AUDIO_FOCUS change=$change") }.build()
                callFocusRequest = request
                manager.requestAudioFocus(request)
            } else {
                val listener = AudioManager.OnAudioFocusChangeListener { change -> Log.i(TAG, "AUDIO_FOCUS change=$change") }
                legacyFocusListener = listener
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(listener, AudioManager.STREAM_VOICE_CALL, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            }
            Log.i(TAG, "AUDIO_FOCUS acquired result=$result mode=${manager.mode}")
        }

        @Synchronized
        fun releaseCallAudioFocus(context: Context? = null) {
            val manager = callAudioManager ?: (context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) callFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
            else legacyFocusListener?.let {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(it)
            }
            callFocusRequest = null
            legacyFocusListener = null
            savedCallAudioMode?.let { manager.mode = it }
            savedCallAudioMode = null
            callAudioManager = null
            Log.i(TAG, "AUDIO_FOCUS released mode=${manager.mode}")
        }

        suspend fun create(
            context: Context,
            onSignal: (type: String, payload: String) -> Unit,
            onState: (String) -> Unit,
            role: String
        ): WebRtcCallClient {
            check(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { "Microphone permission is required for audio calls." }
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
            return WebRtcCallClient(context, onSignal, onState, iceServers, role)
        }
    }
}
