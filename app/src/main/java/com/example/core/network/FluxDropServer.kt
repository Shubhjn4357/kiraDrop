package com.example.core.network

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.core.files.FileUtils
import com.example.core.model.ActiveTransfer
import com.example.core.model.DuplicateFileAction
import com.example.core.model.ExpiringShareLink
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingFileMeta
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.DiscoveryChannel
import com.example.core.protocol.FluxProtocol
import com.example.core.protocol.LocalSendJsonCodec
import com.example.core.security.TlsCertificateFactory
import com.example.core.service.TransferController
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLServerSocket

private const val TAG = "FluxDropServer"

data class ReceiveSession(
    val sessionId: String,
    val request: IncomingTransferRequest,
    val fileTokens: Map<String, String>,
)

/**
 * Lightweight embedded TCP/HTTP server implementing LocalSend v2 REST endpoints
 * plus the built-in Web Drop browser portal for cross-platform LAN sharing.
 */
class FluxDropServer(
    private val context: Context,
    private val onPeerRegistered: (PeerDevice) -> Unit,
    private val onIncomingPrompt: () -> Unit,
    private val onTransferUpdate: (ActiveTransfer) -> Unit,
    private val onTransferCompleted: (ActiveTransfer, String?) -> Unit,
    private val onMeshChatPacket: (String, String) -> Unit = { _, _ -> },
    private val isTrustedAutoAccept: (String) -> Boolean = { false },
    private val isTrustedPeer: (String) -> Boolean = { false },
    private val meshPublicKeyProvider: () -> String = { "" },
    private val onFindDuplicateUri: suspend (sha256: String) -> String? = { null },
    private val autoAcceptOverrideForPeer: (fingerprint: String, ip: String) -> Boolean? = { _, _ -> null },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _activePort = MutableStateFlow(FluxProtocol.DEFAULT_PORT)
    val activePort: StateFlow<Int> = _activePort.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    private val _pendingRequests = MutableStateFlow<List<IncomingTransferRequest>>(emptyList())
    val pendingRequests: StateFlow<List<IncomingTransferRequest>> = _pendingRequests.asStateFlow()

    private val decisionDeferreds = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val activeSessions = ConcurrentHashMap<String, ReceiveSession>()
    private val signalRooms = ConcurrentHashMap<String, SignalRoom>()
    private val _expiringLinks = MutableStateFlow<List<ExpiringShareLink>>(emptyList())
    val expiringLinks: StateFlow<List<ExpiringShareLink>> = _expiringLinks.asStateFlow()

    private data class SignalRoom(
        @Volatile var offer: String = "",
        @Volatile var answer: String = "",
        @Volatile var updatedAtMs: Long = System.currentTimeMillis(),
    )

    @Volatile
    private var currentSettings: FluxSettings = FluxSettings()

    @Volatile
    private var selfFingerprint: String = ""

    @Volatile
    private var sharedQueueProvider: () -> List<QueuedItem> = { emptyList() }

    fun start(
        settings: FluxSettings,
        fingerprint: String,
        queueProvider: () -> List<QueuedItem>,
    ) {
        currentSettings = settings
        selfFingerprint = fingerprint
        sharedQueueProvider = queueProvider
        if (_isRunning.value && _activePort.value == settings.port) return
        stop()

        acceptJob = scope.launch {
            var boundSocket: ServerSocket? = null
            var chosenPort = settings.port
            val useTls = settings.useHttps
            val tlsFactory = if (useTls) {
                runCatching { TlsCertificateFactory.getOrCreateServerTls(context).serverSocketFactory }
                    .onFailure { Log.w(TAG, "TLS init failed, falling back to HTTP: ${it.localizedMessage}") }
                    .getOrNull()
            } else null

            for (candidate in listOf(settings.port, settings.port + 1, settings.port + 2, 0)) {
                val attempt = runCatching {
                    val sock = if (tlsFactory != null) {
                        (tlsFactory.createServerSocket(candidate) as SSLServerSocket).apply {
                            reuseAddress = true
                            enabledProtocols = supportedProtocols.filter {
                                it == "TLSv1.3" || it == "TLSv1.2"
                            }.toTypedArray().takeIf { it.isNotEmpty() } ?: enabledProtocols
                        }
                    } else {
                        ServerSocket(candidate).apply { reuseAddress = true }
                    }
                    sock
                }.getOrNull()
                if (attempt != null) {
                    boundSocket = attempt
                    chosenPort = attempt.localPort
                    break
                }
            }
            if (boundSocket == null) {
                _serverError.value = "Unable to bind local transfer port ${settings.port}."
                _isRunning.value = false
                return@launch
            }
            serverSocket = boundSocket
            _activePort.value = chosenPort
            _serverError.value = null
            _isRunning.value = true
            Log.d(TAG, "kiraDrop server listening on port $chosenPort (${if (tlsFactory != null) "HTTPS/TLS" else "HTTP"})")

            while (isActive && !boundSocket.isClosed) {
                val client = runCatching { boundSocket.accept() }.getOrNull() ?: break
                launch { handleClient(client) }
            }
            _isRunning.value = false
        }
    }

    fun updateSettings(settings: FluxSettings, fingerprint: String) {
        val restartNeeded = settings.port != currentSettings.port || settings.useHttps != currentSettings.useHttps
        currentSettings = settings
        selfFingerprint = fingerprint
        if (restartNeeded && _isRunning.value) {
            start(settings, fingerprint, sharedQueueProvider)
        }
    }

    fun respondToRequest(sessionId: String, accepted: Boolean) {
        decisionDeferreds.remove(sessionId)?.complete(accepted)
        _pendingRequests.update { list -> list.filterNot { it.sessionId == sessionId } }
    }

    fun createExpiringLink(
        label: String,
        items: List<QueuedItem>,
        maxDownloads: Int,
        ttlMinutes: Int,
    ): ExpiringShareLink {
        val token = UUID.randomUUID().toString().replace("-", "").take(12)
        val link = ExpiringShareLink(
            token = token,
            label = label.ifBlank { if (items.size == 1) items.first().name else "${items.size} files" },
            items = items,
            maxDownloads = maxDownloads.coerceAtLeast(0),
            downloadsUsed = 0,
            expiresAtMs = System.currentTimeMillis() + ttlMinutes.coerceIn(1, 1440) * 60_000L,
        )
        _expiringLinks.update { list ->
            val pruned = list.filterNot { it.isExpired() }
            (listOf(link) + pruned).take(15)
        }
        return link
    }

    fun revokeExpiringLink(token: String) {
        _expiringLinks.update { list -> list.filterNot { it.token == token } }
    }

    fun pruneExpiredLinks() {
        _expiringLinks.update { list -> list.filterNot { it.isExpired() } }
    }

    fun stop() {
        acceptJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
        _isRunning.value = false
        decisionDeferreds.values.forEach { it.complete(false) }
        decisionDeferreds.clear()
        _pendingRequests.value = emptyList()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            runCatching {
                sock.soTimeout = 30_000
                val senderIp = sock.inetAddress?.hostAddress ?: "unknown"
                val input = BufferedInputStream(sock.getInputStream(), 64 * 1024)
                val out = sock.getOutputStream()

                val requestLine = readAsciiLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val fullTarget = parts[1]
                val path = fullTarget.substringBefore("?")
                val query = parseQuery(fullTarget.substringAfter("?", ""))

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readAsciiLine(input) ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }
                val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L

                when {
                    method == "OPTIONS" -> sendResponse(out, 204, "No Content", "text/plain", ByteArray(0))
                    method == "GET" && path == FluxProtocol.PATH_INFO -> handleInfo(out)
                    method == "POST" && path == FluxProtocol.PATH_REGISTER -> handleRegister(input, contentLength, senderIp, out)
                    method == "POST" && path == FluxProtocol.PATH_PREPARE_UPLOAD -> handlePrepareUpload(input, contentLength, senderIp, query, out)
                    method == "POST" && path == FluxProtocol.PATH_UPLOAD -> handleUpload(input, contentLength, senderIp, query, out)
                    method == "POST" && path == FluxProtocol.PATH_CANCEL -> {
                        query["sessionId"]?.let { sid ->
                            activeSessions.remove(sid)
                            decisionDeferreds.remove(sid)?.complete(false)
                            _pendingRequests.update { it.filterNot { req -> req.sessionId == sid } }
                        }
                        sendResponse(out, 200, "OK", "application/json", "{}".toByteArray())
                    }
                    method == "GET" && path == FluxProtocol.PATH_WEB_ROOT && currentSettings.webPortalEnabled -> {
                        val fpShort = selfFingerprint.take(12).ifBlank { "local" }
                        val html = WebDropHtml.build(currentSettings.deviceAlias, fpShort)
                        sendResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
                    }
                    method == "GET" && path == FluxProtocol.PATH_WEB_FILES && currentSettings.webPortalEnabled -> {
                        val arr = JSONArray()
                        sharedQueueProvider().forEach { item ->
                            arr.put(JSONObject().apply {
                                put("id", item.id)
                                put("name", item.name)
                                put("size", item.sizeBytes)
                                put("mimeType", item.mimeType)
                            })
                        }
                        sendResponse(out, 200, "OK", "application/json", arr.toString().toByteArray(Charsets.UTF_8))
                    }
                    method == "POST" && path == FluxProtocol.PATH_MESH_CHAT -> {
                        val body = readBytes(input, contentLength).toString(Charsets.UTF_8)
                        if (body.isNotBlank()) onMeshChatPacket(body, senderIp)
                        sendResponse(out, 200, "OK", "application/json", """{"ok":true}""".toByteArray())
                    }
                    method == "POST" && path == FluxProtocol.PATH_WEBRTC_SIGNAL -> {
                        handleSignalPost(input, contentLength, query, out)
                    }
                    method == "GET" && path == FluxProtocol.PATH_WEBRTC_SIGNAL -> {
                        handleSignalGet(query, out)
                    }
                    method == "GET" && path == FluxProtocol.PATH_SHARED_FOLDER_LIST && currentSettings.webPortalEnabled -> {
                        handleSharedFolderList(query, out)
                    }
                    method == "GET" && path == FluxProtocol.PATH_SHARED_FOLDER_DOWNLOAD && currentSettings.webPortalEnabled -> {
                        handleSharedFolderDownload(query, out)
                    }
                    method == "GET" && path == FluxProtocol.PATH_WEB_DOWNLOAD && currentSettings.webPortalEnabled -> {
                        val id = query["id"]
                        val item = sharedQueueProvider().firstOrNull { it.id == id }
                        if (item == null) {
                            sendResponse(out, 404, "Not Found", "text/plain", "File not found".toByteArray())
                        } else {
                            streamQueuedItem(out, item)
                        }
                    }
                    method == "GET" && path == FluxProtocol.PATH_WEB_DOWNLOAD_ALL && currentSettings.webPortalEnabled -> {
                        val items = sharedQueueProvider()
                        if (items.isEmpty()) {
                            sendResponse(out, 404, "Not Found", "text/plain", "No queued files".toByteArray())
                        } else {
                            streamQueuedItemsAsZip(out, items)
                        }
                    }
                    method == "GET" && path == "/api/kira/speedtest" -> {
                        val size = (query["bytes"]?.toIntOrNull() ?: (4 * 1024 * 1024)).coerceIn(1024, 16 * 1024 * 1024)
                        val headersOut = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/octet-stream\r\n")
                            append("Content-Length: $size\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headersOut.toByteArray(Charsets.UTF_8))
                        val zeroBuf = ByteArray(64 * 1024)
                        var remaining = size
                        while (remaining > 0) {
                            val n = minOf(zeroBuf.size, remaining)
                            out.write(zeroBuf, 0, n)
                            remaining -= n
                        }
                        out.flush()
                    }
                    method == "POST" && path == "/api/kira/speedtest" -> {
                        val buf = ByteArray(64 * 1024)
                        var drained = 0L
                        while (contentLength <= 0L || drained < contentLength) {
                            val toRead = if (contentLength > 0L) minOf(buf.size.toLong(), contentLength - drained).toInt() else buf.size
                            val r = input.read(buf, 0, toRead)
                            if (r == -1) break
                            drained += r
                        }
                        sendResponse(out, 200, "OK", "application/json", """{"receivedBytes":$drained}""".toByteArray(Charsets.UTF_8))
                    }
                    method == "GET" && path.startsWith("/s/") -> {
                        handleExpiringShareRequest(path, out)
                    }
                    else -> sendResponse(out, 404, "Not Found", "application/json", """{"error":"Not found"}""".toByteArray())
                }
            }.onFailure { e ->
                Log.w(TAG, "Client handling error: ${e.localizedMessage}")
            }
        }
    }

    private fun pruneSignalRooms() {
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        signalRooms.entries.removeIf { it.value.updatedAtMs < cutoff }
        while (signalRooms.size > 64) {
            val oldest = signalRooms.entries.minByOrNull { it.value.updatedAtMs } ?: break
            signalRooms.remove(oldest.key)
        }
    }

    private fun handleExpiringShareRequest(path: String, out: OutputStream) {
        pruneExpiredLinks()
        val segments = path.removePrefix("/s/").split("/").filter { it.isNotBlank() }
        val token = segments.getOrNull(0).orEmpty()
        val link = _expiringLinks.value.firstOrNull { it.token == token }
        if (link == null || link.isExpired()) {
            val goneHtml = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Link Expired</title><style>body{font-family:system-ui,sans-serif;background:#121316;color:#e5e7eb;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;text-align:center}.card{background:#1c1e24;border-radius:20px;padding:28px;max-width:420px;width:100%}h1{font-size:20px;margin:0 0 8px}p{color:#9ca3af;margin:0;font-size:14px}</style></head><body><div class="card"><h1>Link expired or revoked</h1><p>This one-time kiraDrop share link is no longer available.</p></div></body></html>"""
            sendResponse(out, 410, "Gone", "text/html; charset=utf-8", goneHtml.toByteArray(Charsets.UTF_8))
            return
        }
        val fileIndexStr = segments.getOrNull(1)
        if (fileIndexStr != null) {
            val idx = fileIndexStr.toIntOrNull()
            val item = if (idx != null) link.items.getOrNull(idx) else null
            if (item == null) {
                sendResponse(out, 404, "Not Found", "text/plain", "File not found".toByteArray())
                return
            }
            _expiringLinks.update { list ->
                list.map {
                    if (it.token == token) it.copy(downloadsUsed = it.downloadsUsed + 1) else it
                }
            }
            streamQueuedItem(out, item)
            return
        }
        // Single-file or multi-file landing page
        val remainingDownloads = if (link.maxDownloads <= 0) "Unlimited" else "${(link.maxDownloads - link.downloadsUsed).coerceAtLeast(0)} left"
        val minutesLeft = ((link.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(1L)
        val rows = link.items.mapIndexed { idx, item ->
            val safeName = item.name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            """<a class="file" href="/s/$token/$idx"><span>$safeName</span><span class="meta">${com.example.core.model.formatBytes(item.sizeBytes)}</span></a>"""
        }.joinToString("")
        val safeLabel = link.label.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>$safeLabel - kiraDrop</title><style>body{font-family:system-ui,sans-serif;background:#121316;color:#e5e7eb;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px}.card{background:#1c1e24;border-radius:20px;padding:24px;max-width:460px;width:100%;box-sizing:border-box}h1{font-size:20px;margin:0 0 6px}.sub{color:#9ca3af;font-size:13px;margin-bottom:18px}.file{display:flex;justify-content:space-between;align-items:center;gap:12px;background:#262932;color:#f3f4f6;text-decoration:none;padding:14px 16px;border-radius:14px;margin-bottom:10px;font-weight:500}.meta{color:#fbbf24;font-size:12px;white-space:nowrap}</style></head><body><div class="card"><h1>$safeLabel</h1><div class="sub">$remainingDownloads &middot; expires in ~${minutesLeft}m</div>$rows</div></body></html>"""
        sendResponse(out, 200, "OK", "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    private fun handleSignalPost(
        input: BufferedInputStream,
        contentLength: Long,
        query: Map<String, String>,
        out: OutputStream,
    ) {
        pruneSignalRooms()
        val room = query["room"].orEmpty().trim().uppercase().take(12)
        val kind = query["kind"].orEmpty().trim().lowercase()
        if (!room.matches(Regex("^[A-Z0-9]{3,12}$")) || (kind != "offer" && kind != "answer")) {
            sendResponse(out, 400, "Bad Request", "application/json", """{"error":"Invalid room or kind"}""".toByteArray())
            return
        }
        val payload = readBytes(input, contentLength.coerceAtMost(64 * 1024)).toString(Charsets.UTF_8).trim()
        if (payload.isEmpty()) {
            sendResponse(out, 400, "Bad Request", "application/json", """{"error":"Empty SDP"}""".toByteArray())
            return
        }
        val slot = signalRooms.computeIfAbsent(room) { SignalRoom() }
        if (kind == "offer") slot.offer = payload else slot.answer = payload
        slot.updatedAtMs = System.currentTimeMillis()
        sendResponse(out, 200, "OK", "application/json", """{"ok":true}""".toByteArray())
    }

    private fun handleSignalGet(query: Map<String, String>, out: OutputStream) {
        pruneSignalRooms()
        val room = query["room"].orEmpty().trim().uppercase().take(12)
        val slot = signalRooms[room]
        val json = JSONObject().apply {
            put("offer", slot?.offer.orEmpty())
            put("answer", slot?.answer.orEmpty())
        }.toString()
        sendResponse(out, 200, "OK", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private data class SharedFolderEntry(
        val uri: Uri,
        val name: String,
        val sizeBytes: Long,
        val mimeType: String,
    )

    private fun listSharedFolderEntries(treeUriStr: String): List<SharedFolderEntry> {
        val outList = mutableListOf<SharedFolderEntry>()
        runCatching {
            val treeUri = Uri.parse(treeUriStr)
            val docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                android.provider.DocumentsContract.Document.COLUMN_SIZE,
            )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(android.provider.DocumentsContract.Document.COLUMN_SIZE)
                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                    if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val childId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    if (name.isBlank() || childId.isBlank()) continue
                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L
                    val childUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                    outList.add(
                        SharedFolderEntry(
                            uri = childUri,
                            name = name,
                            sizeBytes = size,
                            mimeType = mime.ifBlank { "application/octet-stream" },
                        )
                    )
                }
            }
        }
        return outList
    }

    private fun handleSharedFolderList(query: Map<String, String>, out: OutputStream) {
        val s = currentSettings
        if (!s.sharedFolderEnabled || s.sharedFolderUri.isBlank()) {
            val payload = JSONObject().apply {
                put("enabled", false)
                put("label", "")
                put("files", JSONArray())
            }.toString()
            sendResponse(out, 200, "OK", "application/json", payload.toByteArray(Charsets.UTF_8))
            return
        }
        val needle = query["q"].orEmpty().trim().lowercase()
        val filesArr = JSONArray()
        listSharedFolderEntries(s.sharedFolderUri)
            .filter { needle.isEmpty() || it.name.lowercase().contains(needle) }
            .sortedBy { it.name.lowercase() }
            .take(200)
            .forEach { entry ->
                filesArr.put(
                    JSONObject().apply {
                        put("name", entry.name)
                        put("size", entry.sizeBytes)
                        put("mimeType", entry.mimeType)
                    }
                )
            }
        val payload = JSONObject().apply {
            put("enabled", true)
            put("label", s.sharedFolderLabel.ifBlank { "Shared Folder" })
            put("files", filesArr)
        }.toString()
        sendResponse(out, 200, "OK", "application/json", payload.toByteArray(Charsets.UTF_8))
    }

    private fun handleSharedFolderDownload(query: Map<String, String>, out: OutputStream) {
        val s = currentSettings
        if (!s.sharedFolderEnabled || s.sharedFolderUri.isBlank()) {
            sendResponse(out, 404, "Not Found", "text/plain", "Shared folder disabled".toByteArray())
            return
        }
        val requestedName = query["name"].orEmpty()
        if (requestedName.isBlank() ||
            requestedName.contains("/") ||
            requestedName.contains("\\") ||
            requestedName.contains("..") ||
            requestedName.contains('\u0000')
        ) {
            sendResponse(out, 400, "Bad Request", "text/plain", "Invalid file name".toByteArray())
            return
        }
        val entry = listSharedFolderEntries(s.sharedFolderUri).firstOrNull { it.name == requestedName }
        if (entry == null) {
            sendResponse(out, 404, "Not Found", "text/plain", "File not found".toByteArray())
            return
        }
        val stream = context.contentResolver.openInputStream(entry.uri) ?: run {
            sendResponse(out, 404, "Not Found", "text/plain", "Cannot open file".toByteArray())
            return
        }
        stream.use { input ->
            val safeName = requestedName.replace("\"", "_")
            val header = StringBuilder()
                .append("HTTP/1.1 200 OK\r\n")
                .append("Content-Type: ${entry.mimeType}\r\n")
                .append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
            if (entry.sizeBytes > 0) header.append("Content-Length: ${entry.sizeBytes}\r\n")
            header.append("Connection: close\r\n\r\n")
            out.write(header.toString().toByteArray(Charsets.UTF_8))
            input.copyTo(out, 64 * 1024)
            out.flush()
        }
    }

    private fun handleInfo(out: OutputStream) {
        val s = currentSettings
        val json = LocalSendJsonCodec.buildInfoJson(
            alias = s.deviceAlias,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            deviceType = s.deviceType,
            fingerprint = selfFingerprint,
            download = s.webPortalEnabled,
            meshPubKey = meshPublicKeyProvider(),
        )
        sendResponse(out, 200, "OK", "application/json", json.toByteArray(Charsets.UTF_8))
    }

    private fun handleRegister(input: BufferedInputStream, contentLength: Long, senderIp: String, out: OutputStream) {
        val body = readBytes(input, contentLength).toString(Charsets.UTF_8)
        LocalSendJsonCodec.parsePeerJson(body, senderIp, DiscoveryChannel.HTTP_REGISTER, selfFingerprint)
            ?.let(onPeerRegistered)
        handleInfo(out)
    }

    private suspend fun handlePrepareUpload(
        input: BufferedInputStream,
        contentLength: Long,
        senderIp: String,
        query: Map<String, String>,
        out: OutputStream,
    ) {
        val s = currentSettings
        val requiredPin = s.receivePin.trim()
        if (requiredPin.isNotEmpty() && query["pin"] != requiredPin) {
            sendResponse(out, 401, "Unauthorized", "application/json", """{"error":"PIN required"}""".toByteArray())
            return
        }
        val bodyStr = readBytes(input, contentLength).toString(Charsets.UTF_8)
        val root = runCatching { JSONObject(bodyStr) }.getOrNull()
        if (root == null) {
            sendResponse(out, 400, "Bad Request", "application/json", """{"error":"Invalid JSON"}""".toByteArray())
            return
        }
        val infoObj = root.optJSONObject("info") ?: JSONObject()
        val filesObj = root.optJSONObject("files") ?: JSONObject()
        val files = LocalSendJsonCodec.parseIncomingFiles(filesObj)
        if (files.isEmpty()) {
            sendResponse(out, 400, "Bad Request", "application/json", """{"error":"No files"}""".toByteArray())
            return
        }

        val sessionId = UUID.randomUUID().toString()
        val request = IncomingTransferRequest(
            sessionId = sessionId,
            senderAlias = infoObj.optString("alias", "Nearby Device"),
            senderIp = senderIp,
            senderModel = infoObj.optString("deviceModel", "Network Device"),
            senderPlatform = DevicePlatform.fromProtocol(infoObj.optString("deviceType"), infoObj.optString("deviceModel")),
            senderFingerprint = infoObj.optString("fingerprint", ""),
            files = files,
            totalBytes = files.sumOf { it.size },
        )

        // Register sender on discovery radar automatically if auto-capture enabled
        if (s.autoCaptureSignals && request.senderFingerprint.isNotBlank()) {
            onPeerRegistered(
                PeerDevice(
                    id = request.senderFingerprint,
                    alias = request.senderAlias,
                    ip = senderIp,
                    port = infoObj.optInt("port", FluxProtocol.DEFAULT_PORT),
                    protocol = infoObj.optString("protocol", "http"),
                    deviceModel = request.senderModel,
                    deviceType = request.senderPlatform,
                    fingerprint = request.senderFingerprint,
                    channel = if (request.senderPlatform == DevicePlatform.WEB) DiscoveryChannel.WEB_PORTAL else DiscoveryChannel.HTTP_REGISTER,
                )
            )
        }

        val trustedFp = request.senderFingerprint
        val perDeviceOverride = autoAcceptOverrideForPeer(trustedFp, senderIp)
        val autoAcceptByPeer = trustedFp.isNotBlank() && (
            isTrustedAutoAccept(trustedFp) ||
                (s.quickSaveFavourites && isTrustedPeer(trustedFp))
            )
        val isWebSender = request.senderPlatform == DevicePlatform.WEB
        val autoAcceptByWeb = isWebSender && s.shareViaLinkAutoAccept
        val accepted: Boolean = if (perDeviceOverride ?: (s.quickSave || autoAcceptByPeer || autoAcceptByWeb)) {
            true
        } else {
            val deferred = CompletableDeferred<Boolean>()
            decisionDeferreds[sessionId] = deferred
            _pendingRequests.update { it + request }
            onIncomingPrompt()
            val decision = withTimeoutOrNull(90_000L) { deferred.await() } ?: false
            decisionDeferreds.remove(sessionId)
            _pendingRequests.update { list -> list.filterNot { it.sessionId == sessionId } }
            decision
        }

        if (!accepted) {
            sendResponse(out, 403, "Forbidden", "application/json", """{"error":"Declined by user"}""".toByteArray())
            return
        }

        val tokens = files.associate { it.id to UUID.randomUUID().toString() }
        activeSessions[sessionId] = ReceiveSession(sessionId, request, tokens)
        val responseJson = JSONObject().apply {
            put("sessionId", sessionId)
            put("files", JSONObject(tokens))
        }.toString()
        sendResponse(out, 200, "OK", "application/json", responseJson.toByteArray(Charsets.UTF_8))
    }

    private suspend fun handleUpload(
        input: BufferedInputStream,
        contentLength: Long,
        senderIp: String,
        query: Map<String, String>,
        out: OutputStream,
    ) {
        val sessionId = query["sessionId"].orEmpty()
        val fileId = query["fileId"].orEmpty()
        val token = query["token"].orEmpty()
        val session = activeSessions[sessionId]
        val expectedToken = session?.fileTokens?.get(fileId)
        val meta = session?.request?.files?.firstOrNull { it.id == fileId }
        if (session == null || expectedToken == null || expectedToken != token || meta == null) {
            sendResponse(out, 403, "Forbidden", "application/json", """{"error":"Invalid session token"}""".toByteArray())
            return
        }

        val transferId = "$sessionId:$fileId"
        val offset = query["offset"]?.toLongOrNull() ?: -1L
        val totalSize = query["totalSize"]?.toLongOrNull() ?: meta.size
        val isChunked = offset >= 0L && totalSize > 0L
        val startMs = System.currentTimeMillis()
        if (offset <= 0L) TransferController.resetForNewTransfer(transferId)

        if (TransferController.isCancelled(transferId)) {
            val cancelled = ActiveTransfer(
                id = transferId,
                sessionId = sessionId,
                fileId = fileId,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                peerAlias = session.request.senderAlias,
                peerIp = senderIp,
                direction = TransferDirection.RECEIVE,
                totalBytes = maxOf(totalSize, contentLength),
                status = TransferStatus.CANCELLED,
                isEncrypted = currentSettings.useHttps,
                startedAtMs = startMs,
            )
            onTransferCompleted(cancelled, null)
            sendResponse(out, 499, "Client Closed Request", "application/json", """{"error":"Cancelled"}""".toByteArray())
            return
        }

        var current = ActiveTransfer(
            id = transferId,
            sessionId = sessionId,
            fileId = fileId,
            fileName = meta.fileName,
            mimeType = meta.mimeType,
            peerAlias = session.request.senderAlias,
            peerIp = senderIp,
            direction = TransferDirection.RECEIVE,
            totalBytes = maxOf(totalSize, contentLength),
            transferredBytes = offset.coerceAtLeast(0L),
            status = TransferStatus.IN_PROGRESS,
            isEncrypted = currentSettings.useHttps,
            startedAtMs = startMs,
        )
        onTransferUpdate(current)

        val duplicateAction = currentSettings.duplicateGuardAction
        if (!isChunked && duplicateAction == DuplicateFileAction.SKIP && !meta.sha256.isNullOrBlank()) {
            val existingUri = onFindDuplicateUri(meta.sha256)
            if (!existingUri.isNullOrBlank()) {
                drainStream(input, contentLength)
                current = current.copy(
                    transferredBytes = maxOf(totalSize, contentLength),
                    status = TransferStatus.COMPLETED,
                    localUri = existingUri,
                    sha256 = meta.sha256,
                    errorMessage = "Skipped (duplicate already received)",
                )
                onTransferCompleted(current, meta.preview)
                sendResponse(out, 200, "OK", "application/json", """{"skipped":true}""".toByteArray())
                return
            }
        }

        val autoSubfolder = when (currentSettings.autoSortMode) {
            com.example.core.model.AutoSortMode.OFF -> ""
            com.example.core.model.AutoSortMode.BY_SENDER -> {
                session.request.senderAlias.replace(Regex("[^A-Za-z0-9._-]"), "_").take(24).ifBlank { "Peer" }
            }
            com.example.core.model.AutoSortMode.BY_TYPE -> {
                val mime = meta.mimeType.lowercase()
                val ext = meta.fileName.substringAfterLast('.', "").lowercase()
                when {
                    mime.startsWith("image/") -> "Photos"
                    mime.startsWith("video/") -> "Videos"
                    mime.startsWith("audio/") -> "Audio"
                    ext == "apk" -> "Apps"
                    ext in setOf("zip", "rar", "7z", "tar", "gz") -> "Archives"
                    mime.contains("pdf") || mime.startsWith("text/") || ext in setOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "md") -> "Documents"
                    else -> "Other"
                }
            }
        }

        if (isChunked) {
            runCatching {
                val res = FileUtils.saveResumableChunk(
                    context = context,
                    chunkKey = "${sessionId}_$fileId",
                    fileName = meta.fileName,
                    mimeType = meta.mimeType,
                    inputStream = input,
                    offset = offset,
                    chunkLength = contentLength,
                    totalSize = totalSize,
                    customTreeUri = currentSettings.customDestinationUri,
                    subfolder = autoSubfolder,
                    saveMediaToGallery = currentSettings.saveMediaToGallery,
                ) { totalWritten ->
                    val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(100L)) / 1000.0
                    current = current.copy(
                        transferredBytes = totalWritten,
                        speedBytesPerSec = ((totalWritten - offset).coerceAtLeast(0L) / elapsedSec).toLong(),
                        status = if (TransferController.isPaused(transferId)) TransferStatus.PAUSED else TransferStatus.IN_PROGRESS,
                    )
                    onTransferUpdate(current)
                }
                val saved = res.finalized
                if (saved != null) {
                    val checksumMatch = !currentSettings.verifyChecksums ||
                        meta.sha256.isNullOrBlank() ||
                        meta.sha256.equals(saved.sha256, ignoreCase = true)
                    val existingUri = if (checksumMatch && duplicateAction != DuplicateFileAction.KEEP_BOTH) {
                        onFindDuplicateUri(saved.sha256)
                    } else null
                    val finalNote = handlePostSaveDuplicate(
                        duplicateAction = duplicateAction,
                        existingUri = existingUri,
                        savedUri = saved.uriString,
                        checksumMatch = checksumMatch,
                    )
                    current = current.copy(
                        transferredBytes = saved.bytesWritten,
                        totalBytes = maxOf(current.totalBytes, saved.bytesWritten),
                        status = if (checksumMatch) TransferStatus.COMPLETED else TransferStatus.FAILED,
                        localUri = if (duplicateAction == DuplicateFileAction.SKIP && !existingUri.isNullOrBlank()) existingUri else saved.uriString,
                        sha256 = saved.sha256,
                        errorMessage = finalNote,
                    )
                    onTransferCompleted(current, meta.preview)
                    val ack = """{"received":${res.totalReceived},"complete":true}"""
                    sendResponse(out, 200, "OK", "application/json", ack.toByteArray())
                } else {
                    val ack = """{"received":${res.totalReceived},"complete":false}"""
                    sendResponse(out, 200, "OK", "application/json", ack.toByteArray())
                }
            }.onFailure { e ->
                current = current.copy(status = TransferStatus.FAILED, errorMessage = e.localizedMessage)
                onTransferUpdate(current)
                sendResponse(out, 500, "Internal Server Error", "application/json", """{"error":"Chunk save failed"}""".toByteArray())
            }
            return
        }

        runCatching {
            val saved = FileUtils.saveIncomingStream(
                context = context,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                inputStream = input,
                expectedBytes = if (contentLength > 0) contentLength else meta.size,
                customTreeUri = currentSettings.customDestinationUri,
                subfolder = autoSubfolder,
                saveMediaToGallery = currentSettings.saveMediaToGallery,
            ) { written ->
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(100L)) / 1000.0
                current = current.copy(
                    transferredBytes = written,
                    speedBytesPerSec = (written / elapsedSec).toLong(),
                )
                onTransferUpdate(current)
            }
            val checksumMatch = !currentSettings.verifyChecksums ||
                meta.sha256.isNullOrBlank() ||
                meta.sha256.equals(saved.sha256, ignoreCase = true)
            val existingUri = if (checksumMatch && duplicateAction != DuplicateFileAction.KEEP_BOTH) {
                onFindDuplicateUri(saved.sha256)
            } else null
            val finalNote = handlePostSaveDuplicate(
                duplicateAction = duplicateAction,
                existingUri = existingUri,
                savedUri = saved.uriString,
                checksumMatch = checksumMatch,
            )
            current = current.copy(
                transferredBytes = saved.bytesWritten,
                totalBytes = maxOf(current.totalBytes, saved.bytesWritten),
                status = if (checksumMatch) TransferStatus.COMPLETED else TransferStatus.FAILED,
                localUri = if (duplicateAction == DuplicateFileAction.SKIP && !existingUri.isNullOrBlank()) existingUri else saved.uriString,
                sha256 = saved.sha256,
                errorMessage = finalNote,
            )
            onTransferCompleted(current, meta.preview)
            sendResponse(out, 200, "OK", "application/json", "{}".toByteArray())
        }.onFailure { e ->
            current = current.copy(status = TransferStatus.FAILED, errorMessage = e.localizedMessage)
            onTransferCompleted(current, null)
            sendResponse(out, 500, "Internal Server Error", "application/json", """{"error":"Save failed"}""".toByteArray())
        }
    }

    private fun handlePostSaveDuplicate(
        duplicateAction: DuplicateFileAction,
        existingUri: String?,
        savedUri: String,
        checksumMatch: Boolean,
    ): String? {
        if (!checksumMatch) return "SHA-256 checksum mismatch"
        if (existingUri.isNullOrBlank() || existingUri == savedUri) return null
        return when (duplicateAction) {
            DuplicateFileAction.KEEP_BOTH -> null
            DuplicateFileAction.SKIP -> {
                runCatching { context.contentResolver.delete(Uri.parse(savedUri), null, null) }
                "Skipped (duplicate already received)"
            }
            DuplicateFileAction.REPLACE -> {
                runCatching { context.contentResolver.delete(Uri.parse(existingUri), null, null) }
                "Replaced older duplicate"
            }
        }
    }

    private fun drainStream(input: BufferedInputStream, contentLength: Long) {
        if (contentLength <= 0L) return
        val buf = ByteArray(16 * 1024)
        var remaining = contentLength
        while (remaining > 0L) {
            val read = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
            if (read == -1) break
            remaining -= read
        }
    }

    private fun streamQueuedItem(out: OutputStream, item: QueuedItem) {
        val header = StringBuilder()
        val safeName = item.name.replace("\"", "_")
        if (item.kind == QueuedItemKind.TEXT) {
            val bytes = item.textPayload.orEmpty().toByteArray(Charsets.UTF_8)
            header.append("HTTP/1.1 200 OK\r\n")
                .append("Content-Type: text/plain; charset=utf-8\r\n")
                .append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
                .append("Content-Length: ${bytes.size}\r\n")
                .append("Connection: close\r\n\r\n")
            out.write(header.toString().toByteArray(Charsets.UTF_8))
            out.write(bytes)
            out.flush()
            return
        }
        val uri = item.uriString?.let(Uri::parse) ?: run {
            sendResponse(out, 404, "Not Found", "text/plain", "Missing URI".toByteArray())
            return
        }
        val inputStream = context.contentResolver.openInputStream(uri) ?: run {
            sendResponse(out, 404, "Not Found", "text/plain", "Cannot open file".toByteArray())
            return
        }
        inputStream.use { stream ->
            header.append("HTTP/1.1 200 OK\r\n")
                .append("Content-Type: ${item.mimeType}\r\n")
                .append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
            if (item.sizeBytes > 0) header.append("Content-Length: ${item.sizeBytes}\r\n")
            header.append("Connection: close\r\n\r\n")
            out.write(header.toString().toByteArray(Charsets.UTF_8))
            stream.copyTo(out, 64 * 1024)
            out.flush()
        }
    }

    private fun streamQueuedItemsAsZip(out: OutputStream, items: List<QueuedItem>) {
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: application/zip\r\n")
            append("Content-Disposition: attachment; filename=\"kiraDrop_bundle.zip\"\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        val usedNames = mutableSetOf<String>()
        java.util.zip.ZipOutputStream(out).use { zos ->
            items.forEach { item ->
                runCatching {
                    val baseName = item.name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
                    var entryName = baseName
                    var suffix = 1
                    while (!usedNames.add(entryName)) {
                        val stem = baseName.substringBeforeLast('.')
                        val ext = baseName.substringAfterLast('.', "")
                        entryName = if (ext.isNotEmpty()) "${stem}_$suffix.$ext" else "${baseName}_$suffix"
                        suffix++
                    }
                    zos.putNextEntry(java.util.zip.ZipEntry(entryName))
                    if (item.kind == QueuedItemKind.TEXT) {
                        zos.write(item.textPayload.orEmpty().toByteArray(Charsets.UTF_8))
                    } else {
                        val uri = item.uriString?.let(Uri::parse)
                        if (uri != null) {
                            context.contentResolver.openInputStream(uri)?.use { stream ->
                                stream.copyTo(zos, 32 * 1024)
                            }
                        }
                    }
                    zos.closeEntry()
                }
            }
            zos.finish()
        }
        out.flush()
    }

    private fun sendResponse(
        out: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
    ) {
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Access-Control-Allow-Private-Network: true\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) break
        }
        return sb.toString()
    }

    private fun readBytes(input: BufferedInputStream, length: Long): ByteArray {
        if (length <= 0) return ByteArray(0)
        val cap = length.coerceAtMost(2L * 1024 * 1024).toInt()
        val out = ByteArrayOutputStream(cap)
        val buf = ByteArray(8192)
        var remaining = cap
        while (remaining > 0) {
            val read = input.read(buf, 0, minOf(buf.size, remaining))
            if (read == -1) break
            out.write(buf, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            k to v
        }.toMap()
    }
}
