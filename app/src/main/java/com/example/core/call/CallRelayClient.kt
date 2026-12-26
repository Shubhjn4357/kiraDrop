package com.example.core.call

import com.example.core.geo.GeohashRelayManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lightweight HTTPS/WSS signaling relay for online 1-to-1 WebRTC calls
 * (compatible byte-for-byte with cross-platform/web-pwa/video-call.js).
 * Topic: kiradrop-call-<sanitizedRoomOrGeohash>
 */
class CallRelayClient(
    private val selfFpShort: () -> String,
    private val onSignalReceived: (room: String, signal: CallSignal) -> Unit,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val seenIds = ConcurrentHashMap.newKeySet<String>()
    private var activeRoom: String = ""
    private var activeSocket: WebSocket? = null

    @Volatile
    var relayBaseUrl: String = GeohashRelayManager.DEFAULT_RELAY_URL

    fun listenRoom(rawRoom: String) {
        val room = CallSignal.sanitizeRoom(rawRoom)
        if (room.length < 3) return
        if (activeRoom == room && activeSocket != null) return
        stopListening()
        activeRoom = room
        val base = GeohashRelayManager.sanitizeRelayBaseUrl(relayBaseUrl)
        val wsBase = base.replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "wss://")
        val wsUrl = "$wsBase/$TOPIC_PREFIX$room/ws"
        val req = Request.Builder()
            .url(wsUrl)
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()
        activeSocket = client.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        val env = JSONObject(text)
                        if (env.optString("event") != "message") return
                        val raw = env.optString("message").trim()
                        if (!raw.startsWith("{")) return
                        val sig = CallSignal.fromJson(raw) ?: return
                        if (!seenIds.add(sig.id)) return
                        if (seenIds.size > 500) seenIds.clear()
                        if (sig.fp.isNotBlank() && sig.fp == selfFpShort().take(12)) return
                        onSignalReceived(room, sig)
                    }
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (activeSocket === webSocket) activeSocket = null
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (activeSocket === webSocket) activeSocket = null
                }
            },
        )
    }

    fun sendSignal(rawRoom: String, signal: CallSignal): Result<Unit> = runCatching {
        val room = CallSignal.sanitizeRoom(rawRoom)
        if (room.length < 3) throw IllegalArgumentException("Invalid call room code.")
        seenIds.add(signal.id)
        val base = GeohashRelayManager.sanitizeRelayBaseUrl(relayBaseUrl)
        val req = Request.Builder()
            .url("$base/$TOPIC_PREFIX$room")
            .post(signal.toJson().toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .header("User-Agent", "kiraDrop-Android/2.0")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Relay returned HTTP ${resp.code}")
        }
    }

    fun stopListening() {
        activeSocket?.close(1000, "Call listener closed")
        activeSocket = null
        activeRoom = ""
    }

    companion object {
        const val TOPIC_PREFIX = "kiradrop-call-"
    }
}
