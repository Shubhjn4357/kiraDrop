package com.example.core.network

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.core.files.FileUtils
import com.example.core.model.ActiveTransfer
import com.example.core.model.AutoSortMode
import com.example.core.model.FluxSettings
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.DiscoveryChannel
import com.example.core.security.TlsCertificateFactory
import com.example.core.service.TransferController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.random.Random

private const val TAG = "WebRtcDataDrop"
private const val SIGNAL_RELAY = "https://ntfy.sh"
private const val CHUNK_SIZE = 16 * 1024
private const val MAX_BUFFER_BYTES = 512 * 1024L

/**
 * WebRTC DataChannel pairing & bidirectional file transfer client compatible
 * byte-for-byte with `cross-platform/web-pwa/webrtc-drop.js`.
 *
 * Allows scanning any kiraDrop Web App P2P room QR code (`?mode=p2p&room=...`,
 * `kiradrop://room/...`, or a bare 6-char room code) on Android and transferring
 * files directly over an encrypted DTLS WebRTC DataChannel without opening a browser.
 */
class WebRtcDataDropManager(
    context: Context,
    private val settingsProvider: () -> FluxSettings,
    private val onPeerConnected: (PeerDevice) -> Unit,
    private val onPeerDisconnected: (peerId: String) -> Unit,
    private val onTransferUpdate: (ActiveTransfer) -> Unit,
    private val onTransferCompleted: (ActiveTransfer, String?) -> Unit,
    private val onStatusMessage: (String) -> Unit,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient by lazy {
        val (sslFactory, trustManager) = TlsCertificateFactory.createLanClientTls()
        OkHttpClient.Builder()
            .sslSocketFactory(sslFactory, trustManager)
            .hostnameVerifier(TlsCertificateFactory.lanHostnameVerifier)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var factory: PeerConnectionFactory? = null

    private data class RoomSession(
        val room: String,
        val peerId: String,
        val peerAlias: String,
        var peerConnection: PeerConnection? = null,
        var dataChannel: DataChannel? = null,
        var signalSocket: WebSocket? = null,
        var handshakeJob: Job? = null,
        val nonce: String = "and_" + Random.nextInt(100_000, 999_999),
        @Volatile var isConnected: Boolean = false,
        @Volatile var handledOffer: Boolean = false,
        @Volatile var closed: Boolean = false,
        // Incoming transfer state on the WebRTC callback thread
        var incomingName: String = "",
        var incomingSize: Long = 0L,
        var incomingMime: String = "application/octet-stream",
        var incomingReceivedBytes: Long = 0L,
        var incomingTransferId: String = "",
        var incomingStartedAtMs: Long = 0L,
        var incomingLastEmitMs: Long = 0L,
        var incomingTempFile: File? = null,
        var incomingOut: BufferedOutputStream? = null,
    )

    private val sessions = ConcurrentHashMap<String, RoomSession>()

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        synchronized(this) {
            factory?.let { return it }
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions(),
            )
            val created = PeerConnectionFactory.builder()
                .createPeerConnectionFactory()
            factory = created
            return created
        }
    }

    fun joinRoom(
        rawRoom: String,
        lanHost: String = "",
        lanPort: Int = 53317,
        lanHttps: Boolean = false,
        autoSendQueue: Boolean = false,
        onRoomReadyForAutoSend: ((PeerDevice) -> Unit)? = null,
    ) {
        val room = cleanRoomCode(rawRoom)
        if (room.length < 3) {
            onStatusMessage("Invalid P2P room code.")
            return
        }

        // Reuse an already-open DataChannel for this room immediately
        val existing = sessions[room]
        if (existing != null && !existing.closed && existing.isConnected && existing.dataChannel?.state() == DataChannel.State.OPEN) {
            val peer = buildWebRtcPeer(room)
            onPeerConnected(peer)
            if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
            else onStatusMessage("Already connected to Web room $room!")
            return
        }

        closeSession(room)

        val session = RoomSession(
            room = room,
            peerId = peerIdForRoom(room),
            peerAlias = "kiraDrop Web ($room)",
        )
        sessions[room] = session

        session.handshakeJob = scope.launch {
            onStatusMessage("Connecting to Web room $room…")
            val topic = relayTopic(room)

            // 1. Check optional LAN HTTP/HTTPS signal endpoint first (zero-internet same Wi-Fi/Hotspot path)
            val lanBase = if (lanHost.isNotBlank()) {
                "${if (lanHttps) "https" else "http"}://$lanHost:$lanPort"
            } else ""
            if (lanBase.isNotBlank()) {
                val lanOffer = fetchLanOffer(lanBase, room)
                if (!lanOffer.isNullOrBlank() && !session.closed) {
                    val answer = acceptOfferAndBuildAnswer(session, lanOffer) { peer ->
                        if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
                    }
                    if (!answer.isNullOrBlank()) {
                        postLanAnswer(lanBase, room, answer)
                        waitAndConfirmConnected(session, autoSendQueue, onRoomReadyForAutoSend)
                        return@launch
                    }
                }
            }

            // 2. Check recent relay signals on ntfy.sh
            val recentOffer = fetchRecentRelayOffer(topic)
            if (!recentOffer.isNullOrBlank() && !session.closed) {
                val answer = acceptOfferAndBuildAnswer(session, recentOffer) { peer ->
                    if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
                }
                if (!answer.isNullOrBlank()) {
                    postRelaySignal(topic, "answer", answer, session.nonce)
                    waitAndConfirmConnected(session, autoSendQueue, onRoomReadyForAutoSend)
                    return@launch
                }
            }

            // 3. No offer yet — open WSS listener + send "hello" so Web PWA re-posts its offer
            if (session.closed) return@launch
            val wsConnected = openOfferWebSocket(session, topic, autoSendQueue, onRoomReadyForAutoSend)
            val helloPosted = postRelaySignal(topic, "hello", null, session.nonce)
            if (!helloPosted && !wsConnected && lanBase.isBlank()) {
                onStatusMessage("Room $room needs internet or same-Wi-Fi LAN host to exchange WebRTC codes.")
                return@launch
            }
            onStatusMessage("Waiting for Web room $room to respond…")

            // Keep listening for up to 60s for host offer
            val deadline = System.currentTimeMillis() + 60_000L
            while (!session.closed && !session.handledOffer && System.currentTimeMillis() < deadline) {
                delay(2_500L)
                if (!session.handledOffer && !session.closed) {
                    val polled = fetchRecentRelayOffer(topic)
                    if (!polled.isNullOrBlank() && !session.handledOffer) {
                        val answer = acceptOfferAndBuildAnswer(session, polled) { peer ->
                            if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
                        }
                        if (!answer.isNullOrBlank()) {
                            postRelaySignal(topic, "answer", answer, session.nonce)
                            waitAndConfirmConnected(session, autoSendQueue, onRoomReadyForAutoSend)
                            return@launch
                        }
                    }
                }
            }
            if (!session.closed && !session.isConnected && !session.handledOffer) {
                onStatusMessage("No host responded in room $room. Open kiraDrop Web → P2P and tap Host.")
                closeSession(room)
            }
        }
    }

    private suspend fun waitAndConfirmConnected(
        session: RoomSession,
        autoSendQueue: Boolean,
        onRoomReadyForAutoSend: ((PeerDevice) -> Unit)?,
    ) {
        val waitStart = System.currentTimeMillis()
        while (!session.closed && !session.isConnected && System.currentTimeMillis() - waitStart < 18_000L) {
            delay(150L)
        }
        if (session.isConnected) {
            val peer = buildWebRtcPeer(session.room)
            if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
        } else if (!session.closed) {
            onStatusMessage("WebRTC connection to room ${session.room} timed out. Ensure both devices can reach each other.")
        }
    }

    private fun openOfferWebSocket(
        session: RoomSession,
        topic: String,
        autoSendQueue: Boolean,
        onRoomReadyForAutoSend: ((PeerDevice) -> Unit)?,
    ): Boolean = runCatching {
        val wsUrl = "${SIGNAL_RELAY.replaceFirst("https://", "wss://")}/$topic/ws"
        val req = Request.Builder()
            .url(wsUrl)
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()
        val socket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (session.closed || session.handledOffer) return
                    runCatching {
                        val env = JSONObject(text)
                        if (env.optString("event") != "message") return
                        val rawMsg = env.optString("message").trim()
                        if (!rawMsg.startsWith("{")) return
                        val msg = JSONObject(rawMsg)
                        if (msg.optString("kind") != "offer") return
                        if (msg.optString("from") == session.nonce) return
                        val sdpCode = msg.optString("sdp").trim()
                        if (sdpCode.isBlank()) return
                        scope.launch {
                            val answer = acceptOfferAndBuildAnswer(session, sdpCode) { peer ->
                                if (autoSendQueue) onRoomReadyForAutoSend?.invoke(peer)
                            }
                            if (!answer.isNullOrBlank()) {
                                postRelaySignal(topic, "answer", answer, session.nonce)
                                runCatching { webSocket.close(1000, "Handshake done") }
                            }
                        }
                    }
                }
            },
        )
        session.signalSocket = socket
        true
    }.getOrDefault(false)

    private suspend fun acceptOfferAndBuildAnswer(
        session: RoomSession,
        encodedOffer: String,
        onOpenedCallback: (PeerDevice) -> Unit,
    ): String? = runCatching {
        synchronized(session) {
            if (session.handledOffer || session.closed) return null
            session.handledOffer = true
        }

        val remoteDesc = decodeSessionCode(encodedOffer)
        val pcFactory = ensureFactory()
        val iceServers = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
        )
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE
        }
        val iceComplete = CompletableDeferred<Unit>()

        val pc = pcFactory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {
                    if (state == PeerConnection.IceGatheringState.COMPLETE) {
                        iceComplete.complete(Unit)
                    }
                }

                override fun onDataChannel(channel: DataChannel?) {
                    if (channel == null || session.closed) return
                    attachDataChannel(session, channel, onOpenedCallback)
                }

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                    when (newState) {
                        PeerConnection.PeerConnectionState.FAILED,
                        PeerConnection.PeerConnectionState.DISCONNECTED,
                        PeerConnection.PeerConnectionState.CLOSED -> {
                            if (session.isConnected) {
                                session.isConnected = false
                                onPeerDisconnected(session.peerId)
                            }
                        }
                        else -> Unit
                    }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
                override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
                override fun onIceConnectionReceivingChange(p0: Boolean) {}
                override fun onIceCandidate(p0: IceCandidate?) {}
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
                override fun onAddStream(p0: MediaStream?) {}
                override fun onRemoveStream(p0: MediaStream?) {}
                override fun onRenegotiationNeeded() {}
                override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
            },
        ) ?: return@runCatching null

        session.peerConnection = pc

        val setRemoteOk = CompletableDeferred<Boolean>()
        pc.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() { setRemoteOk.complete(true) }
                override fun onSetFailure(err: String?) {
                    Log.w(TAG, "setRemoteDescription failed: $err")
                    setRemoteOk.complete(false)
                }
            },
            remoteDesc,
        )
        if (!setRemoteOk.await()) return@runCatching null

        val answerCreated = CompletableDeferred<SessionDescription?>()
        pc.createAnswer(
            object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription?) { answerCreated.complete(desc) }
                override fun onCreateFailure(err: String?) {
                    Log.w(TAG, "createAnswer failed: $err")
                    answerCreated.complete(null)
                }
            },
            MediaConstraints(),
        )
        val answerDesc = answerCreated.await() ?: return@runCatching null

        val setLocalOk = CompletableDeferred<Boolean>()
        pc.setLocalDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() { setLocalOk.complete(true) }
                override fun onSetFailure(err: String?) { setLocalOk.complete(false) }
            },
            answerDesc,
        )
        if (!setLocalOk.await()) return@runCatching null

        // Wait up to 2.6s for STUN/host ICE candidates to be embedded cleanly into localDescription (no trickle ICE needed)
        withTimeoutOrNull(2_600L) { iceComplete.await() }

        val fullLocalDesc = pc.localDescription ?: answerDesc
        encodeSessionCode(fullLocalDesc)
    }.onFailure {
        Log.w(TAG, "acceptOfferAndBuildAnswer error: ${it.localizedMessage}")
        session.handledOffer = false
    }.getOrNull()

    private fun attachDataChannel(
        session: RoomSession,
        channel: DataChannel,
        onOpenedCallback: (PeerDevice) -> Unit,
    ) {
        session.dataChannel = channel
        fun notifyOpen() {
            if (session.closed || session.isConnected) return
            session.isConnected = true
            runCatching { session.signalSocket?.close(1000, "DataChannel open") }
            session.signalSocket = null
            val peer = buildWebRtcPeer(session.room)
            onPeerConnected(peer)
            onStatusMessage("Connected to Web room ${session.room}!")
            onOpenedCallback(peer)
        }
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}

            override fun onStateChange() {
                when (channel.state()) {
                    DataChannel.State.OPEN -> notifyOpen()
                    DataChannel.State.CLOSED, DataChannel.State.CLOSING -> {
                        cleanupIncomingStream(session, deleteTemp = true)
                        if (session.isConnected) {
                            session.isConnected = false
                            onPeerDisconnected(session.peerId)
                            onStatusMessage("Web room ${session.room} disconnected.")
                        }
                    }
                    else -> Unit
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer?) {
                if (buffer == null || session.closed) return
                handleDataChannelMessage(session, buffer)
            }
        })
        if (channel.state() == DataChannel.State.OPEN) {
            notifyOpen()
        }
    }

    private fun handleDataChannelMessage(session: RoomSession, buffer: DataChannel.Buffer) {
        val data = buffer.data
        val bytes = ByteArray(data.remaining())
        data.get(bytes)

        if (!buffer.binary) {
            val text = String(bytes, Charsets.UTF_8).trim()
            val msg = runCatching { JSONObject(text) }.getOrNull() ?: return
            when (msg.optString("kind")) {
                "meta" -> {
                    cleanupIncomingStream(session, deleteTemp = true)
                    val rawName = msg.optString("name", "received_file").ifBlank { "received_file" }
                    val safeName = rawName.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(120)
                    val expectedSize = msg.optLong("size", 0L).coerceAtLeast(0L)
                    val mime = msg.optString("type", "").ifBlank { FileUtils.guessMimeFromName(safeName) }
                    val transferId = UUID.randomUUID().toString()
                    val tempDir = File(appContext.cacheDir, "webrtc_incoming").apply { mkdirs() }
                    val tempFile = File(tempDir, "${transferId}_$safeName")
                    session.incomingName = safeName
                    session.incomingSize = expectedSize
                    session.incomingMime = mime
                    session.incomingReceivedBytes = 0L
                    session.incomingTransferId = transferId
                    session.incomingStartedAtMs = System.currentTimeMillis()
                    session.incomingLastEmitMs = 0L
                    session.incomingTempFile = tempFile
                    session.incomingOut = BufferedOutputStream(FileOutputStream(tempFile), 64 * 1024)

                    onTransferUpdate(
                        ActiveTransfer(
                            id = transferId,
                            sessionId = "webrtc-${session.room}",
                            fileId = transferId,
                            fileName = safeName,
                            mimeType = mime,
                            peerAlias = session.peerAlias,
                            peerIp = "p2p:${session.room}",
                            direction = TransferDirection.RECEIVE,
                            totalBytes = expectedSize,
                            transferredBytes = 0L,
                            status = TransferStatus.IN_PROGRESS,
                            isEncrypted = true,
                            startedAtMs = session.incomingStartedAtMs,
                        ),
                    )
                }

                "done" -> {
                    val tempFile = session.incomingTempFile ?: return
                    val name = session.incomingName
                    val size = maxOf(session.incomingSize, session.incomingReceivedBytes)
                    val mime = session.incomingMime
                    val transferId = session.incomingTransferId
                    val startedAt = session.incomingStartedAtMs
                    cleanupIncomingStream(session, deleteTemp = false)

                    scope.launch {
                        runCatching {
                            val previewText = if (mime.startsWith("text/") && tempFile.length() <= 64 * 1024L) {
                                runCatching { tempFile.readText(Charsets.UTF_8) }.getOrNull()
                            } else null

                            val s = settingsProvider()
                            val subfolder = when (s.autoSortMode) {
                                AutoSortMode.OFF -> ""
                                AutoSortMode.BY_TYPE -> null
                                AutoSortMode.BY_SENDER -> session.peerAlias
                            }
                            val saved = tempFile.inputStream().use { input ->
                                FileUtils.saveIncomingStream(
                                    context = appContext,
                                    fileName = name,
                                    mimeType = mime,
                                    inputStream = input,
                                    expectedBytes = tempFile.length(),
                                    customTreeUri = s.customDestinationUri,
                                    subfolder = subfolder,
                                    saveMediaToGallery = s.saveMediaToGallery,
                                    onProgress = {},
                                )
                            }
                            tempFile.delete()
                            val done = ActiveTransfer(
                                id = transferId,
                                sessionId = "webrtc-${session.room}",
                                fileId = transferId,
                                fileName = name,
                                mimeType = mime,
                                peerAlias = session.peerAlias,
                                peerIp = "p2p:${session.room}",
                                direction = TransferDirection.RECEIVE,
                                totalBytes = saved.bytesWritten,
                                transferredBytes = saved.bytesWritten,
                                status = TransferStatus.COMPLETED,
                                localUri = saved.uriString,
                                sha256 = saved.sha256,
                                isEncrypted = true,
                                startedAtMs = startedAt,
                            )
                            onTransferCompleted(done, previewText)
                        }.onFailure { err ->
                            tempFile.delete()
                            val failed = ActiveTransfer(
                                id = transferId,
                                sessionId = "webrtc-${session.room}",
                                fileId = transferId,
                                fileName = name,
                                mimeType = mime,
                                peerAlias = session.peerAlias,
                                peerIp = "p2p:${session.room}",
                                direction = TransferDirection.RECEIVE,
                                totalBytes = size,
                                transferredBytes = session.incomingReceivedBytes,
                                status = TransferStatus.FAILED,
                                errorMessage = err.localizedMessage ?: "Save failed",
                                isEncrypted = true,
                                startedAtMs = startedAt,
                            )
                            onTransferCompleted(failed, null)
                        }
                    }
                }
            }
            return
        }

        // Binary chunk frame
        val out = session.incomingOut ?: return
        runCatching {
            out.write(bytes)
            session.incomingReceivedBytes += bytes.size
            val now = System.currentTimeMillis()
            if (now - session.incomingLastEmitMs > 150L) {
                session.incomingLastEmitMs = now
                val elapsedMs = (now - session.incomingStartedAtMs).coerceAtLeast(1L)
                val speed = (session.incomingReceivedBytes * 1000L) / elapsedMs
                onTransferUpdate(
                    ActiveTransfer(
                        id = session.incomingTransferId,
                        sessionId = "webrtc-${session.room}",
                        fileId = session.incomingTransferId,
                        fileName = session.incomingName,
                        mimeType = session.incomingMime,
                        peerAlias = session.peerAlias,
                        peerIp = "p2p:${session.room}",
                        direction = TransferDirection.RECEIVE,
                        totalBytes = maxOf(session.incomingSize, session.incomingReceivedBytes),
                        transferredBytes = session.incomingReceivedBytes,
                        speedBytesPerSec = speed,
                        status = TransferStatus.IN_PROGRESS,
                        isEncrypted = true,
                        startedAtMs = session.incomingStartedAtMs,
                    ),
                )
            }
        }
    }

    private fun cleanupIncomingStream(session: RoomSession, deleteTemp: Boolean) {
        runCatching { session.incomingOut?.flush() }
        runCatching { session.incomingOut?.close() }
        session.incomingOut = null
        if (deleteTemp) {
            runCatching { session.incomingTempFile?.delete() }
        }
        session.incomingTempFile = null
    }

    suspend fun sendItems(
        peer: PeerDevice,
        items: List<QueuedItem>,
        settings: FluxSettings,
        onTransferUpdate: (ActiveTransfer) -> Unit,
        onTransferFinished: (ActiveTransfer) -> Unit,
    ): SendOutcome = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext SendOutcome.Failed("No files selected.")
        val room = cleanRoomCode(peer.ip.removePrefix("p2p:"))
        val session = sessions[room]
        val dc = session?.dataChannel
        if (session == null || dc == null || dc.state() != DataChannel.State.OPEN) {
            if (session != null && !session.isConnected) {
                return@withContext SendOutcome.Failed("Web room $room is still connecting or closed. Re-scan QR to reconnect.")
            }
            onPeerDisconnected(peer.id)
            return@withContext SendOutcome.Failed("Web room $room disconnected. Scan the Web QR again.")
        }

        val capBytesPerSec = if (settings.bandwidthCapMbps > 0) settings.bandwidthCapMbps * 1024L * 1024L else 0L
        var sentCount = 0
        for (item in items) {
            val transferId = UUID.randomUUID().toString()
            val startMs = System.currentTimeMillis()
            val payloadBytes = if (item.kind == QueuedItemKind.TEXT) {
                item.textPayload.orEmpty().toByteArray(Charsets.UTF_8)
            } else null
            val totalSize = payloadBytes?.size?.toLong() ?: item.sizeBytes.coerceAtLeast(0L)
            TransferController.resetForNewTransfer(transferId)

            var active = ActiveTransfer(
                id = transferId,
                sessionId = "webrtc-$room",
                fileId = item.id,
                fileName = item.name,
                mimeType = item.mimeType,
                peerAlias = peer.alias,
                peerIp = peer.ip,
                direction = TransferDirection.SEND,
                totalBytes = totalSize,
                status = TransferStatus.IN_PROGRESS,
                localUri = item.uriString,
                isEncrypted = true,
                startedAtMs = startMs,
            )
            onTransferUpdate(active)

            val result = runCatching {
                val metaJson = JSONObject().apply {
                    put("kind", "meta")
                    put("name", item.name)
                    put("size", totalSize)
                    put("type", item.mimeType.ifBlank { "application/octet-stream" })
                }.toString()
                val metaOk = dc.send(DataChannel.Buffer(ByteBuffer.wrap(metaJson.toByteArray(Charsets.UTF_8)), false))
                if (!metaOk) throw IllegalStateException("WebRTC DataChannel rejected metadata")

                var sentBytes = 0L
                var lastEmit = 0L

                suspend fun sendChunkedStream(input: java.io.InputStream) {
                    val buf = ByteArray(CHUNK_SIZE)
                    while (true) {
                        if (TransferController.isCancelled(transferId)) throw java.util.concurrent.CancellationException("Cancelled")
                        while (TransferController.isPaused(transferId)) {
                            if (TransferController.isCancelled(transferId)) throw java.util.concurrent.CancellationException("Cancelled")
                            delay(150L)
                        }
                        if (dc.state() != DataChannel.State.OPEN) throw IllegalStateException("WebRTC connection closed mid-transfer")
                        while (dc.bufferedAmount() > MAX_BUFFER_BYTES) {
                            if (dc.state() != DataChannel.State.OPEN) throw IllegalStateException("WebRTC connection closed")
                            delay(12L)
                        }
                        val read = input.read(buf)
                        if (read <= 0) break
                        val slice = if (read == buf.size) buf.copyOf() else buf.copyOfRange(0, read)
                        val sent = dc.send(DataChannel.Buffer(ByteBuffer.wrap(slice), true))
                        if (!sent) throw IllegalStateException("WebRTC DataChannel buffer overflow")
                        sentBytes += read

                        if (capBytesPerSec > 0L) {
                            val expectedMs = (sentBytes * 1000L) / capBytesPerSec
                            val actualMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                            if (expectedMs > actualMs + 8L) delay((expectedMs - actualMs).coerceAtMost(250L))
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 140L) {
                            lastEmit = now
                            val elapsedMs = (now - startMs).coerceAtLeast(1L)
                            val speed = (sentBytes * 1000L) / elapsedMs
                            active = active.copy(
                                transferredBytes = sentBytes,
                                speedBytesPerSec = speed,
                            )
                            onTransferUpdate(active)
                        }
                    }
                }

                if (payloadBytes != null) {
                    payloadBytes.inputStream().use { sendChunkedStream(it) }
                } else {
                    val uri = Uri.parse(item.uriString ?: error("Missing file URI"))
                    val stream = appContext.contentResolver.openInputStream(uri)
                        ?: error("Cannot read ${item.name}")
                    stream.use { sendChunkedStream(it) }
                }

                val doneJson = """{"kind":"done"}"""
                dc.send(DataChannel.Buffer(ByteBuffer.wrap(doneJson.toByteArray(Charsets.UTF_8)), false))
                val totalElapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                active = active.copy(
                    transferredBytes = maxOf(totalSize, sentBytes),
                    totalBytes = maxOf(totalSize, sentBytes),
                    speedBytesPerSec = (sentBytes * 1000L) / totalElapsedMs,
                    status = TransferStatus.COMPLETED,
                )
                onTransferFinished(active)
            }

            if (result.isSuccess) {
                sentCount++
            } else {
                val err = result.exceptionOrNull()
                val status = if (err is java.util.concurrent.CancellationException) TransferStatus.CANCELLED else TransferStatus.FAILED
                val failed = active.copy(status = status, errorMessage = err?.localizedMessage ?: "Send failed")
                onTransferFinished(failed)
                return@withContext SendOutcome.Failed(failed.errorMessage ?: "WebRTC transfer failed")
            }
        }
        SendOutcome.Success(sentCount)
    }

    fun closeSession(rawRoom: String) {
        val room = cleanRoomCode(rawRoom)
        val removed = sessions.remove(room) ?: return
        removed.closed = true
        removed.handshakeJob?.cancel()
        runCatching { removed.signalSocket?.close(1000, "Session closed") }
        cleanupIncomingStream(removed, deleteTemp = true)
        runCatching { removed.dataChannel?.unregisterObserver() }
        runCatching { removed.dataChannel?.close() }
        runCatching { removed.peerConnection?.close() }
        if (removed.isConnected) {
            onPeerDisconnected(removed.peerId)
        }
    }

    fun release() {
        sessions.keys.toList().forEach { closeSession(it) }
        runCatching { factory?.dispose() }
        factory = null
    }

    private fun fetchLanOffer(baseUrl: String, room: String): String? = runCatching {
        val req = Request.Builder()
            .url("$baseUrl/api/kiradrop/signal?room=$room")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val json = JSONObject(resp.body?.string().orEmpty())
            json.optString("offer").trim().takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun postLanAnswer(baseUrl: String, room: String, answerCode: String): Boolean = runCatching {
        val req = Request.Builder()
            .url("$baseUrl/api/kiradrop/signal?room=$room&kind=answer")
            .post(answerCode.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    private fun fetchRecentRelayOffer(topic: String): String? = runCatching {
        val req = Request.Builder()
            .url("$SIGNAL_RELAY/$topic/json?poll=1&since=10m")
            .header("User-Agent", "kiraDrop-Android/2.0")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string().orEmpty()
            var latestOffer: String? = null
            body.lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isBlank()) return@forEach
                val outer = runCatching { JSONObject(trimmed) }.getOrNull() ?: return@forEach
                val innerStr = outer.optString("message").trim()
                if (!innerStr.startsWith("{")) return@forEach
                val msg = runCatching { JSONObject(innerStr) }.getOrNull() ?: return@forEach
                if (msg.optString("kind") == "offer") {
                    val sdp = msg.optString("sdp").trim()
                    if (sdp.isNotBlank()) latestOffer = sdp
                }
            }
            latestOffer
        }
    }.getOrNull()

    private fun postRelaySignal(topic: String, kind: String, sdpCode: String?, nonce: String): Boolean = runCatching {
        val json = JSONObject().apply {
            put("kind", kind)
            if (!sdpCode.isNullOrBlank()) put("sdp", sdpCode)
            put("from", nonce)
            put("ts", System.currentTimeMillis())
        }.toString()
        val req = Request.Builder()
            .url("$SIGNAL_RELAY/$topic")
            .post(json.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()
        httpClient.newCall(req).execute().use { it.isSuccessful }
    }.getOrDefault(false)

    private fun buildWebRtcPeer(room: String): PeerDevice {
        val clean = cleanRoomCode(room)
        return PeerDevice(
            id = peerIdForRoom(clean),
            alias = "kiraDrop Web ($clean)",
            ip = "p2p:$clean",
            port = 0,
            protocol = "webrtc",
            deviceModel = "Web Browser P2P",
            deviceType = DevicePlatform.WEB,
            fingerprint = "webrtc-$clean",
            channel = DiscoveryChannel.WEBRTC,
        )
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) {}
        override fun onSetFailure(err: String?) {}
    }

    companion object {
        fun cleanRoomCode(raw: String): String =
            raw.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(12)

        fun peerIdForRoom(room: String): String = "webrtc:${cleanRoomCode(room)}"

        fun relayTopic(rawRoom: String): String {
            val clean = cleanRoomCode(rawRoom)
            return runCatching {
                val digest = MessageDigest.getInstance("SHA-256")
                    .digest("kiradrop-p2p-sig-v2:$clean".toByteArray(Charsets.UTF_8))
                val hex = digest.take(10).joinToString("") { "%02x".format(it) }
                "kiradrop-p2p-$hex"
            }.getOrElse {
                "kiradrop-p2p-room-${clean.lowercase()}"
            }
        }

        fun encodeSessionCode(desc: SessionDescription): String {
            val json = JSONObject().apply {
                put("type", desc.type.canonicalForm())
                put("sdp", desc.description)
            }.toString()
            return Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }

        fun decodeSessionCode(code: String): SessionDescription {
            val bytes = Base64.decode(code.trim(), Base64.DEFAULT)
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val typeStr = json.optString("type").trim().lowercase()
            val sdp = json.optString("sdp")
            require(typeStr.isNotBlank() && sdp.isNotBlank()) { "Invalid session code" }
            val type = when (typeStr) {
                "offer" -> SessionDescription.Type.OFFER
                "answer" -> SessionDescription.Type.ANSWER
                else -> throw IllegalArgumentException("Unsupported SDP type: $typeStr")
            }
            return SessionDescription(type, sdp)
        }
    }
}
