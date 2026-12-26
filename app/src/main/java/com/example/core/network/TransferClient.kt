package com.example.core.network

import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.core.model.ActiveTransfer
import com.example.core.model.FluxSettings
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.protocol.FluxProtocol
import com.example.core.protocol.LocalSendJsonCodec
import com.example.core.security.TlsCertificateFactory
import com.example.core.service.TransferController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

sealed interface SendOutcome {
    data class Success(val count: Int) : SendOutcome
    data class PinRequired(val peer: PeerDevice) : SendOutcome
    data class Failed(val message: String) : SendOutcome
}

/**
 * High-throughput LocalSend v2 parallel multi-file sender using OkHttp streaming.
 */
class TransferClient(private val context: Context) {

    private val client: OkHttpClient by lazy {
        val (sslFactory, trustManager) = TlsCertificateFactory.createLanClientTls()
        OkHttpClient.Builder()
            .sslSocketFactory(sslFactory, trustManager)
            .hostnameVerifier(TlsCertificateFactory.lanHostnameVerifier)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    private fun clientForPeer(peer: PeerDevice): OkHttpClient {
        if (peer.protocol != "https" || peer.fingerprint.isBlank()) return client
        val (sslFactory, trustManager) = TlsCertificateFactory.createLanClientTls(peer.fingerprint)
        return client.newBuilder()
            .sslSocketFactory(sslFactory, trustManager)
            .hostnameVerifier(TlsCertificateFactory.lanHostnameVerifier)
            .build()
    }

    suspend fun sendItems(
        peer: PeerDevice,
        items: List<QueuedItem>,
        settings: FluxSettings,
        selfFingerprint: String,
        pin: String? = null,
        onTransferUpdate: (ActiveTransfer) -> Unit,
        onTransferFinished: (ActiveTransfer) -> Unit,
    ): SendOutcome = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext SendOutcome.Failed("No files selected.")

        val preparedItems = if (settings.createChecksums) {
            items.map { item ->
                if (!item.sha256.isNullOrBlank()) item
                else {
                    val computed = computeItemSha256(item)
                    if (computed != null) item.copy(sha256 = computed) else item
                }
            }
        } else items

        val prepareJson = LocalSendJsonCodec.buildPrepareUploadJson(
            infoAlias = settings.deviceAlias,
            infoModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            infoType = settings.deviceType,
            infoFingerprint = selfFingerprint,
            infoPort = settings.port,
            infoProtocol = if (settings.useHttps) "https" else "http",
            items = preparedItems,
        )
        val pinParam = if (!pin.isNullOrBlank()) "?pin=${URLEncoder.encode(pin.trim(), "UTF-8")}" else ""
        val prepareUrl = "${peer.baseUrl}${FluxProtocol.PATH_PREPARE_UPLOAD}$pinParam"
        val peerClient = clientForPeer(peer)

        val prepareResponse = runCatching {
            val req = Request.Builder()
                .url(prepareUrl)
                .post(prepareJson.toRequestBody("application/json".toMediaType()))
                .build()
            peerClient.newCall(req).execute().use { resp ->
                Triple(resp.code, resp.body?.string().orEmpty(), resp.message)
            }
        }.getOrElse { e ->
            return@withContext SendOutcome.Failed("Cannot reach ${peer.alias}: ${e.localizedMessage ?: "Network error"}")
        }

        val (code, bodyStr, msg) = prepareResponse
        if (code == 401) return@withContext SendOutcome.PinRequired(peer)
        if (code == 403) return@withContext SendOutcome.Failed("${peer.alias} declined the transfer.")
        if (code !in 200..299) return@withContext SendOutcome.Failed("Rejected ($code $msg).")

        val root = runCatching { JSONObject(bodyStr) }.getOrNull()
            ?: return@withContext SendOutcome.Failed("Invalid handshake response from ${peer.alias}.")
        val sessionId = root.optString("sessionId", "")
        val tokensObj = root.optJSONObject("files") ?: JSONObject()
        if (sessionId.isBlank()) {
            return@withContext SendOutcome.Failed("Peer did not return a session ID.")
        }

        val semaphore = Semaphore(settings.parallelStreams.coerceIn(1, 4))
        var successCount = 0

        coroutineScope {
            val jobs = items.map { item ->
                async {
                    val token = tokensObj.optString(item.id, "")
                    if (token.isBlank()) return@async false
                    semaphore.withPermit {
                        uploadSingleFile(
                            peerClient = peerClient,
                            peer = peer,
                            item = item,
                            sessionId = sessionId,
                            token = token,
                            bandwidthCapMbps = settings.bandwidthCapMbps,
                            onTransferUpdate = onTransferUpdate,
                            onTransferFinished = onTransferFinished,
                        )
                    }
                }
            }
            successCount = jobs.awaitAll().count { it }
        }

        if (successCount > 0) SendOutcome.Success(successCount)
        else SendOutcome.Failed("All file uploads failed.")
    }

