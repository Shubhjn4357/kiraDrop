package com.emptysol.kiradrop.shared.model

enum class AppTab(val label: String) {
    RECEIVE("Receive"),
    SEND("Send"),
    MESH("Mesh"),
    SETTINGS("Settings"),
}

enum class ThemePreference(val label: String) {
    DARK("Espresso Dark"),
    LIGHT("Warm Ivory"),
    SYSTEM("System"),
}

enum class AccentPalette(val label: String) {
    AMBER("Amber Gold"),
    TEAL("Cyber Teal"),
    OCEAN("Deep Ocean"),
    EMERALD("Emerald"),
    VIOLET("Soft Violet"),
}

enum class DevicePlatform(val protocolValue: String, val displayLabel: String) {
    MOBILE("mobile", "Android / iOS Phone"),
    TABLET("mobile", "Tablet / iPad"),
    DESKTOP("desktop", "Windows / macOS / Linux"),
    WEB("web", "WebAssembly App"),
    HEADLESS("headless", "Node / Server");

    companion object {
        fun fromProtocol(value: String?, model: String? = null): DevicePlatform {
            val lowerModel = model.orEmpty().lowercase()
            return when (value?.lowercase()) {
                "web" -> WEB
                "desktop" -> DESKTOP
                "headless" -> HEADLESS
                "mobile" -> if ("tab" in lowerModel || "ipad" in lowerModel) TABLET else MOBILE
                else -> when {
                    "win" in lowerModel || "mac" in lowerModel || "linux" in lowerModel -> DESKTOP
                    "web" in lowerModel || "wasm" in lowerModel || "browser" in lowerModel -> WEB
                    else -> MOBILE
                }
            }
        }
    }
}

enum class DiscoveryChannel(val label: String) {
    MULTICAST("LocalSend v2"),
    NSD("mDNS / Bonjour"),
    HTTP_REGISTER("LAN Direct"),
    SUBNET_SCAN("Subnet Scan"),
    MANUAL("Smart Connect"),
    WEBRTC_ROOM("P2P Room"),
}

data class PeerDevice(
    val id: String,
    val alias: String,
    val ip: String,
    val port: Int,
    val protocol: String = "http",
    val deviceModel: String = "kiraDrop Node",
    val deviceType: DevicePlatform = DevicePlatform.MOBILE,
    val fingerprint: String = "",
    val channel: DiscoveryChannel = DiscoveryChannel.MULTICAST,
    val lastSeenMs: Long = 0L,
    val supportsDownload: Boolean = true,
    val meshPublicKey: String = "",
    val isTrusted: Boolean = false,
    val latencyMs: Int = 0,
) {
    val baseUrl: String get() = "$protocol://$ip:$port"
}

enum class QueuedItemKind {
    FILE,
    TEXT,
}

data class QueuedItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String = "application/octet-stream",
    val kind: QueuedItemKind = QueuedItemKind.FILE,
    val localPath: String = "",
    val textPayload: String? = null,
    val webBytes: ByteArray? = null,
)

data class IncomingFileMeta(
    val id: String,
    val fileName: String,
    val size: Long,
    val mimeType: String = "application/octet-stream",
    val sha256: String? = null,
    val preview: String? = null,
)

data class IncomingTransferRequest(
    val sessionId: String,
    val senderAlias: String,
    val senderIp: String,
    val senderModel: String,
    val senderPlatform: DevicePlatform,
    val senderFingerprint: String,
    val files: List<IncomingFileMeta>,
    val totalBytes: Long,
)

enum class TransferDirection {
    SEND,
    RECEIVE,
}

enum class TransferStatus {
    PENDING_APPROVAL,
    IN_PROGRESS,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class ActiveTransfer(
    val id: String,
    val sessionId: String,
    val fileId: String,
    val fileName: String,
    val peerAlias: String,
    val peerIp: String,
    val direction: TransferDirection,
    val totalBytes: Long,
    val transferredBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: TransferStatus = TransferStatus.IN_PROGRESS,
    val savedPath: String = "",
    val isEncrypted: Boolean = false,
    val errorMessage: String? = null,
    val startedAtMs: Long = 0L,
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 1f else (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class TransferHistoryRecord(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val peerAlias: String,
    val direction: TransferDirection,
    val status: TransferStatus,
    val savedPath: String = "",
    val timestampMs: Long = 0L,
)

data class MeshMessage(
    val msgId: String,
    val senderAlias: String,
    val senderFingerprint: String,
    val senderIp: String = "",
    val text: String,
    val timestampMs: Long = 0L,
    val isOutgoing: Boolean = false,
    val targetFingerprint: String = "",
    val isEncrypted: Boolean = false,
    val channelName: String = "",
    val hopCount: Int = 0,
)

data class GeoChannelState(
    val geohash: String,
    val status: String = "CONNECTING",
    val messages: List<MeshMessage> = emptyList(),
)

data class AppSettings(
    val deviceAlias: String = "kiraDrop Device",
    val shortTag: String = "#KIRA",
    val port: Int = 53317,
    val quickSave: Boolean = false,
    val receivePin: String = "",
    val themePreference: ThemePreference = ThemePreference.DARK,
    val accentPalette: AccentPalette = AccentPalette.AMBER,
    val animationsEnabled: Boolean = true,
    val geohashRelayUrl: String = "https://ntfy.sh",
    val saveFolder: String = "",
    val autoCheckUpdates: Boolean = true,
    val repoSlug: String = "Shubhjn4357/kiradrop",
    val webPortalEnabled: Boolean = true,
)

data class UpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseName: String,
    val releaseNotes: String = "",
    val htmlUrl: String,
    val assetName: String,
    val assetUrl: String,
    val assetSizeBytes: Long,
    val sha256Url: String = "",
    val isUpdateAvailable: Boolean,
)

data class QrMatrix(
    val size: Int,
    val modules: BooleanArray,
) {
    fun get(x: Int, y: Int): Boolean = modules[y * size + x]
}

sealed interface SendOutcome {
    data class Success(val count: Int) : SendOutcome
    data class PinRequired(val peer: PeerDevice) : SendOutcome
    data class Failed(val message: String) : SendOutcome
}

enum class CallKind {
    AUDIO,
    VIDEO,
}

enum class CallPhase {
    IDLE,
    OUTGOING,
    INCOMING,
    CONNECTING,
    CONNECTED,
    ENDED,
}

data class KmpCallState(
    val callId: String = "",
    val peerAlias: String = "",
    val peerFingerprint: String = "",
    val peerIp: String = "",
    val kind: CallKind = CallKind.AUDIO,
    val phase: CallPhase = CallPhase.IDLE,
    val muted: Boolean = false,
    val videoEnabled: Boolean = false,
    val startedAtMs: Long = 0L,
    val statusNote: String = "",
)

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble()
    var i = 0
    while (v >= 1024.0 && i < units.lastIndex) {
        v /= 1024.0
        i++
    }
    val rounded = ((v * 10.0).toLong()) / 10.0
    val str = if (i == 0 || rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    return "$str ${units[i]}"
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0L) return "0 B/s"
    return "${formatBytes(bytesPerSec)}/s"
}
