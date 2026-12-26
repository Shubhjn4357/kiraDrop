package com.example.core.network

import android.util.Log
import com.example.core.model.FluxSettings
import com.example.core.model.MeshChatMessage
import com.example.core.model.PeerDevice
import com.example.core.protocol.FluxProtocol
import com.example.core.security.MeshCrypto
import com.example.core.security.TlsCertificateFactory
import com.example.core.security.TlsIdentityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.util.Collections
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "MeshChatEngine"

/**
 * 100% offline LAN mesh chat engine combining UDP multicast broadcast,
 * HTTP/TLS multi-hop gossip relay, ECDH P-256 + AES-256-GCM E2E encryption,
 * store-and-forward offline queueing, and shared LAN clipboard sync.
 */
class MeshChatEngine(
    private val meshCrypto: MeshCrypto,
    private val peersProvider: () -> List<PeerDevice>,
    private val onMessageReceived: (MeshChatMessage) -> Unit,
    private val onClipboardReceived: (senderAlias: String, text: String) -> Unit = { _, _ -> },
    private val onEnqueueOffline: (msgId: String, targetFp: String, rawJson: String) -> Unit = { _, _, _ -> },
    private val onSaveIncomingAttachment: (type: String, base64Data: String) -> String? = { _, _ -> null },
    private val onMessageDeleted: (targetMsgId: String, senderFingerprint: String) -> Unit = { _, _ -> },
    private val onMessageEdited: (targetMsgId: String, senderFingerprint: String, newText: String) -> Unit = { _, _, _ -> },
    private val onMessageReacted: (targetMsgId: String, emoji: String) -> Unit = { _, _ -> },
    private val onTypingReceived: (senderFingerprint: String, senderAlias: String, isTyping: Boolean) -> Unit = { _, _, _ -> },
    private val onReadAckReceived: (targetMsgId: String) -> Unit = {},
    private val onCallSignalReceived: (senderIp: String, signalJson: String) -> Unit = { _, _ -> },
    private val onChannelCreated: (channelName: String, creatorFingerprint: String) -> Unit = { _, _ -> },
    private val onChannelDeleted: (channelName: String, senderFingerprint: String) -> Unit = { _, _ -> },
    private val onChannelTransferred: (channelName: String, senderFingerprint: String, newOwnerFingerprint: String) -> Unit = { _, _, _ -> },
    private val onChannelModsUpdated: (channelName: String, senderFingerprint: String, modsCsv: String) -> Unit = { _, _, _ -> },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var multicastSocket: MulticastSocket? = null
    private var listenJob: Job? = null

    private val seenIds = Collections.synchronizedSet(LinkedHashSet<String>(256))

    private val httpClient: OkHttpClient by lazy {
        val (sslFactory, trustManager) = TlsCertificateFactory.createLanClientTls()
        OkHttpClient.Builder()
            .sslSocketFactory(sslFactory, trustManager)
            .hostnameVerifier(TlsCertificateFactory.lanHostnameVerifier)
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2200, TimeUnit.MILLISECONDS)
            .build()
    }

    @Volatile
    private var selfFingerprint: String = ""

    @Volatile
    private var currentSettings: FluxSettings = FluxSettings()

    fun start(settings: FluxSettings, fingerprint: String) {
        currentSettings = settings
        selfFingerprint = fingerprint
        if (listenJob?.isActive == true) return
        listenJob = scope.launch {
            runCatching {
                val socket = MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(FluxProtocol.MESH_CHAT_PORT))
                    joinGroup(InetAddress.getByName(settings.multicastAddress.ifBlank { FluxProtocol.MULTICAST_GROUP }))
                }
                multicastSocket = socket
                val buf = ByteArray(16 * 1024)
                while (isActive) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    val senderIp = packet.address.hostAddress ?: continue
                    if (senderIp in TlsIdentityManager.getLocalIpv4Addresses()) continue
                    val raw = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    handleIncomingPacket(raw, senderIp)
                }
            }.onFailure { e ->
                if (isActive) Log.w(TAG, "Mesh multicast stopped: ${e.localizedMessage}")
            }
        }
    }

    fun updateSettings(settings: FluxSettings, fingerprint: String) {
        currentSettings = settings
        selfFingerprint = fingerprint
    }

    fun stop() {
        listenJob?.cancel()
        listenJob = null
        runCatching { multicastSocket?.close() }
        multicastSocket = null
    }

    fun sendMessage(
        text: String,
        targetFingerprint: String = "",
        attachmentType: String = "",
        attachmentBase64: String = "",
        attachmentLocalPath: String = "",
        attachmentDurationSec: Int = 0,
        expiresInSec: Long = 0L,
        burnAfterRead: Boolean = false,
        channelName: String = "",
    ): MeshChatMessage {
        val cleanText = text.trim().take(1500)
        val cleanChannel = channelName.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(24)
        val peers = peersProvider()
        val targetPeer = if (targetFingerprint.isNotBlank()) {
            peers.firstOrNull { it.fingerprint == targetFingerprint }
        } else null
        val isPendingOffline = targetFingerprint.isNotBlank() && targetPeer == null

        val plainEnvelope = if (attachmentType.isNotBlank() && attachmentBase64.isNotBlank()) {
            JSONObject().apply {
                put("text", cleanText)
                put("attType", attachmentType)
                put("attData", attachmentBase64)
                put("attDur", attachmentDurationSec)
            }.toString()
        } else {
            cleanText
        }

        val encrypted = if (targetPeer != null && targetPeer.meshPublicKey.isNotBlank()) {
            meshCrypto.encryptForPeer(plainEnvelope, targetPeer.meshPublicKey)
        } else null

        val nowMs = System.currentTimeMillis()
        val expiresAtMs = if (expiresInSec > 0L) nowMs + expiresInSec * 1000L else 0L

        val msg = MeshChatMessage(
            msgId = UUID.randomUUID().toString(),
            senderAlias = currentSettings.deviceAlias,
            senderFingerprint = selfFingerprint,
            senderIp = TlsIdentityManager.primaryLocalIp(),
            text = cleanText,
            timestampMs = nowMs,
            hopCount = 0,
            isOutgoing = true,
            targetFingerprint = targetFingerprint,
            isEncrypted = encrypted != null,
            isPending = isPendingOffline,
            attachmentType = attachmentType,
            attachmentPath = attachmentLocalPath,
            attachmentDurationSec = attachmentDurationSec,
            expiresAtMs = expiresAtMs,
            burnAfterRead = burnAfterRead,
            channelName = cleanChannel,
        )
        markSeen(msg.msgId)
        val payload = encodePacket(
            kind = "CHAT",
            msg = msg,
            ttl = FluxProtocol.MESH_MAX_TTL,
            encrypted = encrypted,
            attachmentBase64 = if (encrypted == null) attachmentBase64 else "",
            expiresInSec = expiresInSec,
        )
        if (isPendingOffline) {
            onEnqueueOffline(msg.msgId, targetFingerprint, payload)
        } else {
            scope.launch {
                broadcastUdp(payload)
                relayHttp(payload, excludeIp = "", targetFingerprint = targetFingerprint)
            }
        }
        return msg
    }

    fun broadcastClipboard(text: String) {
        val clean = text.trim().take(2000)
        if (clean.isEmpty()) return
        val msgId = UUID.randomUUID().toString()
        markSeen(msgId)
        val payload = JSONObject().apply {
            put("kind", "CLIPBOARD")
            put("msgId", msgId)
            put("senderAlias", currentSettings.deviceAlias)
            put("senderFingerprint", selfFingerprint)
            put("senderPubKey", meshCrypto.publicKeyBase64)
            put("text", clean)
            put("timestampMs", System.currentTimeMillis())
            put("ttl", 2)
            put("hopCount", 0)
        }.toString()
        scope.launch {
            broadcastUdp(payload)
            relayHttp(payload, excludeIp = "", targetFingerprint = "")
        }
    }

    fun broadcastDelete(targetMsgId: String, targetFingerprint: String = "") {
        sendControlPacket(
            kind = "DELETE",
            targetMsgId = targetMsgId,
            targetFingerprint = targetFingerprint,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastReaction(targetMsgId: String, emoji: String, targetFingerprint: String = "") {
        sendControlPacket(
            kind = "REACT",
            targetMsgId = targetMsgId,
            targetFingerprint = targetFingerprint,
            extraText = emoji,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastEdit(targetMsgId: String, newText: String, targetFingerprint: String = "") {
        sendControlPacket(
            kind = "EDIT",
            targetMsgId = targetMsgId,
            targetFingerprint = targetFingerprint,
            extraText = newText.trim().take(1500),
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastTyping(isTyping: Boolean, targetFingerprint: String = "") {
        sendControlPacket(
            kind = "TYPING",
            targetMsgId = "",
            targetFingerprint = targetFingerprint,
            extraFlag = isTyping,
            ttl = 1,
        )
    }

    fun sendReadAck(targetMsgId: String, senderFingerprint: String) {
        if (targetMsgId.isBlank() || senderFingerprint.isBlank()) return
        sendControlPacket(
            kind = "READ_ACK",
            targetMsgId = targetMsgId,
            targetFingerprint = senderFingerprint,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun sendCallSignal(targetFingerprint: String, signalJson: String) {
        sendControlPacket(
            kind = "CALL",
            targetMsgId = "",
            targetFingerprint = targetFingerprint,
            extraText = signalJson,
            ttl = 1,
        )
    }

    fun broadcastChannelCreate(channelName: String) {
        val clean = channelName.trim().lowercase().take(24)
        if (clean.isEmpty()) return
        sendControlPacket(
            kind = "CHANNEL_CREATE",
            targetMsgId = "",
            targetFingerprint = "",
            extraText = clean,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastChannelDelete(channelName: String) {
        val clean = channelName.trim().lowercase().take(24)
        if (clean.isEmpty()) return
        sendControlPacket(
            kind = "CHANNEL_DELETE",
            targetMsgId = "",
            targetFingerprint = "",
            extraText = clean,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastChannelTransfer(channelName: String, newOwnerFingerprint: String) {
        val clean = channelName.trim().lowercase().take(24)
        if (clean.isEmpty() || newOwnerFingerprint.isBlank()) return
        sendControlPacket(
            kind = "CHANNEL_TRANSFER",
            targetMsgId = newOwnerFingerprint,
            targetFingerprint = "",
            extraText = clean,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    fun broadcastChannelMods(channelName: String, modsCsv: String) {
        val clean = channelName.trim().lowercase().take(24)
        if (clean.isEmpty()) return
        sendControlPacket(
            kind = "CHANNEL_MODS",
            targetMsgId = modsCsv.take(512),
            targetFingerprint = "",
            extraText = clean,
            ttl = FluxProtocol.MESH_MAX_TTL,
        )
    }

    private fun sendControlPacket(
        kind: String,
        targetMsgId: String,
        targetFingerprint: String,
        extraText: String = "",
        extraFlag: Boolean = false,
        ttl: Int = 2,
    ) {
        val msgId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        markSeen(msgId)
        val canonical = "$kind|$selfFingerprint|$targetMsgId|$extraText|$nowMs"
        val sigB64 = if (kind != "TYPING") meshCrypto.signData(canonical) else ""
        val payload = JSONObject().apply {
            put("kind", kind)
            put("msgId", msgId)
            put("targetMsgId", targetMsgId)
            put("senderAlias", currentSettings.deviceAlias)
            put("senderFingerprint", selfFingerprint)
            put("targetFingerprint", targetFingerprint)
            put("text", extraText)
            put("flag", extraFlag)
            put("timestampMs", nowMs)
            put("ttl", ttl)
            put("hopCount", 0)
            if (sigB64.isNotBlank()) {
                put("senderPubKey", meshCrypto.publicKeyBase64)
                put("sig", sigB64)
            }
        }.toString()
        scope.launch {
            broadcastUdp(payload)
            if (kind != "TYPING") {
                relayHttp(payload, excludeIp = "", targetFingerprint = targetFingerprint)
            }
        }
    }

    suspend fun deliverQueuedPacket(peer: PeerDevice, rawJson: String): Boolean {
        return runCatching {
            val body = rawJson.toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url("${peer.baseUrl}${FluxProtocol.PATH_MESH_CHAT}")
                .post(body)
                .build()
            httpClient.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /**
     * Entrypoint for packets arriving via UDP multicast or HTTP/TLS POST /api/kiradrop/mesh-chat
     */
    fun handleIncomingPacket(rawJson: String, senderIp: String): Boolean {
        val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return false
        val msgId = obj.optString("msgId").takeIf { it.isNotBlank() } ?: return false
        if (!markSeen(msgId)) return false

        val originFp = obj.optString("senderFingerprint")
        if (originFp.isNotBlank() && originFp == selfFingerprint) return false

        val kind = obj.optString("kind", "CHAT")
        val ttl = obj.optInt("ttl", 1)
        val hopCount = obj.optInt("hopCount", 0).coerceAtLeast(0)
        val targetFp = obj.optString("targetFingerprint", "")
        val isForMe = targetFp.isBlank() || targetFp == selfFingerprint

        if (isForMe) {
            val senderAlias = obj.optString("senderAlias", "Mesh Node").take(32)
            val targetMsgId = obj.optString("targetMsgId", "")
            val sigB64 = obj.optString("sig", "")
            val sigPubKey = obj.optString("senderPubKey", "")
                .ifBlank { peersProvider().firstOrNull { it.fingerprint == originFp }?.meshPublicKey.orEmpty() }
            val extraText = obj.optString("text", "")
            val pktTs = obj.optLong("timestampMs", 0L)
            val isPrivileged = kind in setOf("DELETE", "EDIT", "CHANNEL_DELETE", "CHANNEL_TRANSFER", "CHANNEL_MODS")
            if (isPrivileged && sigB64.isNotBlank()) {
                val canonical = "$kind|$originFp|$targetMsgId|$extraText|$pktTs"
                if (!meshCrypto.verifyData(canonical, sigB64, sigPubKey)) {
                    return false // invalid cryptographic signature — drop silently
                }
            }
            when (kind) {
                "CLIPBOARD" -> {
                    val clip = extraText.trim().take(2000)
                    if (clip.isNotEmpty() && currentSettings.sharedClipboardSync) {
                        onClipboardReceived(senderAlias, clip)
                    }
                }
                "DELETE" -> if (targetMsgId.isNotBlank() && originFp.isNotBlank()) onMessageDeleted(targetMsgId, originFp)
                "REACT" -> if (targetMsgId.isNotBlank()) onMessageReacted(targetMsgId, extraText)
                "EDIT" -> {
                    val updated = extraText.trim().take(1500)
                    if (targetMsgId.isNotBlank() && originFp.isNotBlank() && updated.isNotEmpty()) {
                        onMessageEdited(targetMsgId, originFp, updated)
                    }
                }
                "CHANNEL_CREATE" -> {
                    val ch = extraText.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
                    if (ch.isNotEmpty() && originFp.isNotBlank()) onChannelCreated(ch, originFp)
                }
                "CHANNEL_DELETE" -> {
                    val ch = extraText.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
                    if (ch.isNotEmpty() && originFp.isNotBlank()) onChannelDeleted(ch, originFp)
                }
                "CHANNEL_TRANSFER" -> {
                    val ch = extraText.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
                    if (ch.isNotEmpty() && originFp.isNotBlank() && targetMsgId.isNotBlank()) {
                        onChannelTransferred(ch, originFp, targetMsgId)
                    }
                }
                "CHANNEL_MODS" -> {
                    val ch = extraText.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
                    if (ch.isNotEmpty() && originFp.isNotBlank()) {
                        onChannelModsUpdated(ch, originFp, targetMsgId)
                    }
                }
                "TYPING" -> onTypingReceived(originFp, senderAlias, obj.optBoolean("flag", false))
                "READ_ACK" -> if (targetMsgId.isNotBlank()) onReadAckReceived(targetMsgId)
                "CALL" -> {
                    val sigJson = obj.optString("text", "")
                    if (sigJson.startsWith("{")) onCallSignalReceived(senderIp, sigJson)
                }
                else -> {
                val encObj = obj.optJSONObject("enc")
                val senderPubKey = obj.optString("senderPubKey", "")
                    .ifBlank { peersProvider().firstOrNull { it.fingerprint == originFp }?.meshPublicKey.orEmpty() }
                val (rawContent, wasEncrypted) = if (encObj != null && senderPubKey.isNotBlank()) {
                    val dec = meshCrypto.decryptFromPeer(
                        ciphertextB64 = encObj.optString("ct"),
                        ivB64 = encObj.optString("iv"),
                        peerPublicKeyB64 = senderPubKey,
                    )
                    if (dec != null) dec to true else "[Encrypted message — key unavailable]" to true
                } else {
                    obj.optString("text").trim().take(1500) to false
                }
                var plainText = rawContent
                var attType = obj.optString("attType", "")
                var attData = obj.optString("attData", "")
                var attDur = obj.optInt("attDur", 0)
                if (wasEncrypted && rawContent.startsWith("{")) {
                    val inner = runCatching { JSONObject(rawContent) }.getOrNull()
                    if (inner != null && inner.has("attType")) {
                        plainText = inner.optString("text", "")
                        attType = inner.optString("attType", "")
                        attData = inner.optString("attData", "")
                        attDur = inner.optInt("attDur", 0)
                    }
                }
                val savedPath = if (attType.isNotBlank() && attData.isNotBlank()) {
                    onSaveIncomingAttachment(attType, attData).orEmpty()
                } else ""
                val expiresInSec = obj.optLong("expiresInSec", 0L).coerceAtLeast(0L)
                val burnAfterRead = obj.optBoolean("burnAfterRead", false)
                val nowMs = System.currentTimeMillis()
                val expiresAtMs = if (expiresInSec > 0L) nowMs + expiresInSec * 1000L else 0L

                if (plainText.isNotEmpty() || savedPath.isNotEmpty()) {
                    onMessageReceived(
                        MeshChatMessage(
                            msgId = msgId,
                            senderAlias = senderAlias,
                            senderFingerprint = originFp,
                            senderIp = senderIp,
                            text = plainText,
                            timestampMs = obj.optLong("timestampMs", nowMs),
                            hopCount = hopCount,
                            isOutgoing = false,
                            targetFingerprint = targetFp,
                            isEncrypted = wasEncrypted,
                            isPending = false,
                            attachmentType = attType,
                            attachmentPath = savedPath,
                            attachmentDurationSec = attDur,
                            expiresAtMs = expiresAtMs,
                            burnAfterRead = burnAfterRead,
                            channelName = obj.optString("channel", "").trim().lowercase().take(24),
                        )
                    )
                    // Send delivery/read ack back to sender
                    if (originFp.isNotBlank()) {
                        sendReadAck(msgId, originFp)
                    }
                }
                }
            }
        }

        // Relay across the mesh (even encrypted envelopes we cannot read!) if hops remain
        if (ttl > 1 && hopCount < FluxProtocol.MESH_MAX_TTL) {
            val forwarded = obj.apply {
                put("ttl", ttl - 1)
                put("hopCount", hopCount + 1)
            }.toString()
            scope.launch {
                broadcastUdp(forwarded)
                relayHttp(forwarded, excludeIp = senderIp, targetFingerprint = targetFp)
            }
        }
        return true
    }

    private fun markSeen(msgId: String): Boolean {
        synchronized(seenIds) {
            if (seenIds.contains(msgId)) return false
            if (seenIds.size > 400) {
                val first = seenIds.iterator()
                repeat(100) {
                    if (first.hasNext()) {
                        first.next()
                        first.remove()
                    }
                }
            }
            seenIds.add(msgId)
            return true
        }
    }

    private fun encodePacket(
        kind: String,
        msg: MeshChatMessage,
        ttl: Int,
        encrypted: MeshCrypto.EncryptedPayload?,
        attachmentBase64: String = "",
        expiresInSec: Long = 0L,
    ): String = JSONObject().apply {
        put("kind", kind)
        put("msgId", msg.msgId)
        put("senderAlias", msg.senderAlias)
        put("senderFingerprint", msg.senderFingerprint)
        put("senderPubKey", meshCrypto.publicKeyBase64)
        put("timestampMs", msg.timestampMs)
        put("ttl", ttl)
        put("hopCount", msg.hopCount)
        put("targetFingerprint", msg.targetFingerprint)
        if (msg.channelName.isNotBlank()) put("channel", msg.channelName)
        if (expiresInSec > 0L) put("expiresInSec", expiresInSec)
        if (msg.burnAfterRead) put("burnAfterRead", true)
        if (encrypted != null) {
            put("enc", JSONObject().apply {
                put("ct", encrypted.ciphertextB64)
                put("iv", encrypted.ivB64)
            })
        } else {
            put("text", msg.text)
            if (msg.attachmentType.isNotBlank() && attachmentBase64.isNotBlank()) {
                put("attType", msg.attachmentType)
                put("attData", attachmentBase64)
                put("attDur", msg.attachmentDurationSec)
            }
        }
    }.toString()

    private fun broadcastUdp(payload: String) {
        runCatching {
            val groupAddr = currentSettings.multicastAddress.ifBlank { FluxProtocol.MULTICAST_GROUP }
            val bytes = payload.toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(
                bytes,
                bytes.size,
                InetAddress.getByName(groupAddr),
                FluxProtocol.MESH_CHAT_PORT,
            )
            val sock = multicastSocket
            if (sock != null && !sock.isClosed) {
                sock.send(packet)
            } else {
                MulticastSocket().use { it.send(packet) }
            }
        }.onFailure { Log.w(TAG, "Mesh UDP send skipped: ${it.localizedMessage}") }
    }

    private fun relayHttp(payload: String, excludeIp: String, targetFingerprint: String) {
        val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
        val peers = peersProvider().filter { peer ->
            peer.ip != excludeIp && peer.ip.isNotBlank()
        }
        val ordered = if (targetFingerprint.isNotBlank()) {
            peers.sortedByDescending { it.fingerprint == targetFingerprint }.take(6)
        } else {
            peers.take(12)
        }
        ordered.forEach { peer ->
            runCatching {
                val req = Request.Builder()
                    .url("${peer.baseUrl}${FluxProtocol.PATH_MESH_CHAT}")
                    .post(body)
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
    }
}
