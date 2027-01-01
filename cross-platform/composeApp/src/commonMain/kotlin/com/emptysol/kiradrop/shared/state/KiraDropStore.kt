package com.emptysol.kiradrop.shared.state

import com.emptysol.kiradrop.shared.model.AccentPalette
import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.AppTab
import com.emptysol.kiradrop.shared.model.CallKind
import com.emptysol.kiradrop.shared.model.CallPhase
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.KmpCallState
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QrMatrix
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.ThemePreference
import com.emptysol.kiradrop.shared.model.TransferDirection
import com.emptysol.kiradrop.shared.model.TransferHistoryRecord
import com.emptysol.kiradrop.shared.model.TransferStatus
import com.emptysol.kiradrop.shared.model.UpdateInfo
import com.emptysol.kiradrop.shared.platform.PlatformBridge
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import com.emptysol.kiradrop.shared.protocol.SmartConnectParser
import com.emptysol.kiradrop.shared.protocol.SmartTargetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

class KiraDropStore(
    private val bridge: PlatformBridge,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : PlatformCallbacks {

    private val _currentTab = MutableStateFlow(AppTab.RECEIVE)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _settings = MutableStateFlow(bridge.loadInitialSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _localIp = MutableStateFlow("127.0.0.1")
    val localIp: StateFlow<String> = _localIp.asStateFlow()

    private val _activePort = MutableStateFlow(_settings.value.port)
    val activePort: StateFlow<Int> = _activePort.asStateFlow()

    private val _fingerprint = MutableStateFlow("")
    val fingerprint: StateFlow<String> = _fingerprint.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    private val _peers = MutableStateFlow<List<PeerDevice>>(emptyList())
    val peers: StateFlow<List<PeerDevice>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _queuedItems = MutableStateFlow<List<QueuedItem>>(emptyList())
    val queuedItems: StateFlow<List<QueuedItem>> = _queuedItems.asStateFlow()

    private val _pendingIncoming = MutableStateFlow<List<IncomingTransferRequest>>(emptyList())
    val pendingIncoming: StateFlow<List<IncomingTransferRequest>> = _pendingIncoming.asStateFlow()

    private val _activeTransfers = MutableStateFlow<List<ActiveTransfer>>(emptyList())
    val activeTransfers: StateFlow<List<ActiveTransfer>> = _activeTransfers.asStateFlow()

    private val _history = MutableStateFlow<List<TransferHistoryRecord>>(emptyList())
    val history: StateFlow<List<TransferHistoryRecord>> = _history.asStateFlow()

    private val _meshMessages = MutableStateFlow<List<MeshMessage>>(emptyList())
    val meshMessages: StateFlow<List<MeshMessage>> = _meshMessages.asStateFlow()

    private val _geoChannels = MutableStateFlow<List<GeoChannelState>>(emptyList())
    val geoChannels: StateFlow<List<GeoChannelState>> = _geoChannels.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _pinPromptPeer = MutableStateFlow<PeerDevice?>(null)
    val pinPromptPeer: StateFlow<PeerDevice?> = _pinPromptPeer.asStateFlow()

    private val _activeRoomCode = MutableStateFlow("")
    val activeRoomCode: StateFlow<String> = _activeRoomCode.asStateFlow()

    private val _updateInfo = MutableStateFlow<UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateInfo?> = _updateInfo.asStateFlow()

    private val _updateStatus = MutableStateFlow("")
    val updateStatus: StateFlow<String> = _updateStatus.asStateFlow()

    private val _showUpdatePopup = MutableStateFlow(false)
    val showUpdatePopup: StateFlow<Boolean> = _showUpdatePopup.asStateFlow()

    private val _isDownloadingUpdate = MutableStateFlow(false)
    val isDownloadingUpdate: StateFlow<Boolean> = _isDownloadingUpdate.asStateFlow()

    private val _updateDownloadPercent = MutableStateFlow(0)
    val updateDownloadPercent: StateFlow<Int> = _updateDownloadPercent.asStateFlow()

    private val _downloadedUpdatePath = MutableStateFlow("")
    val downloadedUpdatePath: StateFlow<String> = _downloadedUpdatePath.asStateFlow()

    private val _callState = MutableStateFlow(KmpCallState())
    val callState: StateFlow<KmpCallState> = _callState.asStateFlow()

    private var skippedUpdateVersion = ""
    private var started = false

    fun start() {
        if (started) return
        started = true
        bridge.startServices(_settings.value, this)
        if (_settings.value.autoCheckUpdates) {
            scope.launch {
                delay(3000)
                checkForUpdates(manual = false)
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _currentTab.value = tab
    }

    fun triggerRescan() {
        bridge.triggerRescan()
        _bannerMessage.value = "Scanning local Wi-Fi devices…"
    }

    fun scanSubnet() {
        scope.launch {
            _isScanning.value = true
            val found = bridge.scanSubnet(_activePort.value)
            _isScanning.value = false
            _bannerMessage.value = if (found > 0) "Found $found device(s) on subnet" else "Subnet scan finished"
        }
    }

    fun handleSmartConnect(rawInput: String, autoSwitchTab: Boolean = true) {
        val parsed = SmartConnectParser.parseSmart(rawInput, _activePort.value)
        if (parsed == null) {
            _bannerMessage.value = "Could not recognize IP, QR link, P2P room, or #geohash."
            return
        }
        when (parsed.kind) {
            SmartTargetKind.GEOHASH_CHANNEL -> {
                scope.launch {
                    bridge.joinGeohash(parsed.geohash, _settings.value.geohashRelayUrl).fold(
                        onSuccess = { hash ->
                            if (autoSwitchTab) _currentTab.value = AppTab.MESH
                            _bannerMessage.value = "Joined geohash channel #$hash"
                        },
                        onFailure = { e -> _bannerMessage.value = e.message ?: "Failed to join geohash" },
                    )
                }
            }
            SmartTargetKind.P2P_ROOM -> {
                _activeRoomCode.value = parsed.roomCode
                if (parsed.host.isNotBlank()) {
                    scope.launch {
                        bridge.addManualPeer("${parsed.protocol}://${parsed.host}:${parsed.port}", _activePort.value)
                    }
                }
                if (autoSwitchTab) _currentTab.value = AppTab.SEND
                _bannerMessage.value = "P2P room ${parsed.roomCode} ready"
            }
            SmartTargetKind.LOCAL_DEVICE -> {
                scope.launch {
                    val target = "${parsed.protocol}://${parsed.host}:${parsed.port}"
                    bridge.addManualPeer(target, _activePort.value).fold(
                        onSuccess = { peer ->
                            _bannerMessage.value = "Connected to ${peer.alias} (${peer.ip})"
                            if (_queuedItems.value.isNotEmpty()) {
                                sendToPeer(peer)
                            } else if (autoSwitchTab) {
                                _currentTab.value = AppTab.SEND
                            }
                        },
                        onFailure = { e -> _bannerMessage.value = e.message ?: "Peer unreachable at ${parsed.host}" },
                    )
                }
            }
        }
    }

    fun pickFiles() {
        scope.launch {
            val picked = bridge.pickFiles()
            if (picked.isNotEmpty()) {
                _queuedItems.update { current ->
                    val existingIds = current.map { it.id }.toSet()
                    current + picked.filterNot { it.id in existingIds }
                }
                _bannerMessage.value = "Queued ${picked.size} item(s)"
            }
        }
    }

    fun addTextNote(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val item = QueuedItem(
            id = "txt-${Random.nextInt(100_000, 999_999)}",
            name = "Note_${Random.nextInt(100, 999)}.txt",
            sizeBytes = clean.encodeToByteArray().size.toLong(),
            mimeType = "text/plain",
            kind = QueuedItemKind.TEXT,
            textPayload = clean,
        )
        _queuedItems.update { it + item }
        _bannerMessage.value = "Added text note to queue"
    }

    fun removeQueuedItem(id: String) {
        _queuedItems.update { list -> list.filterNot { it.id == id } }
    }

    fun clearQueue() {
        _queuedItems.value = emptyList()
    }

    fun respondIncoming(sessionId: String, accepted: Boolean) {
        bridge.respondIncoming(sessionId, accepted)
        _pendingIncoming.update { list -> list.filterNot { it.sessionId == sessionId } }
    }

    fun sendToPeer(peer: PeerDevice, pin: String? = null) {
        val items = _queuedItems.value
        if (items.isEmpty()) {
            _bannerMessage.value = "Add at least one file or text note first"
            return
        }
        scope.launch {
            when (val outcome = bridge.sendItems(peer, items, pin)) {
                is SendOutcome.Success -> {
                    _bannerMessage.value = "Sent ${outcome.count} item(s) to ${peer.alias}"
                }
                is SendOutcome.PinRequired -> {
                    _pinPromptPeer.value = outcome.peer
                }
                is SendOutcome.Failed -> {
                    _bannerMessage.value = outcome.message
                }
            }
        }
    }

    fun submitPinForPeer(pin: String) {
        val peer = _pinPromptPeer.value ?: return
        _pinPromptPeer.value = null
        sendToPeer(peer, pin = pin)
    }

    fun dismissPinPrompt() {
        _pinPromptPeer.value = null
    }

    fun toggleTransferPause(transferId: String) = bridge.toggleTransferPause(transferId)
    fun cancelTransfer(transferId: String) = bridge.cancelTransfer(transferId)

    fun dismissCompletedTransfers() {
        _activeTransfers.update { list ->
            list.filter { it.status == TransferStatus.IN_PROGRESS || it.status == TransferStatus.PAUSED }
        }
    }

    fun sendMeshMessage(text: String, targetFingerprint: String = "", channelName: String = "") {
        val clean = text.trim()
        if (clean.isEmpty()) return
        scope.launch {
            bridge.sendMeshChat(clean, targetFingerprint, channelName)
        }
    }

    fun joinGeohash(rawGeohash: String) {
        scope.launch {
            bridge.joinGeohash(rawGeohash, _settings.value.geohashRelayUrl).fold(
                onSuccess = { _bannerMessage.value = "Joined #$it" },
                onFailure = { _bannerMessage.value = it.message ?: "Invalid geohash" },
            )
        }
    }

    fun leaveGeohash(hash: String) {
        scope.launch { bridge.leaveGeohash(hash) }
    }

    fun sendGeohash(hash: String, text: String) {
        scope.launch {
            bridge.sendGeohash(hash, text).onFailure {
                _bannerMessage.value = it.message ?: "Failed to send message"
            }
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        bridge.saveSettings(next)
        bridge.updateSettings(next)
    }

    fun setTheme(pref: ThemePreference) = updateSettings { it.copy(themePreference = pref) }
    fun setAccent(accent: AccentPalette) = updateSettings { it.copy(accentPalette = accent) }

    fun toggleServerRunning() {
        if (_isServerRunning.value) {
            bridge.stopServices()
        } else {
            bridge.startServices(_settings.value, this)
        }
    }

    fun checkForUpdates(manual: Boolean = true) {
        scope.launch {
            if (manual) {
                _updateStatus.value = "Checking updates for this platform…"
            }
            bridge.checkForUpdates(_settings.value.repoSlug).fold(
                onSuccess = { info ->
                    val prevVersion = _updateInfo.value?.latestVersion
                    if (prevVersion != info.latestVersion) {
                        _downloadedUpdatePath.value = ""
                    }
                    _updateInfo.value = info
                    if (info.isUpdateAvailable) {
                        _updateStatus.value = "Update v${info.latestVersion} available (${info.assetName})"
                        if (manual || skippedUpdateVersion != info.latestVersion) {
                            _showUpdatePopup.value = true
                            _bannerMessage.value = "Update v${info.latestVersion} ready to download"
                        }
                    } else {
                        _updateStatus.value = "Up to date · v${info.currentVersion}"
                        if (manual) {
                            _showUpdatePopup.value = true
                        }
                    }
                },
                onFailure = { e ->
                    if (manual) {
                        _updateStatus.value = e.message ?: "Unable to check updates"
                    }
                },
            )
        }
    }

    fun downloadUpdate() {
        val info = _updateInfo.value ?: return
        if (_isDownloadingUpdate.value) return
        scope.launch {
            _isDownloadingUpdate.value = true
            _updateDownloadPercent.value = 0
            _updateStatus.value = "Downloading ${info.assetName}…"
            try {
                bridge.downloadUpdate(info) { pct ->
                    _updateDownloadPercent.value = pct
                    _updateStatus.value = "Downloading ${info.assetName} ($pct%)…"
                }.fold(
                    onSuccess = { path ->
                        _downloadedUpdatePath.value = path
                        _updateStatus.value = "Ready to install · ${info.assetName}"
                        _bannerMessage.value = "Update downloaded: ${info.assetName}"
                    },
                    onFailure = { e ->
                        val msg = e.message ?: "Update download failed"
                        _updateStatus.value = msg
                        _bannerMessage.value = msg
                    },
                )
            } finally {
                _isDownloadingUpdate.value = false
            }
        }
    }

    fun installDownloadedUpdate() {
        val path = _downloadedUpdatePath.value
        if (path.isNotBlank()) {
            bridge.openFile(path)
        }
    }

    fun dismissUpdatePopup() {
        _showUpdatePopup.value = false
    }

    fun skipUpdateVersion() {
        val v = _updateInfo.value?.latestVersion.orEmpty()
        if (v.isNotBlank()) skippedUpdateVersion = v
        _showUpdatePopup.value = false
    }

    fun buildPairingUri(): String {
        val scheme = "http"
        val url = "$scheme://${_localIp.value}:${_activePort.value}"
        val rawAlias = _settings.value.deviceAlias
        val sb = StringBuilder(rawAlias.length * 2)
        for (b in rawAlias.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            if (c in 'a'.code..'z'.code || c in 'A'.code..'Z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '_'.code || c == '.'.code) {
                sb.append(c.toChar())
            } else {
                val hex = c.toString(16).uppercase().padStart(2, '0')
                sb.append('%').append(hex)
            }
        }
        return "kiradrop://pair?url=$url&fp=${_fingerprint.value.take(16)}&alias=$sb"
    }

    fun generateQr(content: String): QrMatrix? = bridge.generateQrMatrix(content)
    fun openFolder(path: String) = bridge.openFolder(path)
    fun openFile(path: String) = bridge.openFile(path)
    fun openExternalUrl(url: String) = bridge.openExternalUrl(url)
    fun copyText(label: String, text: String) {
        bridge.copyToClipboard(label, text)
        _bannerMessage.value = "Copied $label"
    }
    fun readClipboard(): String = bridge.readClipboard()
    fun clearBanner() { _bannerMessage.value = null }

    // --- Voice / Video Calls ---
    fun startCall(peer: PeerDevice, video: Boolean) {
        val callId = "call-${Random.nextLong().toString(16)}"
        _callState.value = KmpCallState(
            callId = callId,
            peerAlias = peer.alias,
            peerFingerprint = peer.fingerprint,
            peerIp = peer.ip,
            kind = if (video) CallKind.VIDEO else CallKind.AUDIO,
            phase = CallPhase.OUTGOING,
            videoEnabled = video,
            statusNote = if (video) "Calling with video…" else "Calling…",
        )
        bridge.startCall(peer, video)
    }

    fun acceptCall() {
        val cur = _callState.value
        if (cur.phase != CallPhase.INCOMING) return
        _callState.value = cur.copy(
            phase = CallPhase.CONNECTING,
            statusNote = "Connecting…",
        )
        bridge.acceptCall(cur.callId)
    }

    fun declineCall() {
        val cur = _callState.value
        if (cur.phase == CallPhase.IDLE) return
        bridge.declineCall(cur.callId)
        _callState.value = KmpCallState()
    }

    fun endCall() {
        val cur = _callState.value
        if (cur.phase == CallPhase.IDLE) return
        bridge.endCall(cur.callId)
        _callState.value = KmpCallState()
    }

    fun toggleCallMute() {
        val next = !_callState.value.muted
        _callState.update { it.copy(muted = next) }
        bridge.toggleCallMute(next)
    }

    fun toggleCallVideo() {
        val next = !_callState.value.videoEnabled
        _callState.update {
            it.copy(
                videoEnabled = next,
                kind = if (next) CallKind.VIDEO else CallKind.AUDIO,
            )
        }
        bridge.toggleCallVideo(next)
    }

    // --- PlatformCallbacks ---
    override fun onServerState(running: Boolean, localIp: String, port: Int, fingerprint: String, error: String?) {
        _isServerRunning.value = running
        _localIp.value = localIp
        _activePort.value = port
        _fingerprint.value = fingerprint
        _serverError.value = error
    }

    override fun onPeersUpdated(peers: List<PeerDevice>) {
        _peers.value = peers.sortedBy { it.alias.lowercase() }
    }

    override fun onScanningChanged(scanning: Boolean) {
        _isScanning.value = scanning
    }

    override fun onIncomingPrompt(request: IncomingTransferRequest) {
        _pendingIncoming.update { list ->
            if (list.any { it.sessionId == request.sessionId }) list else list + request
        }
    }

    override fun onIncomingRemoved(sessionId: String) {
        _pendingIncoming.update { list -> list.filterNot { it.sessionId == sessionId } }
    }

    override fun onTransferProgress(transfer: ActiveTransfer) {
        _activeTransfers.update { list ->
            val idx = list.indexOfFirst { it.id == transfer.id }
            if (idx >= 0) list.toMutableList().also { it[idx] = transfer } else list + transfer
        }
    }

    override fun onTransferFinished(transfer: ActiveTransfer) {
        onTransferProgress(transfer)
        if (transfer.status == TransferStatus.COMPLETED) {
            _history.update { list ->
                val rec = TransferHistoryRecord(
                    id = transfer.id,
                    fileName = transfer.fileName,
                    sizeBytes = maxOf(transfer.totalBytes, transfer.transferredBytes),
                    peerAlias = transfer.peerAlias,
                    direction = transfer.direction,
                    status = transfer.status,
                    savedPath = transfer.savedPath,
                    timestampMs = transfer.startedAtMs,
                )
                (listOf(rec) + list.filterNot { it.id == rec.id }).take(50)
            }
        }
    }

    override fun onHistoryAdded(record: TransferHistoryRecord) {
        _history.update { list -> (listOf(record) + list.filterNot { it.id == record.id }).take(50) }
    }

    override fun onMeshMessage(msg: MeshMessage) {
        _meshMessages.update { list ->
            if (list.any { it.msgId == msg.msgId }) list else (list + msg).takeLast(120)
        }
    }

    override fun onGeoStatesChanged(states: List<GeoChannelState>) {
        _geoChannels.value = states
    }

    override fun onBanner(message: String) {
        _bannerMessage.value = message
    }

    override fun onCallStateChanged(state: KmpCallState) {
        _callState.value = state
        if (state.phase == CallPhase.ENDED) {
            scope.launch {
                delay(1500L)
                if (_callState.value.callId == state.callId && _callState.value.phase == CallPhase.ENDED) {
                    _callState.value = KmpCallState()
                }
            }
        }
    }
}
