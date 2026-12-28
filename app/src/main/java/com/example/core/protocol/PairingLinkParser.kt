package com.example.core.protocol

import java.net.URLDecoder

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

/**
 * Universal smart parser for any kiraDrop QR code, deep link, pasted address,
 * P2P room code, or geohash channel:
 *  - `kiradrop://pair?url=https://192.168.x.x:53317&fp=...&alias=...`
 *  - `kiradrop://room/K7M2PX` or `https://host/app?mode=p2p&room=K7M2PX`
 *  - `#tdr1y` or `geo:tdr1y` or `https://host/app?geo=tdr1y`
 *  - `https://host/app?host=192.168.1.42&port=53317&tls=1`
 *  - `http(s)://ip:port` or plain `ip[:port]`
 *  - Bare 6-char alphanumeric P2P room code (e.g. `K7M2PX`)
 */
object PairingLinkParser {
    private val GEO_CHARS = Regex("^[0-9bcdefghjkmnpqrstuvwxyz]{3,8}$", RegexOption.IGNORE_CASE)
    private val ROOM_CODE = Regex("^[A-Z0-9]{4,12}$")

    fun parseSmart(raw: String, defaultPort: Int = FluxProtocol.DEFAULT_PORT): ParsedPairingLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        // 1. Geohash channel shorthand: #tdr1y or geo:tdr1y
        if (trimmed.startsWith("#") || trimmed.startsWith("geo:", ignoreCase = true)) {
            val hash = trimmed.removePrefix("#").removePrefix("geo:").removePrefix("GEO:").trim().lowercase()
            if (hash.matches(GEO_CHARS)) {
                return ParsedPairingLink(
                    host = "",
                    port = defaultPort,
                    protocol = "https",
                    fingerprint = "",
                    alias = "#$hash",
                    kind = SmartTargetKind.GEOHASH_CHANNEL,
                    geohash = hash,
                )
            }
        }

