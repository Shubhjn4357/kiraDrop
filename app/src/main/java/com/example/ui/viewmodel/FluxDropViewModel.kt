package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.feedback.FeedbackCue
import com.example.core.feedback.FeedbackManager
import com.example.core.files.FileUtils
import com.example.core.files.FolderZipHelper
import com.example.core.model.AccentPalette
import com.example.core.model.ActiveTransfer
import com.example.core.model.FluxSettings
import com.example.core.model.IncomingTransferRequest
import com.example.core.model.PeerDevice
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import com.example.core.model.SendMode
import com.example.core.model.ThemePreference
import com.example.core.model.TransferDirection
import com.example.core.model.TransferStatus
import com.example.core.network.DiscoveryEngine
import com.example.core.network.FluxDropServer
import com.example.core.network.SendOutcome
import com.example.core.network.TransferClient
import com.example.core.protocol.DevicePlatform
import com.example.core.security.TlsIdentityManager
import com.example.core.service.ReceiveModeBus
import com.example.core.service.ReceiveQuickTileService
import com.example.core.service.TransferController
import com.example.core.service.TransferForegroundService
import com.example.data.FluxDatabase
import com.example.data.SettingsRepository
import com.example.data.TransferHistoryRepository
import com.example.data.TransferRecordEntity
import com.example.data.TrustedPeerEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

    private val _queuedItems = MutableStateFlow<List<QueuedItem>>(emptyList())
    val queuedItems: StateFlow<List<QueuedItem>> = _queuedItems.asStateFlow()

    private val _activeTransfers = MutableStateFlow<Map<String, ActiveTransfer>>(emptyMap())
    val activeTransfers: StateFlow<List<ActiveTransfer>> = _activeTransfers
        .combine(_fingerprint) { map, _ -> map.values.sortedByDescending { it.startedAtMs } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _previewTarget = MutableStateFlow<PreviewTarget?>(null)
    val previewTarget: StateFlow<PreviewTarget?> = _previewTarget.asStateFlow()

    private val _pinPrompt = MutableStateFlow<PinPromptState?>(null)
    val pinPrompt: StateFlow<PinPromptState?> = _pinPrompt.asStateFlow()

    private val _isAddingManualPeer = MutableStateFlow(false)
    val isAddingManualPeer: StateFlow<Boolean> = _isAddingManualPeer.asStateFlow()

    private val discoveryEngine = DiscoveryEngine(application) { _ ->
        feedback.play(FeedbackCue.DISCOVER)
    }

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
            val fp = settingsRepo.getOrCreateFingerprint { TlsIdentityManager.generateDeviceFingerprint() }
            val resolvedIp = withContext(Dispatchers.IO) { TlsIdentityManager.primaryLocalIp() }
            _fingerprint.value = fp
            _localIp.value = resolvedIp
            _settingsLoaded.value = true

            server.start(effectiveServerSettings(initial), fp) { _queuedItems.value }
            discoveryEngine.start(effectiveServerSettings(initial), fp)
            ReceiveQuickTileService.syncStored(getApplication(), true)

            ReceiveModeBus.onToggleRequested = { active ->
                viewModelScope.launch {
                    if (active && !server.isRunning.value) {
                        val eff = effectiveServerSettings(settings.value)
                        server.start(eff, _fingerprint.value) { _queuedItems.value }
                        discoveryEngine.start(eff, _fingerprint.value)
                        showBanner("Receive mode active on port ${eff.port}")
                    } else if (!active && server.isRunning.value) {
                        server.stop()
                        discoveryEngine.stop()
                        showBanner("Receive mode paused from Quick Settings")
                    }
                }
            }
            TransferController.onCancelAllCallback = {
                _activeTransfers.value.values
                    .filter { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED }
                    .forEach { TransferController.cancel(it.id) }
            }

            settingsRepo.settingsFlow.collect { updated ->
                feedback.soundEnabled = updated.soundFeedbackEnabled
                feedback.hapticEnabled = updated.hapticFeedbackEnabled
                val eff = effectiveServerSettings(updated)
                server.updateSettings(eff, _fingerprint.value)
                discoveryEngine.updateSettings(eff, _fingerprint.value)
            }
        }
    }

    private fun effectiveServerSettings(s: FluxSettings): FluxSettings =
        s.copy(receivePin = if (s.requirePin) s.receivePin else "")

    override fun onCleared() {
        super.onCleared()
        ReceiveModeBus.onToggleRequested = null
        TransferController.onCancelAllCallback = null
        TransferForegroundService.stop(getApplication())
        discoveryEngine.stop()
        server.stop()
    }

    fun playCue(cue: FeedbackCue) = feedback.play(cue)
    fun showBanner(msg: String) { _bannerMessage.value = msg }
    fun clearBanner() { _bannerMessage.value = null }

    fun refreshNetwork() {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch(Dispatchers.IO) {
            _localIp.value = TlsIdentityManager.primaryLocalIp()
        }
        discoveryEngine.triggerRescan()
        showBanner("Scanning nearby devices…")
    }

    fun scanSubnet() {
        feedback.play(FeedbackCue.TAP)
        viewModelScope.launch {
            showBanner("Scanning local Wi-Fi subnet…")
            val found = discoveryEngine.scanSubnet(settings.value.port)
            if (found > 0) {
                feedback.play(FeedbackCue.DISCOVER)
                showBanner("Found $found device(s) on your network")
            } else {
                showBanner("No extra devices found on subnet")
            }
        }
    }

    fun restartServer() {
        feedback.play(FeedbackCue.TAP)
        val eff = effectiveServerSettings(settings.value)
        server.stop()
        server.start(eff, _fingerprint.value) { _queuedItems.value }
        discoveryEngine.triggerRescan()
        showBanner("Server restarted on port ${eff.port}")
    }

    fun toggleServerRunning() {
        feedback.play(FeedbackCue.TAP)
        if (server.isRunning.value) {
            server.stop()
            discoveryEngine.stop()
            ReceiveQuickTileService.syncStored(getApplication(), false)
            showBanner("Server stopped")
        } else {
            val eff = effectiveServerSettings(settings.value)
            server.start(eff, _fingerprint.value) { _queuedItems.value }
            discoveryEngine.start(eff, _fingerprint.value)
            ReceiveQuickTileService.syncStored(getApplication(), true)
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

    fun dismissCompletedTransfers() {
        _activeTransfers.update { map ->
            map.filterValues { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PENDING_APPROVAL }
        }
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
