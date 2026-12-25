package com.example.core.protocol

import java.net.URLDecoder

data class ParsedPairingLink(
    val host: String,
    val port: Int,
    val protocol: String,
    val fingerprint: String,
    val alias: String,
)

/**
 * Parses `kiradrop://pair?url=https://192.168.x.x:53317&fp=...&alias=...`
 * or plain `http(s)://ip:port` / `ip:port` strings for instant peer pairing.
 */
object PairingLinkParser {
    fun parse(raw: String, defaultPort: Int = FluxProtocol.DEFAULT_PORT): ParsedPairingLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        val targetUrl: String
        var fp = ""
        var alias = ""

        if (trimmed.startsWith("kiradrop://", ignoreCase = true)) {
            val queryStr = trimmed.substringAfter("?", "")
            val params = queryStr.split("&").mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) return@mapNotNull null
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8").lowercase()
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }.toMap()
            targetUrl = params["url"].orEmpty().trim()
            fp = params["fp"].orEmpty().trim()
            alias = params["alias"].orEmpty().trim()
            if (targetUrl.isEmpty()) return null
        } else {
            targetUrl = trimmed
        }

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
        val port = stripped.substringAfter(":", "").toIntOrNull()?.takeIf { it in 1..65535 } ?: defaultPort

        return ParsedPairingLink(
            host = host,
            port = port,
            protocol = protocol,
            fingerprint = fp,
            alias = alias,
        )
    }
}
