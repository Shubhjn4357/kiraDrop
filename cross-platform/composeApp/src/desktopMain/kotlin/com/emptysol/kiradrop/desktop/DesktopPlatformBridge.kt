package com.emptysol.kiradrop.desktop

import com.emptysol.kiradrop.shared.model.AccentPalette
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QrMatrix
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.ThemePreference
import com.emptysol.kiradrop.shared.model.UpdateInfo
import com.emptysol.kiradrop.shared.platform.PlatformBridge
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.util.Properties
import java.util.UUID
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

class DesktopPlatformBridge(
    private val defaultAlias: String = System.getenv("COMPUTERNAME")
        ?: System.getenv("HOSTNAME")
        ?: "kiraDrop Desktop",
    private val overridePort: Int? = null,
) : PlatformBridge {

    override val platformName: String = "kiraDrop Desktop (${System.getProperty("os.name").orEmpty()})"
    override val platformType: DevicePlatform = DevicePlatform.DESKTOP
    override val supportsLocalServer: Boolean = true

    private val settingsFile: File = File(System.getProperty("user.home"), ".kiradrop/settings.properties")
    private var callbacks: PlatformCallbacks? = null
    private var engine: DesktopLanEngine? = null
    private var geoRelay: DesktopGeohashRelay? = null

    override fun loadInitialSettings(): AppSettings {
        val defaultSave = File(System.getProperty("user.home"), "Downloads/kiraDrop").absolutePath
        if (!settingsFile.isFile) {
            return AppSettings(
                deviceAlias = defaultAlias,
                shortTag = "#KIRA",
                port = overridePort ?: 53317,
                saveFolder = defaultSave,
            )
        }
        return runCatching {
            val p = Properties()
            settingsFile.inputStream().use { p.load(it) }
            AppSettings(
                deviceAlias = p.getProperty("deviceAlias", defaultAlias).ifBlank { defaultAlias },
                shortTag = p.getProperty("shortTag", "#KIRA"),
                port = overridePort ?: (p.getProperty("port", "53317").toIntOrNull() ?: 53317),
                quickSave = p.getProperty("quickSave", "false").toBooleanStrictOrNull() ?: false,
                receivePin = p.getProperty("receivePin", ""),
                themePreference = ThemePreference.entries.firstOrNull { it.name == p.getProperty("themePreference") }
                    ?: ThemePreference.DARK,
                accentPalette = AccentPalette.entries.firstOrNull { it.name == p.getProperty("accentPalette") }
                    ?: AccentPalette.AMBER,
                animationsEnabled = p.getProperty("animationsEnabled", "true").toBooleanStrictOrNull() ?: true,
                geohashRelayUrl = p.getProperty("geohashRelayUrl", DesktopGeohashRelay.DEFAULT_RELAY_URL),
                saveFolder = p.getProperty("saveFolder", defaultSave).ifBlank { defaultSave },
                autoCheckUpdates = p.getProperty("autoCheckUpdates", "true").toBooleanStrictOrNull() ?: true,
                repoSlug = p.getProperty("repoSlug", DesktopUpdater.DEFAULT_REPO),
                webPortalEnabled = p.getProperty("webPortalEnabled", "true").toBooleanStrictOrNull() ?: true,
            )
        }.getOrDefault(AppSettings(deviceAlias = defaultAlias, port = overridePort ?: 53317, saveFolder = defaultSave))
    }

    override fun saveSettings(settings: AppSettings) {
        runCatching {
            settingsFile.parentFile?.mkdirs()
            val p = Properties().apply {
                setProperty("deviceAlias", settings.deviceAlias)
                setProperty("shortTag", settings.shortTag)
                setProperty("port", settings.port.toString())
                setProperty("quickSave", settings.quickSave.toString())
                setProperty("receivePin", settings.receivePin)
                setProperty("themePreference", settings.themePreference.name)
                setProperty("accentPalette", settings.accentPalette.name)
                setProperty("animationsEnabled", settings.animationsEnabled.toString())
                setProperty("geohashRelayUrl", settings.geohashRelayUrl)
                setProperty("saveFolder", settings.saveFolder)
                setProperty("autoCheckUpdates", settings.autoCheckUpdates.toString())
                setProperty("repoSlug", settings.repoSlug)
                setProperty("webPortalEnabled", settings.webPortalEnabled.toString())
            }
            settingsFile.outputStream().use { p.store(it, "kiraDrop Desktop Settings") }
        }
    }

    override fun startServices(settings: AppSettings, callbacks: PlatformCallbacks) {
        this.callbacks = callbacks
        val eng = engine ?: DesktopLanEngine(callbacks, settings).also { engine = it }
        eng.start(settings)
        if (geoRelay == null) {
            geoRelay = DesktopGeohashRelay(
                selfAlias = settings.deviceAlias,
                selfFpShort = eng.fingerprint.take(12),
                onStateUpdated = { emitGeoStates() },
            )
        }
    }

    override fun updateSettings(settings: AppSettings) {
        engine?.updateSettings(settings)
    }

    override fun stopServices() {
        engine?.stop()
        geoRelay?.closeAll()
    }

    override fun triggerRescan() {
        engine?.triggerRescan()
    }

    override suspend fun scanSubnet(port: Int): Int = engine?.scanSubnet(port) ?: 0

    override suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice> =
        engine?.addManualPeer(rawAddress, defaultPort) ?: Result.failure(IllegalStateException("Engine not started"))

    override fun respondIncoming(sessionId: String, accepted: Boolean) {
        engine?.respondIncoming(sessionId, accepted)
    }

    override suspend fun sendItems(peer: PeerDevice, items: List<QueuedItem>, pin: String?): SendOutcome =
        engine?.sendItems(peer, items, pin) ?: SendOutcome.Failed("Desktop engine not started")

    override fun toggleTransferPause(transferId: String) {
        engine?.togglePause(transferId)
    }

    override fun cancelTransfer(transferId: String) {
        engine?.cancelTransfer(transferId)
    }

    override suspend fun sendMeshChat(text: String, targetFingerprint: String, channelName: String) {
        engine?.sendMeshChat(text, targetFingerprint, channelName)
    }

    override suspend fun joinGeohash(rawGeohash: String, relayUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val relay = ensureGeoRelay()
        relay.join(rawGeohash, relayUrl).also { emitGeoStates() }
    }

    override suspend fun leaveGeohash(geohash: String) {
        geoRelay?.leave(geohash)
        emitGeoStates()
    }

    override suspend fun sendGeohash(geohash: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        ensureGeoRelay().send(geohash, text).map { Unit }.also { emitGeoStates() }
    }

    private fun ensureGeoRelay(): DesktopGeohashRelay =
        geoRelay ?: DesktopGeohashRelay(
            selfAlias = engine?.settings?.deviceAlias ?: defaultAlias,
            selfFpShort = engine?.fingerprint?.take(12) ?: "desktop",
            onStateUpdated = { emitGeoStates() },
        ).also { geoRelay = it }

    private fun emitGeoStates() {
        val cb = callbacks ?: return
        val relay = geoRelay ?: return
        val list = relay.snapshot().map { (hash, status, msgs) ->
            GeoChannelState(
                geohash = hash,
                status = status,
                messages = msgs.map { m ->
                    MeshMessage(
                        msgId = m.id,
                        senderAlias = m.senderAlias,
                        senderFingerprint = m.senderFp,
                        text = m.text,
                        timestampMs = m.timestampMs,
                        isOutgoing = m.outgoing,
                        channelName = m.geohash,
                    )
                },
            )
        }
        cb.onGeoStatesChanged(list)
    }

    override suspend fun pickFiles(): List<QueuedItem> = withContext(Dispatchers.Main) {
        var picked: List<File> = emptyList()
        val runnable = Runnable {
            val chooser = JFileChooser().apply {
                isMultiSelectionEnabled = true
                fileSelectionMode = JFileChooser.FILES_ONLY
                dialogTitle = "Select files to send via kiraDrop"
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                picked = chooser.selectedFiles?.toList().orEmpty()
            }
        }
        if (SwingUtilities.isEventDispatchThread()) {
            runnable.run()
        } else {
            SwingUtilities.invokeAndWait(runnable)
        }
        picked.filter { it.isFile }.map { file ->
            val mime = runCatching { Files.probeContentType(file.toPath()) }.getOrNull().orEmpty().ifBlank { "application/octet-stream" }
            QueuedItem(
                id = "f-${UUID.randomUUID().toString().take(8)}",
                name = file.name,
                sizeBytes = file.length(),
                mimeType = mime,
                kind = QueuedItemKind.FILE,
                localPath = file.absolutePath,
            )
        }
    }

    override fun openFolder(path: String) {
        runCatching {
            val dir = File(path).apply { mkdirs() }
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(dir)
            }
        }
    }

    override fun openFile(path: String) {
        runCatching {
            val file = File(path)
            if (!file.exists()) return
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                Desktop.getDesktop().open(file)
            } else if (System.getProperty("os.name").orEmpty().lowercase().contains("linux")) {
                ProcessBuilder("xdg-open", file.absolutePath).start()
            }
        }
    }

    override fun copyToClipboard(label: String, text: String) {
        runCatching {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
        }
    }

    override fun readClipboard(): String = runCatching {
        val clip = Toolkit.getDefaultToolkit().systemClipboard
        if (clip.isDataFlavorAvailable(DataFlavor.stringFlavor)) {
            clip.getData(DataFlavor.stringFlavor) as? String ?: ""
        } else ""
    }.getOrDefault("")

    override fun generateQrMatrix(content: String): QrMatrix? = runCatching {
        val hints = mapOf(
            EncodeHintType.MARGIN to 4,
            EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        val w = bitMatrix.width
        val h = bitMatrix.height
        val size = maxOf(w, h)
        val bools = BooleanArray(size * size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                bools[y * size + x] = bitMatrix.get(x, y)
            }
        }
        QrMatrix(size, bools)
    }.getOrNull()

    override suspend fun checkForUpdates(repoSlug: String): Result<UpdateInfo> = withContext(Dispatchers.IO) {
        DesktopUpdater.checkLatestRelease(repoSlug).map { it.toShared() }
    }

    override suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Result<String> = withContext(Dispatchers.IO) {
        DesktopUpdater.downloadFromSharedInfo(info, onProgress).map { it.file.absolutePath }
    }

    override fun openExternalUrl(url: String) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url))
            }
        }
    }

    override fun startCall(peer: PeerDevice, video: Boolean) {
        engine?.startCall(peer, video)
    }

    override fun acceptCall(callId: String) {
        engine?.acceptCall(callId)
    }

    override fun declineCall(callId: String) {
        engine?.declineCall(callId)
    }

    override fun endCall(callId: String) {
        engine?.endCall(callId)
    }

    override fun toggleCallMute(muted: Boolean) {
        engine?.toggleCallMute(muted)
    }

    override fun toggleCallVideo(enabled: Boolean) {
        engine?.toggleCallVideo(enabled)
    }
}
