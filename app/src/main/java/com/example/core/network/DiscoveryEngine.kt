package com.example.core.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import com.example.core.model.FluxSettings
import com.example.core.model.PeerDevice
import com.example.core.protocol.DevicePlatform
import com.example.core.protocol.DiscoveryChannel
import com.example.core.protocol.FluxProtocol
import com.example.core.protocol.LocalSendJsonCodec
import com.example.core.security.TlsCertificateFactory
import com.example.core.security.TlsIdentityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.util.concurrent.TimeUnit

private const val TAG = "DiscoveryEngine"

/**
 * Multi-channel LAN auto-discovery engine combining:
 * 1. LocalSend v2 UDP Multicast (224.0.0.167:53317)
 * 2. Android mDNS / DNS-SD (NsdManager for _fluxdrop._tcp. and _localsend._tcp.)
 * 3. Direct HTTP v2 /register and /info probing for manual IPs & strict Wi-Fi routers
 */
class DiscoveryEngine(
    context: Context,
    private val meshPublicKeyProvider: () -> String = { "" },
    private val onNewPeer: (PeerDevice) -> Unit,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient: OkHttpClient by lazy {
        val (sslFactory, trustManager) = TlsCertificateFactory.createLanClientTls()
        OkHttpClient.Builder()
            .sslSocketFactory(sslFactory, trustManager)
            .hostnameVerifier(TlsCertificateFactory.lanHostnameVerifier)
            .connectTimeout(1600, TimeUnit.MILLISECONDS)
            .readTimeout(2800, TimeUnit.MILLISECONDS)
            .build()
    }

    private val _peers = MutableStateFlow<Map<String, PeerDevice>>(emptyMap())
    val peers: StateFlow<Map<String, PeerDevice>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var multicastLock: WifiManager.MulticastLock? = null
    private var multicastSocket: MulticastSocket? = null
    private var listenJob: Job? = null
    private var beaconJob: Job? = null
    private var pruneJob: Job? = null

    private val nsdManager: NsdManager? by lazy {
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    }
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListeners = mutableListOf<NsdManager.DiscoveryListener>()

    @Volatile
    private var currentSettings: FluxSettings = FluxSettings()

    @Volatile
    private var selfFingerprint: String = ""

    fun start(settings: FluxSettings, fingerprint: String) {
        currentSettings = settings
        selfFingerprint = fingerprint
        if (_isScanning.value) return
        _isScanning.value = true

        acquireMulticastLock()
        startMulticastListener()
        startBeaconLoop()
        startPruneLoop()
        registerNsdService(settings)
        startNsdDiscovery(FluxProtocol.NSD_TYPE_FLUXDROP)
        startNsdDiscovery(FluxProtocol.NSD_TYPE_LOCALSEND)
    }

    fun updateSettings(settings: FluxSettings, fingerprint: String) {
        currentSettings = settings
        selfFingerprint = fingerprint
        if (_isScanning.value) {
            scope.launch { broadcastAnnouncement() }
        }
    }

    fun triggerRescan() {
        scope.launch {
            broadcastAnnouncement()
            // Re-probe known peers to keep alive states fresh
            _peers.value.values.toList().forEach { peer ->
                probePeer(peer.ip, peer.port, peer.channel)
            }
        }
    }

    fun refreshMulticastInterfaces() {
        val socket = multicastSocket ?: return
        if (socket.isClosed) return
        scope.launch {
            runCatching {
                val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
                val lanIfaces = TlsIdentityManager.getLanMulticastInterfaces()
                if (lanIfaces.isNotEmpty()) {
                    lanIfaces.forEach { nif ->
                        runCatching { socket.joinGroup(InetSocketAddress(group, FluxProtocol.DEFAULT_PORT), nif) }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { socket.joinGroup(group) }
                }
            }
            broadcastAnnouncement()
        }
    }

    /**
     * Scans all active LAN / Hotspot /24 subnets directly when routers or hotspots block UDP multicast.
     */
    suspend fun scanSubnet(port: Int): Int {
        val localIps = TlsIdentityManager.getLanIpCandidates()
        if (localIps.isEmpty()) return 0
        val selfSet = localIps.toSet()
        val prefixes = localIps.mapNotNull { ip ->
            val parts = ip.split(".")
            if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}" else null
        }.distinct().take(3)
        if (prefixes.isEmpty()) return 0

        val candidateIps = buildList {
            // Probe hotspot / router gateway (.1) and common host IPs first across all active subnets
            prefixes.forEach { prefix ->
                val gw = "$prefix.1"
                if (gw !in selfSet) add(gw)
            }
            prefixes.forEach { prefix ->
                for (host in 2..254) {
                    val ip = "$prefix.$host"
                    if (ip !in selfSet) add(ip)
                }
            }
        }

        val gatewaySet = prefixes.map { "$it.1" }.filter { it !in selfSet }.toSet()
        val semaphore = Semaphore(28)
        var foundCount = 0
        coroutineScope {
            val gwJobs = gatewaySet.map { gw ->
                async(Dispatchers.IO) {
                    val direct = probePeer(gw, port, DiscoveryChannel.HTTP_REGISTER)
                    if (direct != null) return@async true
                    if (port != FluxProtocol.DEFAULT_PORT) {
                        return@async probePeer(gw, FluxProtocol.DEFAULT_PORT, DiscoveryChannel.HTTP_REGISTER) != null
                    }
                    false
                }
            }
            val hostJobs = candidateIps.filter { it !in gatewaySet }.map { ip ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val open = runCatching {
                            java.net.Socket().use { s ->
                                s.connect(InetSocketAddress(ip, port), 320)
                                true
                            }
                        }.getOrDefault(false)
                        if (!open) return@withPermit false
                        probePeer(ip, port, DiscoveryChannel.HTTP_REGISTER) != null
                    }
                }
            }
            foundCount = gwJobs.awaitAll().count { it } + hostJobs.awaitAll().count { it }
        }
        return foundCount
    }

    fun stop() {
        _isScanning.value = false
        listenJob?.cancel()
        beaconJob?.cancel()
        pruneJob?.cancel()
        runCatching { multicastSocket?.close() }
        multicastSocket = null
        stopNsd()
        releaseMulticastLock()
    }

    suspend fun addManualPeer(rawAddress: String, defaultPort: Int): Result<PeerDevice> {
        val cleaned = rawAddress.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
        val ip = cleaned.substringBefore(":").trim()
        val port = cleaned.substringAfter(":", "").toIntOrNull() ?: defaultPort
        if (ip.isBlank()) return Result.failure(IllegalArgumentException("Enter a valid IPv4 address."))
        if (ip == "127.0.0.1" || ip.equals("localhost", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("127.0.0.1 points to this device — turn on Wi-Fi or Hotspot first."))
        }

        val peer = probePeer(ip, port, DiscoveryChannel.MANUAL)
            ?: return Result.failure(IllegalStateException("No kiraDrop / LocalSend v2 device responded at $ip:$port."))
        return Result.success(peer)
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            if (multicastLock == null) {
                multicastLock = wifi.createMulticastLock("fluxdrop_multicast_lock").apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) multicastLock?.acquire()
        }.onFailure { Log.w(TAG, "MulticastLock acquire failed", it) }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
    }

    private fun startMulticastListener() {
        listenJob = scope.launch {
            runCatching {
                val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
                val socket = MulticastSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(FluxProtocol.DEFAULT_PORT))
                    val lanIfaces = TlsIdentityManager.getLanMulticastInterfaces()
                    if (lanIfaces.isNotEmpty()) {
                        lanIfaces.forEach { nif ->
                            runCatching { joinGroup(InetSocketAddress(group, FluxProtocol.DEFAULT_PORT), nif) }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        joinGroup(group)
                    }
                }
                multicastSocket = socket
                val buffer = ByteArray(4096)
                while (isActive) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket.receive(packet)
                    val senderIp = packet.address.hostAddress ?: continue
                    val localIps = TlsIdentityManager.getLocalIpv4Addresses()
                    if (senderIp in localIps) continue
                    val payload = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                    val peer = LocalSendJsonCodec.parsePeerJson(
                        rawJson = payload,
                        senderIp = senderIp,
                        channel = DiscoveryChannel.MULTICAST,
                        selfFingerprint = selfFingerprint,
                    )
                    if (peer != null) {
                        upsertPeer(peer)
                        // Reply over HTTP register for instant bidirectional LocalSend v2 discovery
                        replyRegister(peer)
                    }
                }
            }.onFailure { e ->
                if (isActive) Log.w(TAG, "Multicast listener stopped: ${e.localizedMessage}")
            }
        }
    }

    private fun startBeaconLoop() {
        beaconJob = scope.launch {
            while (isActive) {
                broadcastAnnouncement()
                delay(FluxProtocol.ANNOUNCEMENT_INTERVAL_MS)
            }
        }
    }

    private fun startPruneLoop() {
        pruneJob = scope.launch {
            while (isActive) {
                delay(15_000L)
                val now = System.currentTimeMillis()
                _peers.update { map ->
                    map.filterValues { peer ->
                        peer.channel == DiscoveryChannel.MANUAL ||
                            peer.channel == DiscoveryChannel.WEBRTC ||
                            (now - peer.lastSeenMs) < FluxProtocol.PEER_STALE_TIMEOUT_MS
                    }
                }
            }
        }
    }

    private fun broadcastAnnouncement() {
        runCatching {
            val s = currentSettings
            val json = LocalSendJsonCodec.buildAnnouncementJson(
                alias = s.deviceAlias,
                deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                deviceType = s.deviceType,
                fingerprint = selfFingerprint,
                port = s.port,
                protocol = if (s.useHttps) "https" else "http",
                announcement = true,
                download = s.webPortalEnabled,
                meshPubKey = meshPublicKeyProvider(),
            )
            val bytes = json.toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName(FluxProtocol.MULTICAST_GROUP)
            val packet = DatagramPacket(bytes, bytes.size, group, FluxProtocol.DEFAULT_PORT)
            val lanIfaces = TlsIdentityManager.getLanMulticastInterfaces()
            val existingSocket = multicastSocket
            if (lanIfaces.isNotEmpty()) {
                lanIfaces.forEach { nif ->
                    runCatching {
                        MulticastSocket().use { perIfSocket ->
                            perIfSocket.networkInterface = nif
                            perIfSocket.send(packet)
                        }
                    }
                }
            } else if (existingSocket != null && !existingSocket.isClosed) {
                existingSocket.send(packet)
            } else {
                MulticastSocket().use { temp -> temp.send(packet) }
            }
        }.onFailure { Log.w(TAG, "Multicast send skipped: ${it.localizedMessage}") }
    }

    private fun replyRegister(peer: PeerDevice) {
        scope.launch {
            runCatching {
                val s = currentSettings
                val body = LocalSendJsonCodec.buildAnnouncementJson(
                    alias = s.deviceAlias,
                    deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
                    deviceType = s.deviceType,
                    fingerprint = selfFingerprint,
                    port = s.port,
                    protocol = if (s.useHttps) "https" else "http",
                    announcement = false,
                    download = s.webPortalEnabled,
                    meshPubKey = meshPublicKeyProvider(),
                ).toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url("${peer.baseUrl}${FluxProtocol.PATH_REGISTER}")
                    .post(body)
                    .build()
                httpClient.newCall(request).execute().close()
            }
        }
    }

    fun probePeer(ip: String, port: Int, channel: DiscoveryChannel): PeerDevice? {
        val s = currentSettings
        val activeProto = if (s.useHttps) "https" else "http"
        val body = LocalSendJsonCodec.buildAnnouncementJson(
            alias = s.deviceAlias,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            deviceType = s.deviceType,
            fingerprint = selfFingerprint,
            port = s.port,
            protocol = activeProto,
            announcement = false,
            download = s.webPortalEnabled,
            meshPubKey = meshPublicKeyProvider(),
        ).toRequestBody("application/json".toMediaType())

        val candidates = listOf(
            "https://$ip:$port${FluxProtocol.PATH_REGISTER}",
            "https://$ip:$port${FluxProtocol.PATH_INFO}",
            "http://$ip:$port${FluxProtocol.PATH_REGISTER}",
            "http://$ip:$port${FluxProtocol.PATH_INFO}",
        )
        for (url in candidates) {
            val t0 = System.currentTimeMillis()
            val result = runCatching {
                val reqBuilder = Request.Builder().url(url)
                if (url.endsWith("/register")) reqBuilder.post(body) else reqBuilder.get()
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val rtt = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                    val text = resp.body?.string().orEmpty()
                    if (text.isBlank()) return@use null
                    val inferredProto = if (url.startsWith("https://")) "https" else "http"
                    LocalSendJsonCodec.parsePeerJson(text, ip, channel, selfFingerprint)
                        ?.copy(protocol = inferredProto, latencyMs = rtt)
                }
            }.getOrNull()
            if (result != null) {
                upsertPeer(result)
                return result
            }
        }
        return null
    }

    fun registerExternalPeer(peer: PeerDevice) {
        upsertPeer(peer)
    }

    fun removeExternalPeer(id: String) {
        _peers.update { it - id }
    }

    private fun upsertPeer(peer: PeerDevice) {
        var isNew = false
        _peers.update { existing ->
            val previous = existing[peer.id]
            isNew = previous == null
            existing + (peer.id to peer.copy(
                lastSeenMs = System.currentTimeMillis(),
                isTrusted = previous?.isTrusted ?: peer.isTrusted,
            ))
        }
        if (isNew) {
            onNewPeer(peer)
        }
    }

    private fun registerNsdService(settings: FluxSettings) {
        val mgr = nsdManager ?: return
        runCatching {
            val info = NsdServiceInfo().apply {
                serviceName = "kiraDrop-${settings.deviceAlias}"
                serviceType = FluxProtocol.NSD_TYPE_FLUXDROP
                port = settings.port
                setAttribute("alias", settings.deviceAlias)
                setAttribute("fp", selfFingerprint.take(16))
                setAttribute("proto", "v2")
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                    Log.d(TAG, "NSD registered: ${serviceInfo.serviceName}")
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "NSD registration failed: $errorCode")
                }
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { Log.w(TAG, "NSD register skipped: ${it.localizedMessage}") }
    }

    private fun startNsdDiscovery(serviceType: String) {
        val mgr = nsdManager ?: return
        runCatching {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (service.serviceName.contains(currentSettings.deviceAlias)) return
                    runCatching {
                        val onResolved: (String, Int, String?) -> Unit = { hostIp, resolvedPort, aliasAttr ->
                            if (hostIp !in TlsIdentityManager.getLocalIpv4Addresses()) {
                                val fallbackPeer = PeerDevice(
                                    id = "nsd:$hostIp:$resolvedPort",
                                    alias = aliasAttr?.takeIf { it.isNotBlank() } ?: service.serviceName.removePrefix("kiraDrop-"),
                                    ip = hostIp,
                                    port = resolvedPort,
                                    protocol = "http",
                                    deviceModel = "mDNS / iDrop Compatible",
                                    deviceType = DevicePlatform.DESKTOP,
                                    fingerprint = "nsd-$hostIp-$resolvedPort",
                                    channel = DiscoveryChannel.NSD,
                                )
                                scope.launch {
                                    val probed = probePeer(hostIp, resolvedPort, DiscoveryChannel.NSD)
                                    if (probed == null) upsertPeer(fallbackPeer)
                                }
                            }
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            var callbackRef: NsdManager.ServiceInfoCallback? = null
                            val cb = object : NsdManager.ServiceInfoCallback {
                                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
                                override fun onServiceUpdated(serviceInfo: NsdServiceInfo) {
                                    val hostIp = serviceInfo.hostAddresses.firstOrNull()?.hostAddress ?: return
                                    val port = serviceInfo.port.takeIf { it > 0 } ?: FluxProtocol.DEFAULT_PORT
                                    val aliasAttr = serviceInfo.attributes["alias"]?.toString(Charsets.UTF_8)
                                    onResolved(hostIp, port, aliasAttr)
                                    callbackRef?.let { registered ->
                                        runCatching { mgr.unregisterServiceInfoCallback(registered) }
                                    }
                                }
                                override fun onServiceLost() {}
                                override fun onServiceInfoCallbackUnregistered() {}
                            }
                            callbackRef = cb
                            mgr.registerServiceInfoCallback(service, { r -> scope.launch { r.run() } }, cb)
                        } else {
                            @Suppress("DEPRECATION")
                            mgr.resolveService(service, object : NsdManager.ResolveListener {
                                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val hostIp = serviceInfo.host?.hostAddress ?: return
                                    val port = serviceInfo.port.takeIf { it > 0 } ?: FluxProtocol.DEFAULT_PORT
                                    val aliasAttr = serviceInfo.attributes["alias"]?.toString(Charsets.UTF_8)
                                    onResolved(hostIp, port, aliasAttr)
                                }
                            })
                        }
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
            }
            discoveryListeners += listener
            mgr.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure { Log.w(TAG, "NSD discover skipped for $serviceType: ${it.localizedMessage}") }
    }

    private fun stopNsd() {
        val mgr = nsdManager ?: return
        registrationListener?.let { listener ->
            runCatching { mgr.unregisterService(listener) }
        }
        registrationListener = null
        discoveryListeners.forEach { listener ->
            runCatching { mgr.stopServiceDiscovery(listener) }
        }
        discoveryListeners.clear()
    }
}
