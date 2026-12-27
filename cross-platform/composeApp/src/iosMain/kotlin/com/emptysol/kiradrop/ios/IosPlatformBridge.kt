package com.emptysol.kiradrop.ios

import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.DiscoveryChannel
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QrMatrix
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.ThemePreference
import com.emptysol.kiradrop.shared.model.TransferDirection
import com.emptysol.kiradrop.shared.model.TransferStatus
import com.emptysol.kiradrop.shared.model.UpdateInfo
import com.emptysol.kiradrop.shared.model.AccentPalette
import com.emptysol.kiradrop.shared.platform.PlatformBridge
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import com.emptysol.kiradrop.shared.protocol.FluxProtocol
import com.emptysol.kiradrop.shared.protocol.ProtocolCodec
import com.emptysol.kiradrop.shared.protocol.SimpleQrEncoder
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSNetService
import platform.Foundation.NSNetServiceBrowser
import platform.Foundation.NSNetServiceBrowserDelegateProtocol
import platform.Foundation.NSNetServiceDelegateProtocol
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUUID
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIPasteboard
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.random.Random

@OptIn(ExperimentalForeignApi::class)
class IosPlatformBridge : PlatformBridge {
    override val platformName: String = "kiraDrop iOS"
    override val platformType: DevicePlatform = DevicePlatform.MOBILE
    override val supportsLocalServer: Boolean = true

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val defaults = NSUserDefaults.standardUserDefaults
    private val fingerprint = (defaults.stringForKey("kd_fp") ?: NSUUID().UUIDString.also {
        defaults.setObject(it, "kd_fp")
    })

    private val http = HttpClient(Darwin) {
        install(HttpTimeout) {
            connectTimeoutMillis = 2500
            requestTimeoutMillis = 30000
        }
    }

    private var callbacks: PlatformCallbacks? = null
    private var settings: AppSettings = loadInitialSettings()
    private val peers = LinkedHashMap<String, PeerDevice>()
    private val geoTopics = LinkedHashMap<String, MutableList<MeshMessage>>()
    private var geoPollJob: Job? = null
    private var netService: NSNetService? = null
    private var netBrowser: NSNetServiceBrowser? = null
    private var pickerDelegate: NSObject? = null
    private var serviceDelegate: NSObject? = null
    private var browserDelegate: NSObject? = null

    override fun loadInitialSettings(): AppSettings {
        val defaultAlias = UIDevice.currentDevice.name.ifBlank { "kiraDrop iPhone" }
        return AppSettings(
            deviceAlias = defaults.stringForKey("kd_alias")?.takeIf { it.isNotBlank() } ?: defaultAlias,
            shortTag = defaults.stringForKey("kd_tag")?.takeIf { it.isNotBlank() } ?: "#IOS",
            port = defaults.integerForKey("kd_port").toInt().takeIf { it in 1024..65535 } ?: FluxProtocol.DEFAULT_PORT,
            quickSave = defaults.boolForKey("kd_quicksave"),
            receivePin = defaults.stringForKey("kd_pin").orEmpty(),
            themePreference = ThemePreference.entries.firstOrNull { it.name == defaults.stringForKey("kd_theme") } ?: ThemePreference.DARK,
            accentPalette = AccentPalette.entries.firstOrNull { it.name == defaults.stringForKey("kd_accent") } ?: AccentPalette.AMBER,
            animationsEnabled = defaults.objectForKey("kd_anim") == null || defaults.boolForKey("kd_anim"),
            geohashRelayUrl = defaults.stringForKey("kd_geo_relay")?.takeIf { it.isNotBlank() } ?: "https://ntfy.sh",
            saveFolder = "Files app / On My iPhone / kiraDrop",
        )
    }

    override fun saveSettings(settings: AppSettings) {
        this.settings = settings
        defaults.setObject(settings.deviceAlias, "kd_alias")
        defaults.setObject(settings.shortTag, "kd_tag")
        defaults.setInteger(settings.port.toLong(), "kd_port")
        defaults.setBool(settings.quickSave, "kd_quicksave")
        defaults.setObject(settings.receivePin, "kd_pin")
        defaults.setObject(settings.themePreference.name, "kd_theme")
        defaults.setObject(settings.accentPalette.name, "kd_accent")
        defaults.setBool(settings.animationsEnabled, "kd_anim")
        defaults.setObject(settings.geohashRelayUrl, "kd_geo_relay")
    }

    override fun startServices(settings: AppSettings, callbacks: PlatformCallbacks) {
        this.settings = settings
        this.callbacks = callbacks
        callbacks.onServerState(true, "LAN", settings.port, fingerprint, null)
        startBonjour(settings)
    }

    override fun updateSettings(settings: AppSettings) {
        this.settings = settings
    }

