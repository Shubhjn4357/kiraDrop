package com.example.core.protocol

import com.example.core.model.IncomingFileMeta
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Pure JSON codec for LocalSend v2 discovery and upload negotiation messages.
 */
object LocalSendJsonCodec {

    fun buildAnnouncementJson(
        alias: String,
        deviceModel: String,
        deviceType: DevicePlatform,
        fingerprint: String,
        port: Int,
        protocol: String,
        announcement: Boolean = true,
        download: Boolean = true,
        meshPubKey: String = "",
    ): String = JSONObject().apply {
        put("alias", alias)
        put("version", FluxProtocol.PROTOCOL_VERSION)
        put("deviceModel", deviceModel)
        put("deviceType", deviceType.protocolValue)
        put("fingerprint", fingerprint)
        put("port", port)
        put("protocol", protocol)
        put("download", download)
        put("announcement", announcement)
        put("announce", announcement)
        if (meshPubKey.isNotBlank()) put("meshPubKey", meshPubKey)
    }.toString()

    fun buildInfoJson(
        alias: String,
        deviceModel: String,
        deviceType: DevicePlatform,
        fingerprint: String,
        download: Boolean = true,
        meshPubKey: String = "",
    ): String = JSONObject().apply {
        put("alias", alias)
        put("version", FluxProtocol.PROTOCOL_VERSION)
        put("deviceModel", deviceModel)
        put("deviceType", deviceType.protocolValue)
        put("fingerprint", fingerprint)
        put("download", download)
        if (meshPubKey.isNotBlank()) put("meshPubKey", meshPubKey)
    }.toString()

    fun parsePeerJson(
        rawJson: String,
        senderIp: String,
        channel: DiscoveryChannel,
        selfFingerprint: String,
    ): PeerDevice? = runCatching {
        val obj = JSONObject(rawJson)
        val fingerprint = obj.optString("fingerprint", "").ifBlank { "$senderIp:${obj.optInt("port", FluxProtocol.DEFAULT_PORT)}" }
        if (fingerprint == selfFingerprint) return null
        val alias = obj.optString("alias", "Unknown Peer").ifBlank { "Unknown Peer" }
        val model = obj.optString("deviceModel", "Network Device")
        val typeRaw = obj.optString("deviceType", "mobile")
        val port = obj.optInt("port", FluxProtocol.DEFAULT_PORT)
        val protocol = obj.optString("protocol", "http").lowercase().takeIf { it == "http" || it == "https" } ?: "http"
        val version = obj.optString("version", "2.0")
        val download = obj.optBoolean("download", false)
        val meshPubKey = obj.optString("meshPubKey", "")
        PeerDevice(
            id = fingerprint,
            alias = alias,
            ip = senderIp,
            port = port,
            protocol = protocol,
            deviceModel = model,
            deviceType = DevicePlatform.fromProtocol(typeRaw, model),
            fingerprint = fingerprint,
            channel = channel,
            version = version,
            lastSeenMs = System.currentTimeMillis(),
            supportsDownload = download,
            meshPublicKey = meshPubKey,
        )
    }.getOrNull()

    fun buildPrepareUploadJson(
        infoAlias: String,
        infoModel: String,
        infoType: DevicePlatform,
        infoFingerprint: String,
        infoPort: Int,
        infoProtocol: String,
        items: List<QueuedItem>,
    ): String {
        val infoObj = JSONObject().apply {
            put("alias", infoAlias)
            put("version", FluxProtocol.PROTOCOL_VERSION)
            put("deviceModel", infoModel)
            put("deviceType", infoType.protocolValue)
            put("fingerprint", infoFingerprint)
            put("port", infoPort)
            put("protocol", infoProtocol)
        }
        val filesObj = JSONObject()
        items.forEach { item ->
            filesObj.put(item.id, JSONObject().apply {
                put("id", item.id)
                put("fileName", item.name)
                put("size", item.sizeBytes)
                put("fileType", item.mimeType)
                if (!item.sha256.isNullOrBlank()) put("sha256", item.sha256)
                if (item.kind == QueuedItemKind.TEXT && !item.textPayload.isNullOrBlank()) {
                    put("preview", item.textPayload.take(2048))
                }
            })
        }
        return JSONObject().apply {
            put("info", infoObj)
            put("files", filesObj)
        }.toString()
    }

    fun parseIncomingFiles(filesObj: JSONObject): List<IncomingFileMeta> {
        val list = mutableListOf<IncomingFileMeta>()
        val keys = filesObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val f = filesObj.optJSONObject(key) ?: continue
            list += IncomingFileMeta(
                id = f.optString("id", key),
                fileName = f.optString("fileName", "shared_file"),
                size = f.optLong("size", 0L),
                mimeType = f.optString("fileType", "application/octet-stream"),
                sha256 = f.optString("sha256").takeIf { it.isNotBlank() },
                preview = f.optString("preview").takeIf { it.isNotBlank() },
            )
        }
        return list
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun generateFriendlyAlias(): String {
        val adjectives = listOf(
            "Pulse", "Swift", "Nova", "Prism", "Cyber", "Sonic", "Orbit", "Crisp", "Solar", "Flux"
        )
        val nouns = listOf(
            "Beacon", "Relay", "Node", "Core", "Comet", "Wave", "Spark", "Vector", "Drift", "Orbit"
        )
        val adj = adjectives[Random.nextInt(adjectives.size)]
        val noun = nouns[Random.nextInt(nouns.size)]
        return "$adj $noun"
    }
}
