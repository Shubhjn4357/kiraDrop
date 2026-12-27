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

enum class DuplicateFileAction(val label: String) {
    KEEP_BOTH("Keep both"),
    SKIP("Skip duplicates"),
    REPLACE("Replace older"),
}

enum class BandwidthCapOption(val mbps: Int, val label: String) {
    UNLIMITED(0, "Unlimited"),
    MB_5(5, "5 MB/s"),
    MB_15(15, "15 MB/s"),
    MB_40(40, "40 MB/s"),
}

enum class HistoryRetentionOption(val days: Int, val label: String) {
    NEVER(0, "Keep forever"),
    DAYS_7(7, "7 days"),
    DAYS_30(30, "30 days"),
    DAYS_90(90, "90 days"),
}

enum class AppLockTimeoutOption(val seconds: Int, val label: String) {
    IMMEDIATE(0, "Immediately"),
    SEC_30(30, "30 sec"),
    MIN_1(60, "1 min"),
    MIN_5(300, "5 min"),
}

enum class AutoSortMode(val label: String) {
    OFF("Single folder"),
    BY_TYPE("By file type"),
    BY_SENDER("By sender"),
}

enum class SoundTheme(val label: String) {
    CLASSIC("Classic"),
    SOFT("Soft"),
    SCI_FI("Sci-Fi"),
    RETRO("Retro"),
}

enum class SplitChunkOption(val sizeMb: Int, val label: String) {
    OFF(0, "Off"),
    MB_25(25, "25 MB parts"),
    MB_50(50, "50 MB parts"),
    MB_100(100, "100 MB parts"),
    MB_250(250, "250 MB parts"),
}

data class QuickSnippet(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val body: String,
)

data class PeerCustomLabel(
    val nickname: String = "",
    val emoji: String = "",
    val pinned: Boolean = false,
    val autoAcceptOverride: Boolean? = null,
    val bypassQuietHours: Boolean = false,
)

data class ScheduledDrop(
    val id: String = UUID.randomUUID().toString(),
    val peerFingerprint: String,
    val peerAlias: String,
    val peerIp: String,
    val peerPort: Int = 53317,
    val items: List<QueuedItem>,
    val triggerAtMs: Long = 0L,
    val sendWhenOnline: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class ExpiringShareLink(
    val token: String,
    val label: String,
    val items: List<QueuedItem>,
    val maxDownloads: Int = 1, // 0 = unlimited
    val downloadsUsed: Int = 0,
    val expiresAtMs: Long,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= expiresAtMs || (maxDownloads > 0 && downloadsUsed >= maxDownloads)
}

data class FailedTransferBatch(
    val id: String = UUID.randomUUID().toString(),
    val peer: PeerDevice,
    val items: List<QueuedItem>,
    val errorMessage: String,
    val failedAtMs: Long = System.currentTimeMillis(),
)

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
    val channelName: String = "",
)

data class FluxSettings(
    val deviceAlias: String = "kiraDrop",
    val deviceType: DevicePlatform = DevicePlatform.MOBILE,
    val port: Int = 53317,
    val multicastAddress: String = "224.0.0.167",
    val useHttps: Boolean = false,
    val quickSave: Boolean = false,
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
    val duplicateGuardAction: DuplicateFileAction = DuplicateFileAction.KEEP_BOTH,
    val bandwidthCapMbps: Int = 0,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursEndHour: Int = 7,
    val historyRetentionDays: Int = 0,
    val sharedFolderEnabled: Boolean = false,
    val sharedFolderUri: String = "",
    val sharedFolderLabel: String = "",
    val vaultBiometricEnabled: Boolean = false,
    val peerCustomLabelsJson: String = "{}",
    val appLockEnabled: Boolean = false,
    val appLockPinHash: String = "",
    val appLockPinSalt: String = "",
    val appLockBiometricEnabled: Boolean = true,
    val appLockTimeoutSeconds: Int = 0,
    val scheduledDropsJson: String = "[]",
    val pinnedMeshMsgIdsJson: String = "[]",
    val autoSortMode: AutoSortMode = AutoSortMode.OFF,
    val savedSnippetsJson: String = "[]",
    val selfDestructTargetsJson: String = "{}",
    val soundTheme: SoundTheme = SoundTheme.CLASSIC,
    val splitChunkMb: Int = 0,
    val watchFolderEnabled: Boolean = false,
    val watchFolderUri: String = "",
    val watchFolderLabel: String = "",
    val watchFolderTargetFp: String = "",
    val watchFolderTargetAlias: String = "",
    val watchFolderTargetIp: String = "",
    val watchFolderTargetPort: Int = 53317,
    val watchFolderSeenJson: String = "[]",
    val walkieAutoPlay: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val updateRepoSlug: String = com.example.core.protocol.FluxProtocol.DEFAULT_GITHUB_REPO,
    val skippedUpdateVersion: String = "",
    val lastUpdateCheckMs: Long = 0L,
    val geohashRelayUrl: String = com.example.core.geo.GeohashRelayManager.DEFAULT_RELAY_URL,
    val onboardingCompleted: Boolean = false,
) {
    val shortTag: String
        get() = "#${(deviceAlias.hashCode().let { if (it < 0) -it else it } % 9) + 1}"

    fun isInQuietHours(currentHour24: Int): Boolean {
        if (!quietHoursEnabled) return false
        val start = quietHoursStartHour.coerceIn(0, 23)
        val end = quietHoursEndHour.coerceIn(0, 23)
        return if (start <= end) {
            currentHour24 in start until end
        } else {
            currentHour24 >= start || currentHour24 < end
        }
    }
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
