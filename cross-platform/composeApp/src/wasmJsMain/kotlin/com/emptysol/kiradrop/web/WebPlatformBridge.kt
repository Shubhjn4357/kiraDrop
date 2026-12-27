package com.emptysol.kiradrop.web

import com.emptysol.kiradrop.shared.model.AccentPalette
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
import com.emptysol.kiradrop.shared.platform.PlatformBridge
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import com.emptysol.kiradrop.shared.protocol.FluxProtocol
import com.emptysol.kiradrop.shared.protocol.ProtocolCodec
import com.emptysol.kiradrop.shared.protocol.SimpleQrEncoder
import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.khronos.webgl.Int8Array
import org.khronos.webgl.get
import kotlin.random.Random

private fun lsGet(key: String): String? = js("(function(){try{return window.localStorage.getItem(key);}catch(e){return null;}})()")
private fun lsSet(key: String, value: String): Unit = js("(function(){try{window.localStorage.setItem(key,value);}catch(e){}})()")
private fun browserHost(): String = js("(function(){return window.location.hostname || '127.0.0.1';})()")
private fun browserPort(): Int = js("(function(){var p=parseInt(window.location.port,10);return isNaN(p)?53317:p;})()")
private fun browserOrigin(): String = js("(function(){return window.location.origin || '';})()")
private fun copyClipJs(text: String): Unit = js("(function(){try{navigator.clipboard.writeText(text);}catch(e){}})()")
private fun openUrlJs(url: String): Unit = js("(function(){window.open(url,'_blank','noopener,noreferrer');})()")
private fun triggerBrowserDownloadJs(url: String, fileName: String): Unit = js("""(function(){
  try {
    var a = document.createElement('a');
    a.href = url;
    if (fileName) a.download = fileName;
    a.rel = 'noopener noreferrer';
    document.body.appendChild(a);
    a.click();
    setTimeout(function(){ a.remove(); }, 200);
  } catch (e) {}
})()""")
private fun triggerFilePickerJs(onDone: (String, String, Int8Array?) -> Unit, onFinish: () -> Unit): Unit = js("""(function(){
  var inp = document.createElement('input');
  inp.type = 'file';
  inp.multiple = true;
  inp.onchange = async function(){
    var files = Array.from(inp.files || []);
    for (var i = 0; i < files.length; i++) {
      var f = files[i];
      var buf = await f.arrayBuffer();
      onDone(f.name, f.type || 'application/octet-stream', new Int8Array(buf));
    }
    onFinish();
  };
  inp.oncancel = function(){ onFinish(); };
  inp.click();
})()""")

class WebPlatformBridge : PlatformBridge {
    override val platformName: String = "kiraDrop Web (Wasm)"
    override val platformType: DevicePlatform = DevicePlatform.WEB
    override val supportsLocalServer: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http = HttpClient(Js)
    private val fingerprint: String = (lsGet("kd_wasm_fp") ?: "wasm-${Random.nextInt(100000, 999999)}".also {
        lsSet("kd_wasm_fp", it)
    })

    private var callbacks: PlatformCallbacks? = null
    private var settings: AppSettings = loadInitialSettings()
    private val peers = LinkedHashMap<String, PeerDevice>()
    private val geoTopics = LinkedHashMap<String, MutableList<MeshMessage>>()

    override fun loadInitialSettings(): AppSettings {
        val alias = lsGet("kd_alias")?.takeIf { it.isNotBlank() } ?: "Web Browser"
        val theme = ThemePreference.entries.firstOrNull { it.name == lsGet("kd_theme") } ?: ThemePreference.DARK
        val accent = AccentPalette.entries.firstOrNull { it.name == lsGet("kd_accent") } ?: AccentPalette.AMBER
        val anim = lsGet("kd_anim") != "false"
        val relay = lsGet("kd_relay")?.takeIf { it.isNotBlank() } ?: "https://ntfy.sh"
        return AppSettings(
            deviceAlias = alias,
            shortTag = "#WASM",
            port = browserPort(),
            themePreference = theme,
            accentPalette = accent,
            animationsEnabled = anim,
            geohashRelayUrl = relay,
        )
    }

    override fun saveSettings(settings: AppSettings) {
        this.settings = settings
        lsSet("kd_alias", settings.deviceAlias)
        lsSet("kd_theme", settings.themePreference.name)
        lsSet("kd_accent", settings.accentPalette.name)
        lsSet("kd_anim", settings.animationsEnabled.toString())
        lsSet("kd_relay", settings.geohashRelayUrl)
    }

    override fun startServices(settings: AppSettings, callbacks: PlatformCallbacks) {
        this.settings = settings
        this.callbacks = callbacks
        callbacks.onServerState(true, browserHost(), settings.port, fingerprint, null)
        // If hosted on a local kiraDrop node, probe same-origin host automatically
        scope.launch {
            val origin = browserOrigin()
            if (origin.startsWith("http://192.168.") || origin.startsWith("http://10.") || origin.startsWith("http://127.")) {
                probeHost(browserHost(), browserPort(), DiscoveryChannel.HTTP_REGISTER)
            }
        }
    }

    override fun updateSettings(settings: AppSettings) {
        this.settings = settings
    }

