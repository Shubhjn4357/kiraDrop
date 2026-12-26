package com.example.core.call

import org.json.JSONObject
import java.util.UUID

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    CONNECTED,
    ERROR,
}

enum class CallTransport {
    LAN_MESH,
    ONLINE_RELAY,
}

data class CallSignal(
    val id: String = UUID.randomUUID().toString(),
    val callId: String,
    val kind: String, // offer | answer | ice | hangup | reject | busy
    val callType: String = "video", // video | audio
    val from: String = "kiraDrop",
    val fp: String = "",
    val targetFp: String = "",
    val platform: String = "android",
    val sdp: String = "",
    val candidate: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    fun toJson(): String = JSONObject().apply {
        put("v", 1)
        put("id", id)
        put("callId", callId)
        put("kind", kind)
        put("callType", callType)
        put("from", from.take(32))
        put("fp", fp.take(16))
        if (targetFp.isNotBlank()) put("targetFp", targetFp)
        put("platform", platform)
        if (sdp.isNotBlank()) put("sdp", sdp)
        if (candidate.isNotBlank()) {
            put("candidate", candidate)
            put("sdpMid", sdpMid)
            put("sdpMLineIndex", sdpMLineIndex)
        }
        put("ts", timestampMs)
    }.toString()

    companion object {
        fun fromJson(raw: String): CallSignal? = runCatching {
            val o = JSONObject(raw)
            val callId = o.optString("callId").trim()
            val kind = o.optString("kind").trim()
            if (callId.isBlank() || kind.isBlank()) return null
            CallSignal(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                callId = callId,
                kind = kind,
                callType = o.optString("callType", "video").let { if (it == "audio") "audio" else "video" },
                from = o.optString("from", "Peer").take(32),
                fp = o.optString("fp", "").take(16),
                targetFp = o.optString("targetFp", ""),
                platform = o.optString("platform", "web"),
                sdp = o.optString("sdp", ""),
                candidate = o.optString("candidate", ""),
                sdpMid = o.optString("sdpMid", ""),
                sdpMLineIndex = o.optInt("sdpMLineIndex", 0),
                timestampMs = o.optLong("ts", System.currentTimeMillis()),
            )
        }.getOrNull()

        fun sanitizeRoom(raw: String): String =
            raw.trim().lowercase()
                .removePrefix("#")
                .removePrefix("geo_")
                .replace(Regex("[^a-z0-9_-]"), "")
                .take(24)
    }
}

data class CallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callId: String = "",
    val peerAlias: String = "",
    val peerFingerprint: String = "",
    val peerPlatform: String = "",
    val roomOrChannel: String = "",
    val transport: CallTransport = CallTransport.LAN_MESH,
    val isVideo: Boolean = true,
    val isMuted: Boolean = false,
    val isCameraOff: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val hasLocalVideo: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val durationSec: Int = 0,
    val statusText: String = "",
)