    private fun uploadSingleFile(
        peerClient: OkHttpClient,
        peer: PeerDevice,
        item: QueuedItem,
        sessionId: String,
        token: String,
        bandwidthCapMbps: Int,
        onTransferUpdate: (ActiveTransfer) -> Unit,
        onTransferFinished: (ActiveTransfer) -> Unit,
    ): Boolean {
        val transferId = "$sessionId:${item.id}"
        TransferController.resetForNewTransfer(transferId)
        val startMs = System.currentTimeMillis()
        val encrypted = peer.protocol == "https"
        var active = ActiveTransfer(
            id = transferId,
            sessionId = sessionId,
            fileId = item.id,
            fileName = item.name,
            mimeType = item.mimeType,
            peerAlias = peer.alias,
            peerIp = peer.ip,
            direction = TransferDirection.SEND,
            totalBytes = item.sizeBytes,
            status = TransferStatus.IN_PROGRESS,
            localUri = item.uriString,
            isEncrypted = encrypted,
            startedAtMs = startMs,
        )
        onTransferUpdate(active)

        val baseUploadUrl = "${peer.baseUrl}${FluxProtocol.PATH_UPLOAD}" +
            "?sessionId=${URLEncoder.encode(sessionId, "UTF-8")}" +
            "&fileId=${URLEncoder.encode(item.id, "UTF-8")}" +
            "&token=${URLEncoder.encode(token, "UTF-8")}"

        // Resumable 2 MB chunked upload for large files (> 4 MB) so brief Wi-Fi drops recover smoothly
        val chunkThreshold = 4L * 1024L * 1024L
        val chunkSize = 2L * 1024L * 1024L
        if (item.kind == QueuedItemKind.FILE && item.sizeBytes > chunkThreshold && item.uriString != null) {
            val chunkOutcome = uploadChunkedWithResume(
                peerClient = peerClient,
                baseUploadUrl = baseUploadUrl,
                item = item,
                chunkSize = chunkSize,
                transferId = transferId,
                startMs = startMs,
                bandwidthCapMbps = bandwidthCapMbps,
                initialActive = active,
                onTransferUpdate = onTransferUpdate,
                onTransferFinished = onTransferFinished,
            )
            if (chunkOutcome != null) return chunkOutcome
        }

        val uploadUrl = baseUploadUrl

        val body: RequestBody = if (item.kind == QueuedItemKind.TEXT) {
            val bytes = item.textPayload.orEmpty().toByteArray(Charsets.UTF_8)
            active = active.copy(totalBytes = bytes.size.toLong())
            bytes.toRequestBody("text/plain; charset=utf-8".toMediaType())
        } else {
            val uri = item.uriString?.let(Uri::parse) ?: run {
                onTransferFinished(active.copy(status = TransferStatus.FAILED, errorMessage = "Missing file URI"))
                return false
            }
            object : RequestBody() {
                override fun contentType() = item.mimeType.toMediaType()
                override fun contentLength(): Long = if (item.sizeBytes > 0L) item.sizeBytes else -1L
                override fun writeTo(sink: BufferedSink) {
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Cannot open file stream")
                    stream.use { input ->
                        val buffer = ByteArray(FluxProtocol.TRANSFER_BUFFER_SIZE)
                        var sent = 0L
                        var lastEmit = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            sink.write(buffer, 0, read)
                            sent += read
                            throttleForBandwidthCap(sent, startMs, bandwidthCapMbps)
                            val now = System.currentTimeMillis()
                            if (now - lastEmit > 120L) {
                                val elapsed = ((now - startMs).coerceAtLeast(100L)) / 1000.0
                                active = active.copy(
                                    transferredBytes = sent,
                                    speedBytesPerSec = (sent / elapsed).toLong(),
                                )
                                onTransferUpdate(active)
                                lastEmit = now
                            }
                        }
                        active = active.copy(transferredBytes = sent)
                        onTransferUpdate(active)
                    }
                }
            }
        }