    override fun stopServices() {
        callbacks?.onServerState(false, browserHost(), settings.port, fingerprint, null)
    }

    override fun triggerRescan() {
        scope.launch {
            val host = browserHost()
            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("127.")) {
                probeHost(host, browserPort(), DiscoveryChannel.HTTP_REGISTER)
            }
        }
    }

    override suspend fun scanSubnet(port: Int): Int {
        val host = browserHost()
        if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("127.")) {
            if (probeHost(host, port, DiscoveryChannel.SUBNET_SCAN) != null) return 1
        }
        return 0
    }

    override suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice> = runCatching {
        val clean = rawAddress.trim().replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").substringBefore("/")
        val host = clean.substringBefore(":").trim()
        require(host.isNotBlank()) { "Enter an IP or host" }
        val port = clean.substringAfter(":", "").toIntOrNull() ?: defaultPort
        probeHost(host, port, DiscoveryChannel.MANUAL) ?: error("Unreachable or blocked by browser CORS at $host:$port")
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
            infoModel = "WebAssembly Browser",
            infoType = DevicePlatform.WEB,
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
            val active = ActiveTransfer(
                id = "wasm-${parsed.sessionId}-${item.id}",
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
                http.post(uploadUrl) { setBody(payload) }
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
        val msgId = "wasm-msg-${Random.nextInt(100000, 999999)}"
        callbacks?.onMeshMessage(
            MeshMessage(
                msgId = msgId,
                senderAlias = settings.deviceAlias,
                senderFingerprint = fingerprint,
                text = text,
                isOutgoing = true,
                targetFingerprint = targetFingerprint,
                channelName = channelName,
            ),
        )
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
        hash
    }

    override suspend fun leaveGeohash(geohash: String) {
        geoTopics.remove(geohash.lowercase().removePrefix("#"))
        emitGeoStates()
    }

    override suspend fun sendGeohash(geohash: String, text: String): Result<Unit> = runCatching {
        val hash = geohash.lowercase().removePrefix("#")
        val list = geoTopics.getOrPut(hash) { mutableListOf() }
        val id = "geo-${Random.nextInt(100000, 999999)}"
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
            setBody("""{"v":1,"id":"$id","from":"${settings.deviceAlias}","fp":"${fingerprint.take(12)}","platform":"web","geo":"$hash","text":"${text.replace("\"", "\\\"")}","ts":0}""")
        }
        Unit
    }

    private fun emitGeoStates() {
        callbacks?.onGeoStatesChanged(
            geoTopics.entries.map { (h, msgs) -> GeoChannelState(h, "CONNECTED", msgs.toList()) },
        )
    }

    override suspend fun pickFiles(): List<QueuedItem> {
        val done = CompletableDeferred<List<QueuedItem>>()
        val collected = mutableListOf<QueuedItem>()
        triggerFilePickerJs(
            onDone = { name, mime, arr ->
                val bytes = if (arr != null) ByteArray(arr.length) { i -> arr[i] } else ByteArray(0)
                collected.add(
                    QueuedItem(
                        id = "web-${Random.nextInt(100000, 999999)}",
                        name = name,
                        sizeBytes = bytes.size.toLong(),
                        mimeType = mime,
                        kind = QueuedItemKind.FILE,
                        webBytes = bytes,
                    ),
                )
            },
            onFinish = { done.complete(collected.toList()) },
        )
        return done.await()
    }

    override fun openFolder(path: String) {}
    override fun openFile(path: String) {}

    override fun copyToClipboard(label: String, text: String) {
        copyClipJs(text)
    }

    override fun readClipboard(): String = ""

    override fun generateQrMatrix(content: String): QrMatrix? = SimpleQrEncoder.encode(content)

    override suspend fun checkForUpdates(repoSlug: String): Result<UpdateInfo> = runCatching {
        val cleanRepo = repoSlug.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trimEnd('/')
            .ifBlank { FluxProtocol.DEFAULT_GITHUB_REPO }
        val resp = http.get("https://api.github.com/repos/$cleanRepo/releases?per_page=30")
        if (resp.status.value !in 200..299) {
            error("GitHub returned HTTP ${resp.status.value}")
        }
        val arr = ProtocolCodec.json.parseToJsonElement(resp.bodyAsText()) as? kotlinx.serialization.json.JsonArray
            ?: error("Unexpected releases payload")
        for (el in arr) {
            val rel = el as? kotlinx.serialization.json.JsonObject ?: continue
            val isDraft = (rel["draft"] as? kotlinx.serialization.json.JsonPrimitive)?.content == "true"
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
                if (lower.contains("web-pwa") && !lower.endsWith(".sha256") && url.startsWith("https://", ignoreCase = true)) {
                    matchedName = name
                    matchedUrl = url
                    matchedSize = size
                    break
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
        error("No Web PWA release found yet.")
    }

    override suspend fun downloadUpdate(info: UpdateInfo, onProgress: (Int) -> Unit): Result<String> = runCatching {
        val url = info.assetUrl.trim()
        require(url.startsWith("https://", ignoreCase = true)) { "No direct Web package URL available." }
        onProgress(100)
        triggerBrowserDownloadJs(url, info.assetName)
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
        openUrlJs(url)
    }
}
