package com.example.core.model

import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.DiscoveryChannel
import java.util.UUID

enum class ThemePreference(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System"),
}

enum class AccentPalette(val label: String) {
    SYSTEM("System"),
    AMBER("Amber"),
    TEAL("Teal"),
    OCEAN("Ocean"),
    EMERALD("Emerald"),
    VIOLET("Violet"),
}

enum class SendMode(val label: String) {
    SINGLE("Single recipient"),
    MULTIPLE("Multiple recipients"),
    VIA_LINK("Send via link"),
}

enum class AppLanguage(val code: String, val label: String) {
    SYSTEM("system", "System"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
}

enum class ReceiveChime(val label: String) {
    CRYSTAL("Crystal"),
    PULSE("Pulse"),
    SOFT_BELL("Soft Bell"),
    RETRO_PING("Retro Ping"),
    SILENT("Silent"),
}

enum class VisibilityTimerOption(val minutes: Int, val label: String) {
    ALWAYS(0, "Always on"),
    FIVE_MIN(5, "5 min"),
    TEN_MIN(10, "10 min"),
    THIRTY_MIN(30, "30 min"),
}

enum class EphemeralTimer(val seconds: Long, val label: String) {
    OFF(0L, "Off"),
    ONE_HOUR(3600L, "1 hour"),
    ONE_DAY(86400L, "24 hours"),
    BURN_AFTER_READ(-1L, "Burn"),
}

enum class VaultBackupSchedule(val intervalHours: Long, val label: String) {
    OFF(0L, "Off"),
    DAILY(24L, "Daily"),
    WEEKLY(168L, "Weekly"),
}

data class MeshChatMessage(
    val msgId: String,
    val senderAlias: String,
    val senderFingerprint: String,
    val senderIp: String,
    val text: String,
    val timestampMs: Long,
    val hopCount: Int = 0,
    val isOutgoing: Boolean = false,
    val targetFingerprint: String = "", // empty = all-mesh broadcast
    val isEncrypted: Boolean = false,
    val isPending: Boolean = false,
    val attachmentType: String = "", // "", "VOICE", "IMAGE"
    val attachmentPath: String = "",
    val attachmentDurationSec: Int = 0,
    val expiresAtMs: Long = 0L,
    val burnAfterRead: Boolean = false,
)

data class FluxSettings(
    val deviceAlias: String = "Pulse Node",
    val deviceType: DevicePlatform = DevicePlatform.MOBILE,
    val port: Int = 53317,
    val multicastAddress: String = "224.0.0.167",
    val useHttps: Boolean = false,
    val quickSave: Boolean = true,
    val quickSaveFavourites: Boolean = false,
    val requirePin: Boolean = false,
    val receivePin: String = "",
    val destinationLabel: String = "(Downloads)",
    val customDestinationUri: String = "",
    val saveMediaToGallery: Boolean = true,
    val autoFinish: Boolean = false,
    val saveToHistory: Boolean = true,
    val verifyChecksums: Boolean = true,
    val shareViaLinkAutoAccept: Boolean = false,
    val createChecksums: Boolean = false,
    val animationsEnabled: Boolean = true,
    val soundFeedbackEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val autoCaptureSignals: Boolean = true,
    val webPortalEnabled: Boolean = true,
    val parallelStreams: Int = 3,
    val advancedSettingsVisible: Boolean = true,
    val themePreference: ThemePreference = ThemePreference.DARK,
    val accentPalette: AccentPalette = AccentPalette.AMBER,
    val sendMode: SendMode = SendMode.SINGLE,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val receiveChime: ReceiveChime = ReceiveChime.CRYSTAL,
    val visibilityTimerMinutes: Int = 0,
    val autoCleanupTempZips: Boolean = true,
    val sharedClipboardSync: Boolean = false,
    val bleDiscoveryEnabled: Boolean = false,
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val vaultBackupSchedule: VaultBackupSchedule = VaultBackupSchedule.OFF,
    val vaultBackupTargetFp: String = "",
    val vaultBackupTargetAlias: String = "",
    val vaultBackupTargetUrl: String = "",
    val vaultBackupLastMs: Long = 0L,
    val onboardingCompleted: Boolean = false,
) {
    val shortTag: String
        get() = "#${(deviceAlias.hashCode().let { if (it < 0) -it else it } % 9) + 1}"
}

data class PeerDevice(
    val id: String,
    val alias: String,
    val ip: String,
    val port: Int,
    val protocol: String = "http",
    val deviceModel: String = "Unknown Device",
    val deviceType: DevicePlatform = DevicePlatform.MOBILE,
    val fingerprint: String = "",
    val channel: DiscoveryChannel = DiscoveryChannel.MULTICAST,
    val version: String = "2.0",
    val lastSeenMs: Long = System.currentTimeMillis(),
    val isTrusted: Boolean = false,
    val supportsDownload: Boolean = false,
    val meshPublicKey: String = "",
    val latencyMs: Int = -1,
) {
    val baseUrl: String get() = "$protocol://$ip:$port"
    val shortTag: String
        get() = "#${(fingerprint.ifBlank { ip }.hashCode().let { if (it < 0) -it else it } % 999)}"
    val shortFingerprint: String
        get() = if (fingerprint.length > 12) "${fingerprint.take(6)}…${fingerprint.takeLast(4)}" else fingerprint.ifBlank { "local" }
}

enum class QueuedItemKind {
    FILE,
    TEXT,
}

data class QueuedItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val kind: QueuedItemKind = QueuedItemKind.FILE,
    val uriString: String? = null,
    val textPayload: String? = null,
    val sha256: String? = null,
)

enum class TransferDirection { SEND, RECEIVE }

enum class TransferStatus {
    PENDING_APPROVAL,
    IN_PROGRESS,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
    DECLINED,
    PIN_REQUIRED,
}

data class ActiveTransfer(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String = "",
    val fileId: String = "",
    val fileName: String,
    val mimeType: String,
    val peerAlias: String,
    val peerIp: String,
    val direction: TransferDirection,
    val totalBytes: Long,
    val transferredBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val status: TransferStatus = TransferStatus.IN_PROGRESS,
    val errorMessage: String? = null,
    val localUri: String? = null,
    val sha256: String? = null,
    val isEncrypted: Boolean = false,
    val startedAtMs: Long = System.currentTimeMillis(),
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

data class IncomingTransferRequest(
    val sessionId: String,
    val senderAlias: String,
    val senderIp: String,
    val senderModel: String,
    val senderPlatform: DevicePlatform,
    val senderFingerprint: String,
    val files: List<IncomingFileMeta>,
    val totalBytes: Long,
    val receivedAtMs: Long = System.currentTimeMillis(),
)

data class IncomingFileMeta(
    val id: String,
    val fileName: String,
    val size: Long,
    val mimeType: String,
    val sha256: String? = null,
    val preview: String? = null,
)

fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}

fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"