        // 2. kiradrop:// deep links (pair, room, geo)
        if (trimmed.startsWith("kiradrop://", ignoreCase = true)) {
            val afterScheme = trimmed.substringAfter("://")
            val pathPart = afterScheme.substringBefore("?").trim('/').lowercase()
            val queryParams = parseQueryParams(trimmed.substringAfter("?", ""))

            val roomParam = queryParams["room"].orEmpty().trim().uppercase()
            if (pathPart.startsWith("room/") || roomParam.isNotEmpty()) {
                val code = if (roomParam.isNotEmpty()) roomParam
                else afterScheme.substringAfter("room/").substringBefore("?").trim('/').uppercase()
                if (code.matches(ROOM_CODE)) {
                    return ParsedPairingLink(
                        host = queryParams["host"].orEmpty().trim(),
                        port = queryParams["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort,
                        protocol = if (queryParams["tls"] == "1") "https" else "http",
                        fingerprint = queryParams["fp"].orEmpty().trim(),
                        alias = queryParams["alias"].orEmpty().trim(),
                        kind = SmartTargetKind.P2P_ROOM,
                        roomCode = code,
                    )
                }
            }

            val geoParam = queryParams["geo"].orEmpty().ifBlank { queryParams["geohash"].orEmpty() }.trim().lowercase()
            if (pathPart.startsWith("geo/") || geoParam.isNotEmpty()) {
                val hash = if (geoParam.isNotEmpty()) geoParam
                else afterScheme.substringAfter("geo/").substringBefore("?").trim('/').lowercase()
                if (hash.matches(GEO_CHARS)) {
                    return ParsedPairingLink(
                        host = "",
                        port = defaultPort,
                        protocol = "https",
                        fingerprint = "",
                        alias = "#$hash",
                        kind = SmartTargetKind.GEOHASH_CHANNEL,
                        geohash = hash,
                    )
                }
            }

            val targetUrl = queryParams["url"].orEmpty().trim()
            if (targetUrl.isEmpty()) return null
            return parseLocalUrl(
                targetUrl = targetUrl,
                defaultPort = defaultPort,
                fp = queryParams["fp"].orEmpty().trim(),
                alias = queryParams["alias"].orEmpty().trim(),
            )
        }

        // 3. Web share URLs carrying ?room=, ?geo=, or ?host=
        if ((trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) && trimmed.contains("?")) {
            val q = parseQueryParams(trimmed.substringAfter("?", ""))
            val room = q["room"].orEmpty().trim().uppercase()
            val geo = q["geo"].orEmpty().ifBlank { q["geohash"].orEmpty() }.trim().lowercase()
            val hostParam = q["host"].orEmpty().trim()
            if (room.matches(ROOM_CODE)) {
                return ParsedPairingLink(
                    host = hostParam,
                    port = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort,
                    protocol = if (q["tls"] == "1" || q["tls"].equals("true", ignoreCase = true)) "https" else "http",
                    fingerprint = q["fp"].orEmpty().trim(),
                    alias = q["alias"].orEmpty().trim(),
                    kind = SmartTargetKind.P2P_ROOM,
                    roomCode = room,
                )
            }
            if (geo.matches(GEO_CHARS)) {
                return ParsedPairingLink(
                    host = "",
                    port = defaultPort,
                    protocol = "https",
                    fingerprint = "",
                    alias = "#$geo",
                    kind = SmartTargetKind.GEOHASH_CHANNEL,
                    geohash = geo,
                )
            }
            if (hostParam.isNotEmpty()) {
                val p = if (q["tls"] == "1" || q["tls"].equals("true", ignoreCase = true)) "https" else "http"
                val port = q["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort
                return parseLocalUrl("$p://$hostParam:$port", defaultPort, q["fp"].orEmpty(), q["alias"].orEmpty())
            }
        }

        // 4. Bare room code (must not look like an IPv4 address or hostname with dot)
        if (!trimmed.contains('.') && !trimmed.contains(':') && !trimmed.contains('/') &&
            trimmed.length in 5..10 && trimmed.uppercase().matches(ROOM_CODE) &&
            trimmed.any { it.isLetter() }
        ) {
            return ParsedPairingLink(
                host = "",
                port = defaultPort,
                protocol = "https",
                fingerprint = "",
                alias = trimmed.uppercase(),
                kind = SmartTargetKind.P2P_ROOM,
                roomCode = trimmed.uppercase(),
            )
        }

        // 5. Direct HTTP(S) URL or IP[:port]
        return parseLocalUrl(trimmed, defaultPort, "", "", allowPublicDomainWithoutPort = false)
    }

    fun parse(raw: String, defaultPort: Int = FluxProtocol.DEFAULT_PORT): ParsedPairingLink? {
        val smart = parseSmart(raw, defaultPort) ?: return null
        return if (smart.kind == SmartTargetKind.LOCAL_DEVICE) smart else null
    }

    private fun isLikelyLocalHost(host: String): Boolean {
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local") || lower.endsWith(".lan") || !lower.contains('.')) {
            return true
        }
        if (lower.startsWith("192.168.") || lower.startsWith("10.") || lower.startsWith("127.")) return true
        val parts = lower.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val first = parts[0].toIntOrNull() ?: return false
            val second = parts[1].toIntOrNull() ?: return false
            if (first == 172 && second in 16..31) return true
            return true // Any explicit IPv4 literal
        }
        return false
    }

    private fun parseLocalUrl(
        targetUrl: String,
        defaultPort: Int,
        fp: String,
        alias: String,
        allowPublicDomainWithoutPort: Boolean = true,
    ): ParsedPairingLink? {
        val protocol = if (targetUrl.startsWith("https://", ignoreCase = true)) "https" else "http"
        val stripped = targetUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("HTTPS://")
            .removePrefix("HTTP://")
            .substringBefore("/")
            .substringBefore("?")
            .trim()

        val host = stripped.substringBefore(":").trim()
        if (host.isEmpty() || !host.matches(Regex("[a-zA-Z0-9._-]+"))) return null
        val explicitPort = stripped.substringAfter(":", "").toIntOrNull()?.takeIf { it in 1..65535 }
        if (!allowPublicDomainWithoutPort && explicitPort == null && !isLikelyLocalHost(host)) {
            return null
        }
        val port = explicitPort ?: defaultPort

        return ParsedPairingLink(
            host = host,
            port = port,
            protocol = protocol,
            fingerprint = fp,
            alias = alias,
            kind = SmartTargetKind.LOCAL_DEVICE,
        )
    }

    private fun parseQueryParams(queryStr: String): Map<String, String> =
        queryStr.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            runCatching {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase()
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }.getOrNull()
        }.toMap()
}

