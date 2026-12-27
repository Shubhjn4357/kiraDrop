package com.emptysol.kiradrop.shared.protocol

import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.DiscoveryChannel
import com.emptysol.kiradrop.shared.model.IncomingFileMeta
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.random.Random

object FluxProtocol {
    const val PROTOCOL_VERSION = "2.0"
    const val APP_BRAND = "kiraDrop"
    const val APP_VERSION = AppBuildInfo.VERSION
    const val DEFAULT_GITHUB_REPO = "Shubhjn4357/kiradrop"

    const val MULTICAST_GROUP = "224.0.0.167"
    const val DEFAULT_PORT = 53317
    const val MESH_CHAT_PORT = 53318
    const val MESH_MAX_TTL = 3

    const val NSD_TYPE_FLUXDROP = "_fluxdrop._tcp."
    const val NSD_TYPE_LOCALSEND = "_localsend._tcp."

    const val PATH_INFO = "/api/localsend/v2/info"
    const val PATH_REGISTER = "/api/localsend/v2/register"
    const val PATH_PREPARE_UPLOAD = "/api/localsend/v2/prepare-upload"
    const val PATH_UPLOAD = "/api/localsend/v2/upload"
    const val PATH_CANCEL = "/api/localsend/v2/cancel"
    const val PATH_MESH_CHAT = "/api/kiradrop/mesh-chat"
    const val PATH_SIGNAL = "/api/kiradrop/signal"

    const val ANNOUNCEMENT_INTERVAL_MS = 10_000L
    const val PEER_STALE_TIMEOUT_MS = 60_000L
    const val TRANSFER_BUFFER_SIZE = 64 * 1024
}

@Serializable
data class ProtocolPeerDto(
    val alias: String = "kiraDrop Peer",
    val version: String = "2.0",
    val deviceModel: String = "Network Device",
    val deviceType: String = "mobile",
    val fingerprint: String = "",
    val port: Int = FluxProtocol.DEFAULT_PORT,
    val protocol: String = "http",
    val download: Boolean = true,
    val announcement: Boolean? = null,
    val announce: Boolean? = null,
    val meshPubKey: String? = null,
)

@Serializable
data class PrepareUploadFileDto(
    val id: String,
    val fileName: String,
    val size: Long,
    val fileType: String = "application/octet-stream",
    val sha256: String? = null,
    val preview: String? = null,
)

@Serializable
data class PrepareUploadRequestDto(
    val info: ProtocolPeerDto,
    val files: Map<String, PrepareUploadFileDto>,
)

@Serializable
data class PrepareUploadResponseDto(
    val sessionId: String = "",
    val files: Map<String, String> = emptyMap(),
)

object ProtocolCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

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
    ): String = json.encodeToString(
        ProtocolPeerDto(
            alias = alias,
            version = FluxProtocol.PROTOCOL_VERSION,
            deviceModel = deviceModel,
            deviceType = deviceType.protocolValue,
            fingerprint = fingerprint,
            port = port,
            protocol = protocol,
            download = download,
            announcement = announcement,
            announce = announcement,
            meshPubKey = meshPubKey.ifBlank { null },
        ),
    )

    fun buildInfoJson(
        alias: String,
        deviceModel: String,
        deviceType: DevicePlatform,
        fingerprint: String,
        port: Int = FluxProtocol.DEFAULT_PORT,
        protocol: String = "http",
        download: Boolean = true,
        meshPubKey: String = "",
    ): String = buildAnnouncementJson(
        alias = alias,
        deviceModel = deviceModel,
        deviceType = deviceType,
        fingerprint = fingerprint,
        port = port,
        protocol = protocol,
        announcement = false,
        download = download,
        meshPubKey = meshPubKey,
    )

    fun parsePeerJson(
        rawJson: String,
        senderIp: String,
        channel: DiscoveryChannel,
        selfFingerprint: String,
        nowMs: Long = 0L,
    ): PeerDevice? = runCatching {
        val obj = json.parseToJsonElement(rawJson).jsonObject
        val fp = obj["fingerprint"]?.jsonPrimitive?.content.orEmpty()
            .ifBlank { "$senderIp:${obj["port"]?.jsonPrimitive?.intOrNull ?: FluxProtocol.DEFAULT_PORT}" }
        if (fp == selfFingerprint) return null
        val alias = obj["alias"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Nearby Device" }
        val model = obj["deviceModel"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Network Device" }
        val typeRaw = obj["deviceType"]?.jsonPrimitive?.content.orEmpty().ifBlank { "mobile" }
        val port = obj["port"]?.jsonPrimitive?.intOrNull ?: FluxProtocol.DEFAULT_PORT
        val proto = obj["protocol"]?.jsonPrimitive?.content.orEmpty().lowercase()
            .takeIf { it == "http" || it == "https" } ?: "http"
        val download = obj["download"]?.jsonPrimitive?.booleanOrNull ?: true
        val pubKey = obj["meshPubKey"]?.jsonPrimitive?.content.orEmpty()
        PeerDevice(
            id = fp,
            alias = alias,
            ip = senderIp,
            port = port,
            protocol = proto,
            deviceModel = model,
            deviceType = DevicePlatform.fromProtocol(typeRaw, model),
            fingerprint = fp,
            channel = channel,
            lastSeenMs = nowMs,
            supportsDownload = download,
            meshPublicKey = pubKey,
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
        val filesMap = items.associate { item ->
            item.id to PrepareUploadFileDto(
                id = item.id,
                fileName = item.name,
                size = item.sizeBytes,
                fileType = item.mimeType,
                preview = if (item.kind == QueuedItemKind.TEXT) item.textPayload?.take(2048) else null,
            )
        }
        return json.encodeToString(
            PrepareUploadRequestDto(
                info = ProtocolPeerDto(
                    alias = infoAlias,
                    version = FluxProtocol.PROTOCOL_VERSION,
                    deviceModel = infoModel,
                    deviceType = infoType.protocolValue,
                    fingerprint = infoFingerprint,
                    port = infoPort,
                    protocol = infoProtocol,
                ),
                files = filesMap,
            ),
        )
    }

    fun parseIncomingFiles(filesObj: JsonObject): List<IncomingFileMeta> =
        filesObj.entries.mapNotNull { (key, el) ->
            val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            IncomingFileMeta(
                id = obj["id"]?.jsonPrimitive?.content.orEmpty().ifBlank { key },
                fileName = obj["fileName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "shared_file" },
                size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                mimeType = obj["fileType"]?.jsonPrimitive?.content.orEmpty().ifBlank { "application/octet-stream" },
                sha256 = obj["sha256"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
                preview = obj["preview"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() },
            )
        }

    fun buildPrepareUploadResponse(sessionId: String, tokens: Map<String, String>): String =
        json.encodeToString(PrepareUploadResponseDto(sessionId = sessionId, files = tokens))

    fun parsePrepareUploadResponse(rawJson: String): PrepareUploadResponseDto? =
        runCatching { json.decodeFromString<PrepareUploadResponseDto>(rawJson) }.getOrNull()

    fun generateFriendlyAlias(): String {
        val adj = listOf("Pulse", "Swift", "Nova", "Prism", "Cyber", "Sonic", "Orbit", "Crisp", "Solar", "Flux")
        val noun = listOf("Beacon", "Relay", "Node", "Core", "Comet", "Wave", "Spark", "Vector", "Drift", "Link")
        return "${adj[Random.nextInt(adj.size)]} ${noun[Random.nextInt(noun.size)]}"
    }
}

enum class SmartTargetKind {
    LOCAL_DEVICE,
    P2P_ROOM,
    GEOHASH_CHANNEL,
}

data class ParsedPairingLink(
    val host: String,
    val port: Int,
    val protocol: String,
    val fingerprint: String,
    val alias: String,
    val kind: SmartTargetKind = SmartTargetKind.LOCAL_DEVICE,
    val roomCode: String = "",
    val geohash: String = "",
)

object SmartConnectParser {
    private const val BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private val GEO_REGEX = Regex("^[0-9bcdefghjkmnpqrstuvwxyz]{3,8}$", RegexOption.IGNORE_CASE)
    private val ROOM_REGEX = Regex("^[A-Z0-9]{4,12}$")

    fun normalizeGeohash(raw: String?): String =
        raw.orEmpty().trim().lowercase()
            .removePrefix("#")
            .removePrefix("geo:")
            .removePrefix("geo_")
            .filter { it in BASE32 }
            .take(8)

    fun parseSmart(raw: String, defaultPort: Int = FluxProtocol.DEFAULT_PORT): ParsedPairingLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // 1. Geohash shorthand: #tdr1y or geo:tdr1y
        if (trimmed.startsWith("#") || trimmed.startsWith("geo:", ignoreCase = true)) {
            val hash = trimmed.removePrefix("#").removePrefix("geo:").removePrefix("GEO:").trim().lowercase()
            if (hash.matches(GEO_REGEX)) {
                return ParsedPairingLink("", defaultPort, "https", "", "#$hash", SmartTargetKind.GEOHASH_CHANNEL, geohash = hash)
            }
        }

        // 2. kiradrop:// deep link
        if (trimmed.startsWith("kiradrop://", ignoreCase = true)) {
            val after = trimmed.substringAfter("://")
            val path = after.substringBefore("?").trim('/').lowercase()
            val q = parseQuery(trimmed.substringAfter("?", ""))
            val room = q["room"].orEmpty().trim().uppercase()
            if (path.startsWith("room/") || room.isNotEmpty()) {
                val code = room.ifEmpty { after.substringAfter("room/").substringBefore("?").trim('/').uppercase() }
                if (code.matches(ROOM_REGEX)) {
                    return ParsedPairingLink(
                        host = q["host"].orEmpty().trim(),
                        port = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort,
                        protocol = if (q["tls"] == "1") "https" else "http",
                        fingerprint = q["fp"].orEmpty().trim(),
                        alias = q["alias"].orEmpty().trim(),
                        kind = SmartTargetKind.P2P_ROOM,
                        roomCode = code,
                    )
                }
            }
            val geoParam = q["geo"].orEmpty().ifBlank { q["geohash"].orEmpty() }.trim().lowercase()
            if (path.startsWith("geo/") || geoParam.isNotEmpty()) {
                val hash = geoParam.ifEmpty { after.substringAfter("geo/").substringBefore("?").trim('/').lowercase() }
                if (hash.matches(GEO_REGEX)) {
                    return ParsedPairingLink("", defaultPort, "https", "", "#$hash", SmartTargetKind.GEOHASH_CHANNEL, geohash = hash)
                }
            }
            val url = q["url"].orEmpty().trim()
            if (url.isNotEmpty()) {
                return parseLocalUrl(url, defaultPort, q["fp"].orEmpty().trim(), q["alias"].orEmpty().trim())
            }
        }

        // 3. Web links with ?room=, ?geo=, or ?host=
        if ((trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) && trimmed.contains("?")) {
            val q = parseQuery(trimmed.substringAfter("?", ""))
            val room = q["room"].orEmpty().trim().uppercase()
            val geo = q["geo"].orEmpty().ifBlank { q["geohash"].orEmpty() }.trim().lowercase()
            val host = q["host"].orEmpty().trim()
            if (room.matches(ROOM_REGEX)) {
                return ParsedPairingLink(
                    host = host,
                    port = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort,
                    protocol = if (q["tls"] == "1" || q["tls"].equals("true", true)) "https" else "http",
                    fingerprint = q["fp"].orEmpty().trim(),
                    alias = q["alias"].orEmpty().trim(),
                    kind = SmartTargetKind.P2P_ROOM,
                    roomCode = room,
                )
            }
            if (geo.matches(GEO_REGEX)) {
                return ParsedPairingLink("", defaultPort, "https", "", "#$geo", SmartTargetKind.GEOHASH_CHANNEL, geohash = geo)
            }
            if (host.isNotEmpty()) {
                val proto = if (q["tls"] == "1" || q["tls"].equals("true", true)) "https" else "http"
                val p = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
                return parseLocalUrl("$proto://$host:$p", defaultPort, q["fp"].orEmpty(), q["alias"].orEmpty())
            }
        }

        // 4. Bare room code
        if (!trimmed.contains('.') && !trimmed.contains(':') && !trimmed.contains('/') &&
            trimmed.length in 5..10 && trimmed.uppercase().matches(ROOM_REGEX) && trimmed.any { it.isLetter() }
        ) {
            val code = trimmed.uppercase()
            return ParsedPairingLink("", defaultPort, "https", "", code, SmartTargetKind.P2P_ROOM, roomCode = code)
        }

        // 5. Direct URL / IP[:port]
        return parseLocalUrl(trimmed, defaultPort, "", "")
    }

    private fun parseLocalUrl(targetUrl: String, defaultPort: Int, fp: String, alias: String): ParsedPairingLink? {
        val proto = if (targetUrl.startsWith("https://", ignoreCase = true)) "https" else "http"
        val stripped = targetUrl
            .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .substringBefore("/")
            .substringBefore("?")
            .trim()
        val host = stripped.substringBefore(":").trim()
        if (host.isEmpty() || !host.matches(Regex("[a-zA-Z0-9._-]+"))) return null
        val port = stripped.substringAfter(":", "").toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
        return ParsedPairingLink(host = host, port = port, protocol = proto, fingerprint = fp, alias = alias, kind = SmartTargetKind.LOCAL_DEVICE)
    }

    private fun parseQuery(query: String): Map<String, String> =
        query.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            decodeComponent(part.substring(0, idx)).lowercase() to decodeComponent(part.substring(idx + 1))
        }.toMap()

    private fun decodeComponent(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '+' -> { sb.append(' '); i++ }
                c == '%' && i + 2 < s.length -> {
                    val code = s.substring(i + 1, i + 3).toIntOrNull(16)
                    if (code != null) { sb.append(code.toChar()); i += 3 } else { sb.append(c); i++ }
                }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }
}
