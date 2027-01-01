package com.emptysol.kiradrop.desktop

import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.CallKind
import com.emptysol.kiradrop.shared.model.CallPhase
import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.DiscoveryChannel
import com.emptysol.kiradrop.shared.model.IncomingFileMeta
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.KmpCallState
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.TransferDirection
import com.emptysol.kiradrop.shared.model.TransferStatus
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import com.emptysol.kiradrop.shared.protocol.FluxProtocol
import com.emptysol.kiradrop.shared.protocol.ProtocolCodec
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.RandomAccessFile
import java.net.DatagramPacket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

private data class UploadSession(
    val sessionId: String,
    val senderAlias: String,
    val senderIp: String,
    val files: Map<String, Pair<IncomingFileMeta, String>>, // fileId -> (meta, token)
)

private data class SignalSlot(
    @Volatile var offer: String = "",
    @Volatile var answer: String = "",
    @Volatile var updatedAtMs: Long = System.currentTimeMillis(),
)

private class TransferControl {
    @Volatile var paused: Boolean = false
    @Volatile var cancelled: Boolean = false
}

class DesktopLanEngine(
    private val callbacks: PlatformCallbacks,
    initialSettings: AppSettings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var activeCall: KmpCallState = KmpCallState()
    private val running = AtomicBoolean(false)

    @Volatile var settings: AppSettings = initialSettings
        private set

    val fingerprint: String = MessageDigest.getInstance("SHA-256")
        .digest(("kiradrop-desktop-" + UUID.randomUUID()).toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    val deviceModel: String = run {
        val os = System.getProperty("os.name").orEmpty()
        when {
            os.contains("win", true) -> "Windows PC"
            os.contains("mac", true) -> "Mac"
            else -> "Linux PC"
        }
    }

    @Volatile var localIp: String = detectLanIp()
        private set

    @Volatile var boundPort: Int = initialSettings.port
        private set

    private var server: HttpServer? = null
    private var jmdns: JmDNS? = null
    private var udpMulticastThread: Thread? = null
    private var udpAnnounceThread: Thread? = null
    private var meshSocketThread: Thread? = null
    private var pruneThread: Thread? = null

    private val peers = ConcurrentHashMap<String, PeerDevice>()
    private val sessions = ConcurrentHashMap<String, UploadSession>()
    private val pendingApprovals = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val transferControls = ConcurrentHashMap<String, TransferControl>()
    private val signalRooms = ConcurrentHashMap<String, SignalSlot>()
    private val seenMeshIds = ConcurrentHashMap.newKeySet<String>()

    private val trustAllSsl: SSLContext = SSLContext.getInstance("TLS").apply {
        val trust = arrayOf<TrustManager>(
            object : X509TrustManager {
                override fun checkClientTrusted(c: Array<X509Certificate>, a: String) {}
                override fun checkServerTrusted(c: Array<X509Certificate>, a: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            },
        )
        init(null, trust, SecureRandom())
    }
    private val lanHostVerifier = HostnameVerifier { _, _ -> true }

    @Synchronized
    fun start(newSettings: AppSettings) {
        settings = newSettings
        if (running.get()) return
        running.set(true)
        localIp = detectLanIp()

        val dir = shareDir()
        dir.mkdirs()

        try {
            val (srv, actualPort) = bindServerWithFallback(newSettings.port)
            server = srv
            boundPort = actualPort
            srv.executor = Executors.newCachedThreadPool()
            registerRoutes(srv, dir)
            srv.start()

            startUdpDiscovery()
            startJmDns(actualPort)
            startMeshChatListener()
            startPeerPruner()

            callbacks.onServerState(
                running = true,
                localIp = localIp,
                port = actualPort,
                fingerprint = fingerprint,
                error = null,
            )
        } catch (t: Throwable) {
            running.set(false)
            callbacks.onServerState(
                running = false,
                localIp = localIp,
                port = newSettings.port,
                fingerprint = fingerprint,
                error = t.message ?: "Failed to bind port ${newSettings.port}",
            )
        }
    }

    @Synchronized
    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching { server?.stop(0) }
        server = null
        runCatching { jmdns?.close() }
        jmdns = null
        udpMulticastThread?.interrupt()
        udpAnnounceThread?.interrupt()
        meshSocketThread?.interrupt()
        pruneThread?.interrupt()
        pendingApprovals.values.forEach { it.complete(false) }
        pendingApprovals.clear()
        callbacks.onServerState(
            running = false,
            localIp = localIp,
            port = boundPort,
            fingerprint = fingerprint,
            error = null,
        )
    }

    fun updateSettings(next: AppSettings) {
        val portChanged = next.port != settings.port
        settings = next
        if (portChanged && running.get()) {
            stop()
            start(next)
        } else {
            broadcastMulticastAnnouncement()
        }
    }

    fun shareDir(): File {
        val custom = settings.saveFolder.trim()
        return if (custom.isNotEmpty()) File(custom) else File(System.getProperty("user.home"), "Downloads/kiraDrop")
    }

    fun respondIncoming(sessionId: String, accepted: Boolean) {
        pendingApprovals.remove(sessionId)?.complete(accepted)
    }

    fun togglePause(transferId: String) {
        val ctrl = transferControls[transferId] ?: return
        ctrl.paused = !ctrl.paused
    }

    fun cancelTransfer(transferId: String) {
        transferControls[transferId]?.cancelled = true
    }

    fun triggerRescan() {
        localIp = detectLanIp()
        scope.launch {
            broadcastMulticastAnnouncement()
            // Re-probe already known peers to verify liveness immediately
            peers.values.toList().forEach { p ->
                probePeer(p.ip, p.port, listOf(p.protocol, if (p.protocol == "https") "http" else "https"), DiscoveryChannel.HTTP_REGISTER)
            }
        }
    }

    suspend fun scanSubnet(targetPort: Int): Int = withContext(Dispatchers.IO) {
        localIp = detectLanIp()
        val prefix = localIp.substringBeforeLast('.', "").takeIf { it.count { c -> c == '.' } == 2 } ?: return@withContext 0
        val ports = listOf(targetPort, FluxProtocol.DEFAULT_PORT).distinct()
        var found = 0
        val hosts = (1..254).map { "$prefix.$it" }.filter { it != localIp }
        hosts.chunked(32).forEach { batch ->
            val results = batch.map { ip ->
                async {
                    for (p in ports) {
                        val peer = probePeer(ip, p, listOf("https", "http"), DiscoveryChannel.SUBNET_SCAN, timeoutMs = 420)
                        if (peer != null) return@async true
                    }
                    false
                }
            }.awaitAll()
            found += results.count { it }
        }
        found
    }

    suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice> = withContext(Dispatchers.IO) {
        runCatching {
            val smart = com.emptysol.kiradrop.shared.protocol.SmartConnectParser.parseSmart(rawAddress, defaultPort)
            val resolvedAddress = if (smart != null && smart.host.isNotBlank()) {
                "${smart.protocol}://${smart.host}:${smart.port}"
            } else rawAddress.trim()
            val clean = resolvedAddress
                .removePrefix("kiradrop://")
                .substringBefore("?")
            val explicitProto = when {
                clean.startsWith("https://", true) -> "https"
                clean.startsWith("http://", true) -> "http"
                else -> null
            }
            val stripped = clean.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").substringBefore("/")
            val host = stripped.substringBefore(":").trim()
            require(host.isNotBlank()) { "Invalid host address" }
            val explicitPort = stripped.substringAfter(":", "").toIntOrNull()
            val portsToTry = listOfNotNull(explicitPort, defaultPort, FluxProtocol.DEFAULT_PORT).distinct()
            val protos = if (explicitProto != null) {
                listOf(explicitProto, if (explicitProto == "https") "http" else "https")
            } else {
                listOf("https", "http")
            }

            for (port in portsToTry) {
                val found = probePeer(host, port, protos, DiscoveryChannel.MANUAL, timeoutMs = 2000)
                if (found != null) return@runCatching found
            }
            error("No kiraDrop/LocalSend device responded at $host")
        }
    }

    suspend fun sendItems(peer: PeerDevice, items: List<QueuedItem>, pin: String?): SendOutcome = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext SendOutcome.Failed("Queue is empty")
        val protos = listOf(peer.protocol, if (peer.protocol == "https") "http" else "https").distinct()
        val prepareBody = ProtocolCodec.buildPrepareUploadJson(
            infoAlias = settings.deviceAlias,
            infoModel = deviceModel,
            infoType = DevicePlatform.DESKTOP,
            infoFingerprint = fingerprint,
            infoPort = boundPort,
            infoProtocol = "http",
            items = items,
        )

        var chosenProto = peer.protocol
        var prepareRespCode = -1
        var prepareRespBody = ""
        var lastErr: String? = null

        val pinQuery = if (!pin.isNullOrBlank()) "?pin=${java.net.URLEncoder.encode(pin, "UTF-8")}" else ""
        for (proto in protos) {
            try {
                val url = "$proto://${peer.ip}:${peer.port}${FluxProtocol.PATH_PREPARE_UPLOAD}$pinQuery"
                val conn = openLanConnection(url, timeoutMs = 15_000)
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(prepareBody.toByteArray(Charsets.UTF_8)) }
                prepareRespCode = conn.responseCode
                prepareRespBody = (if (prepareRespCode in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                conn.disconnect()
                chosenProto = proto
                if (prepareRespCode in 200..299 || prepareRespCode == 401 || prepareRespCode == 403) break
            } catch (t: Throwable) {
                lastErr = t.message
            }
        }

        if (prepareRespCode == 401) return@withContext SendOutcome.PinRequired(peer)
        if (prepareRespCode == 403) return@withContext SendOutcome.Failed("${peer.alias} declined the transfer")
        if (prepareRespCode !in 200..299) {
            return@withContext SendOutcome.Failed(lastErr ?: "Prepare failed (HTTP $prepareRespCode)")
        }

        val prep = ProtocolCodec.parsePrepareUploadResponse(prepareRespBody)
            ?: return@withContext SendOutcome.Failed("Invalid prepare response from ${peer.alias}")
        if (prep.sessionId.isBlank()) {
            return@withContext SendOutcome.Failed("Empty sessionId from ${peer.alias}")
        }

        var sentCount = 0
        for (item in items) {
            val token = prep.files[item.id] ?: continue
            val xferId = "tx-${prep.sessionId}-${item.id}"
            val ctrl = TransferControl()
            transferControls[xferId] = ctrl
            val startedAt = System.currentTimeMillis()
            var transfer = ActiveTransfer(
                id = xferId,
                sessionId = prep.sessionId,
                fileId = item.id,
                fileName = item.name,
                peerAlias = peer.alias,
                peerIp = peer.ip,
                direction = TransferDirection.SEND,
                totalBytes = item.sizeBytes,
                status = TransferStatus.IN_PROGRESS,
                startedAtMs = startedAt,
            )
            callbacks.onTransferProgress(transfer)

            try {
                val uploadUrl = "$chosenProto://${peer.ip}:${peer.port}${FluxProtocol.PATH_UPLOAD}" +
                    "?sessionId=${enc(prep.sessionId)}&fileId=${enc(item.id)}&token=${enc(token)}"
                val conn = openLanConnection(uploadUrl, timeoutMs = 30_000)
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", item.mimeType)
                if (item.sizeBytes >= 0) {
                    conn.setFixedLengthStreamingMode(item.sizeBytes)
                }

                val streamBytes = if (item.kind == QueuedItemKind.TEXT) {
                    item.textPayload.orEmpty().toByteArray(Charsets.UTF_8).inputStream()
                } else {
                    File(item.localPath).inputStream()
                }

                var sentBytes = 0L
                var lastEmit = startedAt
                streamBytes.use { input ->
                    conn.outputStream.use { out ->
                        val buf = ByteArray(FluxProtocol.TRANSFER_BUFFER_SIZE)
                        while (true) {
                            while (ctrl.paused && !ctrl.cancelled) {
                                transfer = transfer.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L)
                                callbacks.onTransferProgress(transfer)
                                Thread.sleep(150)
                            }
                            if (ctrl.cancelled) throw CancellationException("Cancelled by user")
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            sentBytes += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 160) {
                                val elapsedSec = ((now - startedAt).coerceAtLeast(1L)) / 1000.0
                                transfer = transfer.copy(
                                    status = TransferStatus.IN_PROGRESS,
                                    transferredBytes = sentBytes,
                                    speedBytesPerSec = (sentBytes / elapsedSec).toLong(),
                                )
                                callbacks.onTransferProgress(transfer)
                                lastEmit = now
                            }
                        }
                        out.flush()
                    }
                }

                val code = conn.responseCode
                conn.disconnect()
                if (code !in 200..299) {
                    error("Upload HTTP $code")
                }
                sentCount++
                callbacks.onTransferFinished(
                    transfer.copy(
                        transferredBytes = maxOf(item.sizeBytes, sentBytes),
                        status = TransferStatus.COMPLETED,
                        speedBytesPerSec = 0L,
                    ),
                )
            } catch (c: CancellationException) {
                runCatching {
                    val cancelConn = openLanConnection(
                        "$chosenProto://${peer.ip}:${peer.port}${FluxProtocol.PATH_CANCEL}?sessionId=${enc(prep.sessionId)}",
                        timeoutMs = 3000,
                    )
                    cancelConn.requestMethod = "POST"
                    cancelConn.responseCode
                    cancelConn.disconnect()
                }
                callbacks.onTransferFinished(transfer.copy(status = TransferStatus.CANCELLED, speedBytesPerSec = 0L))
                transferControls.remove(xferId)
                return@withContext SendOutcome.Failed("Transfer cancelled")
            } catch (t: Throwable) {
                callbacks.onTransferFinished(
                    transfer.copy(status = TransferStatus.FAILED, errorMessage = t.message, speedBytesPerSec = 0L),
                )
                transferControls.remove(xferId)
                return@withContext SendOutcome.Failed("Send failed: ${t.message}")
            } finally {
                transferControls.remove(xferId)
            }
        }

        SendOutcome.Success(sentCount)
    }

    suspend fun sendMeshChat(text: String, targetFingerprint: String = "", channelName: String = "") = withContext(Dispatchers.IO) {
        val msgId = UUID.randomUUID().toString()
        val ts = System.currentTimeMillis()
        seenMeshIds.add(msgId)
        val localMsg = MeshMessage(
            msgId = msgId,
            senderAlias = settings.deviceAlias,
            senderFingerprint = fingerprint,
            senderIp = localIp,
            text = text,
            timestampMs = ts,
            isOutgoing = true,
            targetFingerprint = targetFingerprint,
            channelName = channelName,
        )
        callbacks.onMeshMessage(localMsg)

        val escapedText = escJson(text)
        val escapedAlias = escJson(settings.deviceAlias)
        val packet = """{"kind":"CHAT","msgId":"$msgId","senderAlias":"$escapedAlias","senderFingerprint":"$fingerprint","senderIp":"$localIp","text":"$escapedText","timestampMs":$ts,"ttl":${FluxProtocol.MESH_MAX_TTL},"hopCount":0,"channel":"${escJson(channelName)}","targetFingerprint":"${escJson(targetFingerprint)}"}"""
        val bytes = packet.toByteArray(Charsets.UTF_8)

        runCatching {
            val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
            MulticastSocket().use { sock ->
                sock.send(DatagramPacket(bytes, bytes.size, group, FluxProtocol.MESH_CHAT_PORT))
            }
        }

        val targets = if (targetFingerprint.isNotBlank()) {
            peers.values.filter { it.fingerprint == targetFingerprint }
        } else {
            peers.values.toList()
        }
        targets.forEach { p ->
            runCatching {
                val url = "${p.baseUrl}${FluxProtocol.PATH_MESH_CHAT}"
                val conn = openLanConnection(url, timeoutMs = 2500)
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(bytes) }
                conn.responseCode
                conn.disconnect()
            }
        }
    }

    fun startCall(peer: PeerDevice, video: Boolean) {
        val callId = "call-${UUID.randomUUID().toString().take(12)}"
        val state = KmpCallState(
            callId = callId,
            peerAlias = peer.alias,
            peerFingerprint = peer.fingerprint,
            peerIp = peer.ip,
            kind = if (video) CallKind.VIDEO else CallKind.AUDIO,
            phase = CallPhase.OUTGOING,
            videoEnabled = video,
            statusNote = "Waiting for ${peer.alias} (LAN signaling)…",
        )
        activeCall = state
        callbacks.onCallStateChanged(state)
        sendCallSignal("CALL_OFFER", state, peer.fingerprint)
    }

    fun acceptCall(callId: String) {
        val cur = activeCall
        if (cur.callId != callId) return
        val next = cur.copy(
            phase = CallPhase.CONNECTED,
            startedAtMs = System.currentTimeMillis(),
            statusNote = "Signaling connected · Desktop audio/video pending native WebRTC",
        )
        activeCall = next
        callbacks.onCallStateChanged(next)
        sendCallSignal("CALL_ACCEPT", next, cur.peerFingerprint)
    }

    fun declineCall(callId: String) {
        val cur = activeCall
        if (cur.callId != callId && cur.phase == CallPhase.IDLE) return
        sendCallSignal("CALL_DECLINE", cur, cur.peerFingerprint)
        activeCall = KmpCallState()
        callbacks.onCallStateChanged(cur.copy(phase = CallPhase.ENDED, statusNote = "Declined"))
    }

    fun endCall(callId: String) {
        val cur = activeCall
        if (cur.callId != callId && cur.phase == CallPhase.IDLE) return
        sendCallSignal("CALL_END", cur, cur.peerFingerprint)
        activeCall = KmpCallState()
        callbacks.onCallStateChanged(cur.copy(phase = CallPhase.ENDED, statusNote = "Call ended"))
    }

    fun toggleCallMute(muted: Boolean) {
        if (activeCall.phase == CallPhase.IDLE) return
        activeCall = activeCall.copy(muted = muted)
    }

    fun toggleCallVideo(enabled: Boolean) {
        if (activeCall.phase == CallPhase.IDLE) return
        activeCall = activeCall.copy(
            videoEnabled = enabled,
            kind = if (enabled) CallKind.VIDEO else CallKind.AUDIO,
        )
    }

    private fun sendCallSignal(kind: String, call: KmpCallState, targetFingerprint: String) {
        scope.launch {
            val msgId = UUID.randomUUID().toString()
            val ts = System.currentTimeMillis()
            seenMeshIds.add(msgId)
            val packet = """{"kind":"$kind","msgId":"$msgId","callId":"${escJson(call.callId)}","video":${call.videoEnabled},"senderAlias":"${escJson(settings.deviceAlias)}","senderFingerprint":"$fingerprint","senderIp":"$localIp","targetFingerprint":"${escJson(targetFingerprint)}","timestampMs":$ts}"""
            val bytes = packet.toByteArray(Charsets.UTF_8)
            val target = peers.values.firstOrNull { it.fingerprint == targetFingerprint }
            if (target != null) {
                runCatching {
                    val conn = openLanConnection("${target.baseUrl}${FluxProtocol.PATH_MESH_CHAT}", timeoutMs = 2500)
                    conn.requestMethod = "POST"
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(bytes) }
                    conn.responseCode
                    conn.disconnect()
                }
            }
        }
    }

    // --- HTTP Server Routes ---
    private fun registerRoutes(srv: HttpServer, dir: File) {
        srv.createContext(FluxProtocol.PATH_INFO) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            sendJson(ex, 200, buildSelfInfoJson(announcement = false))
        }

        srv.createContext(FluxProtocol.PATH_REGISTER) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val remoteIp = ex.remoteAddress?.address?.hostAddress ?: ""
            if (body.isNotBlank() && remoteIp.isNotBlank() && !isSelfIp(remoteIp)) {
                ProtocolCodec.parsePeerJson(body, remoteIp, DiscoveryChannel.HTTP_REGISTER, fingerprint, System.currentTimeMillis())
                    ?.let { addOrUpdatePeer(it) }
            }
            sendJson(ex, 200, buildSelfInfoJson(announcement = false))
        }

        srv.createContext(FluxProtocol.PATH_PREPARE_UPLOAD) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
                sendJson(ex, 405, """{"error":"Method not allowed"}""")
                return@createContext
            }
            val query = parseQuery(ex.requestURI.rawQuery.orEmpty())
            val requiredPin = settings.receivePin.trim()
            if (requiredPin.isNotEmpty() && query["pin"].orEmpty() != requiredPin) {
                sendJson(ex, 401, """{"error":"PIN required"}""")
                return@createContext
            }

            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val root = runCatching { ProtocolCodec.json.parseToJsonElement(body).jsonObject }.getOrNull()
            if (root == null) {
                sendJson(ex, 400, """{"error":"Invalid JSON"}""")
                return@createContext
            }
            val infoObj = root["info"]?.jsonObject
            val senderAlias = infoObj?.get("alias")?.jsonPrimitive?.content.orEmpty().ifBlank { "Nearby Device" }
            val senderModel = infoObj?.get("deviceModel")?.jsonPrimitive?.content.orEmpty().ifBlank { "Device" }
            val senderTypeRaw = infoObj?.get("deviceType")?.jsonPrimitive?.content.orEmpty().ifBlank { "mobile" }
            val senderFp = infoObj?.get("fingerprint")?.jsonPrimitive?.content.orEmpty()
            val senderPort = infoObj?.get("port")?.jsonPrimitive?.intOrNull ?: FluxProtocol.DEFAULT_PORT
            val senderIp = ex.remoteAddress?.address?.hostAddress.orEmpty()

            if (senderIp.isNotBlank() && !isSelfIp(senderIp) && senderFp != fingerprint) {
                addOrUpdatePeer(
                    PeerDevice(
                        id = senderFp.ifBlank { "$senderIp:$senderPort" },
                        alias = senderAlias,
                        ip = senderIp,
                        port = senderPort,
                        protocol = infoObj?.get("protocol")?.jsonPrimitive?.content.orEmpty().ifBlank { "http" },
                        deviceModel = senderModel,
                        deviceType = DevicePlatform.fromProtocol(senderTypeRaw, senderModel),
                        fingerprint = senderFp.ifBlank { "$senderIp:$senderPort" },
                        channel = DiscoveryChannel.HTTP_REGISTER,
                        lastSeenMs = System.currentTimeMillis(),
                    ),
                )
            }

            val filesObj = root["files"]?.jsonObject
            val fileMetas = if (filesObj != null) ProtocolCodec.parseIncomingFiles(filesObj) else emptyList()
            if (fileMetas.isEmpty()) {
                sendJson(ex, 400, """{"error":"No files specified"}""")
                return@createContext
            }

            val sessionId = UUID.randomUUID().toString()
            if (!settings.quickSave) {
                val deferred = CompletableDeferred<Boolean>()
                pendingApprovals[sessionId] = deferred
                callbacks.onIncomingPrompt(
                    IncomingTransferRequest(
                        sessionId = sessionId,
                        senderAlias = senderAlias,
                        senderIp = senderIp,
                        senderModel = senderModel,
                        senderPlatform = DevicePlatform.fromProtocol(senderTypeRaw, senderModel),
                        senderFingerprint = senderFp,
                        files = fileMetas,
                        totalBytes = fileMetas.sumOf { it.size.coerceAtLeast(0L) },
                    ),
                )
                val accepted = kotlinx.coroutines.runBlocking {
                    withTimeoutOrNull(60_000L) { deferred.await() } ?: false
                }
                pendingApprovals.remove(sessionId)
                callbacks.onIncomingRemoved(sessionId)
                if (!accepted) {
                    sendJson(ex, 403, """{"error":"Declined by receiver"}""")
                    return@createContext
                }
            }

            val mapped = fileMetas.associate { meta ->
                val sanitized = meta.copy(fileName = sanitizeName(meta.fileName))
                meta.id to (sanitized to UUID.randomUUID().toString())
            }
            sessions[sessionId] = UploadSession(sessionId, senderAlias, senderIp, mapped)
            val tokens = mapped.mapValues { it.value.second }
            sendJson(ex, 200, ProtocolCodec.buildPrepareUploadResponse(sessionId, tokens))
        }

        srv.createContext(FluxProtocol.PATH_UPLOAD) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
            val sid = q["sessionId"].orEmpty()
            val fileId = q["fileId"].orEmpty()
            val token = q["token"].orEmpty()
            val session = sessions[sid]
            val entry = session?.files?.get(fileId)
            if (session == null || entry == null || entry.second != token) {
                sendJson(ex, 403, """{"error":"Invalid session or token"}""")
                return@createContext
            }

            val meta = entry.first
            val destDir = shareDir().apply { mkdirs() }
            val chunked = q["chunked"] == "1"
            val offset = q["offset"]?.toLongOrNull() ?: 0L
            val totalSize = q["totalSize"]?.toLongOrNull() ?: meta.size
            val xferId = "rx-$sid-$fileId"
            val ctrl = transferControls.computeIfAbsent(xferId) { TransferControl() }
            val startedAt = System.currentTimeMillis()

            var transfer = ActiveTransfer(
                id = xferId,
                sessionId = sid,
                fileId = fileId,
                fileName = meta.fileName,
                peerAlias = session.senderAlias,
                peerIp = session.senderIp,
                direction = TransferDirection.RECEIVE,
                totalBytes = totalSize,
                transferredBytes = offset,
                status = TransferStatus.IN_PROGRESS,
                startedAtMs = startedAt,
            )
            callbacks.onTransferProgress(transfer)

            try {
                if (chunked) {
                    val partFile = File(destDir, ".part-$sid-$fileId")
                    var chunkRead = 0L
                    RandomAccessFile(partFile, "rw").use { raf ->
                        raf.seek(offset)
                        val buf = ByteArray(FluxProtocol.TRANSFER_BUFFER_SIZE)
                        while (true) {
                            if (ctrl.cancelled) error("Cancelled")
                            val r = ex.requestBody.read(buf)
                            if (r <= 0) break
                            raf.write(buf, 0, r)
                            chunkRead += r
                        }
                    }
                    val totalReceived = offset + chunkRead
                    val complete = totalSize <= 0L || totalReceived >= totalSize
                    var finalPath = partFile.absolutePath
                    if (complete) {
                        val finalFile = uniqueTargetFile(destDir, meta.fileName)
                        if (!partFile.renameTo(finalFile)) {
                            partFile.copyTo(finalFile, overwrite = true)
                            partFile.delete()
                        }
                        finalPath = finalFile.absolutePath
                        callbacks.onTransferFinished(
                            transfer.copy(
                                transferredBytes = totalReceived,
                                status = TransferStatus.COMPLETED,
                                savedPath = finalPath,
                                speedBytesPerSec = 0L,
                            ),
                        )
                        transferControls.remove(xferId)
                    } else {
                        callbacks.onTransferProgress(
                            transfer.copy(transferredBytes = totalReceived, status = TransferStatus.IN_PROGRESS),
                        )
                    }
                    sendJson(ex, 200, """{"received":$totalReceived,"complete":$complete}""")
                } else {
                    val targetFile = uniqueTargetFile(destDir, meta.fileName)
                    var received = 0L
                    var lastEmit = startedAt
                    targetFile.outputStream().buffered().use { out ->
                        val buf = ByteArray(FluxProtocol.TRANSFER_BUFFER_SIZE)
                        while (true) {
                            if (ctrl.cancelled) error("Cancelled")
                            val r = ex.requestBody.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            received += r
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 160) {
                                val elapsedSec = ((now - startedAt).coerceAtLeast(1L)) / 1000.0
                                transfer = transfer.copy(
                                    transferredBytes = received,
                                    speedBytesPerSec = (received / elapsedSec).toLong(),
                                )
                                callbacks.onTransferProgress(transfer)
                                lastEmit = now
                            }
                        }
                    }
                    callbacks.onTransferFinished(
                        transfer.copy(
                            transferredBytes = received,
                            status = TransferStatus.COMPLETED,
                            savedPath = targetFile.absolutePath,
                            speedBytesPerSec = 0L,
                        ),
                    )
                    transferControls.remove(xferId)
                    sendJson(ex, 200, "{}")
                }
            } catch (t: Throwable) {
                transferControls.remove(xferId)
                callbacks.onTransferFinished(
                    transfer.copy(status = TransferStatus.FAILED, errorMessage = t.message, speedBytesPerSec = 0L),
                )
                sendJson(ex, 500, """{"error":"${escJson(t.message ?: "Upload failed")}"}""")
            }
        }

        srv.createContext(FluxProtocol.PATH_CANCEL) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val sid = parseQuery(ex.requestURI.rawQuery.orEmpty())["sessionId"].orEmpty()
            sessions.remove(sid)
            pendingApprovals.remove(sid)?.complete(false)
            callbacks.onIncomingRemoved(sid)
            sendJson(ex, 200, "{}")
        }

        srv.createContext("/api/fluxdrop/files") { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val files = shareDir().listFiles()?.filter { it.isFile && !it.name.startsWith(".part-") }
                ?.sortedByDescending { it.lastModified() }.orEmpty()
            val arr = files.joinToString(",") { f ->
                """{"id":"${escJson(f.name)}","name":"${escJson(f.name)}","size":${f.length()},"mimeType":"application/octet-stream"}"""
            }
            sendJson(ex, 200, "[$arr]")
        }

        srv.createContext("/api/fluxdrop/download") { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
            val rawName = q["name"] ?: q["id"].orEmpty()
            val safe = File(rawName).name
            val target = File(shareDir(), safe)
            if (safe.isBlank() || !target.exists() || !target.isFile) {
                sendBytes(ex, 404, "text/plain; charset=utf-8", "File not found".toByteArray(Charsets.UTF_8))
                return@createContext
            }
            addCors(ex)
            ex.responseHeaders.add("Content-Type", "application/octet-stream")
            ex.responseHeaders.add("Content-Disposition", "attachment; filename=\"${safe.replace("\"", "_")}\"")
            ex.sendResponseHeaders(200, target.length())
            ex.responseBody.use { out -> target.inputStream().buffered().use { it.copyTo(out) } }
        }

        srv.createContext(FluxProtocol.PATH_MESH_CHAT) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val remoteIp = ex.remoteAddress?.address?.hostAddress.orEmpty()
            handleIncomingMeshJson(body, remoteIp)
            sendJson(ex, 200, """{"ok":true}""")
        }

        srv.createContext(FluxProtocol.PATH_SIGNAL) { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
            val room = q["room"].orEmpty().trim().uppercase().take(12)
            if (!room.matches(Regex("^[A-Z0-9]{3,12}$"))) {
                sendJson(ex, 400, """{"error":"Invalid room"}""")
                return@createContext
            }
            val cutoff = System.currentTimeMillis() - 10 * 60_000L
            signalRooms.entries.removeIf { it.value.updatedAtMs < cutoff }
            if (ex.requestMethod.equals("POST", ignoreCase = true)) {
                val kind = q["kind"].orEmpty().lowercase()
                val payload = ex.requestBody.readBytes().toString(Charsets.UTF_8).trim()
                if (payload.isEmpty() || (kind != "offer" && kind != "answer")) {
                    sendJson(ex, 400, """{"error":"Invalid payload"}""")
                    return@createContext
                }
                val slot = signalRooms.computeIfAbsent(room) { SignalSlot() }
                if (kind == "offer") slot.offer = payload else slot.answer = payload
                slot.updatedAtMs = System.currentTimeMillis()
                sendJson(ex, 200, """{"ok":true}""")
            } else {
                val slot = signalRooms[room]
                sendJson(ex, 200, """{"offer":"${escJson(slot?.offer.orEmpty())}","answer":"${escJson(slot?.answer.orEmpty())}"}""")
            }
        }

        srv.createContext("/icon.svg") { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            val bytes = loadStaticAsset("icon.svg")
            if (bytes == null) sendBytes(ex, 404, "text/plain", ByteArray(0))
            else sendBytes(ex, 200, "image/svg+xml", bytes)
        }

        srv.createContext("/") { ex ->
            if (handleCorsPreflight(ex)) return@createContext
            if (!settings.webPortalEnabled) {
                sendJson(ex, 404, """{"error":"Guest web portal disabled"}""")
                return@createContext
            }
            val html = DesktopWebUi.build(
                alias = settings.deviceAlias,
                localIp = localIp,
                port = boundPort,
                fingerprintShort = fingerprint.take(12),
                sharePath = dir.absolutePath,
            )
            sendBytes(ex, 200, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
        }
    }

    // --- Discovery & Mesh Sockets ---
    private fun startUdpDiscovery() {
        udpMulticastThread = Thread {
            runCatching {
                val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
                MulticastSocket(FluxProtocol.DEFAULT_PORT).use { sock ->
                    sock.reuseAddress = true
                    joinAllMulticastInterfaces(sock, group)
                    val buf = ByteArray(8192)
                    while (running.get() && !Thread.currentThread().isInterrupted) {
                        val packet = DatagramPacket(buf, buf.size)
                        sock.receive(packet)
                        val senderIp = packet.address?.hostAddress.orEmpty()
                        if (senderIp.isBlank() || isSelfIp(senderIp)) continue
                        val payload = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        ProtocolCodec.parsePeerJson(payload, senderIp, DiscoveryChannel.MULTICAST, fingerprint, System.currentTimeMillis())
                            ?.let { peer ->
                                addOrUpdatePeer(peer)
                            }
                    }
                }
            }
        }.apply { isDaemon = true; name = "kiraDrop-UDP-Listen"; start() }

        udpAnnounceThread = Thread {
            while (running.get() && !Thread.currentThread().isInterrupted) {
                broadcastMulticastAnnouncement()
                runCatching { Thread.sleep(FluxProtocol.ANNOUNCEMENT_INTERVAL_MS) }
            }
        }.apply { isDaemon = true; name = "kiraDrop-UDP-Announce"; start() }
    }

    private fun broadcastMulticastAnnouncement() {
        runCatching {
            val announce = buildSelfInfoJson(announcement = true).toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
            MulticastSocket().use { sock ->
                sock.send(DatagramPacket(announce, announce.size, group, FluxProtocol.DEFAULT_PORT))
            }
        }
    }

    private fun startJmDns(port: Int) {
        Thread {
            runCatching {
                val addr = InetAddress.getByName(localIp)
                val dns = JmDNS.create(addr, "kiradrop-${fingerprint.take(6)}")
                jmdns = dns
                val txt = mapOf(
                    "alias" to settings.deviceAlias,
                    "fp" to fingerprint,
                    "type" to DevicePlatform.DESKTOP.protocolValue,
                    "model" to deviceModel,
                    "port" to port.toString(),
                )
                dns.registerService(ServiceInfo.create("_fluxdrop._tcp.local.", "${settings.deviceAlias}-${fingerprint.take(4)}", port, 0, 0, txt))
                dns.registerService(ServiceInfo.create("_localsend._tcp.local.", "${settings.deviceAlias}-${fingerprint.take(4)}", port, 0, 0, txt))

                val listener = object : ServiceListener {
                    override fun serviceAdded(event: ServiceEvent) {
                        dns.requestServiceInfo(event.type, event.name, 1500)
                    }
                    override fun serviceRemoved(event: ServiceEvent) {}
                    override fun serviceResolved(event: ServiceEvent) {
                        val info = event.info ?: return
                        val ip = info.inet4Addresses.firstOrNull()?.hostAddress ?: return
                        if (isSelfIp(ip)) return
                        val p = info.port.takeIf { it in 1..65535 } ?: FluxProtocol.DEFAULT_PORT
                        scope.launch {
                            probePeer(ip, p, listOf("https", "http"), DiscoveryChannel.NSD, timeoutMs = 1500)
                        }
                    }
                }
                dns.addServiceListener("_fluxdrop._tcp.local.", listener)
                dns.addServiceListener("_localsend._tcp.local.", listener)
            }
        }.apply { isDaemon = true; name = "kiraDrop-JmDNS"; start() }
    }

    private fun startMeshChatListener() {
        meshSocketThread = Thread {
            runCatching {
                val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
                MulticastSocket(FluxProtocol.MESH_CHAT_PORT).use { sock ->
                    sock.reuseAddress = true
                    joinAllMulticastInterfaces(sock, group)
                    val buf = ByteArray(16384)
                    while (running.get() && !Thread.currentThread().isInterrupted) {
                        val pkt = DatagramPacket(buf, buf.size)
                        sock.receive(pkt)
                        val senderIp = pkt.address?.hostAddress.orEmpty()
                        val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        handleIncomingMeshJson(raw, senderIp)
                    }
                }
            }
        }.apply { isDaemon = true; name = "kiraDrop-MeshUDP"; start() }
    }

    private fun handleIncomingMeshJson(raw: String, senderIp: String) {
        val obj = runCatching { ProtocolCodec.json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return
        val msgId = obj["msgId"]?.jsonPrimitive?.content.orEmpty()
        if (msgId.isBlank() || !seenMeshIds.add(msgId)) return
        val senderFp = obj["senderFingerprint"]?.jsonPrimitive?.content.orEmpty()
        if (senderFp == fingerprint) return
        val targetFp = obj["targetFingerprint"]?.jsonPrimitive?.content.orEmpty()
        if (targetFp.isNotBlank() && targetFp != fingerprint) return
        val kind = obj["kind"]?.jsonPrimitive?.content.orEmpty()
        if (kind.startsWith("CALL_")) {
            val callId = obj["callId"]?.jsonPrimitive?.content.orEmpty()
            val alias = obj["senderAlias"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Nearby" }
            val video = obj["video"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
            val ip = obj["senderIp"]?.jsonPrimitive?.content.orEmpty().ifBlank { senderIp }
            when (kind) {
                "CALL_OFFER" -> {
                    val incoming = KmpCallState(
                        callId = callId,
                        peerAlias = alias,
                        peerFingerprint = senderFp,
                        peerIp = ip,
                        kind = if (video) CallKind.VIDEO else CallKind.AUDIO,
                        phase = CallPhase.INCOMING,
                        videoEnabled = video,
                        statusNote = "LAN call signaling",
                    )
                    activeCall = incoming
                    callbacks.onCallStateChanged(incoming)
                }
                "CALL_ACCEPT" -> if (activeCall.callId == callId) {
                    val connected = activeCall.copy(
                        phase = CallPhase.CONNECTED,
                        startedAtMs = System.currentTimeMillis(),
                        statusNote = "Signaling connected · Desktop audio/video pending native WebRTC",
                    )
                    activeCall = connected
                    callbacks.onCallStateChanged(connected)
                }
                "CALL_DECLINE" -> if (activeCall.callId == callId) {
                    val ended = activeCall.copy(phase = CallPhase.ENDED, statusNote = "Declined by $alias")
                    activeCall = KmpCallState()
                    callbacks.onCallStateChanged(ended)
                }
                "CALL_END" -> if (activeCall.callId == callId) {
                    val ended = activeCall.copy(phase = CallPhase.ENDED, statusNote = "Ended by $alias")
                    activeCall = KmpCallState()
                    callbacks.onCallStateChanged(ended)
                }
            }
            return
        }
        val text = obj["text"]?.jsonPrimitive?.content.orEmpty().trim()
        if (text.isEmpty()) return

        callbacks.onMeshMessage(
            MeshMessage(
                msgId = msgId,
                senderAlias = obj["senderAlias"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Nearby" },
                senderFingerprint = senderFp,
                senderIp = obj["senderIp"]?.jsonPrimitive?.content.orEmpty().ifBlank { senderIp },
                text = text,
                timestampMs = obj["timestampMs"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                isOutgoing = false,
                targetFingerprint = targetFp,
                channelName = obj["channel"]?.jsonPrimitive?.content.orEmpty(),
                hopCount = obj["hopCount"]?.jsonPrimitive?.intOrNull ?: 0,
            ),
        )
    }

    private fun startPeerPruner() {
        pruneThread = Thread {
            while (running.get() && !Thread.currentThread().isInterrupted) {
                runCatching { Thread.sleep(10_000L) }
                val cutoff = System.currentTimeMillis() - FluxProtocol.PEER_STALE_TIMEOUT_MS
                var removed = false
                peers.entries.removeIf { (_, peer) ->
                    val stale = peer.lastSeenMs > 0L && peer.lastSeenMs < cutoff
                    if (stale) removed = true
                    stale
                }
                if (removed) callbacks.onPeersUpdated(peers.values.toList())
            }
        }.apply { isDaemon = true; name = "kiraDrop-PeerPruner"; start() }
    }

    private fun probePeer(
        host: String,
        port: Int,
        protocols: List<String>,
        channel: DiscoveryChannel,
        timeoutMs: Int = 900,
    ): PeerDevice? {
        for (proto in protocols.distinct()) {
            try {
                val url = "$proto://$host:$port${FluxProtocol.PATH_INFO}"
                val conn = openLanConnection(url, timeoutMs)
                conn.requestMethod = "GET"
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    conn.disconnect()
                    val peer = ProtocolCodec.parsePeerJson(body, host, channel, fingerprint, System.currentTimeMillis())
                        ?.copy(port = port, protocol = proto)
                    if (peer != null) {
                        addOrUpdatePeer(peer)
                        return peer
                    }
                }
                conn.disconnect()
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun addOrUpdatePeer(peer: PeerDevice) {
        if (peer.fingerprint == fingerprint) return
        peers[peer.id] = peer
        callbacks.onPeersUpdated(peers.values.toList())
    }

    private fun openLanConnection(url: String, timeoutMs: Int): HttpURLConnection {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = maxOf(timeoutMs, 15_000)
        if (conn is HttpsURLConnection) {
            conn.sslSocketFactory = trustAllSsl.socketFactory
            conn.hostnameVerifier = lanHostVerifier
        }
        return conn
    }

    private fun buildSelfInfoJson(announcement: Boolean): String = ProtocolCodec.buildAnnouncementJson(
        alias = settings.deviceAlias,
        deviceModel = deviceModel,
        deviceType = DevicePlatform.DESKTOP,
        fingerprint = fingerprint,
        port = boundPort,
        protocol = "http",
        announcement = announcement,
        download = true,
    )

    private fun bindServerWithFallback(preferredPort: Int, maxOffset: Int = 10): Pair<HttpServer, Int> {
        var lastError: Exception? = null
        for (candidate in preferredPort..(preferredPort + maxOffset)) {
            try {
                return HttpServer.create(InetSocketAddress(candidate), 0) to candidate
            } catch (e: java.net.BindException) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("No free port in $preferredPort..${preferredPort + maxOffset}")
    }

    private fun joinAllMulticastInterfaces(sock: MulticastSocket, group: InetAddress) {
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && it.supportsMulticast() }
            if (ifaces.isEmpty()) {
                sock.joinGroup(InetSocketAddress(group, sock.localPort), null)
            } else {
                ifaces.forEach { iface ->
                    runCatching { sock.joinGroup(InetSocketAddress(group, sock.localPort), iface) }
                }
            }
        }.onFailure {
            @Suppress("DEPRECATION")
            runCatching { sock.joinGroup(group) }
        }
    }

    private fun isSelfIp(ip: String): Boolean {
        if (ip == "127.0.0.1" || ip == "::1" || ip == localIp) return true
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList().any { iface ->
                iface.inetAddresses.toList().any { it.hostAddress == ip }
            }
        }.getOrDefault(false)
    }

    private fun detectLanIp(): String = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
            ?.hostAddress
    }.getOrNull() ?: "127.0.0.1"

    private fun loadStaticAsset(name: String): ByteArray? =
        DesktopLanEngine::class.java.classLoader.getResourceAsStream(name)?.use { it.readBytes() }
            ?: listOf(File("web-pwa/$name"), File("cross-platform/web-pwa/$name")).firstOrNull { it.isFile }?.readBytes()

    private fun sanitizeName(raw: String): String =
        File(raw).name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "received_file" }

    private fun uniqueTargetFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "$base ($n)$ext")
            n++
        }
        return candidate
    }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null
            else runCatching {
                URLDecoder.decode(part.substring(0, idx), "UTF-8") to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            }.getOrNull()
        }.toMap()

    private fun addCors(ex: HttpExchange) {
        ex.responseHeaders.add("Access-Control-Allow-Origin", "*")
        ex.responseHeaders.add("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        ex.responseHeaders.add("Access-Control-Allow-Headers", "Content-Type")
        ex.responseHeaders.add("Access-Control-Allow-Private-Network", "true")
    }

    private fun handleCorsPreflight(ex: HttpExchange): Boolean {
        if (!ex.requestMethod.equals("OPTIONS", ignoreCase = true)) return false
        addCors(ex)
        ex.sendResponseHeaders(204, -1)
        ex.close()
        return true
    }

    private fun sendJson(ex: HttpExchange, code: Int, json: String) {
        sendBytes(ex, code, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
    }

    private fun sendBytes(ex: HttpExchange, code: Int, contentType: String, bytes: ByteArray) {
        addCors(ex)
        ex.responseHeaders.add("Content-Type", contentType)
        ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
    }

    private fun enc(s: String): String = java.net.URLEncoder.encode(s, "UTF-8")

    private fun escJson(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
}