    override fun stopServices() {
        netService?.stop()
        netBrowser?.stop()
        geoPollJob?.cancel()
        callbacks?.onServerState(false, "LAN", settings.port, fingerprint, null)
    }

    private fun startBonjour(settings: AppSettings) {
        val bDelegate = object : NSObject(), NSNetServiceBrowserDelegateProtocol {
            override fun netServiceBrowser(browser: NSNetServiceBrowser, didFindService: NSNetService, moreComing: Boolean) {
                val sDelegate = object : NSObject(), NSNetServiceDelegateProtocol {
                    override fun netServiceDidResolveAddress(sender: NSNetService) {
                        val host = sender.hostName?.trimEnd('.') ?: return
                        val port = sender.port.toInt().takeIf { it > 0 } ?: FluxProtocol.DEFAULT_PORT
                        scope.launch {
                            probeHost(host, port, DiscoveryChannel.NSD)
                        }
                    }
                }
                serviceDelegate = sDelegate
                didFindService.delegate = sDelegate
                didFindService.resolveWithTimeout(3.0)
            }
        }
        browserDelegate = bDelegate
        val browser = NSNetServiceBrowser()
        browser.delegate = bDelegate
        browser.searchForServicesOfType("_localsend._tcp.", "local.")
        netBrowser = browser

        val svc = NSNetService("local.", "_localsend._tcp.", settings.deviceAlias, settings.port)
        svc.publish()
        netService = svc
    }

    override fun triggerRescan() {
        netBrowser?.stop()
        startBonjour(settings)
    }

    override suspend fun scanSubnet(port: Int): Int {
        var found = 0
        val bases = listOf("192.168.1", "192.168.0", "10.0.0")
        for (prefix in bases) {
            val hits = (1..254).chunked(32).sumOf { chunk ->
                chunk.map { hostLast ->
                    scope.async {
                        probeHost("$prefix.$hostLast", port, DiscoveryChannel.SUBNET_SCAN) != null
                    }
                }.awaitAll().count { it }
            }
            found += hits
            if (found > 0) break
        }
        return found
    }

    override suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice> = runCatching {
        val clean = rawAddress.trim().replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").substringBefore("/")
        val host = clean.substringBefore(":").trim()
        require(host.isNotBlank()) { "Enter an IP or host" }
        val port = clean.substringAfter(":", "").toIntOrNull() ?: defaultPort
        probeHost(host, port, DiscoveryChannel.MANUAL) ?: error("No kiraDrop device found at $host:$port")
    }

    private suspend fun probeHost(host: String, port: Int, channel: DiscoveryChannel): PeerDevice? {
        for (proto in listOf("http", "https")) {
            val peer = runCatching {
                val resp = http.get("$proto://$host:$port${FluxProtocol.PATH_INFO}")
                if (resp.status.value in 200..299) {
                    ProtocolCodec.parsePeerJson(resp.bodyAsText(), host, channel, fingerprint)
                        ?.copy(port = port, protocol = proto)
                } else null
            }.getOrNull()
            if (peer != null) {
                peers[peer.id] = peer
                callbacks?.onPeersUpdated(peers.values.toList())
                return peer
            }
        }
        return null
    }

    override fun respondIncoming(sessionId: String, accepted: Boolean) {
        callbacks?.onIncomingRemoved(sessionId)
    }

    override suspend fun sendItems(peer: PeerDevice, items: List<QueuedItem>, pin: String?): SendOutcome {
        if (items.isEmpty()) return SendOutcome.Failed("Queue is empty")
        val prepJson = ProtocolCodec.buildPrepareUploadJson(
            infoAlias = settings.deviceAlias,
            infoModel = UIDevice.currentDevice.model,
            infoType = DevicePlatform.MOBILE,
            infoFingerprint = fingerprint,
            infoPort = settings.port,
            infoProtocol = "http",
            items = items,
        )
        val prepUrl = "${peer.baseUrl}${FluxProtocol.PATH_PREPARE_UPLOAD}" +
            if (!pin.isNullOrBlank()) "?pin=$pin" else ""
        val prepResp = runCatching {
            http.post(prepUrl) {
                contentType(ContentType.Application.Json)
                setBody(prepJson)
            }
        }.getOrElse { return SendOutcome.Failed(it.message ?: "Connection failed") }

        if (prepResp.status.value == 401) return SendOutcome.PinRequired(peer)
        if (prepResp.status.value !in 200..299) return SendOutcome.Failed("Peer rejected (HTTP ${prepResp.status.value})")
        val parsed = ProtocolCodec.parsePrepareUploadResponse(prepResp.bodyAsText())
            ?: return SendOutcome.Failed("Invalid prepare response")

        var sent = 0
        for (item in items) {
            val token = parsed.files[item.id] ?: continue
            val xferId = "ios-${parsed.sessionId}-${item.id}"
            val active = ActiveTransfer(
                id = xferId,
                sessionId = parsed.sessionId,
                fileId = item.id,
                fileName = item.name,
                peerAlias = peer.alias,
                peerIp = peer.ip,
                direction = TransferDirection.SEND,
                totalBytes = item.sizeBytes,
                status = TransferStatus.IN_PROGRESS,
            )
            callbacks?.onTransferProgress(active)

            val payload = item.webBytes ?: item.textPayload?.encodeToByteArray() ?: ByteArray(0)
            val uploadUrl = "${peer.baseUrl}${FluxProtocol.PATH_UPLOAD}?sessionId=${parsed.sessionId}&fileId=${item.id}&token=$token"
            val upResp = runCatching {
                http.post(uploadUrl) {
                    setBody(payload)
                }
            }
            if (upResp.isSuccess && upResp.getOrThrow().status.value in 200..299) {
                sent++
                callbacks?.onTransferFinished(active.copy(transferredBytes = item.sizeBytes, status = TransferStatus.COMPLETED))
            } else {
                callbacks?.onTransferFinished(active.copy(status = TransferStatus.FAILED))
                return SendOutcome.Failed("Upload failed for ${item.name}")
            }
        }
        return SendOutcome.Success(sent)
    }