        return runCatching {
            val req = Request.Builder().url(uploadUrl).post(body).build()
            peerClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    onTransferFinished(
                        active.copy(
                            transferredBytes = maxOf(active.totalBytes, active.transferredBytes),
                            status = TransferStatus.COMPLETED,
                        )
                    )
                    true
                } else {
                    onTransferFinished(
                        active.copy(
                            status = TransferStatus.FAILED,
                            errorMessage = "HTTP ${resp.code} ${resp.message}",
                        )
                    )
                    false
                }
            }
        }.getOrElse { e ->
            onTransferFinished(
                active.copy(
                    status = TransferStatus.FAILED,
                    errorMessage = e.localizedMessage ?: "Upload failed",
                )
            )
            false
        }
    }

    /**
     * Uploads large files in resumable chunks with 3x retry per chunk and cooperative Pause/Cancel.
     * Returns null only if the remote peer is a legacy LocalSend client that doesn't acknowledge chunk JSON.
     */
    private fun uploadChunkedWithResume(
        peerClient: OkHttpClient,
        baseUploadUrl: String,
        item: QueuedItem,
        chunkSize: Long,
        transferId: String,
        startMs: Long,
        bandwidthCapMbps: Int,
        initialActive: ActiveTransfer,
        onTransferUpdate: (ActiveTransfer) -> Unit,
        onTransferFinished: (ActiveTransfer) -> Unit,
    ): Boolean? {
        val uri = Uri.parse(item.uriString)
        val totalSize = item.sizeBytes
        var active = initialActive
        var offset = 0L
        val chunkBuf = ByteArray(chunkSize.toInt())

        val input = context.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            while (offset < totalSize) {
                if (TransferController.isPaused(transferId)) {
                    active = active.copy(status = TransferStatus.PAUSED, speedBytesPerSec = 0L)
                    onTransferUpdate(active)
                    TransferController.awaitIfPausedBlocking(transferId)
                }
                if (TransferController.isCancelled(transferId)) {
                    onTransferFinished(active.copy(status = TransferStatus.CANCELLED, errorMessage = "Cancelled"))
                    return false
                }
                val wanted = minOf(chunkSize, totalSize - offset).toInt()
                var filled = 0
                while (filled < wanted) {
                    val r = stream.read(chunkBuf, filled, wanted - filled)
                    if (r == -1) break
                    filled += r
                }
                if (filled <= 0) break
                throttleForBandwidthCap(offset + filled, startMs, bandwidthCapMbps)

                val chunkUrl = "$baseUploadUrl&offset=$offset&totalSize=$totalSize&chunked=1"
                val chunkBody = chunkBuf.toRequestBody(item.mimeType.toMediaType(), 0, filled)
                var succeeded = false
                var lastErr: String? = null

                for (attempt in 1..3) {
                    if (TransferController.isCancelled(transferId)) {
                        onTransferFinished(active.copy(status = TransferStatus.CANCELLED, errorMessage = "Cancelled"))
                        return false
                    }
                    val respPair = runCatching {
                        val req = Request.Builder().url(chunkUrl).post(chunkBody).build()
                        peerClient.newCall(req).execute().use { resp ->
                            resp.code to resp.body?.string().orEmpty()
                        }
                    }.getOrNull()

                    if (respPair != null && respPair.first in 200..299) {
                        val bodyText = respPair.second
                        if (offset == 0L && !bodyText.contains("received")) {
                            // Peer does not speak chunked protocol — fall back to standard single-POST
                            return null
                        }
                        succeeded = true
                        break
                    }
                    lastErr = respPair?.let { "HTTP ${it.first}" } ?: "Network drop"
                    if (attempt < 3) Thread.sleep(350L * attempt)
                }

                if (!succeeded) {
                    onTransferFinished(active.copy(status = TransferStatus.FAILED, errorMessage = "Chunk retry failed: $lastErr"))
                    return false
                }

                offset += filled
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(100L)) / 1000.0
                active = active.copy(
                    transferredBytes = offset,
                    speedBytesPerSec = (offset / elapsedSec).toLong(),
                    status = TransferStatus.IN_PROGRESS,
                )
                onTransferUpdate(active)
            }
        }

        onTransferFinished(
            active.copy(
                transferredBytes = maxOf(totalSize, offset),
                status = TransferStatus.COMPLETED,
            ),
        )
        return true
    }

    private fun computeItemSha256(item: QueuedItem): String? = runCatching {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        if (item.kind == QueuedItemKind.TEXT) {
            val bytes = (item.textPayload ?: "").toByteArray(Charsets.UTF_8)
            md.update(bytes)
        } else {
            val uri = item.uriString?.let(Uri::parse) ?: return@runCatching null
            val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            stream.use { ins ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = ins.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun throttleForBandwidthCap(bytesSent: Long, startMs: Long, capMbps: Int) {
        if (capMbps <= 0 || bytesSent <= 0L) return
        val bytesPerSec = capMbps.toLong() * 1024L * 1024L
        val expectedElapsedMs = (bytesSent * 1000L) / bytesPerSec
        val actualElapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        val sleepMs = (expectedElapsedMs - actualElapsedMs).coerceAtMost(500L)
        if (sleepMs > 8L) {
            runCatching { Thread.sleep(sleepMs) }
        }
    }
}
