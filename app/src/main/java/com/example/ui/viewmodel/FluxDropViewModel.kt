package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.feedback.FeedbackCue
import com.example.core.feedback.FeedbackManager
import com.example.core.files.FileUtils
import com.example.core.files.FolderZipHelper
import com.example.core.files.HistoryCodec
import com.example.core.media.OfflineSpeechTranscriber
import com.example.core.media.VoiceNoteManager
import com.example.core.model.AccentPalette
import com.example.core.model.ActiveTransfer
import com.example.core.model.AppLanguage
import com.example.core.model.AutoSortMode
import com.example.core.model.DuplicateFileAction
import com.example.core.model.EphemeralTimer
import com.example.core.model.ExpiringShareLink
import com.example.core.model.FailedTransferBatch
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.PeerCustomLabel
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.QuickSnippet
import com.example.core.model.ReceiveChime
import com.example.core.model.ScheduledDrop
import com.example.core.model.SendMode
import com.example.core.model.SoundTheme
import com.example.core.model.ThemePreference
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.model.VaultBackupSchedule
import com.example.core.model.formatBytes
import com.example.core.network.BleMeshBeacon
import com.example.core.network.DiscoveryEngine
import com.example.core.network.FluxDropServer
import com.example.core.network.LocalNetworkAccess
import com.example.core.network.MeshChatEngine
import com.example.core.network.SendOutcome
import com.example.core.network.TransferClient
import com.example.core.network.WebRtcDataDropManager
import com.example.core.network.WifiDirectGroupState
import com.example.core.network.WifiDirectManager
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.FluxProtocol
import com.example.core.protocol.PairingLinkParser
import com.example.core.update.AppUpdateChecker
import com.example.core.update.InstallLaunchResult
import com.example.core.update.ReleaseUpdateInfo
import com.example.core.update.UpdateUiState
import com.example.core.security.EncryptedVaultManager
import com.example.core.security.MeshCrypto
import com.example.core.security.TlsIdentityManager
import com.example.core.security.VaultBackupArchive
import com.example.core.security.VaultBackupScheduler
import com.example.core.security.VaultItem
import com.example.core.service.ReceiveModeBus
import com.example.core.service.ReceiveQuickTileService
import com.example.core.service.ReceiveWidgetProvider
import com.example.core.service.ShareShortcutHelper
import com.example.core.service.TransferController
import com.example.core.service.TransferForegroundService
import com.example.data.ClipboardSnippetEntity
import com.example.data.FluxDatabase
import com.example.data.MeshChannelEntity
import com.example.data.MeshMessageEntity
import com.example.data.PeerPreferenceEntity
import com.example.data.PendingMeshPacketEntity
import com.example.data.SettingsRepository
import com.example.data.TransferHistoryRepository
import com.example.data.TransferRecordEntity
import com.example.data.TrustedPeerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class PreviewSourceBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

data class PreviewTarget(
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uriString: String? = null,
    val textContent: String? = null,
    val sha256: String? = null,
    val sourceBounds: PreviewSourceBounds? = null,
)

data class PinPromptState(
    val peer: PeerDevice,
    val items: List<QueuedItem>,
)

class FluxDropViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val historyRepo = TransferHistoryRepository(FluxDatabase.getInstance(application))
    val feedback = FeedbackManager(application)
    private val transferClient = TransferClient(application)
    private val meshCrypto = MeshCrypto(application)
    private val voiceNoteManager = VoiceNoteManager(application)
    private val speechTranscriber = OfflineSpeechTranscriber(application)
    private val vaultManager = EncryptedVaultManager(application)
    private val wifiDirectManager = WifiDirectManager(application) { ownerIp ->
        viewModelScope.launch(Dispatchers.IO) {
            _localIp.value = ownerIp
        }
        discoveryEngine.triggerRescan()
        showBanner("Wi-Fi Direct ready at $ownerIp")
    }

    val isRecordingVoice: StateFlow<Boolean> = voiceNoteManager.isRecording
    val playingVoicePath: StateFlow<String?> = voiceNoteManager.playingPath
    val voicePlaybackSpeed: StateFlow<Float> = voiceNoteManager.playbackSpeed

    data class ScheduledMeshMessage(
        val id: String = java.util.UUID.randomUUID().toString(),
        val text: String,
        val targetFingerprint: String,
        val channelName: String,
        val ephemeral: EphemeralTimer,
        val sendAtMs: Long,
        val label: String,
    )

    private val _scheduledMessages = MutableStateFlow<List<ScheduledMeshMessage>>(emptyList())
    val scheduledMessages: StateFlow<List<ScheduledMeshMessage>> = _scheduledMessages.asStateFlow()
    val isDictating: StateFlow<Boolean> = speechTranscriber.isListening
    val dictationPartial: StateFlow<String> = speechTranscriber.partialText
    val vaultItems: StateFlow<List<VaultItem>> = vaultManager.items
    val wifiDirectState: StateFlow<WifiDirectGroupState> = wifiDirectManager.groupState

    private val _fingerprint = MutableStateFlow("")
    val fingerprint: StateFlow<String> = _fingerprint.asStateFlow()

    private val _localIp = MutableStateFlow("")
    val localIp: StateFlow<String> = _localIp.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    val settings: StateFlow<FluxSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, FluxSettings())

    val history: StateFlow<List<TransferRecordEntity>> = historyRepo.history
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trustedPeers: StateFlow<List<TrustedPeerEntity>> = historyRepo.trustedPeers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val meshMessages: StateFlow<List<MeshMessageEntity>> = historyRepo.meshMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingMeshQueue: StateFlow<List<PendingMeshPacketEntity>> = historyRepo.pendingMeshQueue
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val peerPreferences: StateFlow<Map<String, PeerPreferenceEntity>> = historyRepo.peerPreferences
        .combine(_fingerprint) { list, _ -> list.associateBy { it.fingerprint } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val meshChannels: StateFlow<List<MeshChannelEntity>> = historyRepo.meshChannels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clipboardHistory: StateFlow<List<ClipboardSnippetEntity>> = historyRepo.clipboardHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @Volatile
    private var cachedPeerPrefs: Map<String, PeerPreferenceEntity> = emptyMap()

    @Volatile
    private var cachedMeshChannels: Map<String, MeshChannelEntity> = emptyMap()

    private val _selectedSwarmIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedSwarmIds: StateFlow<Set<String>> = _selectedSwarmIds.asStateFlow()

    private val _failedTransfers = MutableStateFlow<List<FailedTransferBatch>>(emptyList())
    val failedTransfers: StateFlow<List<FailedTransferBatch>> = _failedTransfers.asStateFlow()

    val peerCustomLabels: StateFlow<Map<String, PeerCustomLabel>> = settings
        .combine(_fingerprint) { s, _ -> settingsRepo.parsePeerLabels(s.peerCustomLabelsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val scheduledDrops: StateFlow<List<ScheduledDrop>> = settings
        .combine(_fingerprint) { s, _ -> settingsRepo.parseScheduledDrops(s.scheduledDropsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val pinnedMeshMsgIds: StateFlow<Set<String>> = settings
        .combine(_fingerprint) { s, _ -> settingsRepo.parsePinnedMeshMsgIds(s.pinnedMeshMsgIdsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val quickSnippets: StateFlow<List<QuickSnippet>> = settings
        .combine(_fingerprint) { s, _ -> settingsRepo.parseQuickSnippets(s.savedSnippetsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val selfDestructTargets: StateFlow<Map<Long, Long>> = settings
        .combine(_fingerprint) { s, _ -> settingsRepo.parseSelfDestructTargets(s.selfDestructTargetsJson) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _unreadMeshCount = MutableStateFlow(0)
    val unreadMeshCount: StateFlow<Int> = _unreadMeshCount.asStateFlow()

    private val _queuedItems = MutableStateFlow<List<QueuedItem>>(emptyList())
    val queuedItems: StateFlow<List<QueuedItem>> = _queuedItems.asStateFlow()

    private val _activeTransfers = MutableStateFlow<Map<String, ActiveTransfer>>(emptyMap())
    val activeTransfers: StateFlow<List<ActiveTransfer>> = _activeTransfers
        .combine(_fingerprint) { map, _ -> map.values.sortedByDescending { it.startedAtMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _speedHistory = MutableStateFlow<Map<String, List<Long>>>(emptyMap())
    val speedHistory: StateFlow<Map<String, List<Long>>> = _speedHistory.asStateFlow()

    private val _visibilityRemainingSec = MutableStateFlow(0)
    val visibilityRemainingSec: StateFlow<Int> = _visibilityRemainingSec.asStateFlow()
    private var visibilityJob: Job? = null

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _showUpdatePopup = MutableStateFlow(false)
    val showUpdatePopup: StateFlow<Boolean> = _showUpdatePopup.asStateFlow()

    private var updateJob: Job? = null

    private val geohashRelayManager = com.example.core.geo.GeohashRelayManager(
        selfFingerprintShort = { _fingerprint.value.take(12) },
        onMessageReceived = { incoming ->
            viewModelScope.launch(Dispatchers.IO) {
                val chName = com.example.core.geo.Geohash.channelNameFor(incoming.geohash)
                val inserted = historyRepo.insertMeshMessage(
                    MeshMessageEntity(
                        msgId = incoming.id,
                        senderAlias = "${incoming.senderAlias} (${incoming.platform})",
                        senderFingerprint = incoming.senderFp,
                        senderIp = "online-relay",
                        text = incoming.text,
                        timestampMs = incoming.timestampMs,
                        hopCount = 1,
                        isOutgoing = false,
                        targetFingerprint = "",
                        isEncrypted = false,
                        isPending = false,
                        channelName = chName,
                    ),
                )
                if (inserted) {
                    _unreadMeshCount.value = _unreadMeshCount.value + 1
                    val chMuted = meshChannels.value.firstOrNull { it.name == chName }?.isMuted == true
                    if (!chMuted && !isCurrentlyQuietHours()) {
                        feedback.play(FeedbackCue.MESH_MESSAGE)
                    }
                }
            }
        },
    )
    val geohashRelayStates: StateFlow<Map<String, com.example.core.geo.RelayConnState>> =
        geohashRelayManager.connectionStates

    val videoCallManager: com.example.core.call.VideoCallManager = com.example.core.call.VideoCallManager(
        context = application,
        selfAlias = { settings.value.deviceAlias.ifBlank { "kiraDrop" } },
        selfFp = { fingerprint.value },
        sendLanSignal = { targetFp, signalJson ->
            meshChatEngine.sendCallSignal(targetFp, signalJson)
        },
    )
    val callState: StateFlow<com.example.core.call.CallUiState> = videoCallManager.uiState
    val localVideoTrack = videoCallManager.localVideoTrack
    val remoteVideoTrack = videoCallManager.remoteVideoTrack

    val walkieLiveEngine = com.example.core.audio.WalkieTalkieLiveEngine(
        context = application,
        selfAlias = { settings.value.deviceAlias.ifBlank { "kiraDrop" } },
        selfFingerprint = { fingerprint.value },
        multicastGroup = { settings.value.multicastAddress.ifBlank { FluxProtocol.MULTICAST_GROUP } },
        peersProvider = { discoveryEngine.peers.value.values.toList() },
    )
    val walkieLiveState: StateFlow<com.example.core.audio.WalkieLiveUiState> = walkieLiveEngine.uiState
    private val _showWalkieScreen = MutableStateFlow(false)
    val showWalkieScreen: StateFlow<Boolean> = _showWalkieScreen.asStateFlow()
    private val _walkieTargetChannel = MutableStateFlow("")
    val walkieTargetChannel: StateFlow<String> = _walkieTargetChannel.asStateFlow()
    private val _walkieTargetFp = MutableStateFlow("")
    val walkieTargetFp: StateFlow<String> = _walkieTargetFp.asStateFlow()
    private val _walkieTargetLabel = MutableStateFlow("ALL")
    val walkieTargetLabel: StateFlow<String> = _walkieTargetLabel.asStateFlow()

    private val _previewTarget = MutableStateFlow<PreviewTarget?>(null)
    val previewTarget: StateFlow<PreviewTarget?> = _previewTarget.asStateFlow()

    private val _pinPrompt = MutableStateFlow<PinPromptState?>(null)
    val pinPrompt: StateFlow<PinPromptState?> = _pinPrompt.asStateFlow()

    private val _isAddingManualPeer = MutableStateFlow(false)
    val isAddingManualPeer: StateFlow<Boolean> = _isAddingManualPeer.asStateFlow()

    private val _isAutoScanning = MutableStateFlow(false)
    val isAutoScanning: StateFlow<Boolean> = _isAutoScanning.asStateFlow()
    private var autoScanJob: Job? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile
    private var lastKnownLanIps: List<String> = emptyList()

    private val _hasLocalNetworkPermission = MutableStateFlow(LocalNetworkAccess.isGranted(application))
    val hasLocalNetworkPermission: StateFlow<Boolean> = _hasLocalNetworkPermission.asStateFlow()

    private val _typingPeers = MutableStateFlow<Map<String, String>>(emptyMap())
    val typingPeers: StateFlow<Map<String, String>> = _typingPeers.asStateFlow()
    private val typingExpiryJobs = mutableMapOf<String, Job>()

    @Volatile
    private var cachedTrustedPeers: List<TrustedPeerEntity> = emptyList()

    private val bleBeacon = BleMeshBeacon(application) { _ ->
        // When a nearby kiraDrop BLE beacon appears, trigger a quick LAN rescan to auto-reconnect
        discoveryEngine.triggerRescan()
    }

    val bleNearbyCount: StateFlow<Int> = bleBeacon.nearbyCount
    val bleActive: StateFlow<Boolean> = bleBeacon.isActive

    private val discoveryEngine = DiscoveryEngine(
        context = application,
        meshPublicKeyProvider = { meshCrypto.publicKeyBase64 },
    ) { peer ->
        feedback.play(FeedbackCue.DISCOVER)
        flushOfflineQueueForPeer(peer)
        autoRetryFailedForPeer(peer)
        checkScheduledDropsForPeer(peer)
    }

    private val meshChatEngine = MeshChatEngine(
        meshCrypto = meshCrypto,
        peersProvider = { discoveryEngine.peers.value.values.toList() },
        onMessageReceived = { incoming ->
            viewModelScope.launch(Dispatchers.IO) {
                val inserted = historyRepo.insertMeshMessage(
                    MeshMessageEntity(
                        msgId = incoming.msgId,
                        senderAlias = incoming.senderAlias,
                        senderFingerprint = incoming.senderFingerprint,
                        senderIp = incoming.senderIp,
                        text = incoming.text,
                        timestampMs = incoming.timestampMs,
                        hopCount = incoming.hopCount,
                        isOutgoing = false,
                        targetFingerprint = incoming.targetFingerprint,
                        isEncrypted = incoming.isEncrypted,
                        isPending = false,
                        attachmentType = incoming.attachmentType,
                        attachmentPath = incoming.attachmentPath,
                        attachmentDurationSec = incoming.attachmentDurationSec,
                        expiresAtMs = incoming.expiresAtMs,
                        burnAfterRead = incoming.burnAfterRead,
                        channelName = incoming.channelName,
                    )
                )
                if (inserted) {
                    _unreadMeshCount.update { it + 1 }
                    val pref = cachedPeerPrefs[incoming.senderFingerprint]
                    val channelMuted = incoming.channelName.isNotBlank() &&
                        cachedMeshChannels[incoming.channelName]?.isMuted == true
                    val isMuted = pref?.isMuted == true || channelMuted || isCurrentlyQuietHours()
                    val overrideChime = pref?.chimeName?.takeIf { it.isNotBlank() }?.let { name ->
                        runCatching { ReceiveChime.valueOf(name) }.getOrNull()
                    }
                    feedback.playForPeer(
                        cue = FeedbackCue.MESH_MESSAGE,
                        isMuted = isMuted,
                        overrideChime = overrideChime,
                    )
                    if (settings.value.walkieAutoPlay && incoming.attachmentType == "VOICE" && incoming.attachmentPath.isNotBlank() && !isMuted) {
                        withContext(Dispatchers.Main) {
                            voiceNoteManager.togglePlayback(incoming.attachmentPath)
                        }
                    }
                }
            }
        },
        onClipboardReceived = { senderAlias, text ->
            val cb = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cb?.setPrimaryClip(android.content.ClipData.newPlainText("kiraDrop shared clipboard", text))
            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.addClipboardSnippet(text, senderAlias)
            }
            showBanner("Clipboard synced from $senderAlias")
        },
        onEnqueueOffline = { msgId, targetFp, rawJson ->
            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.enqueuePendingPacket(
                    PendingMeshPacketEntity(
                        msgId = msgId,
                        targetFingerprint = targetFp,
                        rawPacketJson = rawJson,
                    )
                )
                showBanner("Peer offline — queued for delivery when they reconnect")
            }
        },
        onSaveIncomingAttachment = { type, b64 ->
            voiceNoteManager.saveIncomingAttachment(type, b64)
        },
        onMessageDeleted = { targetMsgId, originFp ->
            viewModelScope.launch(Dispatchers.IO) {
                val existing = historyRepo.getMeshMessageById(targetMsgId) ?: return@launch
                if (existing.senderFingerprint.isNotBlank() && originFp == existing.senderFingerprint) {
                    voiceNoteManager.deleteAttachmentFile(existing.attachmentPath)
                    historyRepo.deleteMeshMessage(targetMsgId)
                }
            }
        },
        onMessageEdited = { targetMsgId, originFp, newText ->
            viewModelScope.launch(Dispatchers.IO) {
                val existing = historyRepo.getMeshMessageById(targetMsgId) ?: return@launch
                if (existing.senderFingerprint.isNotBlank() && originFp == existing.senderFingerprint) {
                    historyRepo.editMeshMessage(targetMsgId, newText)
                }
            }
        },
        onChannelCreated = { chName, creatorFp ->
            viewModelScope.launch(Dispatchers.IO) {
                if (!com.example.core.geo.Geohash.isGeohashChannel(chName)) {
                    historyRepo.createMeshChannel(chName, creatorFingerprint = creatorFp)
                }
            }
        },
        onChannelDeleted = { chName, originFp ->
            viewModelScope.launch(Dispatchers.IO) {
                val existing = historyRepo.getMeshChannelByName(chName) ?: return@launch
                if (existing.creatorFingerprint.isNotBlank() && originFp == existing.creatorFingerprint) {
                    historyRepo.deleteMeshChannel(chName)
                }
            }
        },
        onChannelTransferred = { chName, originFp, newOwnerFp ->
            viewModelScope.launch(Dispatchers.IO) {
                val existing = historyRepo.getMeshChannelByName(chName) ?: return@launch
                if (existing.creatorFingerprint.isNotBlank() && originFp == existing.creatorFingerprint) {
                    historyRepo.setMeshChannelCreator(chName, newOwnerFp)
                }
            }
        },
        onChannelModsUpdated = { chName, originFp, modsCsv ->
            viewModelScope.launch(Dispatchers.IO) {
                val existing = historyRepo.getMeshChannelByName(chName) ?: return@launch
                if (existing.creatorFingerprint.isNotBlank() && originFp == existing.creatorFingerprint) {
                    historyRepo.setMeshChannelModerators(chName, modsCsv)
                }
            }
        },
        onMessageReacted = { targetMsgId, emoji ->
            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.setMeshMessageReaction(targetMsgId, emoji)
            }
        },
        onTypingReceived = { senderFp, senderAlias, isTyping ->
            if (senderFp.isNotBlank()) {
                typingExpiryJobs[senderFp]?.cancel()
                if (isTyping) {
                    _typingPeers.update { it + (senderFp to senderAlias) }
                    typingExpiryJobs[senderFp] = viewModelScope.launch {
                        delay(4200L)
                        _typingPeers.update { it - senderFp }
                    }
                } else {
                    _typingPeers.update { it - senderFp }
                }
            }
        },
        onReadAckReceived = { targetMsgId ->
            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.markMeshMessageRead(targetMsgId)
            }
        },
        onCallSignalReceived = { _, signalJson ->
            videoCallManager.handleIncomingSignal(signalJson, com.example.core.call.CallTransport.LAN_MESH)
        },
    )

    private val server = FluxDropServer(
        context = application,
        onPeerRegistered = { peer -> discoveryEngine.registerExternalPeer(peer) },
        onIncomingPrompt = { handleIncomingPrompt() },
        onTransferUpdate = { transfer -> upsertActiveTransfer(transfer) },
        onTransferCompleted = { transfer, previewText ->
            upsertActiveTransfer(transfer)
            if (transfer.status == TransferStatus.COMPLETED) {
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Received ${transfer.fileName}")
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Failed receiving ${transfer.fileName}")
            }
            if (settings.value.saveToHistory) {
                recordHistory(transfer, DevicePlatform.MOBILE.displayLabel, previewText)
            }
        },
        onMeshChatPacket = { rawJson, senderIp ->
            meshChatEngine.handleIncomingPacket(rawJson, senderIp)
        },
        isTrustedAutoAccept = { fp -> cachedTrustedPeers.any { it.fingerprint == fp && it.autoAccept } },
        isTrustedPeer = { fp -> cachedTrustedPeers.any { it.fingerprint == fp } },
        meshPublicKeyProvider = { meshCrypto.publicKeyBase64 },
        onFindDuplicateUri = { sha256 ->
            historyRepo.findDuplicateBySha256(sha256)?.localUri
        },
        autoAcceptOverrideForPeer = { fp, ip ->
            val labels = peerCustomLabels.value
            val rule = (if (fp.isNotBlank()) labels[fp] else null) ?: labels[ip]
            rule?.autoAcceptOverride
        },
    )

    val expiringShareLinks: StateFlow<List<ExpiringShareLink>> = server.expiringLinks

    val discoveredPeers: StateFlow<List<PeerDevice>> = combine(
        discoveryEngine.peers,
        historyRepo.trustedPeers,
    ) { peerMap, trusted ->
        val trustedIds = trusted.map { it.fingerprint }.toSet()
        peerMap.values.map { p -> p.copy(isTrusted = p.fingerprint in trustedIds) }
            .sortedWith(compareByDescending<PeerDevice> { it.isTrusted }.thenByDescending { it.lastSeenMs })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val webRtcDataDropManager = WebRtcDataDropManager(
        context = application,
        settingsProvider = { settings.value },
        onPeerConnected = { peer ->
            discoveryEngine.registerExternalPeer(peer)
            feedback.play(FeedbackCue.DISCOVER)
        },
        onPeerDisconnected = { peerId ->
            discoveryEngine.removeExternalPeer(peerId)
        },
        onTransferUpdate = { transfer -> upsertActiveTransfer(transfer) },
        onTransferCompleted = { transfer, previewText ->
            upsertActiveTransfer(transfer)
            if (transfer.status == TransferStatus.COMPLETED) {
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Received ${transfer.fileName} via WebRTC")
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Failed receiving ${transfer.fileName}")
            }
            if (settings.value.saveToHistory) {
                recordHistory(transfer, DevicePlatform.WEB.displayLabel, previewText)
            }
        },
        onStatusMessage = { msg -> showBanner(msg) },
    )

    val isScanning: StateFlow<Boolean> = discoveryEngine.isScanning
    val isServerRunning: StateFlow<Boolean> = server.isRunning
    val activePort: StateFlow<Int> = server.activePort
    val serverError: StateFlow<String?> = server.serverError
    val pendingIncoming: StateFlow<List<IncomingTransferRequest>> = server.pendingRequests

    init {
        viewModelScope.launch {
            val initial = settingsRepo.settingsFlow.first()
            feedback.soundEnabled = initial.soundFeedbackEnabled
            feedback.hapticEnabled = initial.hapticFeedbackEnabled
            feedback.receiveChime = initial.receiveChime
            feedback.soundTheme = initial.soundTheme
            val fp = settingsRepo.getOrCreateFingerprint { TlsIdentityManager.generateDeviceFingerprint() }
            val resolvedIp = withContext(Dispatchers.IO) { TlsIdentityManager.primaryLocalIp() }
            _fingerprint.value = fp
            _localIp.value = resolvedIp
            _settingsLoaded.value = true

            if (initial.autoCleanupTempZips) {
                withContext(Dispatchers.IO) {
                    FileUtils.cleanupTempZips(getApplication())
                    vaultManager.clearTempShareCache()
                }
            }
            if (initial.historyRetentionDays > 0) {
                withContext(Dispatchers.IO) {
                    historyRepo.purgeHistoryOlderThanDays(initial.historyRetentionDays)
                }
            }
            if (initial.autoCheckUpdates && (initial.onboardingCompleted || com.example.core.util.DeviceFormFactor.isTelevision(getApplication()))) {
                val elapsed = System.currentTimeMillis() - initial.lastUpdateCheckMs
                if (elapsed > 6 * 60 * 60 * 1000L || initial.lastUpdateCheckMs == 0L) {
                    launch(Dispatchers.IO) {
                        delay(3_500L)
                        checkForAppUpdates(manual = false)
                    }
                }
            }

            geohashRelayManager.updateRelayBaseUrl(initial.geohashRelayUrl)
            videoCallManager.updateRelayBaseUrl(initial.geohashRelayUrl)
            launch(Dispatchers.IO) {
                delay(1_200L)
                historyRepo.meshChannels.first()
                    .filter { com.example.core.geo.Geohash.isGeohashChannel(it.name) }
                    .forEach { ch ->
                        val hash = com.example.core.geo.Geohash.displayHash(ch.name)
                        geohashRelayManager.subscribe(hash)
                        videoCallManager.listenOnlineRoom(hash)
                    }
            }

            lastKnownLanIps = withContext(Dispatchers.IO) { TlsIdentityManager.getLanIpCandidates() }
            registerLanNetworkWatcher()

            // Interface/Hotspot watcher (4s) + maintenance & quiet empty-peer discovery (12-16s)
            launch(Dispatchers.IO) {
                var tick = 0
                while (true) {
                    val currentLanIps = TlsIdentityManager.getLanIpCandidates()
                    val latestPrimary = currentLanIps.firstOrNull() ?: "127.0.0.1"
                    if (_localIp.value != latestPrimary) {
                        _localIp.value = latestPrimary
                    }
                    if (currentLanIps != lastKnownLanIps && currentLanIps.isNotEmpty()) {
                        lastKnownLanIps = currentLanIps
                        if (server.isRunning.value && _hasLocalNetworkPermission.value) {
                            discoveryEngine.refreshMulticastInterfaces()
                            runSilentAutoScan(settings.value.port, announceResult = false)
                        }
                    } else if (tick % 3 == 0 && server.isRunning.value && _hasLocalNetworkPermission.value && discoveredPeers.value.isEmpty()) {
                        discoveryEngine.refreshMulticastInterfaces()
                        runSilentAutoScan(settings.value.port, announceResult = false)
                    }

                    if (tick % 4 == 0) {
                        val now = System.currentTimeMillis()
                        val expired = historyRepo.purgeExpiredMeshMessages(now)
                        expired.forEach { voiceNoteManager.deleteAttachmentFile(it.attachmentPath) }
                        server.pruneExpiredLinks()
                        checkDueScheduledDrops(now)
                        purgeExpiredSelfDestructs(now)
                        checkWatchFolderAutoSync()
                    }
                    tick++
                    delay(4_000L)
                }
            }

            if (LocalNetworkAccess.isGranted(getApplication())) {
                _hasLocalNetworkPermission.value = true
                startLanServices(effectiveServerSettings(initial), fp)
            } else {
                // On Android 17+, wait for explicit inline user tap before touching LAN/mDNS sockets
                // so the OS never shows an unsolicited "Choose a device to connect" popup on launch.
                _hasLocalNetworkPermission.value = false
            }
            if (initial.bleDiscoveryEnabled) bleBeacon.start(fp)
            syncSystemSurfaces(server.isRunning.value, initial.deviceAlias)
            if (initial.visibilityTimerMinutes > 0 && _hasLocalNetworkPermission.value) {
                startVisibilityCountdown(initial.visibilityTimerMinutes)
            }

            ReceiveModeBus.onToggleRequested = { active ->
                viewModelScope.launch {
                    if (active && !server.isRunning.value) {
                        if (!_hasLocalNetworkPermission.value) {
                            showBanner("Open kiraDrop and enable local Wi-Fi access first")
                            syncSystemSurfaces(false, settings.value.deviceAlias)
                            return@launch
                        }
                        val eff = effectiveServerSettings(settings.value)
                        server.start(eff, _fingerprint.value) { _queuedItems.value }
                        discoveryEngine.start(eff, _fingerprint.value)
                        meshChatEngine.start(eff, _fingerprint.value)
                        syncSystemSurfaces(true, eff.deviceAlias)
                        showBanner("Receive mode active on port ${eff.port}")
                    } else if (!active && server.isRunning.value) {
                        stopVisibilityCountdown()
                        server.stop()
                        discoveryEngine.stop()
                        meshChatEngine.stop()
                        syncSystemSurfaces(false, settings.value.deviceAlias)
                        showBanner("Receive mode paused")
                    }
                }
            }
            TransferController.onCancelAllCallback = {
                _activeTransfers.value.values
                    .filter { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED }
                    .forEach { TransferController.cancel(it.id) }
            }

            launch {
                historyRepo.trustedPeers.collect { list ->
                    cachedTrustedPeers = list
                    ShareShortcutHelper.publishFavouriteShortcuts(
                        context = getApplication(),
                        trustedPeers = list,
                        useHttps = settings.value.useHttps,
                    )
                }
            }

            launch {
                historyRepo.peerPreferences.collect { list ->
                    cachedPeerPrefs = list.associateBy { it.fingerprint }
                }
            }

            launch {
                historyRepo.meshChannels.collect { list ->
                    cachedMeshChannels = list.associateBy { it.name }
                }
            }

            if (initial.vaultBackupSchedule != VaultBackupSchedule.OFF) {
                VaultBackupScheduler.syncSchedule(getApplication(), initial.vaultBackupSchedule)
            }

            settingsRepo.settingsFlow.collect { updated ->
                feedback.soundEnabled = updated.soundFeedbackEnabled
                feedback.hapticEnabled = updated.hapticFeedbackEnabled
                feedback.receiveChime = updated.receiveChime
                feedback.soundTheme = updated.soundTheme
                val eff = effectiveServerSettings(updated)
                server.updateSettings(eff, _fingerprint.value)
                discoveryEngine.updateSettings(eff, _fingerprint.value)
                meshChatEngine.updateSettings(eff, _fingerprint.value)
                syncSystemSurfaces(server.isRunning.value, updated.deviceAlias)
            }
        }
    }

    private fun syncSystemSurfaces(active: Boolean, alias: String) {
        ReceiveQuickTileService.syncStored(getApplication(), active)
        ReceiveWidgetProvider.syncState(getApplication(), active, alias)
    }

    private fun effectiveServerSettings(s: FluxSettings): FluxSettings =
        s.copy(receivePin = if (s.requirePin) s.receivePin else "")

    override fun onCleared() {
        super.onCleared()
        networkCallback?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        networkCallback = null
        stopVisibilityCountdown()
        ReceiveModeBus.onToggleRequested = null
        TransferController.onCancelAllCallback = null
        TransferForegroundService.stop(getApplication())
        voiceNoteManager.release()
        speechTranscriber.release()
        wifiDirectManager.release()
        vaultManager.clearTempShareCache()
        bleBeacon.stop()
        walkieLiveEngine.release()
        videoCallManager.release()
        webRtcDataDropManager.release()
        geohashRelayManager.disconnectAll()
        meshChatEngine.stop()
        discoveryEngine.stop()
        server.stop()
    }

    private fun isCurrentlyQuietHours(): Boolean {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return settings.value.isInQuietHours(hour)
    }

    private fun handleIncomingPrompt() {
        val latestReq = server.pendingRequests.value.lastOrNull()
        val latestSenderFp = latestReq?.senderFingerprint.orEmpty()
        val latestSenderIp = latestReq?.senderIp.orEmpty()
        val pref = cachedPeerPrefs[latestSenderFp]
        val rule = (if (latestSenderFp.isNotBlank()) peerCustomLabels.value[latestSenderFp] else null)
            ?: peerCustomLabels.value[latestSenderIp]
        val overrideChime = pref?.chimeName?.takeIf { it.isNotBlank() }?.let { name ->
            runCatching { ReceiveChime.valueOf(name) }.getOrNull()
        }
        val quietMuted = isCurrentlyQuietHours() && rule?.bypassQuietHours != true
        feedback.playForPeer(
            cue = FeedbackCue.INCOMING_REQUEST,
            isMuted = pref?.isMuted == true || quietMuted,
            overrideChime = overrideChime,
        )
    }

    private fun flushOfflineQueueForPeer(peer: PeerDevice) {
        viewModelScope.launch(Dispatchers.IO) {
            val queued = historyRepo.getPendingForTarget(peer.fingerprint)
            if (queued.isEmpty()) return@launch
            var delivered = 0
            queued.forEach { pkt ->
                val ok = meshChatEngine.deliverQueuedPacket(peer, pkt.rawPacketJson)
                if (ok) {
                    historyRepo.removePendingPacket(pkt.msgId)
                    historyRepo.markMeshDelivered(pkt.msgId)
                    delivered++
                }
            }
            if (delivered > 0) {
                showBanner("Delivered $delivered queued message(s) to ${peer.alias}")
            }
        }
    }

    fun toggleSwarmPeerSelection(peerId: String) {
        feedback.play(FeedbackCue.TAP)
        _selectedSwarmIds.update { set -> if (peerId in set) set - peerId else set + peerId }
    }

    fun sendToPeersSwarm(targets: List<PeerDevice>) {
        val items = _queuedItems.value
        if (items.isEmpty()) {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Select files or text above first")
            return
        }
        if (targets.isEmpty()) {
            showBanner("Select at least one device for swarm broadcast")
            return
        }
        feedback.play(FeedbackCue.SEND_START)
        showBanner("Broadcasting to ${targets.size} device(s) in parallel…")
        val throttle = Semaphore(3) // adaptive concurrency cap so slow links don't stall fast ones
        viewModelScope.launch {
            val jobs = targets.map { peer ->
                async {
                    throttle.withPermit {
                        val outcome = sendItemsViaBestTransport(
                            peer = peer,
                            items = items,
                            pin = null,
                            snippetForTransfer = null,
                        )
                        outcome is SendOutcome.Success
                    }
                }
            }
            val okCount = jobs.count { it.await() }
            if (okCount > 0 && settings.value.autoFinish) {
                _queuedItems.value = emptyList()
            }
            _selectedSwarmIds.value = emptySet()
            if (okCount > 0) {
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Broadcast completed to $okCount/${targets.size} device(s)")
            }
        }
    }

    fun broadcastSharedClipboard(text: String) {
        if (text.isBlank()) {
            showBanner("Clipboard is empty")
            return
        }
        meshChatEngine.broadcastClipboard(text)
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.addClipboardSnippet(text, settings.value.deviceAlias)
        }
        feedback.play(FeedbackCue.SEND_START)
        showBanner("Shared clipboard across LAN mesh")
    }

    fun saveClipboardSnippet(text: String) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.addClipboardSnippet(text, settings.value.deviceAlias)
        }
    }

    fun deleteClipboardSnippet(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.deleteClipboardSnippet(id)
        }
    }

    fun clearClipboardHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.clearClipboardHistory()
            showBanner("Clipboard history cleared")
        }
    }

    fun playCue(cue: FeedbackCue) = feedback.play(cue)
    fun showBanner(msg: String) { _bannerMessage.value = msg }
    fun clearBanner() { _bannerMessage.value = null }

    // Visibility Timer
    fun startVisibilityCountdown(minutes: Int) {
        visibilityJob?.cancel()
        if (minutes <= 0) {
            _visibilityRemainingSec.value = 0
            return
        }
        val totalSec = minutes * 60
        _visibilityRemainingSec.value = totalSec
        if (!server.isRunning.value) toggleServerRunning()
        visibilityJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _visibilityRemainingSec.value = remaining
            }
            if (server.isRunning.value) {
                server.stop()
                discoveryEngine.stop()
                meshChatEngine.stop()
                syncSystemSurfaces(false, settings.value.deviceAlias)
                showBanner("Visibility timer expired — Receive paused")
            }
        }
    }

    private fun stopVisibilityCountdown() {
        visibilityJob?.cancel()
        visibilityJob = null
        _visibilityRemainingSec.value = 0
    }

    // Mesh Chat
    fun markMeshRead() { _unreadMeshCount.value = 0 }

    fun canDeleteChannel(ch: MeshChannelEntity): Boolean {
        if (com.example.core.geo.Geohash.isGeohashChannel(ch.name)) return true // leaving own subscription
        return ch.creatorFingerprint.isBlank() || ch.creatorFingerprint == _fingerprint.value
    }

    fun createMeshChannel(name: String) {
        val clean = name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
        if (clean.isEmpty()) {
            showBanner("Enter a channel name (letters, numbers, - or _)")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.createMeshChannel(clean, creatorFingerprint = _fingerprint.value)
            meshChatEngine.broadcastChannelCreate(clean)
            showBanner("Created #$clean")
        }
    }

    fun setMeshChannelMuted(name: String, muted: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.setMeshChannelMuted(name, muted)
            showBanner(if (muted) "Muted #$name" else "Unmuted #$name")
        }
    }

    fun setMeshChannelPinned(name: String, pinned: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.setMeshChannelPinned(name, pinned)
            showBanner(if (pinned) "Pinned #$name to top" else "Unpinned #$name")
        }
    }

    fun isChannelModerator(ch: MeshChannelEntity, fp: String = _fingerprint.value): Boolean {
        if (fp.isBlank()) return false
        return ch.moderators.split(",").any { it.trim() == fp }
    }

    fun transferMeshChannelOwner(name: String, newOwnerFp: String, newOwnerAlias: String) {
        if (newOwnerFp.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = historyRepo.getMeshChannelByName(name) ?: return@launch
            if (!canDeleteChannel(existing)) {
                showBanner("Only the creator can transfer ownership")
                return@launch
            }
            historyRepo.setMeshChannelCreator(name, newOwnerFp)
            meshChatEngine.broadcastChannelTransfer(name, newOwnerFp)
            showBanner("Transferred #$name ownership to $newOwnerAlias")
        }
    }

    fun toggleMeshChannelModerator(name: String, peerFp: String, peerAlias: String) {
        if (peerFp.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = historyRepo.getMeshChannelByName(name) ?: return@launch
            if (!canDeleteChannel(existing)) {
                showBanner("Only the creator can manage moderators")
                return@launch
            }
            val currentSet = existing.moderators.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
            val granted = if (peerFp in currentSet) {
                currentSet.remove(peerFp); false
            } else {
                currentSet.add(peerFp); true
            }
            val csv = currentSet.joinToString(",")
            historyRepo.setMeshChannelModerators(name, csv)
            meshChatEngine.broadcastChannelMods(name, csv)
            showBanner(if (granted) "$peerAlias is now a mod in #$name" else "Removed mod role from $peerAlias")
        }
    }

    fun scheduleMeshMessage(
        text: String,
        targetFingerprint: String,
        channelName: String,
        ephemeral: EphemeralTimer,
        delayMs: Long,
        label: String,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = ScheduledMeshMessage(
            text = clean,
            targetFingerprint = targetFingerprint,
            channelName = channelName,
            ephemeral = ephemeral,
            sendAtMs = System.currentTimeMillis() + delayMs,
            label = label,
        )
        _scheduledMessages.update { it + item }
        showBanner("Scheduled message ($label)")
        viewModelScope.launch {
            delay(delayMs)
            val stillPending = _scheduledMessages.value.any { it.id == item.id }
            if (stillPending) {
                _scheduledMessages.update { list -> list.filterNot { it.id == item.id } }
                sendMeshMessage(item.text, item.targetFingerprint, item.ephemeral, item.channelName)
                showBanner("Scheduled message sent")
            }
        }
    }

    fun cancelAllScheduledMessages() {
        _scheduledMessages.value = emptyList()
        showBanner("Cancelled scheduled messages")
    }

    fun deleteMeshChannel(name: String) {
        if (com.example.core.geo.Geohash.isGeohashChannel(name)) {
            geohashRelayManager.unsubscribe(com.example.core.geo.Geohash.displayHash(name))
            viewModelScope.launch(Dispatchers.IO) {
                historyRepo.deleteMeshChannel(name)
                showBanner("Left online #${com.example.core.geo.Geohash.displayHash(name)}")
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val existing = historyRepo.getMeshChannelByName(name)
            if (existing != null && existing.creatorFingerprint.isNotBlank() && existing.creatorFingerprint != _fingerprint.value) {
                showBanner("Only the creator of #$name can delete it")
                return@launch
            }
            historyRepo.deleteMeshChannel(name)
            meshChatEngine.broadcastChannelDelete(name)
            showBanner("Deleted #$name")
        }
    }

    fun joinGeohashChannel(rawGeohash: String, relayUrl: String? = null): String? {
        val hash = com.example.core.geo.Geohash.normalize(rawGeohash)
        if (!com.example.core.geo.Geohash.isValid(hash)) {
            showBanner("Enter a valid 3–8 character geohash (e.g. tdr1y or 9q8yy)")
            return null
        }
        val chName = com.example.core.geo.Geohash.channelNameFor(hash)
        viewModelScope.launch(Dispatchers.IO) {
            if (!relayUrl.isNullOrBlank()) {
                val cleanRelay = geohashRelayManager.updateRelayBaseUrl(relayUrl)
                videoCallManager.updateRelayBaseUrl(cleanRelay)
                settingsRepo.updateGeohashRelayUrl(cleanRelay)
            }
            historyRepo.createMeshChannel(chName)
            geohashRelayManager.subscribe(hash)
            videoCallManager.listenOnlineRoom(hash)
            showBanner("Joined online geohash #$hash")
        }
        return chName
    }

    fun startCall(
        peerAlias: String,
        peerFingerprint: String,
        channelName: String,
        isVideo: Boolean,
    ) {
        val isGeo = com.example.core.geo.Geohash.isGeohashChannel(channelName)
        if (isGeo) {
            val hash = com.example.core.geo.Geohash.displayHash(channelName)
            videoCallManager.startOutgoingCall(
                peerAlias = "#$hash",
                peerFingerprint = "",
                transport = com.example.core.call.CallTransport.ONLINE_RELAY,
                onlineRoom = hash,
                isVideo = isVideo,
            )
        } else {
            val lanPeers = discoveryEngine.peers.value.values
            val targetPeer = if (peerFingerprint.isNotBlank()) {
                lanPeers.firstOrNull { it.fingerprint == peerFingerprint }
            } else {
                lanPeers.firstOrNull()
            }
            if (targetPeer == null) {
                showBanner("Select a nearby peer or join a Geohash channel to call")
                return
            }
            videoCallManager.startOutgoingCall(
                peerAlias = peerAlias.ifBlank { targetPeer.alias },
                peerFingerprint = targetPeer.fingerprint,
                transport = com.example.core.call.CallTransport.LAN_MESH,
                isVideo = isVideo,
            )
        }
    }

    fun acceptIncomingCall(withVideo: Boolean) = videoCallManager.acceptIncomingCall(withVideo)
    fun declineIncomingCall() = videoCallManager.declineIncomingCall()
    fun hangUpCall() = videoCallManager.hangUp()
    fun toggleCallMute() = videoCallManager.toggleMute()
    fun toggleCallCamera() = videoCallManager.toggleCamera()
    fun switchCallCamera() = videoCallManager.switchCamera()
    fun toggleCallSpeaker() = videoCallManager.toggleSpeaker()

    fun openWalkieScreen(channelName: String = "", targetFingerprint: String = "", targetLabel: String = "ALL") {
        _walkieTargetChannel.value = channelName
        _walkieTargetFp.value = targetFingerprint
        _walkieTargetLabel.value = targetLabel.ifBlank {
            when {
                channelName.isNotBlank() -> "#${com.example.core.geo.Geohash.displayHash(channelName)}"
                else -> "ALL"
            }
        }
        walkieLiveEngine.updateChannelFilter(channelName)
        _showWalkieScreen.value = true
    }

    fun closeWalkieScreen() {
        _showWalkieScreen.value = false
        walkieLiveEngine.stopListening()
    }

    fun reconnectGeohashChannel(channelName: String) {
        if (!com.example.core.geo.Geohash.isGeohashChannel(channelName)) return
        val hash = com.example.core.geo.Geohash.displayHash(channelName)
        geohashRelayManager.unsubscribe(hash)
        geohashRelayManager.subscribe(hash)
    }

    fun sendMeshMessage(
        text: String,
        targetFingerprint: String = "",
        ephemeral: EphemeralTimer = EphemeralTimer.OFF,
        channelName: String = "",
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        feedback.play(FeedbackCue.SEND_START)
        if (targetFingerprint.isBlank() && com.example.core.geo.Geohash.isGeohashChannel(channelName)) {
            val hash = com.example.core.geo.Geohash.displayHash(channelName)
            val msgId = java.util.UUID.randomUUID().toString()
            val localMsg = com.example.core.model.MeshChatMessage(
                msgId = msgId,
                senderAlias = settings.value.deviceAlias,
                senderFingerprint = _fingerprint.value,
                senderIp = "online-relay",
                text = clean,
                timestampMs = System.currentTimeMillis(),
                hopCount = 0,
                isOutgoing = true,
                targetFingerprint = "",
                isEncrypted = false,
                isPending = true,
                channelName = channelName,
            )
            insertOutgoingMesh(localMsg)
            viewModelScope.launch(Dispatchers.IO) {
                geohashRelayManager.subscribe(hash)
                val res = geohashRelayManager.publish(
                    rawGeohash = hash,
                    senderAlias = settings.value.deviceAlias,
                    text = clean,
                    msgId = msgId,
                )
                res.onSuccess {
                    historyRepo.markMeshDelivered(msgId)
                }.onFailure { err ->
                    showBanner("Online relay offline: ${err.message ?: "check internet"}")
                }
            }
            return
        }
        val sent = meshChatEngine.sendMessage(
            text = clean,
            targetFingerprint = targetFingerprint,
            expiresInSec = if (ephemeral.seconds > 0L) ephemeral.seconds else 0L,
            burnAfterRead = ephemeral == EphemeralTimer.BURN_AFTER_READ,
            channelName = channelName,
        )
        insertOutgoingMesh(sent)
    }

    fun startVoiceNoteRecording(): Boolean {
        val started = voiceNoteManager.startRecording()
        if (!started) showBanner("Microphone unavailable or permission denied")
        return started
    }

    fun stopAndSendVoiceNote(
        targetFingerprint: String = "",
        ephemeral: EphemeralTimer = EphemeralTimer.OFF,
        channelName: String = "",
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val note = voiceNoteManager.stopRecording()
            if (note == null) {
                showBanner("Voice note too short — hold/tap longer")
                return@launch
            }
            val sent = meshChatEngine.sendMessage(
                text = "Voice note (${note.durationSec}s)",
                targetFingerprint = targetFingerprint,
                attachmentType = "VOICE",
                attachmentBase64 = note.base64Data,
                attachmentLocalPath = note.file.absolutePath,
                attachmentDurationSec = note.durationSec,
                expiresInSec = if (ephemeral.seconds > 0L) ephemeral.seconds else 0L,
                burnAfterRead = ephemeral == EphemeralTimer.BURN_AFTER_READ,
                channelName = channelName,
            )
            insertOutgoingMesh(sent)
            feedback.play(FeedbackCue.SEND_START)
        }
    }

    fun cancelVoiceNoteRecording() {
        voiceNoteManager.cancelRecording()
    }

    fun toggleVoiceNotePlayback(path: String) {
        voiceNoteManager.togglePlayback(path)
    }

    fun sampleVoiceAmplitude(): Float = voiceNoteManager.sampleAmplitude()

    fun sampleVoicePlaybackProgress(): Float = voiceNoteManager.samplePlaybackProgress()

    fun seekVoicePlayback(fraction: Float) = voiceNoteManager.seekTo(fraction)

    fun setVoicePlaybackSpeed(speed: Float) = voiceNoteManager.setPlaybackSpeed(speed)

    fun startDictation(onTranscribed: (String) -> Unit) {
        speechTranscriber.start(
            onResult = { text -> onTranscribed(text) },
            onError = { err -> showBanner(err) },
        )
    }

    fun stopDictation() {
        speechTranscriber.stop()
    }

    fun setPeerMuted(fingerprint: String, alias: String, muted: Boolean) {
        if (fingerprint.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = cachedPeerPrefs[fingerprint]
            val updated = PeerPreferenceEntity(
                fingerprint = fingerprint,
                alias = alias.ifBlank { existing?.alias.orEmpty() },
                isMuted = muted,
                chimeName = existing?.chimeName.orEmpty(),
            )
            historyRepo.upsertPeerPreference(updated)
            showBanner(if (muted) "Muted $alias" else "Unmuted $alias")
        }
    }

    fun setPeerChime(fingerprint: String, alias: String, chime: ReceiveChime?) {
        if (fingerprint.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = cachedPeerPrefs[fingerprint]
            val updated = PeerPreferenceEntity(
                fingerprint = fingerprint,
                alias = alias.ifBlank { existing?.alias.orEmpty() },
                isMuted = existing?.isMuted ?: false,
                chimeName = chime?.name.orEmpty(),
            )
            historyRepo.upsertPeerPreference(updated)
            if (chime != null) {
                feedback.previewChime(chime)
                showBanner("$alias chime set to ${chime.label}")
            } else {
                showBanner("$alias reset to default chime")
            }
        }
    }

    fun sendMeshImage(
        uri: Uri,
        targetFingerprint: String = "",
        ephemeral: EphemeralTimer = EphemeralTimer.OFF,
        channelName: String = "",
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val compressed = voiceNoteManager.compressImageForMesh(uri)
            if (compressed == null) {
                showBanner("Unable to compress image for mesh")
                return@launch
            }
            val sent = meshChatEngine.sendMessage(
                text = "Photo",
                targetFingerprint = targetFingerprint,
                attachmentType = "IMAGE",
                attachmentBase64 = compressed.base64Data,
                attachmentLocalPath = compressed.file.absolutePath,
                expiresInSec = if (ephemeral.seconds > 0L) ephemeral.seconds else 0L,
                burnAfterRead = ephemeral == EphemeralTimer.BURN_AFTER_READ,
                channelName = channelName,
            )
            insertOutgoingMesh(sent)
            feedback.play(FeedbackCue.SEND_START)
        }
    }

    fun burnMeshMessage(msg: MeshMessageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            voiceNoteManager.deleteAttachmentFile(msg.attachmentPath)
            historyRepo.deleteMeshMessage(msg.msgId)
        }
    }

    fun canDeleteMessage(msg: MeshMessageEntity): Boolean {
        return msg.isOutgoing || (msg.senderFingerprint.isNotBlank() && msg.senderFingerprint == _fingerprint.value)
    }

    fun deleteMeshMessage(msg: MeshMessageEntity) {
        if (!canDeleteMessage(msg)) {
            showBanner("Only the sender can delete this message")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (playingVoicePath.value == msg.attachmentPath && msg.attachmentPath.isNotBlank()) {
                voiceNoteManager.stopPlayback()
            }
            voiceNoteManager.deleteAttachmentFile(msg.attachmentPath)
            historyRepo.deleteMeshMessage(msg.msgId)
            meshChatEngine.broadcastDelete(msg.msgId, msg.targetFingerprint)
            showBanner("Message deleted across mesh")
        }
    }

    fun deleteMeshMessages(msgs: List<MeshMessageEntity>) {
        if (msgs.isEmpty()) return
        val owned = msgs.filter { canDeleteMessage(it) }
        if (owned.isEmpty()) {
            showBanner("You can only delete your own messages")
            return
        }
        val skipped = msgs.size - owned.size
        viewModelScope.launch(Dispatchers.IO) {
            owned.forEach { msg ->
                if (playingVoicePath.value == msg.attachmentPath && msg.attachmentPath.isNotBlank()) {
                    voiceNoteManager.stopPlayback()
                }
                voiceNoteManager.deleteAttachmentFile(msg.attachmentPath)
                meshChatEngine.broadcastDelete(msg.msgId, msg.targetFingerprint)
            }
            historyRepo.deleteMeshMessages(owned.map { it.msgId })
            if (skipped > 0) {
                showBanner("Deleted ${owned.size} of your message(s) · $skipped skipped (not yours)")
            } else {
                showBanner("Deleted ${owned.size} message(s)")
            }
        }
    }

    fun starMeshMessages(msgs: List<MeshMessageEntity>, starred: Boolean) {
        if (msgs.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            msgs.forEach { historyRepo.setMeshMessageStarred(it.msgId, starred) }
            showBanner(if (starred) "Starred ${msgs.size} message(s)" else "Removed stars")
        }
    }

    fun editMeshMessage(msg: MeshMessageEntity, newText: String) {
        if (!canDeleteMessage(msg)) {
            showBanner("Only the sender can edit this message")
            return
        }
        val clean = newText.trim().take(1500)
        if (clean.isEmpty() || clean == msg.text) return
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.editMeshMessage(msg.msgId, clean)
            meshChatEngine.broadcastEdit(msg.msgId, clean, msg.targetFingerprint)
            showBanner("Message edited")
        }
    }

    fun toggleMeshMessagePin(msg: MeshMessageEntity) {
        feedback.play(FeedbackCue.TAP)
        val next = !msg.isPinned
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.setMeshMessagePinned(msg.msgId, next)
            showBanner(if (next) "Pinned message to top" else "Unpinned message")
        }
    }

    fun sendTypingStatus(targetFingerprint: String, isTyping: Boolean) {
        if (!_hasLocalNetworkPermission.value) return
        meshChatEngine.broadcastTyping(isTyping, targetFingerprint)
    }

    fun toggleMeshMessageStar(msg: MeshMessageEntity) {
        feedback.play(FeedbackCue.TAP)
        val next = !msg.isStarred
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.setMeshMessageStarred(msg.msgId, next)
            showBanner(if (next) "Starred message" else "Removed star")
        }
    }

    fun setMeshMessageReaction(msg: MeshMessageEntity, emoji: String) {
        feedback.play(FeedbackCue.TAP)
        val next = if (msg.reaction == emoji) "" else emoji
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.setMeshMessageReaction(msg.msgId, next)
            meshChatEngine.broadcastReaction(msg.msgId, next, msg.targetFingerprint)
        }
    }

    fun saveMeshMessageToVault(msg: MeshMessageEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = if (msg.attachmentPath.isNotBlank() && File(msg.attachmentPath).exists()) {
                val f = File(msg.attachmentPath)
                val mime = if (msg.attachmentType == "IMAGE") "image/jpeg" else "audio/mp4"
                vaultManager.encryptAndSave(f.name, mime, f.length(), f.inputStream())
            } else {
                val bytes = "${msg.senderAlias}: ${msg.text}".toByteArray(Charsets.UTF_8)
                vaultManager.encryptAndSave(
                    "chat_note_${System.currentTimeMillis() % 100000}.txt",
                    "text/plain",
                    bytes.size.toLong(),
                    bytes.inputStream(),
                )
            }
            if (saved != null) {
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Saved to Encrypted Vault")
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Could not save to Vault")
            }
        }
    }

    fun exportChatTranscript(targetUri: Uri, messages: List<MeshMessageEntity>, asJson: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val content = if (asJson) {
                    val arr = org.json.JSONArray()
                    messages.forEach { m ->
                        arr.put(
                            org.json.JSONObject().apply {
                                put("msgId", m.msgId)
                                put("sender", m.senderAlias)
                                put("text", m.text)
                                put("timestampMs", m.timestampMs)
                                put("encrypted", m.isEncrypted)
                                put("starred", m.isStarred)
                                put("pinned", m.isPinned)
                                put("edited", m.isEdited)
                                if (m.reaction.isNotBlank()) put("reaction", m.reaction)
                            }
                        )
                    }
                    arr.toString(2)
                } else {
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
                    buildString {
                        appendLine("kiraDrop Mesh Chat Transcript")
                        appendLine("Exported: ${fmt.format(java.util.Date())}")
                        appendLine("====================================")
                        messages.forEach { m ->
                            val tag = if (m.isEdited) " (edited)" else ""
                            appendLine("[${fmt.format(java.util.Date(m.timestampMs))}] ${m.senderAlias}$tag: ${m.text}")
                        }
                    }
                }
                getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write transcript")
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Exported ${messages.size} chat message(s)")
            }.onFailure {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Export failed: ${it.localizedMessage}")
            }
        }
    }

    private fun insertOutgoingMesh(sent: com.example.core.model.MeshChatMessage) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.insertMeshMessage(
                MeshMessageEntity(
                    msgId = sent.msgId,
                    senderAlias = sent.senderAlias,
                    senderFingerprint = sent.senderFingerprint,
                    senderIp = sent.senderIp,
                    text = sent.text,
                    timestampMs = sent.timestampMs,
                    hopCount = 0,
                    isOutgoing = true,
                    targetFingerprint = sent.targetFingerprint,
                    isEncrypted = sent.isEncrypted,
                    isPending = sent.isPending,
                    attachmentType = sent.attachmentType,
                    attachmentPath = sent.attachmentPath,
                    attachmentDurationSec = sent.attachmentDurationSec,
                    expiresAtMs = sent.expiresAtMs,
                    burnAfterRead = sent.burnAfterRead,
                    channelName = sent.channelName,
                )
            )
        }
    }

    fun safetyNumberForPeer(peer: PeerDevice): String =
        meshCrypto.safetyNumberFor(peer.meshPublicKey)

    fun setPeerSafetyVerified(peer: PeerDevice, verified: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = cachedTrustedPeers.firstOrNull { it.fingerprint == peer.fingerprint }
            if (existing == null) {
                historyRepo.trustPeer(
                    TrustedPeerEntity(
                        fingerprint = peer.fingerprint,
                        alias = peer.alias,
                        lastIp = peer.ip,
                        lastPort = peer.port,
                        deviceType = peer.deviceType.name,
                        safetyVerified = verified,
                        meshPublicKey = peer.meshPublicKey,
                    )
                )
            } else {
                historyRepo.setPeerSafetyVerified(peer.fingerprint, verified, peer.meshPublicKey)
            }
            showBanner(if (verified) "Verified ${peer.alias}'s E2E safety number" else "Removed verification for ${peer.alias}")
        }
    }

    // Wi-Fi Direct group negotiation
    fun startWifiDirectGroup() {
        val ok = wifiDirectManager.startGroup()
        if (ok) showBanner("Starting Wi-Fi Direct group…")
    }

    fun stopWifiDirectGroup() {
        wifiDirectManager.stopGroup()
        showBanner("Wi-Fi Direct group stopped")
    }

    // Encrypted local Vault
    fun importFileToVault(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val item = vaultManager.importFromUri(uri)
            if (item != null) {
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Encrypted & saved ${item.originalName} to Vault")
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Could not seal file (limit 25 MB per item)")
            }
        }
    }

    fun exportVaultItem(item: VaultItem, targetUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = getApplication<Application>().contentResolver.openOutputStream(targetUri)?.let { out ->
                vaultManager.decryptToStream(item.id, out)
            } ?: false
            showBanner(if (ok) "Exported ${item.originalName}" else "Failed to decrypt/export file")
        }
    }

    fun shareVaultItem(context: android.content.Context, item: VaultItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = vaultManager.decryptToTempShareFile(item)
            if (file != null) {
                withContext(Dispatchers.Main) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                    FileUtils.shareMultipleToOtherApps(context, listOf(uri), item.mimeType)
                }
            } else {
                showBanner("Unable to decrypt item for sharing")
            }
        }
    }

    fun deleteVaultItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            vaultManager.deleteItem(id)
            showBanner("Deleted encrypted Vault item")
        }
    }

    fun setVaultPin(pin: String) {
        viewModelScope.launch {
            val (hash, salt) = EncryptedVaultManager.hashPin(pin)
            settingsRepo.updateVaultPin(hash, salt)
            showBanner("Vault PIN updated")
        }
    }

    fun clearVaultPin() {
        viewModelScope.launch {
            settingsRepo.updateVaultPin("", "")
            showBanner("Vault PIN removed")
        }
    }

    fun setVaultBackupTarget(peer: PeerDevice?) {
        viewModelScope.launch {
            if (peer == null) {
                settingsRepo.updateVaultBackupTarget("", "", "")
                showBanner("Vault backup target cleared")
            } else {
                settingsRepo.updateVaultBackupTarget(peer.fingerprint, peer.alias, peer.baseUrl)
                showBanner("Backup companion set to ${peer.alias}")
            }
        }
    }

    fun setVaultBackupSchedule(schedule: VaultBackupSchedule) {
        viewModelScope.launch {
            settingsRepo.updateVaultBackupSchedule(schedule)
            VaultBackupScheduler.syncSchedule(getApplication(), schedule)
            showBanner(
                if (schedule == VaultBackupSchedule.OFF) "Auto-backup turned off"
                else "Vault auto-backup scheduled (${schedule.label})"
            )
        }
    }

    fun exportPortableVaultBackup(passphrase: String, targetUri: Uri) {
        if (passphrase.length < 4) {
            showBanner("Use a passphrase of at least 4 characters")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val count = getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    vaultManager.exportPortableBackup(passphrase, out)
                } ?: error("Unable to open destination file")
                if (count == 0) {
                    showBanner("Vault is empty — nothing exported")
                } else {
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Exported $count encrypted vault item(s)")
                }
            }.onFailure {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Backup export failed: ${it.localizedMessage}")
            }
        }
    }

    fun restorePortableVaultBackup(passphrase: String, sourceUri: Uri) {
        if (passphrase.length < 4) {
            showBanner("Enter the backup passphrase (4+ characters)")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                getApplication<Application>().contentResolver.openInputStream(sourceUri)?.use { input ->
                    vaultManager.restorePortableBackup(passphrase, input).getOrThrow()
                } ?: error("Unable to read backup file")
            }
            result.onSuccess { count ->
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Restored $count item(s) into Encrypted Vault")
            }.onFailure {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Restore failed: ${it.localizedMessage ?: "Wrong passphrase or invalid file"}")
            }
        }
    }

    fun backupVaultNow() {
        val current = settings.value
        if (current.vaultBackupTargetUrl.isBlank()) {
            showBanner("Select a backup companion device first")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val zip = VaultBackupArchive.createEncryptedZip(getApplication())
            if (zip == null) {
                showBanner("Vault is empty — nothing to back up")
                return@launch
            }
            val parsed = runCatching { Uri.parse(current.vaultBackupTargetUrl) }.getOrNull()
            val host = parsed?.host.orEmpty()
            if (host.isBlank()) {
                showBanner("Invalid backup target address")
                return@launch
            }
            val peer = PeerDevice(
                id = current.vaultBackupTargetFp.ifBlank { current.vaultBackupTargetUrl },
                alias = current.vaultBackupTargetAlias.ifBlank { "Backup Companion" },
                ip = host,
                port = if ((parsed?.port ?: -1) > 0) parsed!!.port else 53317,
                protocol = parsed?.scheme ?: "http",
                deviceModel = "Backup Companion",
                deviceType = DevicePlatform.DESKTOP,
                fingerprint = current.vaultBackupTargetFp,
                channel = com.example.core.protocol.DiscoveryChannel.MANUAL,
            )
            val item = QueuedItem(
                name = zip.name,
                mimeType = "application/zip",
                sizeBytes = zip.length(),
                kind = QueuedItemKind.FILE,
                uriString = Uri.fromFile(zip).toString(),
            )
            showBanner("Backing up encrypted Vault to ${peer.alias}…")
            val outcome = transferClient.sendItems(
                peer = peer,
                items = listOf(item),
                settings = current,
                selfFingerprint = _fingerprint.value,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = { upsertActiveTransfer(it) },
            )
            when (outcome) {
                is SendOutcome.Success -> {
                    settingsRepo.updateVaultBackupLastMs(System.currentTimeMillis())
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Encrypted Vault backup sent to ${peer.alias}")
                }
                is SendOutcome.Failed -> {
                    feedback.play(FeedbackCue.ERROR)
                    showBanner("Backup failed: ${outcome.message}")
                }
                is SendOutcome.PinRequired -> {
                    showBanner("${peer.alias} requires a transfer PIN")
                }
            }
        }
    }

    fun clearMeshChat() {
        viewModelScope.launch(Dispatchers.IO) {
            voiceNoteManager.stopPlayback()
            historyRepo.clearMeshMessages()
            showBanner("Mesh chat cleared")
        }
    }

    // Universal Smart Connect: handles IPs, URLs, kiradrop:// links, P2P room codes, and #geohash channels
    fun handlePairingLink(
        raw: String,
        autoSendQueue: Boolean = false,
        onGeohashJoined: ((String) -> Unit)? = null,
    ) {
        val parsed = PairingLinkParser.parseSmart(raw, settings.value.port)
        if (parsed == null) {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Invalid pairing link, IP, room code, or geohash")
            return
        }
        when (parsed.kind) {
            com.example.core.protocol.SmartTargetKind.GEOHASH_CHANNEL -> {
                val joined = joinGeohashChannel(parsed.geohash)
                if (joined != null) {
                    feedback.play(FeedbackCue.DISCOVER)
                    showBanner("Joined nearby channel #$joined")
                    onGeohashJoined?.invoke(joined)
                } else {
                    feedback.play(FeedbackCue.ERROR)
                    showBanner("Could not join channel #${parsed.geohash}")
                }
                return
            }
            com.example.core.protocol.SmartTargetKind.P2P_ROOM -> {
                webRtcDataDropManager.joinRoom(
                    rawRoom = parsed.roomCode,
                    lanHost = parsed.host,
                    lanPort = parsed.port,
                    lanHttps = parsed.protocol == "https",
                    autoSendQueue = autoSendQueue,
                    onRoomReadyForAutoSend = { webrtcPeer ->
                        if (autoSendQueue && _queuedItems.value.isNotEmpty()) {
                            sendToPeer(webrtcPeer)
                        }
                    },
                )
                if (parsed.host.isNotBlank()) {
                    viewModelScope.launch {
                        runCatching { discoveryEngine.addManualPeer("${parsed.host}:${parsed.port}", parsed.port) }
                    }
                }
                return
            }
            com.example.core.protocol.SmartTargetKind.LOCAL_DEVICE -> Unit
        }
        viewModelScope.launch {
            _isAddingManualPeer.value = true
            val result = discoveryEngine.addManualPeer("${parsed.host}:${parsed.port}", parsed.port)
            _isAddingManualPeer.value = false
            result.onSuccess { peer ->
                feedback.play(FeedbackCue.DISCOVER)
                if (autoSendQueue && _queuedItems.value.isNotEmpty()) {
                    showBanner("Paired with ${peer.alias} — sending ${_queuedItems.value.size} item(s)…")
                    sendToPeer(peer)
                } else {
                    showBanner("Paired with ${peer.alias} (${peer.ip})")
                }
            }.onFailure {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Could not reach ${parsed.host}:${parsed.port}")
            }
        }
    }

    // History JSON Export / Import
    fun exportHistoryJson(targetUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val records = historyRepo.getHistorySnapshot()
                val json = HistoryCodec.encodeToJson(records)
                getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Cannot write file")
                showBanner("Exported ${records.size} history item(s)")
            }.onFailure {
                showBanner("Export failed: ${it.localizedMessage}")
            }
        }
    }

    fun importHistoryJson(sourceUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = getApplication<Application>().contentResolver.openInputStream(sourceUri)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                val records = HistoryCodec.decodeFromJson(raw)
                if (records.isEmpty()) {
                    showBanner("No valid records found in file")
                } else {
                    historyRepo.importTransfers(records)
                    showBanner("Imported ${records.size} history item(s)")
                }
            }.onFailure {
                showBanner("Import failed: ${it.localizedMessage}")
            }
        }
    }

    fun cleanupTempZipsNow() {
        viewModelScope.launch(Dispatchers.IO) {
            val freed = FileUtils.cleanupTempZips(getApplication())
            showBanner(if (freed > 0) "Cleaned ${formatBytes(freed)} of temp files" else "Temp cache is already clean")
        }
    }

    private fun startLanServices(eff: FluxSettings, fp: String) {
        if (fp.isBlank()) return
        server.start(eff, fp) { _queuedItems.value }
        discoveryEngine.start(eff, fp)
        meshChatEngine.start(eff, fp)
        syncSystemSurfaces(true, eff.deviceAlias)
        runSilentAutoScan(eff.port, announceResult = false)
    }

    fun syncLocalNetworkPermission() {
        val granted = LocalNetworkAccess.isGranted(getApplication())
        val wasGranted = _hasLocalNetworkPermission.value
        _hasLocalNetworkPermission.value = granted
        if (granted && (!wasGranted || !server.isRunning.value) && _fingerprint.value.isNotBlank()) {
            val eff = effectiveServerSettings(settings.value)
            startLanServices(eff, _fingerprint.value)
        } else if (!granted && server.isRunning.value) {
            stopVisibilityCountdown()
            server.stop()
            discoveryEngine.stop()
            meshChatEngine.stop()
            syncSystemSurfaces(false, settings.value.deviceAlias)
        }
    }

    fun onLocalNetworkPermissionResult(granted: Boolean) {
        _hasLocalNetworkPermission.value = granted
        if (granted && _fingerprint.value.isNotBlank()) {
            val eff = effectiveServerSettings(settings.value)
            startLanServices(eff, _fingerprint.value)
            showBanner("Local Wi-Fi discovery enabled")
        } else {
            showBanner("Local Wi-Fi access needed to discover nearby devices")
        }
    }

    private fun runSilentAutoScan(port: Int, announceResult: Boolean = false) {
        if (!_hasLocalNetworkPermission.value) return
        if (autoScanJob?.isActive == true) return
        autoScanJob = viewModelScope.launch(Dispatchers.IO) {
            _isAutoScanning.value = true
            try {
                _localIp.value = TlsIdentityManager.primaryLocalIp()
                discoveryEngine.triggerRescan()
                val found = discoveryEngine.scanSubnet(port)
                if (announceResult) {
                    if (found > 0) {
                        feedback.play(FeedbackCue.DISCOVER)
                        showBanner("Found $found device(s) on your network")
                    } else {
                        showBanner("No extra devices found on subnet")
                    }
                } else if (found > 0) {
                    feedback.play(FeedbackCue.DISCOVER)
                }
            } finally {
                _isAutoScanning.value = false
            }
        }
    }

    private fun registerLanNetworkWatcher() {
        if (networkCallback != null) return
        val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = onNetworkTopologyChanged()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = onNetworkTopologyChanged()
            override fun onLost(network: Network) = onNetworkTopologyChanged()
        }
        runCatching {
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        }
    }

    private fun onNetworkTopologyChanged() {
        viewModelScope.launch(Dispatchers.IO) {
            delay(350L)
            val candidates = TlsIdentityManager.getLanIpCandidates()
            _localIp.value = candidates.firstOrNull() ?: "127.0.0.1"
            if (candidates != lastKnownLanIps) {
                lastKnownLanIps = candidates
                if (server.isRunning.value && _hasLocalNetworkPermission.value) {
                    discoveryEngine.refreshMulticastInterfaces()
                    runSilentAutoScan(settings.value.port, announceResult = false)
                }
            }
        }
    }

    fun refreshLocalIp() {
        viewModelScope.launch(Dispatchers.IO) {
            val candidates = TlsIdentityManager.getLanIpCandidates()
            _localIp.value = candidates.firstOrNull() ?: "127.0.0.1"
            lastKnownLanIps = candidates
            if (server.isRunning.value && _hasLocalNetworkPermission.value) {
                discoveryEngine.refreshMulticastInterfaces()
            }
        }
    }

    fun refreshNetwork() {
        feedback.play(FeedbackCue.TAP)
        if (!_hasLocalNetworkPermission.value) return
        runSilentAutoScan(settings.value.port, announceResult = false)
    }

    fun scanSubnet() {
        feedback.play(FeedbackCue.TAP)
        if (!_hasLocalNetworkPermission.value) {
            showBanner("Allow local Wi-Fi access to scan your network")
            return
        }
        runSilentAutoScan(settings.value.port, announceResult = true)
    }

    fun restartServer() {
        feedback.play(FeedbackCue.TAP)
        if (!_hasLocalNetworkPermission.value) {
            showBanner("Allow local Wi-Fi access to start the server")
            return
        }
        val eff = effectiveServerSettings(settings.value)
        server.stop()
        server.start(eff, _fingerprint.value) { _queuedItems.value }
        meshChatEngine.start(eff, _fingerprint.value)
        discoveryEngine.triggerRescan()
        syncSystemSurfaces(true, eff.deviceAlias)
        showBanner("Server restarted on port ${eff.port}")
    }

    fun toggleServerRunning() {
        feedback.play(FeedbackCue.TAP)
        if (server.isRunning.value) {
            stopVisibilityCountdown()
            server.stop()
            discoveryEngine.stop()
            meshChatEngine.stop()
            syncSystemSurfaces(false, settings.value.deviceAlias)
            showBanner("Server stopped")
        } else {
            if (!_hasLocalNetworkPermission.value) {
                showBanner("Allow local Wi-Fi access to turn on Receive mode")
                return
            }
            val eff = effectiveServerSettings(settings.value)
            server.start(eff, _fingerprint.value) { _queuedItems.value }
            discoveryEngine.start(eff, _fingerprint.value)
            meshChatEngine.start(eff, _fingerprint.value)
            syncSystemSurfaces(true, eff.deviceAlias)
            if (settings.value.visibilityTimerMinutes > 0) {
                startVisibilityCountdown(settings.value.visibilityTimerMinutes)
            }
            showBanner("Server started on port ${eff.port}")
        }
    }

    fun toggleTransferPause(transferId: String) {
        feedback.play(FeedbackCue.TAP)
        val pausedNow = TransferController.togglePause(transferId)
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            map + (transferId to current.copy(status = if (pausedNow) TransferStatus.PAUSED else TransferStatus.IN_PROGRESS))
        }
    }

    fun cancelTransfer(transferId: String) {
        feedback.play(FeedbackCue.TAP)
        TransferController.cancel(transferId)
        _activeTransfers.update { map ->
            val current = map[transferId] ?: return@update map
            map + (transferId to current.copy(status = TransferStatus.CANCELLED, errorMessage = "Cancelled"))
        }
        val stillActive = _activeTransfers.value.values.any {
            it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED
        }
        if (!stillActive) TransferForegroundService.stop(getApplication())
    }

    fun addFolderAsZip(treeUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            showBanner("Zipping folder for transfer…")
            val item = FolderZipHelper.zipFolderTree(getApplication(), treeUri)
            if (item != null) {
                _queuedItems.update { it + item }
                feedback.play(FeedbackCue.SUCCESS)
                showBanner("Zipped & queued ${item.name}")
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Folder is empty or restricted (pick a subfolder inside Downloads/Documents)")
            }
        }
    }

    fun pushClipboardToPeer(peer: PeerDevice, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            showBanner("Clipboard is empty")
            return
        }
        val item = QueuedItem(
            id = UUID.randomUUID().toString(),
            name = "clipboard_${System.currentTimeMillis() % 10000}.txt",
            mimeType = "text/plain",
            sizeBytes = clean.toByteArray(Charsets.UTF_8).size.toLong(),
            kind = QueuedItemKind.TEXT,
            textPayload = clean,
        )
        feedback.play(FeedbackCue.SEND_START)
        viewModelScope.launch {
            val outcome = sendItemsViaBestTransport(
                peer = peer,
                items = listOf(item),
                pin = null,
                snippetForTransfer = { clean },
            )
            when (outcome) {
                is SendOutcome.Success -> {
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Pushed clipboard to ${peer.alias}")
                }
                is SendOutcome.PinRequired -> _pinPrompt.value = PinPromptState(peer, listOf(item))
                is SendOutcome.Failed -> {
                    feedback.play(FeedbackCue.ERROR)
                    showBanner(outcome.message)
                }
            }
        }
    }

    fun addManualPeer(rawAddress: String) {
        if (rawAddress.trim().startsWith("kiradrop://", ignoreCase = true)) {
            handlePairingLink(rawAddress)
            return
        }
        viewModelScope.launch {
            _isAddingManualPeer.value = true
            val result = discoveryEngine.addManualPeer(rawAddress, settings.value.port)
            _isAddingManualPeer.value = false
            result.onSuccess { peer ->
                feedback.play(FeedbackCue.DISCOVER)
                showBanner("Found ${peer.alias} (${peer.ip})")
            }.onFailure { err ->
                feedback.play(FeedbackCue.ERROR)
                showBanner(err.localizedMessage ?: "Device unreachable.")
            }
        }
    }

    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newItems = uris.mapNotNull { FileUtils.queryQueuedItem(getApplication(), it) }
            val skipped = uris.size - newItems.size
            if (newItems.isNotEmpty()) {
                _queuedItems.update { it + newItems }
                feedback.play(FeedbackCue.TAP)
                val msg = if (skipped > 0) {
                    "Selected ${newItems.size} file(s) ($skipped unreadable skipped)"
                } else {
                    "Selected ${newItems.size} file(s)"
                }
                showBanner(msg)
            } else {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Could not read the selected file(s)")
            }
        }
    }

    fun addApkFileToQueue(appName: String, sourceApkPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val ctx = getApplication<Application>()
            val source = File(sourceApkPath)
            if (!source.exists() || !source.canRead()) {
                feedback.play(FeedbackCue.ERROR)
                showBanner("Cannot read APK for $appName")
                return@launch
            }
            val safeFileName = "${appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk"
            val outDir = File(ctx.cacheDir, "shared_apks").apply { mkdirs() }
            // Prune stale APK copies older than 6 hours
            val staleCutoff = System.currentTimeMillis() - 6L * 60L * 60L * 1000L
            outDir.listFiles()?.filter { it.isFile && it.lastModified() < staleCutoff }?.forEach { it.delete() }
            val cachedApk = File(outDir, safeFileName)
            val uri = runCatching {
                source.inputStream().use { input ->
                    cachedApk.outputStream().use { output -> input.copyTo(output) }
                }
                androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", cachedApk)
            }.getOrElse {
                Uri.fromFile(source)
            }
            val size = if (cachedApk.exists()) cachedApk.length() else source.length()
            val item = QueuedItem(
                name = safeFileName,
                mimeType = "application/vnd.android.package-archive",
                sizeBytes = size,
                kind = QueuedItemKind.FILE,
                uriString = uri.toString(),
            )
            _queuedItems.update { it + item }
            feedback.play(FeedbackCue.TAP)
            showBanner("Added $appName APK to queue")
        }
    }

    fun addTextNoteToQueue(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = QueuedItem(
            id = UUID.randomUUID().toString(),
            name = "text_${System.currentTimeMillis() % 10000}.txt",
            mimeType = "text/plain",
            sizeBytes = clean.toByteArray(Charsets.UTF_8).size.toLong(),
            kind = QueuedItemKind.TEXT,
            textPayload = clean,
        )
        _queuedItems.update { it + item }
        feedback.play(FeedbackCue.TAP)
        showBanner("Added text to send queue")
    }

    fun removeQueuedItem(id: String) {
        feedback.play(FeedbackCue.TAP)
        _queuedItems.update { list -> list.filterNot { it.id == id } }
    }

    fun removeQueuedItems(ids: Set<String>) {
        if (ids.isEmpty()) return
        feedback.play(FeedbackCue.TAP)
        _queuedItems.update { list -> list.filterNot { it.id in ids } }
    }

    fun moveQueuedItem(id: String, delta: Int) {
        if (delta == 0) return
        _queuedItems.update { list ->
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@update list
            val targetIdx = (idx + delta).coerceIn(0, list.lastIndex)
            if (targetIdx == idx) return@update list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(targetIdx, item)
            mutable
        }
        feedback.play(FeedbackCue.TAP)
    }

    fun clearQueue() {
        feedback.play(FeedbackCue.TAP)
        _queuedItems.value = emptyList()
    }

    private suspend fun sendItemsViaBestTransport(
        peer: PeerDevice,
        items: List<QueuedItem>,
        pin: String?,
        snippetForTransfer: ((ActiveTransfer) -> String?)?,
    ): SendOutcome {
        val finishHandler: (ActiveTransfer) -> Unit = { t ->
            upsertActiveTransfer(t)
            val snippet = snippetForTransfer?.invoke(t)
            if (settings.value.saveToHistory) {
                recordHistory(t, peer.deviceType.displayLabel, snippet)
            }
        }
        return if (peer.channel == com.example.core.protocol.DiscoveryChannel.WEBRTC || peer.protocol == "webrtc") {
            webRtcDataDropManager.sendItems(
                peer = peer,
                items = items,
                settings = settings.value,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = finishHandler,
            )
        } else {
            transferClient.sendItems(
                peer = peer,
                items = items,
                settings = settings.value,
                selfFingerprint = _fingerprint.value,
                pin = pin,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = finishHandler,
            )
        }
    }

    fun sendToPeer(peer: PeerDevice, pin: String? = null) {
        val items = _queuedItems.value
        if (items.isEmpty()) {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Select files or text above first")
            return
        }
        feedback.play(FeedbackCue.SEND_START)
        viewModelScope.launch {
            val outcome = sendItemsViaBestTransport(
                peer = peer,
                items = items,
                pin = pin,
                snippetForTransfer = { t -> items.firstOrNull { it.id == t.fileId }?.textPayload },
            )
            when (outcome) {
                is SendOutcome.Success -> {
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Sent ${outcome.count} item(s) to ${peer.alias}")
                    _pinPrompt.value = null
                    if (settings.value.autoFinish) _queuedItems.value = emptyList()
                }
                is SendOutcome.PinRequired -> {
                    feedback.play(FeedbackCue.INCOMING_REQUEST)
                    _pinPrompt.value = PinPromptState(peer, items)
                }
                is SendOutcome.Failed -> {
                    feedback.play(FeedbackCue.ERROR)
                    showBanner(outcome.message)
                    _failedTransfers.update { list ->
                        val next = list.filterNot { it.peer.fingerprint == peer.fingerprint && it.items == items }
                        (next + FailedTransferBatch(peer = peer, items = items, errorMessage = outcome.message)).takeLast(10)
                    }
                }
            }
        }
    }

    fun retryFailedTransfer(batch: FailedTransferBatch) {
        _failedTransfers.update { list -> list.filterNot { it.id == batch.id } }
        viewModelScope.launch {
            val outcome = sendItemsViaBestTransport(
                peer = batch.peer,
                items = batch.items,
                pin = null,
                snippetForTransfer = null,
            )
            when (outcome) {
                is SendOutcome.Success -> {
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Retried & sent ${outcome.count} item(s) to ${batch.peer.alias}")
                }
                is SendOutcome.Failed -> {
                    _failedTransfers.update { it + batch.copy(errorMessage = outcome.message, failedAtMs = System.currentTimeMillis()) }
                    showBanner("Retry failed: ${outcome.message}")
                }
                is SendOutcome.PinRequired -> _pinPrompt.value = PinPromptState(batch.peer, batch.items)
            }
        }
    }

    fun retryAllFailedTransfers() {
        val pending = _failedTransfers.value
        pending.forEach { retryFailedTransfer(it) }
    }

    fun dismissFailedTransfer(id: String) {
        _failedTransfers.update { list -> list.filterNot { it.id == id } }
    }

    private fun autoRetryFailedForPeer(peer: PeerDevice) {
        val matching = _failedTransfers.value.filter {
            (peer.fingerprint.isNotBlank() && it.peer.fingerprint == peer.fingerprint) || it.peer.ip == peer.ip
        }
        matching.forEach { retryFailedTransfer(it.copy(peer = peer)) }
    }

    fun updateVaultBiometricEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateVaultBiometricEnabled(enabled)
        showBanner(if (enabled) "Biometric Vault unlock enabled" else "Biometric Vault unlock disabled")
    }

    fun updatePeerCustomLabel(
        peer: PeerDevice,
        nickname: String,
        emoji: String,
        pinned: Boolean,
        autoAcceptOverride: Boolean? = null,
        bypassQuietHours: Boolean = false,
    ) = viewModelScope.launch {
        val key = peer.fingerprint.ifBlank { peer.ip }
        settingsRepo.updatePeerCustomLabel(key, nickname, emoji, pinned, autoAcceptOverride, bypassQuietHours)
        showBanner(if (pinned) "Pinned ${nickname.ifBlank { peer.alias }}" else "Saved device rules")
    }

    fun setAppLockPin(pin: String) = viewModelScope.launch {
        val clean = pin.filter(Char::isDigit).take(6)
        if (clean.length < 4) return@launch
        val (salt, hash) = com.example.core.security.EncryptedVaultManager.hashPin(clean)
        settingsRepo.updateAppLockPin(hash = hash, salt = salt, enabled = true)
        showBanner("App Lock enabled")
    }

    fun clearAppLockPin() = viewModelScope.launch {
        settingsRepo.updateAppLockPin(hash = "", salt = "", enabled = false)
        showBanner("App Lock removed")
    }

    fun updateAppLockEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateAppLockEnabled(enabled)
    }

    fun updateAppLockBiometric(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateAppLockBiometric(enabled)
    }

    fun updateAppLockTimeout(seconds: Int) = viewModelScope.launch {
        settingsRepo.updateAppLockTimeout(seconds)
    }

    fun scheduleDrop(peer: PeerDevice, delayMinutes: Int, sendWhenOnline: Boolean) = viewModelScope.launch {
        val items = _queuedItems.value
        if (items.isEmpty()) {
            showBanner("Select files before scheduling a drop")
            return@launch
        }
        val triggerAt = if (sendWhenOnline) 0L else System.currentTimeMillis() + delayMinutes.coerceAtLeast(1) * 60_000L
        val drop = ScheduledDrop(
            peerFingerprint = peer.fingerprint,
            peerAlias = peer.alias,
            peerIp = peer.ip,
            peerPort = peer.port,
            items = items,
            triggerAtMs = triggerAt,
            sendWhenOnline = sendWhenOnline,
        )
        settingsRepo.saveScheduledDrops(scheduledDrops.value + drop)
        _queuedItems.value = emptyList()
        showBanner(
            if (sendWhenOnline) "Queued to send when ${peer.alias} is online"
            else "Scheduled drop to ${peer.alias} in ${delayMinutes}m",
        )
    }

    fun cancelScheduledDrop(id: String) = viewModelScope.launch {
        settingsRepo.saveScheduledDrops(scheduledDrops.value.filterNot { it.id == id })
        showBanner("Scheduled drop cancelled")
    }

    fun sendScheduledDropNow(drop: ScheduledDrop) {
        val livePeer = discoveryEngine.peers.value.values.firstOrNull {
            (drop.peerFingerprint.isNotBlank() && it.fingerprint == drop.peerFingerprint) || it.ip == drop.peerIp
        } ?: PeerDevice(
            id = drop.peerFingerprint.ifBlank { drop.peerIp },
            alias = drop.peerAlias,
            ip = drop.peerIp,
            port = drop.peerPort,
            fingerprint = drop.peerFingerprint,
        )
        viewModelScope.launch {
            settingsRepo.saveScheduledDrops(scheduledDrops.value.filterNot { it.id == drop.id })
            val outcome = transferClient.sendItems(
                peer = livePeer,
                items = drop.items,
                settings = settings.value,
                selfFingerprint = _fingerprint.value,
                pin = null,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = { t ->
                    upsertActiveTransfer(t)
                    if (settings.value.saveToHistory) recordHistory(t, livePeer.deviceType.displayLabel, null)
                },
            )
            when (outcome) {
                is SendOutcome.Success -> {
                    feedback.play(FeedbackCue.SUCCESS)
                    showBanner("Scheduled drop sent to ${livePeer.alias}")
                }
                is SendOutcome.Failed -> {
                    _failedTransfers.update {
                        (it + FailedTransferBatch(peer = livePeer, items = drop.items, errorMessage = outcome.message)).takeLast(10)
                    }
                    showBanner("Scheduled drop failed: ${outcome.message}")
                }
                is SendOutcome.PinRequired -> _pinPrompt.value = PinPromptState(livePeer, drop.items)
            }
        }
    }

    private fun checkScheduledDropsForPeer(peer: PeerDevice) {
        val matching = scheduledDrops.value.filter { drop ->
            drop.sendWhenOnline &&
                ((peer.fingerprint.isNotBlank() && drop.peerFingerprint == peer.fingerprint) || drop.peerIp == peer.ip)
        }
        matching.forEach { sendScheduledDropNow(it) }
    }

    private fun checkDueScheduledDrops(nowMs: Long) {
        val due = scheduledDrops.value.filter { !it.sendWhenOnline && it.triggerAtMs in 1..nowMs }
        due.forEach { sendScheduledDropNow(it) }
    }

    fun createExpiringShareLink(
        label: String,
        items: List<QueuedItem>,
        maxDownloads: Int,
        ttlMinutes: Int,
    ): ExpiringShareLink? {
        if (items.isEmpty()) {
            showBanner("Select or queue files first")
            return null
        }
        val link = server.createExpiringLink(label, items, maxDownloads, ttlMinutes)
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Created expiring link (${if (maxDownloads == 0) "unlimited" else "${maxDownloads}x"}, ${ttlMinutes}m)")
        return link
    }

    fun revokeExpiringShareLink(token: String) {
        server.revokeExpiringLink(token)
        showBanner("Link revoked")
    }

    fun compressQueuedImagesAndStripExif() = viewModelScope.launch(Dispatchers.IO) {
        val current = _queuedItems.value
        val images = current.filter { it.mimeType.startsWith("image/") && it.uriString != null }
        if (images.isEmpty()) {
            showBanner("No images in queue to optimize")
            return@launch
        }
        var optimized = 0
        var savedBytes = 0L
        val next = current.map { item ->
            if (!item.mimeType.startsWith("image/") || item.uriString == null) item
            else {
                val res = com.example.core.files.MediaAndArchiveTools.compressImageAndStripExif(getApplication(), item)
                val out = res.getOrNull()
                if (out != null) {
                    optimized++
                    savedBytes += (item.sizeBytes - out.sizeBytes).coerceAtLeast(0L)
                    out
                } else item
            }
        }
        _queuedItems.value = next
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Optimized $optimized image(s), EXIF stripped (saved ${formatBytes(savedBytes)})")
    }

    fun mergeQueuedImagesToPdf() = viewModelScope.launch(Dispatchers.IO) {
        val images = _queuedItems.value.filter { it.mimeType.startsWith("image/") && it.uriString != null }
        if (images.isEmpty()) {
            showBanner("Add at least 1 image to make a PDF")
            return@launch
        }
        val res = com.example.core.files.MediaAndArchiveTools.mergeImagesToPdf(
            context = getApplication(),
            images = images,
            outputName = "kiraDrop_${System.currentTimeMillis() % 100000}.pdf",
        )
        res.onSuccess { pdfItem ->
            _queuedItems.update { list -> list + pdfItem }
            feedback.play(FeedbackCue.SUCCESS)
            showBanner("Created ${pdfItem.name} (${formatBytes(pdfItem.sizeBytes)})")
        }.onFailure { err ->
            showBanner("PDF merge failed: ${err.localizedMessage}")
        }
    }

    fun togglePinMeshMessage(msgId: String) = viewModelScope.launch {
        val cur = pinnedMeshMsgIds.value
        val next = if (msgId in cur) cur - msgId else cur + msgId
        settingsRepo.savePinnedMeshMsgIds(next)
        showBanner(if (msgId in next) "Message pinned" else "Message unpinned")
    }

    fun sendMeshPoll(
        question: String,
        options: List<String>,
        targetFingerprint: String = "",
        channelName: String = "",
    ) {
        val encoded = com.example.core.mesh.MeshPollCodec.encodePoll(question, options)
        sendMeshMessage(text = encoded, targetFingerprint = targetFingerprint, channelName = channelName)
    }

    fun sendMeshPollVote(
        pollId: String,
        optionIndex: Int,
        targetFingerprint: String = "",
        channelName: String = "",
    ) {
        val encoded = com.example.core.mesh.MeshPollCodec.encodeVote(pollId, optionIndex, _fingerprint.value.ifBlank { "me" })
        val sent = meshChatEngine.sendMessage(
            text = encoded,
            targetFingerprint = targetFingerprint,
            channelName = channelName,
        )
        insertOutgoingMesh(sent)
    }

    fun clearStorageCacheNow() = viewModelScope.launch(Dispatchers.IO) {
        val freed = com.example.core.files.StorageUsageHelper.clearReclaimable(getApplication())
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Cleaned ${formatBytes(freed)} from cache")
    }

    fun updateAutoSortMode(mode: AutoSortMode) = viewModelScope.launch {
        settingsRepo.updateAutoSortMode(mode)
        showBanner("Auto-sort: ${mode.label}")
    }

    fun addQuickSnippet(title: String, body: String) = viewModelScope.launch {
        val cleanBody = body.trim().take(1000)
        if (cleanBody.isEmpty()) return@launch
        val cleanTitle = title.trim().ifBlank { cleanBody.take(24) }.take(40)
        val snippet = QuickSnippet(title = cleanTitle, body = cleanBody)
        settingsRepo.saveQuickSnippets((quickSnippets.value + snippet).takeLast(30))
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Saved snippet \"$cleanTitle\"")
    }

    fun deleteQuickSnippet(id: String) = viewModelScope.launch {
        settingsRepo.saveQuickSnippets(quickSnippets.value.filterNot { it.id == id })
        showBanner("Snippet deleted")
    }

    fun queueQuickSnippet(snippet: QuickSnippet) {
        addTextNoteToQueue(snippet.body)
    }

    fun batchRenameQueuedItems(prefix: String, addNumbering: Boolean) {
        val cleanPrefix = prefix.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (cleanPrefix.isEmpty() && !addNumbering) return
        val current = _queuedItems.value
        if (current.isEmpty()) return
        val padWidth = current.size.toString().length.coerceAtLeast(2)
        val renamed = current.mapIndexed { idx, item ->
            val dot = item.name.lastIndexOf('.')
            val ext = if (dot > 0 && dot < item.name.length - 1) item.name.substring(dot) else ""
            val origBase = if (dot > 0) item.name.substring(0, dot) else item.name
            val base = cleanPrefix.ifEmpty { origBase }
            val num = if (addNumbering) "_${(idx + 1).toString().padStart(padWidth, '0')}" else ""
            item.copy(name = "$base$num$ext")
        }
        _queuedItems.value = renamed
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Renamed ${renamed.size} queued item(s)")
    }

    fun setHistorySelfDestruct(recordId: Long, minutes: Int) = viewModelScope.launch {
        val next = selfDestructTargets.value.toMutableMap()
        if (minutes <= 0) {
            next.remove(recordId)
            settingsRepo.saveSelfDestructTargets(next)
            showBanner("Self-destruct timer cleared")
        } else {
            next[recordId] = System.currentTimeMillis() + minutes * 60_000L
            settingsRepo.saveSelfDestructTargets(next)
            val label = if (minutes >= 60) "${minutes / 60}h" else "${minutes}m"
            showBanner("Self-destruct armed ($label)")
        }
    }

    fun shredHistoryItemNow(record: TransferRecordEntity) = viewModelScope.launch(Dispatchers.IO) {
        shredRecordInternal(record)
        val next = selfDestructTargets.value.toMutableMap().apply { remove(record.id) }
        settingsRepo.saveSelfDestructTargets(next)
        feedback.play(FeedbackCue.TAP)
        showBanner("Shredded ${record.fileName}")
    }

    private suspend fun shredRecordInternal(record: TransferRecordEntity) {
        record.localUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
            runCatching {
                val uri = Uri.parse(uriStr)
                if (uri.scheme == "file") {
                    uri.path?.let { File(it).takeIf(File::exists)?.delete() }
                } else {
                    getApplication<Application>().contentResolver.delete(uri, null, null)
                }
            }
        }
        historyRepo.deleteTransfer(record.id)
    }

    private suspend fun purgeExpiredSelfDestructs(nowMs: Long) {
        val targets = selfDestructTargets.value
        val expiredIds = targets.filterValues { it in 1..nowMs }.keys
        if (expiredIds.isEmpty()) return
        val snapshot = historyRepo.getHistorySnapshot()
        snapshot.filter { it.id in expiredIds }.forEach { shredRecordInternal(it) }
        val remaining = targets.filterKeys { it !in expiredIds }
        settingsRepo.saveSelfDestructTargets(remaining)
    }

    fun updateSoundTheme(theme: SoundTheme) = viewModelScope.launch {
        feedback.soundTheme = theme
        settingsRepo.updateSoundTheme(theme)
        feedback.previewSoundTheme(theme)
        showBanner("Sound theme: ${theme.label}")
    }

    fun updateSplitChunkMb(mb: Int) = viewModelScope.launch {
        settingsRepo.updateSplitChunkMb(mb)
        showBanner(if (mb <= 0) "Auto-split turned off" else "Large file split set to ${mb} MB parts")
    }

    fun splitQueuedLargeFiles(chunkMbOverride: Int = 0) = viewModelScope.launch(Dispatchers.IO) {
        val chunkMb = if (chunkMbOverride > 0) chunkMbOverride else settings.value.splitChunkMb.takeIf { it > 0 } ?: 25
        val current = _queuedItems.value
        if (current.isEmpty()) return@launch
        val out = mutableListOf<QueuedItem>()
        var splitCount = 0
        current.forEach { item ->
            if (item.kind == QueuedItemKind.FILE && item.sizeBytes > chunkMb * 1024L * 1024L) {
                val res = com.example.core.files.SplitFileHelper.splitQueuedItem(getApplication(), item, chunkMb)
                val parts = res.getOrNull()
                if (parts != null && parts.size > 1) {
                    out += parts
                    splitCount++
                } else {
                    out += item
                }
            } else {
                out += item
            }
        }
        _queuedItems.value = out
        if (splitCount > 0) {
            feedback.play(FeedbackCue.SUCCESS)
            showBanner("Split $splitCount file(s) into ${out.size} total item(s) (${chunkMb} MB parts)")
        } else {
            showBanner("No queued files exceed ${chunkMb} MB")
        }
    }

    fun rejoinSplitParts(partUris: List<Uri>) = viewModelScope.launch(Dispatchers.IO) {
        if (partUris.size < 2) {
            showBanner("Select at least 2 .part files to rejoin")
            return@launch
        }
        val res = com.example.core.files.SplitFileHelper.rejoinParts(getApplication(), partUris)
        res.onSuccess { name ->
            feedback.play(FeedbackCue.SUCCESS)
            showBanner("Rejoined into Downloads/kiraDrop/Rejoined/$name")
        }.onFailure { err ->
            feedback.play(FeedbackCue.ERROR)
            showBanner("Rejoin failed: ${err.localizedMessage}")
        }
    }

    fun updateWatchFolderConfig(uri: String, label: String, enabled: Boolean, targetPeer: PeerDevice?) = viewModelScope.launch {
        val current = settings.value
        val fp = targetPeer?.fingerprint ?: current.watchFolderTargetFp
        val alias = targetPeer?.alias ?: current.watchFolderTargetAlias
        val ip = targetPeer?.ip ?: current.watchFolderTargetIp
        val port = targetPeer?.port ?: current.watchFolderTargetPort
        settingsRepo.updateWatchFolder(
            uri = uri,
            label = label,
            enabled = enabled,
            targetFp = fp,
            targetAlias = alias,
            targetIp = ip,
            targetPort = port,
        )
        showBanner(if (enabled && uri.isNotBlank()) "Watching \"$label\" for auto-sync" else "Watch-folder updated")
    }

    fun setWatchFolderEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setWatchFolderEnabled(enabled)
        showBanner(if (enabled) "Watch-folder auto-sync enabled" else "Watch-folder auto-sync paused")
    }

    fun clearWatchFolder() = viewModelScope.launch {
        settingsRepo.updateWatchFolder(
            uri = "",
            label = "",
            enabled = false,
            targetFp = "",
            targetAlias = "",
            targetIp = "",
            targetPort = settings.value.port,
        )
        showBanner("Watch-folder cleared")
    }

    fun updateWalkieAutoPlay(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateWalkieAutoPlay(enabled)
        showBanner(if (enabled) "Walkie-talkie auto-play enabled" else "Walkie-talkie auto-play off")
    }

    private suspend fun checkWatchFolderAutoSync() {
        val s = settings.value
        if (!s.watchFolderEnabled || s.watchFolderUri.isBlank() || s.watchFolderTargetIp.isBlank()) return
        val seen = settingsRepo.parseWatchFolderSeen(s.watchFolderSeenJson).toMutableSet()
        val found = com.example.core.files.WatchFolderManager.scanNewFiles(getApplication(), s.watchFolderUri, seen)
        if (found.isEmpty()) return
        val peer = discoveryEngine.peers.value.values.firstOrNull {
            (s.watchFolderTargetFp.isNotBlank() && it.fingerprint == s.watchFolderTargetFp) || it.ip == s.watchFolderTargetIp
        } ?: PeerDevice(
            id = s.watchFolderTargetFp.ifBlank { s.watchFolderTargetIp },
            alias = s.watchFolderTargetAlias.ifBlank { "Favourite" },
            ip = s.watchFolderTargetIp,
            port = s.watchFolderTargetPort,
            fingerprint = s.watchFolderTargetFp,
        )
        val items = found.map { it.item }
        val outcome = transferClient.sendItems(
            peer = peer,
            items = items,
            settings = s,
            selfFingerprint = _fingerprint.value,
            pin = null,
            onTransferUpdate = { upsertActiveTransfer(it) },
            onTransferFinished = { t ->
                upsertActiveTransfer(t)
                if (s.saveToHistory) recordHistory(t, peer.deviceType.displayLabel, null)
            },
        )
        if (outcome is SendOutcome.Success) {
            found.forEach { seen.add(it.key) }
            settingsRepo.saveWatchFolderSeen(seen)
            showBanner("Auto-synced ${found.size} new file(s) to ${peer.alias}")
        }
    }

    fun dismissPinPrompt() { _pinPrompt.value = null }
    fun respondIncoming(sessionId: String, accepted: Boolean) {
        feedback.play(if (accepted) FeedbackCue.SEND_START else FeedbackCue.TAP)
        server.respondToRequest(sessionId, accepted)
    }

    fun openPreview(item: QueuedItem, sourceBounds: PreviewSourceBounds? = null) {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            val text = if (item.kind == QueuedItemKind.TEXT) item.textPayload
            else if (item.mimeType.startsWith("text/") && item.uriString != null) {
                withContext(Dispatchers.IO) { FileUtils.readTextPreview(getApplication(), item.uriString) }
            } else null
            _previewTarget.value = PreviewTarget(item.name, item.mimeType, item.sizeBytes, item.uriString, text, item.sha256, sourceBounds)
        }
    }

    fun openHistoryPreview(record: TransferRecordEntity, sourceBounds: PreviewSourceBounds? = null) {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            val text = record.textPreview ?: if (record.mimeType.startsWith("text/") && record.localUri != null) {
                withContext(Dispatchers.IO) { FileUtils.readTextPreview(getApplication(), record.localUri) }
            } else null
            _previewTarget.value = PreviewTarget(record.fileName, record.mimeType, record.sizeBytes, record.localUri, text, record.sha256, sourceBounds)
        }
    }

    fun closePreview() { _previewTarget.value = null }

    fun toggleTrustPeer(peer: PeerDevice) {
        viewModelScope.launch {
            feedback.play(FeedbackCue.TAP)
            if (peer.isTrusted) {
                historyRepo.untrustPeer(peer.fingerprint)
                showBanner("Removed ${peer.alias} from Favourites")
            } else {
                historyRepo.trustPeer(
                    TrustedPeerEntity(peer.fingerprint, peer.alias, peer.ip, peer.port, peer.deviceType.name)
                )
                showBanner("Added ${peer.alias} to Favourites")
            }
        }
    }

    fun setPeerAutoAccept(fingerprint: String, autoAccept: Boolean) = viewModelScope.launch {
        historyRepo.setPeerAutoAccept(fingerprint, autoAccept)
        showBanner(if (autoAccept) "Auto-accept enabled for device" else "Auto-accept disabled for device")
    }

    fun untrustPeer(fingerprint: String) = viewModelScope.launch { historyRepo.untrustPeer(fingerprint) }
    fun deleteHistoryItem(id: Long) = viewModelScope.launch { historyRepo.deleteTransfer(id) }

    fun deleteHistoryItems(ids: Set<Long>) {
        if (ids.isEmpty()) return
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            ids.forEach { id -> historyRepo.deleteTransfer(id) }
        }
    }
    fun clearHistory() = viewModelScope.launch { historyRepo.clearHistory(); showBanner("History cleared") }

    // Settings updaters
    fun updateAlias(alias: String) = viewModelScope.launch { settingsRepo.updateAlias(alias) }
    fun updateDeviceType(type: DevicePlatform) = viewModelScope.launch { settingsRepo.updateDeviceType(type) }
    fun updatePort(port: Int) = viewModelScope.launch { settingsRepo.updatePort(port) }
    fun updateMulticast(addr: String) = viewModelScope.launch { settingsRepo.updateMulticast(addr) }
    fun updateUseHttps(v: Boolean) = viewModelScope.launch { settingsRepo.updateUseHttps(v) }
    fun updateQuickSave(v: Boolean) = viewModelScope.launch { settingsRepo.updateQuickSave(v) }
    fun updateQuickSaveFavourites(v: Boolean) = viewModelScope.launch { settingsRepo.updateQuickSaveFavourites(v) }
    fun updateRequirePin(v: Boolean) = viewModelScope.launch { settingsRepo.updateRequirePin(v) }
    fun updateReceivePin(pin: String) = viewModelScope.launch { settingsRepo.updateReceivePin(pin) }
    fun updateCustomDestination(uri: String, label: String) = viewModelScope.launch {
        settingsRepo.updateCustomDestination(uri, label)
        showBanner("Save folder set to $label")
    }
    fun updateSaveGallery(v: Boolean) = viewModelScope.launch { settingsRepo.updateSaveGallery(v) }
    fun updateAutoFinish(v: Boolean) = viewModelScope.launch { settingsRepo.updateAutoFinish(v) }
    fun updateSaveHistory(v: Boolean) = viewModelScope.launch { settingsRepo.updateSaveHistory(v) }
    fun updateVerifyChecksums(v: Boolean) = viewModelScope.launch { settingsRepo.updateVerifyChecksums(v) }
    fun updateLinkAutoAccept(v: Boolean) = viewModelScope.launch { settingsRepo.updateLinkAutoAccept(v) }
    fun updateCreateChecksums(v: Boolean) = viewModelScope.launch { settingsRepo.updateCreateChecksums(v) }
    fun updateAnimations(v: Boolean) = viewModelScope.launch { settingsRepo.updateAnimations(v) }
    fun updateSoundEnabled(v: Boolean) = viewModelScope.launch {
        feedback.soundEnabled = v
        settingsRepo.updateSoundFeedback(v)
        if (v) feedback.play(FeedbackCue.DISCOVER)
    }
    fun updateHapticEnabled(v: Boolean) = viewModelScope.launch {
        feedback.hapticEnabled = v
        settingsRepo.updateHapticFeedback(v)
        if (v) feedback.play(FeedbackCue.TAP)
    }
    fun updateAdvancedVisible(v: Boolean) = viewModelScope.launch { settingsRepo.updateAdvancedVisible(v) }
    fun updateTheme(t: ThemePreference) = viewModelScope.launch { settingsRepo.updateTheme(t) }
    fun updateAccent(a: AccentPalette) = viewModelScope.launch { settingsRepo.updateAccent(a) }
    fun updateSendMode(m: SendMode) = viewModelScope.launch { settingsRepo.updateSendMode(m) }
    fun updateLanguage(lang: AppLanguage) = viewModelScope.launch { settingsRepo.updateLanguage(lang) }
    fun updateReceiveChime(chime: ReceiveChime) = viewModelScope.launch {
        feedback.receiveChime = chime
        settingsRepo.updateReceiveChime(chime)
        feedback.previewChime(chime)
    }
    fun updateVisibilityTimer(minutes: Int) = viewModelScope.launch {
        settingsRepo.updateVisibilityTimer(minutes)
        startVisibilityCountdown(minutes)
    }
    fun updateAutoCleanupZips(v: Boolean) = viewModelScope.launch { settingsRepo.updateAutoCleanupZips(v) }
    fun updateSharedClipboard(v: Boolean) = viewModelScope.launch {
        settingsRepo.updateSharedClipboard(v)
        showBanner(if (v) "Shared LAN clipboard sync enabled" else "Shared clipboard sync disabled")
    }
    fun updateBleDiscovery(v: Boolean) = viewModelScope.launch {
        settingsRepo.updateBleDiscovery(v)
        if (v) {
            val started = bleBeacon.start(_fingerprint.value)
            showBanner(if (started) "BLE discovery beacon active" else "Enable Bluetooth or grant permission for BLE beacons")
        } else {
            bleBeacon.stop()
            showBanner("BLE discovery beacon stopped")
        }
    }
    fun setOnboardingCompleted(v: Boolean) = viewModelScope.launch { settingsRepo.setOnboardingCompleted(v) }

    fun updateDuplicateGuardAction(action: DuplicateFileAction) = viewModelScope.launch {
        settingsRepo.updateDuplicateGuardAction(action)
        showBanner("Duplicate guard: ${action.label}")
    }

    fun updateBandwidthCapMbps(mbps: Int) = viewModelScope.launch {
        settingsRepo.updateBandwidthCapMbps(mbps)
        showBanner(if (mbps <= 0) "Transfer speed cap removed" else "Speed capped at $mbps MB/s")
    }

    fun updateQuietHours(enabled: Boolean, startHour: Int, endHour: Int) = viewModelScope.launch {
        settingsRepo.updateQuietHours(enabled, startHour, endHour)
        showBanner(
            if (enabled) "Quiet hours active (${"%02d:00".format(startHour)}–${"%02d:00".format(endHour)})"
            else "Quiet hours turned off"
        )
    }

    fun updateHistoryRetentionDays(days: Int) = viewModelScope.launch(Dispatchers.IO) {
        settingsRepo.updateHistoryRetentionDays(days)
        val purged = if (days > 0) historyRepo.purgeHistoryOlderThanDays(days) else 0
        showBanner(
            when {
                days <= 0 -> "History kept forever"
                purged > 0 -> "Retention set to $days days (cleared $purged old item(s))"
                else -> "Auto-delete history older than $days days"
            }
        )
    }

    fun updateSharedFolder(uri: String, label: String, enabled: Boolean) = viewModelScope.launch {
        settingsRepo.updateSharedFolder(uri, label, enabled)
        showBanner(if (enabled) "Sharing folder \"$label\" on LAN web portal" else "Shared folder cleared")
    }

    fun setSharedFolderEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setSharedFolderEnabled(enabled)
        showBanner(if (enabled) "Shared folder browser enabled" else "Shared folder browser paused")
    }

    fun exportSettingsProfile(targetUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val json = settingsRepo.exportProfileJson(settings.value)
            getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output file")
            feedback.play(FeedbackCue.SUCCESS)
            showBanner("Exported settings & theme profile")
        }.onFailure {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Profile export failed: ${it.localizedMessage}")
        }
    }

    fun importSettingsProfile(sourceUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val raw = getApplication<Application>().contentResolver.openInputStream(sourceUri)?.use { input ->
                input.bufferedReader().readText()
            } ?: error("Cannot read profile file")
            val name = settingsRepo.importProfileJson(raw).getOrThrow()
            feedback.play(FeedbackCue.SUCCESS)
            showBanner("Imported profile ($name)")
        }.onFailure {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Import failed: ${it.localizedMessage ?: "Invalid profile JSON"}")
        }
    }

    fun regenerateFingerprint() = viewModelScope.launch {
        val next = settingsRepo.regenerateFingerprint { TlsIdentityManager.generateDeviceFingerprint() }
        _fingerprint.value = next
        feedback.play(FeedbackCue.SUCCESS)
        showBanner("Generated new SHA-256 fingerprint")
    }

    private fun upsertActiveTransfer(transfer: ActiveTransfer) {
        var snapshot: Map<String, ActiveTransfer> = emptyMap()
        _activeTransfers.update { current ->
            val updated = current + (transfer.id to transfer)
            snapshot = updated
            updated
        }
        if (transfer.speedBytesPerSec > 0L) {
            _speedHistory.update { map ->
                val list = (map[transfer.id].orEmpty() + transfer.speedBytesPerSec).takeLast(24)
                map + (transfer.id to list)
            }
        }
        val activeList = snapshot.values.filter {
            it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED || it.status == TransferStatus.PENDING_APPROVAL
        }
        if (activeList.isNotEmpty()) {
            val totalBytes = activeList.sumOf { it.totalBytes }.coerceAtLeast(1L)
            val doneBytes = activeList.sumOf { it.transferredBytes }
            val percent = ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
            val first = activeList.first()
            val paused = activeList.all { it.status == TransferStatus.PAUSED }
            val dir = if (first.direction == TransferDirection.SEND) "Sending" else "Receiving"
            val title = if (activeList.size == 1) "$dir ${first.fileName}" else "$dir ${activeList.size} files"
            val detail = if (paused) "Paused · $percent%" else "${first.peerAlias} · $percent%"
            TransferForegroundService.update(getApplication(), title, detail, percent, paused = paused)
        } else {
            TransferForegroundService.stop(getApplication())
        }
    }

    private fun recordHistory(transfer: ActiveTransfer, platformLabel: String, textPreview: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepo.recordTransfer(
                TransferRecordEntity(
                    fileName = transfer.fileName,
                    mimeType = transfer.mimeType,
                    sizeBytes = maxOf(transfer.totalBytes, transfer.transferredBytes),
                    direction = if (transfer.direction == TransferDirection.SEND) "SEND" else "RECEIVE",
                    status = transfer.status.name,
                    peerAlias = transfer.peerAlias,
                    peerPlatform = platformLabel,
                    peerIp = transfer.peerIp,
                    localUri = transfer.localUri,
                    textPreview = textPreview?.take(2000),
                    sha256 = transfer.sha256,
                    timestampMs = System.currentTimeMillis(),
                )
            )
        }
    }

    fun updateAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateAutoCheckUpdates(enabled) }
    }

    fun updateAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateAutoUpdateEnabled(enabled) }
    }

    fun updateGitHubRepoSlug(slug: String) {
        val clean = slug.trim()
        if (!AppUpdateChecker.isValidRepoSlug(clean)) {
            showBanner("Use GitHub format: owner/repo")
            return
        }
        viewModelScope.launch {
            settingsRepo.updateRepoSlug(clean)
            showBanner("Update source saved: $clean")
        }
    }

    fun dismissUpdatePopup() {
        _showUpdatePopup.value = false
    }

    fun skipUpdateVersion(version: String) {
        _showUpdatePopup.value = false
        viewModelScope.launch {
            settingsRepo.updateSkippedUpdateVersion(version)
            showBanner("Skipped v$version")
        }
    }

    fun openUpdateUrl(url: String) {
        AppUpdateChecker.openExternalUrl(getApplication(), url)
    }

    @Volatile
    private var pendingInstallApkUri: String? = null

    fun openDownloadedUpdate(uriString: String) {
        val targetUri = uriString.ifBlank {
            (_updateState.value as? UpdateUiState.Ready)?.result?.uriString.orEmpty()
        }
        if (targetUri.isBlank()) {
            showBanner("Update APK not found — tap Check now to download again")
            return
        }
        when (val result = AppUpdateChecker.openDownloadedFile(getApplication(), targetUri)) {
            InstallLaunchResult.Launched -> {
                pendingInstallApkUri = null
            }
            InstallLaunchResult.NeedsUnknownSourcesPermission -> {
                pendingInstallApkUri = targetUri
                showBanner("Enable 'Allow from this source' for ${FluxProtocol.APP_BRAND}, then return to install")
            }
            is InstallLaunchResult.Failed -> {
                pendingInstallApkUri = null
                showBanner(result.reason)
            }
        }
    }

    fun resumePendingUpdateInstall() {
        val pending = pendingInstallApkUri ?: return
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            return
        }
        pendingInstallApkUri = null
        openDownloadedUpdate(pending)
    }

    fun checkForAppUpdates(manual: Boolean = true) {
        if (updateJob?.isActive == true) return
        val current = settings.value
        val repo = current.updateRepoSlug.ifBlank { FluxProtocol.DEFAULT_GITHUB_REPO }
        if (manual) {
            _updateState.value = UpdateUiState.Checking
            _showUpdatePopup.value = true
        }
        updateJob = viewModelScope.launch(Dispatchers.IO) {
            val result = AppUpdateChecker.checkLatestRelease(repo, FluxProtocol.APP_VERSION)
            val now = System.currentTimeMillis()
            settingsRepo.updateLastUpdateCheckMs(now)
            result.onSuccess { info ->
                if (info.isNewer) {
                    val isSkipped = !manual && current.skippedUpdateVersion == info.version
                    if (!isSkipped) {
                        _updateState.value = UpdateUiState.Available(info)
                        _showUpdatePopup.value = true
                        if (!manual && current.autoUpdateEnabled && info.downloadUrl.isNotBlank()) {
                            downloadAppUpdate(info)
                        }
                    }
                } else {
                    _updateState.value = UpdateUiState.UpToDate(FluxProtocol.APP_VERSION, now)
                    if (!manual) _showUpdatePopup.value = false
                }
            }.onFailure { err ->
                if (manual) {
                    _updateState.value = UpdateUiState.Error(err.message ?: "Unable to reach GitHub releases.")
                    _showUpdatePopup.value = true
                }
            }
        }
    }

    fun downloadAppUpdate(info: ReleaseUpdateInfo? = null) {
        val target = info ?: (_updateState.value as? UpdateUiState.Available)?.info ?: return
        if (target.downloadUrl.isBlank()) {
            openUpdateUrl(target.htmlUrl)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _updateState.value = UpdateUiState.Downloading(target, 0f, 0L, target.assetSizeBytes)
            val res = AppUpdateChecker.downloadUpdateApk(
                context = getApplication(),
                info = target,
                onProgress = { frac, done, total ->
                    _updateState.value = UpdateUiState.Downloading(target, frac, done, total)
                },
            )
            res.onSuccess { saved ->
                _updateState.value = UpdateUiState.Ready(target, saved)
                _showUpdatePopup.value = true
                showBanner("Update v${target.version} downloaded")
            }.onFailure { err ->
                _updateState.value = UpdateUiState.Error(err.message ?: "Download failed.")
                _showUpdatePopup.value = true
            }
        }
    }
}
