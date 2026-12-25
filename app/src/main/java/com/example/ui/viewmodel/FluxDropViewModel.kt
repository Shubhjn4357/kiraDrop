package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.feedback.FeedbackCue
import com.example.core.feedback.FeedbackManager
import com.example.core.files.FileUtils
import com.example.core.files.FolderZipHelper
import com.example.core.files.HistoryCodec
import com.example.core.media.VoiceNoteManager
import com.example.core.model.AccentPalette
import com.example.core.model.ActiveTransfer
import com.example.core.model.AppLanguage
import com.example.core.model.EphemeralTimer
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.ReceiveChime
import com.example.core.model.SendMode
import com.example.core.model.ThemePreference
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.model.formatBytes
import com.example.core.network.BleMeshBeacon
import com.example.core.network.DiscoveryEngine
import com.example.core.network.FluxDropServer
import com.example.core.network.MeshChatEngine
import com.example.core.network.SendOutcome
import com.example.core.network.TransferClient
import com.example.core.network.WifiDirectGroupState
import com.example.core.network.WifiDirectManager
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.PairingLinkParser
import com.example.core.security.EncryptedVaultManager
import com.example.core.security.MeshCrypto
import com.example.core.security.TlsIdentityManager
import com.example.core.security.VaultItem
import com.example.core.service.ReceiveModeBus
import com.example.core.service.ReceiveQuickTileService
import com.example.core.service.ReceiveWidgetProvider
import com.example.core.service.ShareShortcutHelper
import com.example.core.service.TransferController
import com.example.core.service.TransferForegroundService
import com.example.data.FluxDatabase
import com.example.data.MeshMessageEntity
import com.example.data.PendingMeshPacketEntity
import com.example.data.SettingsRepository
import com.example.data.TransferHistoryRepository
import com.example.data.TransferRecordEntity
import com.example.data.TrustedPeerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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

