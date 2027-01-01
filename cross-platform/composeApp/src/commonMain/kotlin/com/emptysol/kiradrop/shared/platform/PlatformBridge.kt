package com.emptysol.kiradrop.shared.platform

import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.KmpCallState
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QrMatrix
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.TransferHistoryRecord
import com.emptysol.kiradrop.shared.model.UpdateInfo

interface PlatformCallbacks {
    fun onServerState(running: Boolean, localIp: String, port: Int, fingerprint: String, error: String? = null)
    fun onPeersUpdated(peers: List<PeerDevice>)
    fun onScanningChanged(scanning: Boolean)
    fun onIncomingPrompt(request: IncomingTransferRequest)
    fun onIncomingRemoved(sessionId: String)
    fun onTransferProgress(transfer: ActiveTransfer)
    fun onTransferFinished(transfer: ActiveTransfer)
    fun onHistoryAdded(record: TransferHistoryRecord)
    fun onMeshMessage(msg: MeshMessage)
    fun onGeoStatesChanged(states: List<GeoChannelState>)
    fun onBanner(message: String)
    fun onCallStateChanged(state: KmpCallState) {}
}

interface PlatformBridge {
    val platformName: String
    val platformType: DevicePlatform
    val supportsLocalServer: Boolean

    fun loadInitialSettings(): AppSettings
    fun saveSettings(settings: AppSettings)

    fun startServices(settings: AppSettings, callbacks: PlatformCallbacks)
    fun updateSettings(settings: AppSettings)
    fun stopServices()

    fun triggerRescan()
    suspend fun scanSubnet(port: Int): Int
    suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice>

    fun respondIncoming(sessionId: String, accepted: Boolean)
    suspend fun sendItems(peer: PeerDevice, items: List<QueuedItem>, pin: String?): SendOutcome
    fun toggleTransferPause(transferId: String)
    fun cancelTransfer(transferId: String)

    suspend fun sendMeshChat(text: String, targetFingerprint: String = "", channelName: String = "")
    suspend fun joinGeohash(rawGeohash: String, relayUrl: String): Result<String>
    suspend fun leaveGeohash(geohash: String)
    suspend fun sendGeohash(geohash: String, text: String): Result<Unit>

    suspend fun pickFiles(): List<QueuedItem>
    fun openFolder(path: String)
    fun openFile(path: String)
    fun copyToClipboard(label: String, text: String)
    fun readClipboard(): String
    fun generateQrMatrix(content: String): QrMatrix?
    suspend fun checkForUpdates(repoSlug: String): Result<UpdateInfo>
    suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Result<String>
    fun openExternalUrl(url: String)

    // Cross-platform voice/video call signaling (overridden on platforms with active engines)
    fun startCall(peer: PeerDevice, video: Boolean) {}
    fun acceptCall(callId: String) {}
    fun declineCall(callId: String) {}
    fun endCall(callId: String) {}
    fun toggleCallMute(muted: Boolean) {}
    fun toggleCallVideo(enabled: Boolean) {}
}

expect fun createPlatformBridge(): PlatformBridge
