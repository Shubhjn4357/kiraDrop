package com.example.core.geo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class GeohashRelayMessage(
    val id: String,
    val geohash: String,
    val senderAlias: String,
    val senderFp: String,
    val platform: String,
    val text: String,
    val timestampMs: Long,
)

enum class RelayConnState {
    OFFLINE,
    CONNECTING,
    CONNECTED,
    ERROR,
}

/**
 * Connects Android Mesh Chat's Online Geohash Channels to public HTTPS/WSS relays
 * (default: open-source ntfy.sh; user-editable to any self-hosted HTTPS relay).
 * Uses OkHttp WebSocket for instant receive and HTTPS POST for publish.
 * Never transmits exact GPS coordinates — only the coarse geohash topic tag.
 */
class GeohashRelayManager(
    private val selfFingerprintShort: () -> String,
    private val onMessageReceived: (GeohashRelayMessage) -> Unit,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSocket streams
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val sockets = ConcurrentHashMap<String, WebSocket>()
    private val seenIds = ConcurrentHashMap.newKeySet<String>()

    private val _connectionStates = MutableStateFlow<Map<String, RelayConnState>>(emptyMap())
    val connectionStates: StateFlow<Map<String, RelayConnState>> = _connectionStates.asStateFlow()

    @Volatile
    var relayBaseUrl: String = DEFAULT_RELAY_URL
        private set

    fun updateRelayBaseUrl(rawUrl: String): String {
        val clean = sanitizeRelayBaseUrl(rawUrl)
        relayBaseUrl = clean
        val activeHashes = sockets.keys.toList()
        if (activeHashes.isNotEmpty()) {
            disconnectAll()
            activeHashes.forEach { subscribe(it) }
        }
        return clean
    }

    fun subscribe(rawGeohash: String) {
        val hash = Geohash.normalize(rawGeohash)
        if (!Geohash.isValid(hash)) return
        if (sockets.containsKey(hash)) return

        val base = sanitizeRelayBaseUrl(relayBaseUrl)
        val wsBase = base.replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "wss://")
        val topic = Geohash.topicFor(hash)
        val wsUrl = "$wsBase/$topic/ws"

        setConnState(hash, RelayConnState.CONNECTING)
        val request = Request.Builder()
            .url(wsUrl)
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()

        val ws = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    setConnState(hash, RelayConnState.CONNECTED)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingFrame(hash, text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    sockets.remove(hash)
                    setConnState(hash, RelayConnState.OFFLINE)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    sockets.remove(hash)
                    setConnState(hash, RelayConnState.ERROR)
                }
            },
        )
        sockets[hash] = ws
    }

    fun unsubscribe(rawGeohash: String) {
        val hash = Geohash.normalize(rawGeohash)
        sockets.remove(hash)?.close(1000, "Channel left")
        _connectionStates.value = _connectionStates.value - hash
    }

    fun disconnectAll() {
        sockets.values.forEach { runCatching { it.close(1000, "Shutdown") } }
        sockets.clear()
        _connectionStates.value = emptyMap()
    }

    fun publish(
        rawGeohash: String,
        senderAlias: String,
        text: String,
        msgId: String = UUID.randomUUID().toString(),
    ): Result<String> = runCatching {
        val hash = Geohash.normalize(rawGeohash)
        if (!Geohash.isValid(hash)) throw IllegalArgumentException("Invalid geohash channel.")
        val cleanText = text.trim()
        if (cleanText.isEmpty()) throw IllegalArgumentException("Message is empty.")

        seenIds.add(msgId)
        val payload = JSONObject().apply {
            put("v", 1)
            put("id", msgId)
            put("from", senderAlias.trim().ifBlank { "kiraDrop" }.take(32))
            put("fp", selfFingerprintShort().take(12))
            put("platform", "android")
            put("geo", hash)
            put("text", cleanText.take(2000))
            put("ts", System.currentTimeMillis())
        }.toString()

        val url = "${sanitizeRelayBaseUrl(relayBaseUrl)}/${Geohash.topicFor(hash)}"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Relay returned HTTP ${resp.code}")
        }
        msgId
    }

    private fun handleIncomingFrame(expectedHash: String, frame: String) {
        runCatching {
            val env = JSONObject(frame)
            if (env.optString("event") != "message") return
            val rawMsg = env.optString("message").trim()
            if (rawMsg.isEmpty()) return

            val inner = if (rawMsg.startsWith("{")) JSONObject(rawMsg) else return
            val id = inner.optString("id").ifBlank { env.optString("id") }
            if (id.isBlank() || !seenIds.add(id)) return
            if (seenIds.size > 1000) seenIds.clear()

            val fp = inner.optString("fp").trim()
            if (fp.isNotBlank() && fp == selfFingerprintShort().take(12)) return

            val text = inner.optString("text").trim()
            if (text.isEmpty()) return

            val msg = GeohashRelayMessage(
                id = id,
                geohash = Geohash.normalize(inner.optString("geo").ifBlank { expectedHash }),
                senderAlias = inner.optString("from").ifBlank { "Nearby" }.take(32),
                senderFp = fp.ifBlank { "geo" },
                platform = inner.optString("platform").ifBlank { "web" },
                text = text.take(2000),
                timestampMs = inner.optLong("ts", System.currentTimeMillis()),
            )
            onMessageReceived(msg)
        }
    }

    private fun setConnState(hash: String, state: RelayConnState) {
        _connectionStates.value = _connectionStates.value + (hash to state)
    }

    companion object {
        const val DEFAULT_RELAY_URL = "https://ntfy.sh"

        fun sanitizeRelayBaseUrl(raw: String?): String {
            val trimmed = raw.orEmpty().trim().trimEnd('/')
            return if (trimmed.startsWith("https://", ignoreCase = true) && !trimmed.contains(" ")) {
                trimmed
            } else {
                DEFAULT_RELAY_URL
            }
        }
    }
}