    override fun toggleTransferPause(transferId: String) {}
    override fun cancelTransfer(transferId: String) {}

    override suspend fun sendMeshChat(text: String, targetFingerprint: String, channelName: String) {
        val msgId = NSUUID().UUIDString
        val msg = MeshMessage(
            msgId = msgId,
            senderAlias = settings.deviceAlias,
            senderFingerprint = fingerprint,
            text = text,
            isOutgoing = true,
            targetFingerprint = targetFingerprint,
            channelName = channelName,
        )
        callbacks?.onMeshMessage(msg)
        val targets = if (targetFingerprint.isNotBlank()) peers.values.filter { it.fingerprint == targetFingerprint } else peers.values.toList()
        val payload = """{"kind":"CHAT","msgId":"$msgId","senderAlias":"${settings.deviceAlias}","senderFingerprint":"$fingerprint","text":"${text.replace("\"", "\\\"")}","timestampMs":0,"ttl":3,"hopCount":0}"""
        targets.forEach { p ->
            runCatching {
                http.post("${p.baseUrl}${FluxProtocol.PATH_MESH_CHAT}") {
                    contentType(ContentType.Application.Json)
                    setBody(payload)
                }
            }
        }
    }

    override suspend fun joinGeohash(rawGeohash: String, relayUrl: String): Result<String> = runCatching {
        val hash = rawGeohash.trim().lowercase().removePrefix("#").take(8)
        require(hash.length in 3..8) { "Enter a valid 3-8 character geohash" }
        geoTopics.getOrPut(hash) { mutableListOf() }
        emitGeoStates()
        if (geoPollJob == null) {
            geoPollJob = scope.launch {
                while (isActive) {
                    delay(4000)
                    emitGeoStates()
                }
            }
        }
        hash
    }

    override suspend fun leaveGeohash(geohash: String) {
        geoTopics.remove(geohash.lowercase().removePrefix("#"))
        emitGeoStates()
    }

    override suspend fun sendGeohash(geohash: String, text: String): Result<Unit> = runCatching {
        val hash = geohash.lowercase().removePrefix("#")
        val list = geoTopics.getOrPut(hash) { mutableListOf() }
        val id = NSUUID().UUIDString
        list.add(
            MeshMessage(
                msgId = id,
                senderAlias = settings.deviceAlias,
                senderFingerprint = fingerprint.take(12),
                text = text,
                isOutgoing = true,
                channelName = hash,
            ),
        )
        emitGeoStates()
        val relay = settings.geohashRelayUrl.trimEnd('/')
        http.post("$relay/kiradrop-geo-$hash") {
            setBody("""{"v":1,"id":"$id","from":"${settings.deviceAlias}","fp":"${fingerprint.take(12)}","platform":"ios","geo":"$hash","text":"${text.replace("\"", "\\\"")}","ts":0}""")
        }
        Unit
    }

    private fun emitGeoStates() {
        callbacks?.onGeoStatesChanged(
            geoTopics.entries.map { (h, msgs) -> GeoChannelState(h, "CONNECTED", msgs.toList()) },
        )
    }