data class PreviewTarget(
    val title: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uriString: String? = null,
    val textContent: String? = null,
    val sha256: String? = null,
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
    val vaultItems: StateFlow<List<VaultItem>> = vaultManager.items
    val wifiDirectState: StateFlow<WifiDirectGroupState> = wifiDirectManager.groupState

    private val _fingerprint = MutableStateFlow("")
    val fingerprint: StateFlow<String> = _fingerprint.asStateFlow()

    private val _localIp = MutableStateFlow("192.0.0.4")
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

    private val _selectedSwarmIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedSwarmIds: StateFlow<Set<String>> = _selectedSwarmIds.asStateFlow()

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

    private val _previewTarget = MutableStateFlow<PreviewTarget?>(null)
    val previewTarget: StateFlow<PreviewTarget?> = _previewTarget.asStateFlow()

    private val _pinPrompt = MutableStateFlow<PinPromptState?>(null)
    val pinPrompt: StateFlow<PinPromptState?> = _pinPrompt.asStateFlow()

    private val _isAddingManualPeer = MutableStateFlow(false)
    val isAddingManualPeer: StateFlow<Boolean> = _isAddingManualPeer.asStateFlow()

    private val _isAutoScanning = MutableStateFlow(false)
    val isAutoScanning: StateFlow<Boolean> = _isAutoScanning.asStateFlow()
    private var autoScanJob: Job? = null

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
                    )
                )
                if (inserted) {
                    _unreadMeshCount.update { it + 1 }
                    feedback.play(FeedbackCue.MESH_MESSAGE)
                }
            }
        },
        onClipboardReceived = { senderAlias, text ->
            val cb = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cb?.setPrimaryClip(android.content.ClipData.newPlainText("kiraDrop shared clipboard", text))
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
    )

    private val server = FluxDropServer(
        context = application,
        onPeerRegistered = { peer -> discoveryEngine.registerExternalPeer(peer) },
        onIncomingPrompt = { feedback.play(FeedbackCue.INCOMING_REQUEST) },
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
    )

    val discoveredPeers: StateFlow<List<PeerDevice>> = combine(
        discoveryEngine.peers,
        historyRepo.trustedPeers,
    ) { peerMap, trusted ->
        val trustedIds = trusted.map { it.fingerprint }.toSet()
        peerMap.values.map { p -> p.copy(isTrusted = p.fingerprint in trustedIds) }
            .sortedWith(compareByDescending<PeerDevice> { it.isTrusted }.thenByDescending { it.lastSeenMs })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

            // Periodically purge expired disappearing mesh messages & their local media
            launch(Dispatchers.IO) {
                while (true) {
                    val expired = historyRepo.purgeExpiredMeshMessages(System.currentTimeMillis())
                    expired.forEach { voiceNoteManager.deleteAttachmentFile(it.attachmentPath) }
                    delay(30_000L)
                }
            }

            server.start(effectiveServerSettings(initial), fp) { _queuedItems.value }
            discoveryEngine.start(effectiveServerSettings(initial), fp)
            meshChatEngine.start(effectiveServerSettings(initial), fp)
            if (initial.bleDiscoveryEnabled) bleBeacon.start(fp)
            syncSystemSurfaces(true, initial.deviceAlias)
            if (initial.visibilityTimerMinutes > 0) startVisibilityCountdown(initial.visibilityTimerMinutes)
            // Silently probe multicast + local /24 subnet on startup with zero popup dialogs
            runSilentAutoScan(initial.port, announceResult = false)

            ReceiveModeBus.onToggleRequested = { active ->
                viewModelScope.launch {
                    if (active && !server.isRunning.value) {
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
                    ShareShortcutHelper.publishFavouriteShortcuts(getApplication(), list)
                }
            }

            settingsRepo.settingsFlow.collect { updated ->
                feedback.soundEnabled = updated.soundFeedbackEnabled
                feedback.hapticEnabled = updated.hapticFeedbackEnabled
                feedback.receiveChime = updated.receiveChime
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
        stopVisibilityCountdown()
        ReceiveModeBus.onToggleRequested = null
        TransferController.onCancelAllCallback = null
        TransferForegroundService.stop(getApplication())
        voiceNoteManager.release()
        wifiDirectManager.release()
        vaultManager.clearTempShareCache()
        bleBeacon.stop()
        meshChatEngine.stop()
        discoveryEngine.stop()
        server.stop()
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
            var okCount = 0
            targets.forEach { peer ->
                launch {
                    throttle.withPermit {
                        val outcome = transferClient.sendItems(
                            peer = peer,
                            items = items,
                            settings = settings.value,
                            selfFingerprint = _fingerprint.value,
                            pin = null,
                            onTransferUpdate = { upsertActiveTransfer(it) },
                            onTransferFinished = { t ->
                                upsertActiveTransfer(t)
                                if (settings.value.saveToHistory) {
                                    recordHistory(t, peer.deviceType.displayLabel, null)
                                }
                            },
                        )
                        if (outcome is SendOutcome.Success) okCount++
                    }
                }
            }
            _selectedSwarmIds.value = emptySet()
        }
    }

    fun broadcastSharedClipboard(text: String) {
        if (text.isBlank()) {
            showBanner("Clipboard is empty")
            return
        }
        meshChatEngine.broadcastClipboard(text)
        feedback.play(FeedbackCue.SEND_START)
        showBanner("Shared clipboard across LAN mesh")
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

    fun sendMeshMessage(
        text: String,
        targetFingerprint: String = "",
        ephemeral: EphemeralTimer = EphemeralTimer.OFF,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        feedback.play(FeedbackCue.SEND_START)
        val sent = meshChatEngine.sendMessage(
            text = clean,
            targetFingerprint = targetFingerprint,
            expiresInSec = if (ephemeral.seconds > 0L) ephemeral.seconds else 0L,
            burnAfterRead = ephemeral == EphemeralTimer.BURN_AFTER_READ,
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

    fun sendMeshImage(
        uri: Uri,
        targetFingerprint: String = "",
        ephemeral: EphemeralTimer = EphemeralTimer.OFF,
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

    fun clearMeshChat() {
        viewModelScope.launch(Dispatchers.IO) {
            voiceNoteManager.stopPlayback()
            historyRepo.clearMeshMessages()
            showBanner("Mesh chat cleared")
        }
    }

    // Pairing Deep Link / Pasted Code
    fun handlePairingLink(raw: String) {
        val parsed = PairingLinkParser.parse(raw, settings.value.port)
        if (parsed == null) {
            feedback.play(FeedbackCue.ERROR)
            showBanner("Invalid pairing link or IP address")
            return
        }
        viewModelScope.launch {
            _isAddingManualPeer.value = true
            val result = discoveryEngine.addManualPeer("${parsed.host}:${parsed.port}", parsed.port)
            _isAddingManualPeer.value = false
            result.onSuccess { peer ->
                feedback.play(FeedbackCue.DISCOVER)
                showBanner("Paired with ${peer.alias} (${peer.ip})")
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

    private fun runSilentAutoScan(port: Int, announceResult: Boolean = false) {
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

    fun refreshNetwork() {
        feedback.play(FeedbackCue.TAP)
        runSilentAutoScan(settings.value.port, announceResult = false)
    }

    fun scanSubnet() {
        feedback.play(FeedbackCue.TAP)
        runSilentAutoScan(settings.value.port, announceResult = true)
    }

    fun restartServer() {
        feedback.play(FeedbackCue.TAP)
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
                showBanner("Folder is empty or unreadable")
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
            val outcome = transferClient.sendItems(
                peer = peer,
                items = listOf(item),
                settings = settings.value,
                selfFingerprint = _fingerprint.value,
                pin = null,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = { t ->
                    upsertActiveTransfer(t)
                    if (settings.value.saveToHistory) recordHistory(t, peer.deviceType.displayLabel, clean)
                },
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
            if (newItems.isNotEmpty()) {
                _queuedItems.update { it + newItems }
                feedback.play(FeedbackCue.TAP)
                showBanner("Selected ${newItems.size} file(s)")
            }
        }
    }

    fun addApkFileToQueue(appName: String, sourceApkPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(sourceApkPath)
            if (!file.exists()) {
                showBanner("Cannot read APK for $appName")
                return@launch
            }
            val uri = Uri.fromFile(file)
            val item = QueuedItem(
                name = "${appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.apk",
                mimeType = "application/vnd.android.package-archive",
                sizeBytes = file.length(),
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

    fun clearQueue() {
        feedback.play(FeedbackCue.TAP)
        _queuedItems.value = emptyList()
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
            val outcome = transferClient.sendItems(
                peer = peer,
                items = items,
                settings = settings.value,
                selfFingerprint = _fingerprint.value,
                pin = pin,
                onTransferUpdate = { upsertActiveTransfer(it) },
                onTransferFinished = { t ->
                    upsertActiveTransfer(t)
                    val snippet = items.firstOrNull { it.id == t.fileId }?.textPayload
                    if (settings.value.saveToHistory) {
                        recordHistory(t, peer.deviceType.displayLabel, snippet)
                    }
                },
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
                }
            }
        }
    }

    fun dismissPinPrompt() { _pinPrompt.value = null }
    fun respondIncoming(sessionId: String, accepted: Boolean) {
        feedback.play(if (accepted) FeedbackCue.SEND_START else FeedbackCue.TAP)
        server.respondToRequest(sessionId, accepted)
    }

    fun openPreview(item: QueuedItem) {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            val text = if (item.kind == QueuedItemKind.TEXT) item.textPayload
            else if (item.mimeType.startsWith("text/") && item.uriString != null) {
                withContext(Dispatchers.IO) { FileUtils.readTextPreview(getApplication(), item.uriString) }
            } else null
            _previewTarget.value = PreviewTarget(item.name, item.mimeType, item.sizeBytes, item.uriString, text, item.sha256)
        }
    }

    fun openHistoryPreview(record: TransferRecordEntity) {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            val text = record.textPreview ?: if (record.mimeType.startsWith("text/") && record.localUri != null) {
                withContext(Dispatchers.IO) { FileUtils.readTextPreview(getApplication(), record.localUri) }
            } else null
            _previewTarget.value = PreviewTarget(record.fileName, record.mimeType, record.sizeBytes, record.localUri, text, record.sha256)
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
}
