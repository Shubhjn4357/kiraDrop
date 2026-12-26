package com.example.core.call

import android.content.Context
import android.media.AudioManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

private const val TAG = "VideoCallManager"

/**
 * Manages 1-to-1 encrypted WebRTC video & voice calls on Android.
 * Supports both 100% offline LAN mesh signaling and online HTTPS relay signaling
 * (compatible with kiraDrop Web PWA and Desktop Web UI).
 */
class VideoCallManager(
    context: Context,
    private val selfAlias: () -> String,
    private val selfFp: () -> String,
    private val sendLanSignal: (targetFp: String, signalJson: String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _uiState = MutableStateFlow(CallUiState())
    val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    @Volatile
    private var eglBaseInstance: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var videoTrack: VideoTrack? = null

    private val teardownLock = Any()
    @Volatile
    private var isEndingCall = false
    @Volatile
    private var isFrontCamera = true
    private var pendingOffer: CallSignal? = null
    private var pendingOfferTransport: CallTransport = CallTransport.LAN_MESH
    private var pendingOfferRoom: String = ""
    private val pendingIce = CopyOnWriteArrayList<IceCandidate>()
    private var timerJob: Job? = null
    private var previousAudioMode: Int? = null
    private var previousSpeaker: Boolean? = null

    val isUsingFrontCamera: Boolean get() = isFrontCamera

    val relayClient = CallRelayClient(
        selfFpShort = { selfFp().take(12) },
        onSignalReceived = { room, signal ->
            handleIncomingSignal(signal, CallTransport.ONLINE_RELAY, room)
        },
    )

    fun getOrCreateEglBase(): EglBase {
        eglBaseInstance?.let { return it }
        synchronized(this) {
            eglBaseInstance?.let { return it }
            val created = EglBase.create()
            eglBaseInstance = created
            return created
        }
    }

    private fun ensureFactory(): PeerConnectionFactory {
        peerConnectionFactory?.let { return it }
        synchronized(this) {
            peerConnectionFactory?.let { return it }
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions(),
            )
            val eglContext = getOrCreateEglBase().eglBaseContext
            val encoderFactory = DefaultVideoEncoderFactory(eglContext, true, true)
            val decoderFactory = DefaultVideoDecoderFactory(eglContext)
            val factory = PeerConnectionFactory.builder()
                .setVideoEncoderFactory(encoderFactory)
                .setVideoDecoderFactory(decoderFactory)
                .createPeerConnectionFactory()
            peerConnectionFactory = factory
            return factory
        }
    }

    fun updateRelayBaseUrl(url: String) {
        relayClient.relayBaseUrl = url
    }

    fun listenOnlineRoom(room: String) {
        relayClient.listenRoom(room)
    }

    fun startOutgoingCall(
        peerAlias: String,
        peerFingerprint: String,
        transport: CallTransport,
        onlineRoom: String = "",
        isVideo: Boolean,
    ) {
        if (_uiState.value.phase != CallPhase.IDLE) return
        val callId = UUID.randomUUID().toString()
        val cleanRoom = CallSignal.sanitizeRoom(onlineRoom)
        _uiState.value = CallUiState(
            phase = CallPhase.OUTGOING_RINGING,
            callId = callId,
            peerAlias = peerAlias.ifBlank { if (cleanRoom.isNotBlank()) "#$cleanRoom" else "Peer" },
            peerFingerprint = peerFingerprint,
            roomOrChannel = cleanRoom,
            transport = transport,
            isVideo = isVideo,
            isCameraOff = !isVideo,
            isSpeakerOn = isVideo,
            statusText = if (transport == CallTransport.LAN_MESH) "Calling over Wi-Fi…" else "Calling via relay…",
        )
        scope.launch {
            runCatching {
                if (transport == CallTransport.ONLINE_RELAY && cleanRoom.length >= 3) {
                    relayClient.listenRoom(cleanRoom)
                }
                configureAudioForCall(speakerOn = isVideo)
                val pc = createPeerConnection(callId, peerFingerprint, transport, cleanRoom, isVideo)
                attachLocalMedia(pc, isVideo)
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
                }
                pc.createOffer(
                    object : SimpleSdpObserver() {
                        override fun onCreateSuccess(desc: SessionDescription?) {
                            if (desc == null) return
                            pc.setLocalDescription(SimpleSdpObserver(), desc)
                            val sig = CallSignal(
                                callId = callId,
                                kind = "offer",
                                callType = if (isVideo) "video" else "audio",
                                from = selfAlias(),
                                fp = selfFp().take(12),
                                targetFp = peerFingerprint,
                                sdp = desc.description,
                            )
                            dispatchSignal(transport, peerFingerprint, cleanRoom, sig)
                            _uiState.update { it.copy(statusText = "Ringing…") }
                        }

                        override fun onCreateFailure(err: String?) {
                            failCall("Could not start call: ${err ?: "SDP error"}")
                        }
                    },
                    constraints,
                )
            }.onFailure { e ->
                Log.w(TAG, "Failed starting call", e)
                failCall("Call error: ${e.localizedMessage ?: "unknown"}")
            }
        }
    }

    fun handleIncomingSignal(rawJson: String, transport: CallTransport, room: String = "") {
        val sig = CallSignal.fromJson(rawJson) ?: return
        handleIncomingSignal(sig, transport, room)
    }

    fun handleIncomingSignal(sig: CallSignal, transport: CallTransport, room: String = "") {
        if (sig.fp.isNotBlank() && sig.fp == selfFp().take(12)) return
        val current = _uiState.value
        when (sig.kind) {
            "offer" -> {
                if (current.phase != CallPhase.IDLE && current.callId != sig.callId) {
                    val busy = CallSignal(
                        callId = sig.callId,
                        kind = "busy",
                        callType = sig.callType,
                        from = selfAlias(),
                        fp = selfFp().take(12),
                        targetFp = sig.fp,
                    )
                    dispatchSignal(transport, sig.fp, room, busy)
                    return
                }
                pendingOffer = sig
                pendingOfferTransport = transport
                pendingOfferRoom = room
                _uiState.value = CallUiState(
                    phase = CallPhase.INCOMING_RINGING,
                    callId = sig.callId,
                    peerAlias = sig.from.ifBlank { "Nearby Peer" },
                    peerFingerprint = sig.fp,
                    peerPlatform = sig.platform,
                    roomOrChannel = room,
                    transport = transport,
                    isVideo = sig.callType == "video",
                    statusText = if (sig.callType == "video") "Incoming video call…" else "Incoming voice call…",
                )
            }
            "answer" -> {
                if (sig.callId != current.callId) return
                val pc = peerConnection ?: return
                val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, sig.sdp)
                pc.setRemoteDescription(
                    object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            flushPendingIce(pc)
                            _uiState.update { it.copy(phase = CallPhase.CONNECTING, statusText = "Connecting…") }
                        }
                    },
                    remoteDesc,
                )
            }
            "ice" -> {
                val cand = IceCandidate(sig.sdpMid, sig.sdpMLineIndex, sig.candidate)
                val pc = peerConnection
                if (pc != null && pc.remoteDescription != null && sig.callId == current.callId) {
                    pc.addIceCandidate(cand)
                } else {
                    pendingIce.add(cand)
                }
            }
            "hangup", "reject", "busy" -> {
                if (sig.callId == current.callId || (pendingOffer != null && pendingOffer?.callId == sig.callId)) {
                    val msg = when (sig.kind) {
                        "reject" -> "Call declined"
                        "busy" -> "Peer is busy"
                        else -> "Call ended"
                    }
                    endCallInternal(msg)
                }
            }
        }
    }

    fun acceptIncomingCall(withVideo: Boolean) {
        val offer = pendingOffer ?: return
        pendingOffer = null
        val transport = pendingOfferTransport
        val room = pendingOfferRoom
        _uiState.update {
            it.copy(
                phase = CallPhase.CONNECTING,
                isVideo = withVideo,
                isCameraOff = !withVideo,
                isSpeakerOn = withVideo,
                statusText = "Connecting…",
            )
        }
        scope.launch {
            runCatching {
                configureAudioForCall(speakerOn = withVideo)
                val pc = createPeerConnection(offer.callId, offer.fp, transport, room, withVideo)
                attachLocalMedia(pc, withVideo)
                val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offer.sdp)
                pc.setRemoteDescription(
                    object : SimpleSdpObserver() {
                        override fun onSetSuccess() {
                            flushPendingIce(pc)
                            val constraints = MediaConstraints().apply {
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (withVideo) "true" else "false"))
                            }
                            pc.createAnswer(
                                object : SimpleSdpObserver() {
                                    override fun onCreateSuccess(desc: SessionDescription?) {
                                        if (desc == null) return
                                        pc.setLocalDescription(SimpleSdpObserver(), desc)
                                        val answer = CallSignal(
                                            callId = offer.callId,
                                            kind = "answer",
                                            callType = if (withVideo) "video" else "audio",
                                            from = selfAlias(),
                                            fp = selfFp().take(12),
                                            targetFp = offer.fp,
                                            sdp = desc.description,
                                        )
                                        dispatchSignal(transport, offer.fp, room, answer)
                                    }

                                    override fun onCreateFailure(err: String?) {
                                        failCall("Answer failed: ${err ?: "error"}")
                                    }
                                },
                                constraints,
                            )
                        }
                    },
                    remoteDesc,
                )
            }.onFailure { e ->
                failCall("Could not answer: ${e.localizedMessage ?: "error"}")
            }
        }
    }

    fun declineIncomingCall() {
        val offer = pendingOffer ?: run {
            endCallInternal("")
            return
        }
        pendingOffer = null
        val sig = CallSignal(
            callId = offer.callId,
            kind = "reject",
            callType = offer.callType,
            from = selfAlias(),
            fp = selfFp().take(12),
            targetFp = offer.fp,
        )
        scope.launch { dispatchSignal(pendingOfferTransport, offer.fp, pendingOfferRoom, sig) }
        endCallInternal("")
    }

    fun hangUp() {
        val st = _uiState.value
        if (st.callId.isNotBlank()) {
            val sig = CallSignal(
                callId = st.callId,
                kind = "hangup",
                callType = if (st.isVideo) "video" else "audio",
                from = selfAlias(),
                fp = selfFp().take(12),
                targetFp = st.peerFingerprint,
            )
            scope.launch { dispatchSignal(st.transport, st.peerFingerprint, st.roomOrChannel, sig) }
        }
        endCallInternal("")
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        runCatching { audioTrack?.setEnabled(!next) }
        _uiState.update { it.copy(isMuted = next) }
    }

    fun toggleCamera() {
        val vt = videoTrack ?: return
        val nextOff = !_uiState.value.isCameraOff
        runCatching { vt.setEnabled(!nextOff) }
        _uiState.update { it.copy(isCameraOff = nextOff) }
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        runCatching {
            capturer.switchCamera(
                object : CameraVideoCapturer.CameraSwitchHandler {
                    override fun onCameraSwitchDone(isFront: Boolean) {
                        isFrontCamera = isFront
                    }

                    override fun onCameraSwitchError(errorDescription: String?) {
                        Log.w(TAG, "Camera switch error: $errorDescription")
                    }
                },
            )
        }
    }

    fun toggleSpeaker() {
        val next = !_uiState.value.isSpeakerOn
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = next
        }
        _uiState.update { it.copy(isSpeakerOn = next) }
    }

    private fun createPeerConnection(
        callId: String,
        peerFp: String,
        transport: CallTransport,
        room: String,
        isVideo: Boolean,
    ): PeerConnection {
        val factory = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        )
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val observer = object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val sig = CallSignal(
                    callId = callId,
                    kind = "ice",
                    callType = if (isVideo) "video" else "audio",
                    from = selfAlias(),
                    fp = selfFp().take(12),
                    targetFp = peerFp,
                    candidate = candidate.sdp,
                    sdpMid = candidate.sdpMid ?: "",
                    sdpMLineIndex = candidate.sdpMLineIndex,
                )
                scope.launch { dispatchSignal(transport, peerFp, room, sig) }
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        startDurationTimer()
                        _uiState.update {
                            it.copy(
                                phase = CallPhase.CONNECTED,
                                statusText = if (transport == CallTransport.LAN_MESH) "Wi-Fi Encrypted" else "P2P Encrypted",
                            )
                        }
                    }
                    PeerConnection.PeerConnectionState.FAILED -> {
                        failCall("Connection failed (strict NAT may need TURN)")
                    }
                    PeerConnection.PeerConnectionState.DISCONNECTED -> {
                        _uiState.update { it.copy(statusText = "Reconnecting…") }
                    }
                    PeerConnection.PeerConnectionState.CLOSED -> {
                        if (!isEndingCall && _uiState.value.phase != CallPhase.IDLE) {
                            endCallInternal("")
                        }
                    }
                    else -> Unit
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    _remoteVideoTrack.value = track
                    _uiState.update { it.copy(hasRemoteVideo = true) }
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
            override fun onAddStream(p0: MediaStream?) = Unit
            override fun onRemoveStream(p0: MediaStream?) = Unit
            override fun onDataChannel(p0: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }
        val pc = factory.createPeerConnection(config, observer)
            ?: throw IllegalStateException("Could not create WebRTC PeerConnection")
        peerConnection = pc
        return pc
    }

    private fun attachLocalMedia(pc: PeerConnection, withVideo: Boolean) {
        val factory = ensureFactory()
        val streamIds = listOf("kiradrop-stream")
        val aSource = factory.createAudioSource(MediaConstraints())
        audioSource = aSource
        val aTrack = factory.createAudioTrack("kiradrop-audio", aSource)
        audioTrack = aTrack
        pc.addTrack(aTrack, streamIds)

        if (withVideo) {
            val capturer = createCameraCapturer()
            if (capturer != null) {
                videoCapturer = capturer
                val helper = SurfaceTextureHelper.create("kiraDropCapture", getOrCreateEglBase().eglBaseContext)
                surfaceTextureHelper = helper
                val vSource = factory.createVideoSource(capturer.isScreencast)
                videoSource = vSource
                capturer.initialize(helper, appContext, vSource.capturerObserver)
                runCatching { capturer.startCapture(640, 480, 24) }
                val vTrack = factory.createVideoTrack("kiradrop-video", vSource)
                videoTrack = vTrack
                _localVideoTrack.value = vTrack
                _uiState.update { it.copy(hasLocalVideo = true) }
                pc.addTrack(vTrack, streamIds)
            } else {
                _uiState.update { it.copy(hasLocalVideo = false, statusText = "No camera — audio only") }
            }
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        return runCatching {
            val enumerator = Camera2Enumerator(appContext)
            val names = enumerator.deviceNames
            val front = names.firstOrNull { enumerator.isFrontFacing(it) }
            val chosen = front ?: names.firstOrNull() ?: return null
            enumerator.createCapturer(chosen, null)
        }.getOrNull()
    }

    private fun dispatchSignal(transport: CallTransport, targetFp: String, room: String, signal: CallSignal) {
        when (transport) {
            CallTransport.LAN_MESH -> sendLanSignal(targetFp, signal.toJson())
            CallTransport.ONLINE_RELAY -> if (room.length >= 3) relayClient.sendSignal(room, signal)
        }
    }

    private fun flushPendingIce(pc: PeerConnection) {
        val list = pendingIce.toList()
        pendingIce.clear()
        list.forEach { runCatching { pc.addIceCandidate(it) } }
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        runCatching {
            val am = audioManager ?: return
            if (previousAudioMode == null) previousAudioMode = am.mode
            @Suppress("DEPRECATION")
            if (previousSpeaker == null) previousSpeaker = am.isSpeakerphoneOn
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        }
    }

    private fun restoreAudio() {
        runCatching {
            val am = audioManager ?: return
            previousAudioMode?.let { am.mode = it }
            @Suppress("DEPRECATION")
            previousSpeaker?.let { am.isSpeakerphoneOn = it }
            previousAudioMode = null
            previousSpeaker = null
        }
    }

    private fun startDurationTimer() {
        if (timerJob?.isActive == true) return
        timerJob = scope.launch {
            var sec = 0
            while (isActive) {
                delay(1_000L)
                sec++
                _uiState.update { it.copy(durationSec = sec) }
            }
        }
    }

    private fun failCall(reason: String) {
        _uiState.update { it.copy(phase = CallPhase.ERROR, statusText = reason) }
        scope.launch {
            delay(2_200L)
            if (_uiState.value.phase == CallPhase.ERROR) endCallInternal("")
        }
    }

    private fun endCallInternal(status: String, synchronous: Boolean = false) {
        val pcToClose: PeerConnection?
        val capturerToStop: CameraVideoCapturer?
        val vSourceToDispose: VideoSource?
        val texHelperToDispose: SurfaceTextureHelper?
        val aSourceToDispose: AudioSource?

        synchronized(teardownLock) {
            if (isEndingCall && !synchronous) return
            isEndingCall = true

            timerJob?.cancel()
            timerJob = null
            pendingOffer = null
            pendingIce.clear()

            // Immediately mute/disable tracks so audio & video stop before teardown
            runCatching { audioTrack?.setEnabled(false) }
            runCatching { videoTrack?.setEnabled(false) }

            // Detach UI flows first so Compose releases SurfaceViewRenderers cleanly
            _localVideoTrack.value = null
            _remoteVideoTrack.value = null

            capturerToStop = videoCapturer
            videoCapturer = null
            vSourceToDispose = videoSource
            videoSource = null
            texHelperToDispose = surfaceTextureHelper
            surfaceTextureHelper = null
            aSourceToDispose = audioSource
            audioSource = null
            videoTrack = null
            audioTrack = null
            pcToClose = peerConnection
            peerConnection = null
            isFrontCamera = true

            _uiState.value = CallUiState(statusText = status)
        }

        val performNativeDispose: () -> Unit = {
            try {
                runCatching { capturerToStop?.stopCapture() }
                runCatching { capturerToStop?.dispose() }
                runCatching { pcToClose?.close() }
                runCatching { pcToClose?.dispose() }
                runCatching { vSourceToDispose?.dispose() }
                runCatching { texHelperToDispose?.stopListening() }
                runCatching { texHelperToDispose?.dispose() }
                runCatching { aSourceToDispose?.dispose() }
                restoreAudio()
            } finally {
                synchronized(teardownLock) {
                    isEndingCall = false
                }
            }
        }

        if (synchronous) {
            performNativeDispose()
        } else {
            scope.launch {
                // Give Compose one short frame window to removeSink() & release SurfaceViewRenderers
                // before disposing native WebRTC tracks/sources/peerConnection.
                delay(180L)
                performNativeDispose()
            }
        }
    }

    fun release() {
        endCallInternal("", synchronous = true)
        relayClient.stopListening()
        synchronized(teardownLock) {
            runCatching { peerConnectionFactory?.dispose() }
            peerConnectionFactory = null
            runCatching { eglBaseInstance?.release() }
            eglBaseInstance = null
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(err: String?) = Unit
        override fun onSetFailure(err: String?) = Unit
    }
}