    override suspend fun pickFiles(): List<QueuedItem> = withContext(Dispatchers.Main) {
        val deferred = CompletableDeferred<List<QueuedItem>>()
        val vc = UIApplication.sharedApplication.keyWindow?.rootViewController
        if (vc == null) return@withContext emptyList()
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem))
        picker.allowsMultipleSelection = true
        val del = object : NSObject(), UIDocumentPickerDelegateProtocol {
            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                val out = didPickDocumentsAtURLs.mapNotNull { anyUrl ->
                    val url = anyUrl as? NSURL ?: return@mapNotNull null
                    url.startAccessingSecurityScopedResource()
                    val data = NSData.dataWithContentsOfURL(url)
                    val bytes = data?.toByteArray() ?: ByteArray(0)
                    url.stopAccessingSecurityScopedResource()
                    val name = url.lastPathComponent ?: "file_${Random.nextInt(100, 999)}"
                    QueuedItem(
                        id = "ios-${Random.nextInt(100000, 999999)}",
                        name = name,
                        sizeBytes = bytes.size.toLong(),
                        kind = QueuedItemKind.FILE,
                        webBytes = bytes,
                    )
                }
                deferred.complete(out)
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                deferred.complete(emptyList())
            }
        }
        pickerDelegate = del
        picker.delegate = del
        vc.presentViewController(picker, animated = true, completion = null)
        deferred.await()
    }

    private fun NSData.toByteArray(): ByteArray {
        val size = length.toInt()
        if (size == 0) return ByteArray(0)
        val out = ByteArray(size)
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), bytes, length)
        }
        return out
    }

    override fun openFolder(path: String) {}
    override fun openFile(path: String) {}

    override fun copyToClipboard(label: String, text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun readClipboard(): String = UIPasteboard.generalPasteboard.string.orEmpty()

    override fun generateQrMatrix(content: String): QrMatrix? = SimpleQrEncoder.encode(content)

    override suspend fun checkForUpdates(repoSlug: String): Result<UpdateInfo> = runCatching {
        val cleanRepo = repoSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trimEnd('/')
            .ifBlank { FluxProtocol.DEFAULT_GITHUB_REPO }
        val resp = http.get("https://api.github.com/repos/$cleanRepo/releases?per_page=30") {
            header("Accept", "application/vnd.github+json")
        }
        if (resp.status.value !in 200..299) {
            error("GitHub returned HTTP ${resp.status.value}")
        }
        val arr = ProtocolCodec.json.parseToJsonElement(resp.bodyAsText()) as? kotlinx.serialization.json.JsonArray
            ?: error("Unexpected releases payload")
        for (el in arr) {
            val rel = el as? kotlinx.serialization.json.JsonObject ?: continue
            val isDraft = rel["draft"]?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content == "true" } ?: false
            if (isDraft) continue
            val tag = (rel["tag_name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
            if (tag.isBlank()) continue
            val latestVersion = tag.removePrefix("v").removePrefix("V")
            val releaseName = (rel["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
                .ifBlank { "kiraDrop $tag" }
            val releaseNotes = (rel["body"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
                .take(2000)
            val htmlUrl = (rel["html_url"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
                .ifBlank { "https://github.com/$cleanRepo/releases" }
            val assets = rel["assets"] as? kotlinx.serialization.json.JsonArray ?: continue
            var matchedName = ""
            var matchedUrl = ""
            var matchedSize = 0L
            for (aEl in assets) {
                val a = aEl as? kotlinx.serialization.json.JsonObject ?: continue
                val name = (a["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
                val url = (a["browser_download_url"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
                val size = (a["size"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L
                val lower = name.lowercase()
                if (lower.endsWith(".ipa") || (lower.contains("ios") && !lower.endsWith(".sha256") && !lower.endsWith(".apk"))) {
                    if (url.startsWith("https://", ignoreCase = true)) {
                        matchedName = name
                        matchedUrl = url
                        matchedSize = size
                        break
                    }
                }
            }
            if (matchedUrl.isBlank()) continue
            return@runCatching UpdateInfo(
                currentVersion = FluxProtocol.APP_VERSION,
                latestVersion = latestVersion,
                releaseName = releaseName,
                releaseNotes = releaseNotes,
                htmlUrl = htmlUrl,
                assetName = matchedName,
                assetUrl = matchedUrl,
                assetSizeBytes = matchedSize,
                isUpdateAvailable = isSemverNewer(FluxProtocol.APP_VERSION, latestVersion),
            )
        }
        error("No iOS release package found yet.")
    }

    override suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Result<String> = runCatching {
        val url = info.assetUrl.trim()
        require(url.startsWith("https://", ignoreCase = true)) { "No direct iOS package URL available." }
        onProgress(100)
        openExternalUrl(url)
        info.assetName.ifBlank { url }
    }

    private fun isSemverNewer(current: String, remote: String): Boolean {
        val parse = { v: String ->
            v.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
                .split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        }
        val c = parse(current)
        val r = parse(remote)
        for (i in 0 until maxOf(c.size, r.size)) {
            val cv = c.getOrElse(i) { 0 }
            val rv = r.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    override fun openExternalUrl(url: String) {
        val nsUrl = NSURL.URLWithString(url) ?: return
        UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any?>(), null)
    }
}
