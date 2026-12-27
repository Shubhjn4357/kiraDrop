package com.emptysol.kiradrop.desktop

import java.net.HttpURLConnection
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CompletionStage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class DesktopGeoMessage(
    val id: String,
    val geohash: String,
    val senderAlias: String,
    val senderFp: String,
    val platform: String,
    val text: String,
    val timestampMs: Long,
    val outgoing: Boolean,
)

class DesktopGeohashRelay(
    private val selfAlias: String,
    private val selfFpShort: String,
    private val onStateUpdated: (() -> Unit)? = null,
) {
    private val base32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private val validRegex = Regex("^[0-9bcdefghjkmnpqrstuvwxyz]{3,8}$")

    private val httpClient: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .build()

    private val sockets = ConcurrentHashMap<String, WebSocket>()
    private val states = ConcurrentHashMap<String, String>()
    private val messages = ConcurrentHashMap<String, CopyOnWriteArrayList<DesktopGeoMessage>>()
    private val seenIds = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var relayBaseUrl: String = DEFAULT_RELAY_URL
        private set

    fun normalizeGeohash(raw: String?): String =
        raw.orEmpty().trim().lowercase().removePrefix("#").removePrefix("geo:").removePrefix("geo_").filter { it in base32 }.take(8)

    fun sanitizeRelayUrl(raw: String?): String {
        val trimmed = raw.orEmpty().trim().trimEnd('/')
        return if (trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")) trimmed else DEFAULT_RELAY_URL
    }

    fun join(rawGeohash: String, customRelay: String? = null): Result<String> = runCatching {
        val hash = normalizeGeohash(rawGeohash)
        require(hash.matches(validRegex)) { "Enter a valid 3-8 character geohash (e.g. tdr1y or 9q8yy)." }
        if (!customRelay.isNullOrBlank()) {
            val cleanRelay = sanitizeRelayUrl(customRelay)
            if (cleanRelay != relayBaseUrl) {
                relayBaseUrl = cleanRelay
                val active = sockets.keys.toList()
                active.forEach { leaveSocketOnly(it) }
                active.forEach { connectSocket(it) }
            }
        }
        messages.computeIfAbsent(hash) { CopyOnWriteArrayList() }
        connectSocket(hash)
        onStateUpdated?.invoke()
        hash
    }

    fun leave(rawGeohash: String) {
        val hash = normalizeGeohash(rawGeohash)
        leaveSocketOnly(hash)
        states.remove(hash)
        messages.remove(hash)
        onStateUpdated?.invoke()
    }

    private fun leaveSocketOnly(hash: String) {
        sockets.remove(hash)?.sendClose(WebSocket.NORMAL_CLOSURE, "Left channel")
    }

    private fun connectSocket(hash: String) {
        if (sockets.containsKey(hash)) return
        val base = sanitizeRelayUrl(relayBaseUrl)
        val wsBase = base.replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "wss://")
        val wsUrl = "$wsBase/$TOPIC_PREFIX$hash/ws"
        states[hash] = "CONNECTING"
        val buf = StringBuilder()
        runCatching {
            httpClient.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(
                    URI.create(wsUrl),
                    object : WebSocket.Listener {
                        override fun onOpen(webSocket: WebSocket) {
                            sockets[hash] = webSocket
                            states[hash] = "CONNECTED"
                            onStateUpdated?.invoke()
                            webSocket.request(1)
                        }

                        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                            buf.append(data)
                            if (last) {
                                handleFrame(hash, buf.toString())
                                buf.setLength(0)
                            }
                            webSocket.request(1)
                            return null
                        }

                        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
                            sockets.remove(hash)
                            if (states.containsKey(hash)) states[hash] = "OFFLINE"
                            onStateUpdated?.invoke()
                            return null
                        }

                        override fun onError(webSocket: WebSocket, error: Throwable) {
                            sockets.remove(hash)
                            states[hash] = "ERROR"
                            onStateUpdated?.invoke()
                        }
                    },
                )
        }.onFailure {
            states[hash] = "ERROR"
            onStateUpdated?.invoke()
        }
    }

    fun send(rawGeohash: String, text: String): Result<DesktopGeoMessage> = runCatching {
        val hash = normalizeGeohash(rawGeohash)
        require(hash.matches(validRegex)) { "Invalid geohash channel." }
        val cleanText = text.trim().take(2000)
        require(cleanText.isNotEmpty()) { "Message cannot be empty." }

        val id = UUID.randomUUID().toString()
        val ts = System.currentTimeMillis()
        seenIds.add(id)
        val msg = DesktopGeoMessage(
            id = id,
            geohash = hash,
            senderAlias = selfAlias.take(32),
            senderFp = selfFpShort.take(12),
            platform = "desktop",
            text = cleanText,
            timestampMs = ts,
            outgoing = true,
        )
        appendMessage(hash, msg)
        onStateUpdated?.invoke()

        val payload = """{"v":1,"id":"${esc(id)}","from":"${esc(msg.senderAlias)}","fp":"${esc(msg.senderFp)}","platform":"desktop","geo":"$hash","text":"${esc(cleanText)}","ts":$ts}"""
        val url = URI.create("${sanitizeRelayUrl(relayBaseUrl)}/$TOPIC_PREFIX$hash").toURL()
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Content-Type", "text/plain; charset=utf-8")
        conn.setRequestProperty("User-Agent", "kiraDrop-Desktop/2.0")
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        conn.disconnect()
        if (code !in 200..299) throw IllegalStateException("Relay returned HTTP $code")
        msg
    }

    fun snapshot(): List<Triple<String, String, List<DesktopGeoMessage>>> =
        states.keys.sorted().map { h ->
            Triple(h, states[h] ?: "OFFLINE", messages[h]?.toList().orEmpty())
        }

    fun stateJson(): String {
        val channelsArr = states.keys.sorted().joinToString(",") { h ->
            val st = states[h] ?: "OFFLINE"
            val list = messages[h].orEmpty()
            val msgsJson = list.takeLast(80).joinToString(",") { m ->
                """{"id":"${esc(m.id)}","geohash":"${esc(m.geohash)}","from":"${esc(m.senderAlias)}","fp":"${esc(m.senderFp)}","platform":"${esc(m.platform)}","text":"${esc(m.text)}","ts":${m.timestampMs},"outgoing":${m.outgoing}}"""
            }
            """{"geohash":"$h","status":"$st","messages":[$msgsJson]}"""
        }
        return """{"relayUrl":"${esc(relayBaseUrl)}","channels":[$channelsArr]}"""
    }

    fun closeAll() {
        sockets.keys.toList().forEach { leaveSocketOnly(it) }
    }

    private fun handleFrame(expectedHash: String, frame: String) {
        runCatching {
            val event = jsonStr(frame, "event")
            if (event != "message") return
            val inner = jsonStr(frame, "message").trim()
            if (!inner.startsWith("{")) return
            val id = jsonStr(inner, "id").ifBlank { jsonStr(frame, "id") }
            if (id.isBlank() || !seenIds.add(id)) return
            val fp = jsonStr(inner, "fp")
            if (fp.isNotBlank() && fp == selfFpShort.take(12)) return
            val text = jsonStr(inner, "text").trim()
            if (text.isEmpty()) return
            val hash = normalizeGeohash(jsonStr(inner, "geo").ifBlank { expectedHash })
            val ts = Regex(""""ts"\s*:\s*(\d+)""").find(inner)?.groupValues?.get(1)?.toLongOrNull() ?: System.currentTimeMillis()
            appendMessage(
                hash,
                DesktopGeoMessage(
                    id = id,
                    geohash = hash,
                    senderAlias = jsonStr(inner, "from").ifBlank { "Nearby" }.take(32),
                    senderFp = fp.ifBlank { "geo" },
                    platform = jsonStr(inner, "platform").ifBlank { "web" },
                    text = text.take(2000),
                    timestampMs = ts,
                    outgoing = false,
                ),
            )
            onStateUpdated?.invoke()
        }
    }

    private fun appendMessage(hash: String, msg: DesktopGeoMessage) {
        val list = messages.computeIfAbsent(hash) { CopyOnWriteArrayList() }
        list.add(msg)
        while (list.size > 120) list.removeAt(0)
    }

    private fun jsonStr(json: String, key: String): String {
        val m = Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return ""
        val raw = m.groupValues[1]
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val n = raw[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    else -> sb.append(n)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    companion object {
        const val DEFAULT_RELAY_URL = "https://ntfy.sh"
        const val TOPIC_PREFIX = "kiradrop-geo-"
    }
}
