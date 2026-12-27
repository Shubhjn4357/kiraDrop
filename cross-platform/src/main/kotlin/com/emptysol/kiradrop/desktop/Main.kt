package com.emptysol.kiradrop.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.awt.Desktop
import java.io.File
import java.net.DatagramPacket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.URI
import java.net.URLDecoder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object KiraDropCrypto {
    fun generateP256KeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        }.generateKeyPair()

    fun publicKeyBase64(kp: KeyPair): String =
        Base64.getEncoder().encodeToString(kp.public.encoded)

    fun computeSafetyNumber(keyA: String, keyB: String): String {
        if (keyA.isBlank() || keyB.isBlank()) return ""
        val ordered = listOf(keyA.trim(), keyB.trim()).sorted()
        val combined = "${ordered[0]}|${ordered[1]}|kiradrop-safety-v1".toByteArray(Charsets.UTF_8)
        val digest = MessageDigest.getInstance("SHA-256").digest(combined)
        val digits = StringBuilder(60)
        var round = 0
        while (digits.length < 60) {
            val hash = MessageDigest.getInstance("SHA-256").digest(digest + round.toByte())
            for (i in 0 until hash.size step 4) {
                if (digits.length >= 60) break
                val chunk = ((hash[i].toLong() and 0xFFL) shl 24) or
                    ((hash[(i + 1) % hash.size].toLong() and 0xFFL) shl 16) or
                    ((hash[(i + 2) % hash.size].toLong() and 0xFFL) shl 8) or
                    (hash[(i + 3) % hash.size].toLong() and 0xFFL)
                digits.append(String.format("%05d", chunk % 100_000L))
            }
            round++
        }
        return digits.toString().chunked(5).joinToString(" ")
    }

    fun encryptAesGcm(plaintext: String, sharedSecret: ByteArray): Pair<String, String> {
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret + "kiradrop-mesh-e2e-v1".toByteArray())
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(ct) to Base64.getEncoder().encodeToString(iv)
    }

    fun decryptAesGcm(ctB64: String, ivB64: String, sharedSecret: ByteArray): String {
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret + "kiradrop-mesh-e2e-v1".toByteArray())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(keyBytes, "AES"),
            GCMParameterSpec(128, Base64.getDecoder().decode(ivB64)),
        )
        return String(cipher.doFinal(Base64.getDecoder().decode(ctB64)), Charsets.UTF_8)
    }

    fun deriveSharedSecret(myPair: KeyPair, peerKey: java.security.PublicKey): ByteArray =
        KeyAgreement.getInstance("ECDH").run {
            init(myPair.private)
            doPhase(peerKey, true)
            generateSecret()
        }
}

private data class DesktopUploadSession(
    val files: Map<String, Pair<String, String>>, // fileId -> (fileName, token)
)

private data class SignalSlot(
    @Volatile var offer: String = "",
    @Volatile var answer: String = "",
    @Volatile var updatedAtMs: Long = System.currentTimeMillis(),
)

fun main(args: Array<String>) {
    DesktopLogger.init()
    try {
        runDesktopApp(args)
    } catch (t: Throwable) {
        DesktopLogger.error("Fatal startup error", t)
        DesktopLogger.showFatalDialog(t)
        kotlin.system.exitProcess(1)
    }
}

private object DesktopLogger {
    val logFile: File by lazy {
        val dir = File(System.getProperty("user.home"), ".kiradrop").apply { mkdirs() }
        File(dir, "desktop.log")
    }

    fun init() {
        runCatching {
            if (logFile.exists() && logFile.length() > 512 * 1024) {
                val backup = File(logFile.parentFile, "desktop.log.prev")
                if (backup.exists()) backup.delete()
                logFile.renameTo(backup)
            }
            val header = "\n=== kiraDrop Desktop v${DesktopUpdater.APP_VERSION} started ${java.time.Instant.now()} | Java ${System.getProperty("java.version")} | OS ${System.getProperty("os.name")} ===\n"
            logFile.appendText(header)
        }
    }

    fun info(msg: String) {
        println(msg)
        runCatching { logFile.appendText("[INFO] $msg\n") }
    }

    fun error(msg: String, t: Throwable? = null) {
        System.err.println(msg)
        t?.printStackTrace(System.err)
        runCatching {
            val sw = java.io.StringWriter()
            t?.printStackTrace(java.io.PrintWriter(sw))
            logFile.appendText("[ERROR] $msg\n$sw\n")
        }
    }

    fun showFatalDialog(t: Throwable) {
        runCatching {
            if (java.awt.GraphicsEnvironment.isHeadless()) return
            val detail = "${t::class.java.simpleName}: ${t.message ?: "Unknown startup error"}\n\nLog saved to:\n${logFile.absolutePath}"
            val options = arrayOf("Open Log Folder", "Copy Error", "Close")
            val choice = javax.swing.JOptionPane.showOptionDialog(
                null,
                "kiraDrop could not start cleanly.\n\n$detail",
                "kiraDrop Startup Error",
                javax.swing.JOptionPane.DEFAULT_OPTION,
                javax.swing.JOptionPane.ERROR_MESSAGE,
                null,
                options,
                options[2],
            )
            if (choice == 0 && Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(logFile.parentFile)
            } else if (choice == 1) {
                val clip = java.awt.Toolkit.getDefaultToolkit().systemClipboard
                clip.setContents(java.awt.datatransfer.StringSelection(detail), null)
            }
        }
    }
}

private fun bindServerWithFallback(preferredPort: Int, maxOffset: Int = 10): Pair<HttpServer, Int> {
    var lastError: Exception? = null
    for (candidate in preferredPort..(preferredPort + maxOffset)) {
        try {
            val server = HttpServer.create(InetSocketAddress(candidate), 0)
            if (candidate != preferredPort) {
                DesktopLogger.info("Port $preferredPort was busy — bound to fallback port $candidate")
            }
            return server to candidate
        } catch (e: java.net.BindException) {
            lastError = e
        }
    }
    throw lastError ?: IllegalStateException("No available port in range $preferredPort..${preferredPort + maxOffset}")
}

private fun runDesktopApp(args: Array<String>) {
    val preferredPort = args.firstOrNull { it.startsWith("--port=") }?.substringAfter("=")?.toIntOrNull() ?: 53317
    val alias = args.firstOrNull { it.startsWith("--alias=") }?.substringAfter("=")?.takeIf { it.isNotBlank() }
        ?: (System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "kiraDrop Desktop")
    val noBrowser = args.any { it == "--no-browser" }
    val openBrowser = args.any { it == "--open-browser" }
    val noGui = args.any { it == "--no-gui" || it == "--headless" }
    val smokeTest = args.any { it == "--smoke-test" }
    val shareDir = File(System.getProperty("user.home"), "Downloads/kiraDrop").apply { mkdirs() }
    val localIp = detectLanIp()
    val keyPair = KiraDropCrypto.generateP256KeyPair()
    val pubKeyB64 = KiraDropCrypto.publicKeyBase64(keyPair)
    val fingerprint = MessageDigest.getInstance("SHA-256")
        .digest((pubKeyB64 + UUID.randomUUID()).toByteArray())
        .joinToString("") { "%02x".format(it) }

    val sessions = ConcurrentHashMap<String, DesktopUploadSession>()
    val signalRooms = ConcurrentHashMap<String, SignalSlot>()
    val geoRelay = DesktopGeohashRelay(selfAlias = alias, selfFpShort = fingerprint.take(12))
    val (server, port) = bindServerWithFallback(preferredPort)
    server.executor = Executors.newCachedThreadPool()

    fun infoJson() = """
        {"alias":"${escapeJson(alias)}","version":"2.0","deviceModel":"Desktop JVM","deviceType":"desktop","fingerprint":"$fingerprint","download":true,"meshPubKey":"$pubKeyB64"}
    """.trimIndent()

    server.createContext("/api/localsend/v2/info") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        sendJson(ex, 200, infoJson())
    }

    server.createContext("/api/localsend/v2/register") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        ex.requestBody.readBytes()
        sendJson(ex, 200, infoJson())
    }

    server.createContext("/api/localsend/v2/prepare-upload") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        val fileEntries = parsePrepareUploadFiles(body)
        if (fileEntries.isEmpty()) {
            sendJson(ex, 400, """{"error":"No files"}""")
            return@createContext
        }
        val sessionId = UUID.randomUUID().toString()
        val mapped = fileEntries.associate { (id, name) -> id to (sanitizeName(name) to UUID.randomUUID().toString()) }
        sessions[sessionId] = DesktopUploadSession(mapped)
        val tokensJson = mapped.entries.joinToString(",") { (id, pair) ->
            "\"${escapeJson(id)}\":\"${escapeJson(pair.second)}\""
        }
        sendJson(ex, 200, """{"sessionId":"$sessionId","files":{$tokensJson}}""")
    }

    server.createContext("/api/localsend/v2/upload") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
        val sid = q["sessionId"].orEmpty()
        val fileId = q["fileId"].orEmpty()
        val token = q["token"].orEmpty()
        val entry = sessions[sid]?.files?.get(fileId)
        if (entry == null || entry.second != token) {
            sendJson(ex, 403, """{"error":"Invalid session token"}""")
            return@createContext
        }
        val targetFile = uniqueTargetFile(shareDir, entry.first)
        targetFile.outputStream().buffered().use { out ->
            ex.requestBody.copyTo(out)
        }
        sendJson(ex, 200, "{}")
    }

    server.createContext("/api/localsend/v2/cancel") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val sid = parseQuery(ex.requestURI.rawQuery.orEmpty())["sessionId"].orEmpty()
        sessions.remove(sid)
        sendJson(ex, 200, "{}")
    }

    server.createContext("/api/fluxdrop/files") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val files = shareDir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }.orEmpty()
        val arr = files.joinToString(",") { f ->
            """{"id":"${escapeJson(f.name)}","name":"${escapeJson(f.name)}","size":${f.length()},"mimeType":"application/octet-stream"}"""
        }
        sendJson(ex, 200, "[$arr]")
    }

    server.createContext("/api/fluxdrop/download") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
        val rawName = q["name"] ?: q["id"].orEmpty()
        val safe = File(rawName).name
        val target = File(shareDir, safe)
        if (safe.isBlank() || !target.exists() || !target.isFile) {
            sendBytes(ex, 404, "text/plain; charset=utf-8", "File not found".toByteArray(Charsets.UTF_8))
            return@createContext
        }
        addCors(ex)
        ex.responseHeaders.add("Content-Type", "application/octet-stream")
        ex.responseHeaders.add("Content-Disposition", "attachment; filename=\"${safe.replace("\"", "_")}\"")
        ex.sendResponseHeaders(200, target.length())
        ex.responseBody.use { out ->
            target.inputStream().buffered().use { it.copyTo(out) }
        }
    }

    server.createContext("/api/kiradrop/mesh-chat") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        if (body.isNotBlank()) println("[MESH] $body")
        sendJson(ex, 200, """{"ok":true}""")
    }

    server.createContext("/api/kiradrop/signal") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
        val room = q["room"].orEmpty().trim().uppercase().take(12)
        if (!room.matches(Regex("^[A-Z0-9]{3,12}$"))) {
            sendJson(ex, 400, """{"error":"Invalid room"}""")
            return@createContext
        }
        val cutoff = System.currentTimeMillis() - 10 * 60_000L
        signalRooms.entries.removeIf { it.value.updatedAtMs < cutoff }
        if (ex.requestMethod.equals("POST", ignoreCase = true)) {
            val kind = q["kind"].orEmpty().lowercase()
            val payload = ex.requestBody.readBytes().toString(Charsets.UTF_8).trim()
            if (payload.isEmpty() || (kind != "offer" && kind != "answer")) {
                sendJson(ex, 400, """{"error":"Invalid payload"}""")
                return@createContext
            }
            val slot = signalRooms.computeIfAbsent(room) { SignalSlot() }
            if (kind == "offer") slot.offer = payload else slot.answer = payload
            slot.updatedAtMs = System.currentTimeMillis()
            sendJson(ex, 200, """{"ok":true}""")
        } else {
            val slot = signalRooms[room]
            sendJson(ex, 200, """{"offer":"${escapeJson(slot?.offer.orEmpty())}","answer":"${escapeJson(slot?.answer.orEmpty())}"}""")
        }
    }

    server.createContext("/qr.js") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val bytes = loadStaticAsset("qr.js")
        if (bytes == null) sendBytes(ex, 404, "text/plain", ByteArray(0))
        else sendBytes(ex, 200, "application/javascript; charset=utf-8", bytes)
    }

    server.createContext("/icon.svg") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val bytes = loadStaticAsset("icon.svg")
        if (bytes == null) sendBytes(ex, 404, "text/plain", ByteArray(0))
        else sendBytes(ex, 200, "image/svg+xml", bytes)
    }

    server.createContext("/api/kiradrop/update/settings") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (ex.requestMethod.equals("POST", ignoreCase = true)) {
            val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
            val current = DesktopUpdater.loadPrefs()
            val autoCheck = parseJsonBool(body, "autoCheckUpdates") ?: current.autoCheckUpdates
            val autoUpdate = parseJsonBool(body, "autoUpdateEnabled") ?: current.autoUpdateEnabled
            val repo = parseJsonString(body, "repoSlug")?.let { DesktopUpdater.normalizeRepoSlug(it) } ?: current.repoSlug
            val saved = DesktopUpdater.savePrefs(
                current.copy(
                    autoCheckUpdates = autoCheck,
                    autoUpdateEnabled = autoUpdate,
                    repoSlug = repo,
                ),
            )
            sendJson(ex, 200, updatePrefsJson(saved))
        } else {
            sendJson(ex, 200, updatePrefsJson(DesktopUpdater.loadPrefs()))
        }
    }

    server.createContext("/api/kiradrop/update/check") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val q = parseQuery(ex.requestURI.rawQuery.orEmpty())
        val force = q["force"] == "1" || q["force"] == "true"
        val prefs = DesktopUpdater.loadPrefs()
        val info = if (!force && DesktopUpdater.latestCheck != null) {
            DesktopUpdater.latestCheck
        } else {
            DesktopUpdater.checkLatestRelease(prefs.repoSlug).getOrNull()
        }
        val err = DesktopUpdater.lastError
        val dl = DesktopUpdater.lastDownload
        if (info == null) {
            sendJson(ex, 200, """{"ok":false,"error":"${escapeJson(err.ifBlank { "Offline or unable to reach GitHub." })}","currentVersion":"${DesktopUpdater.APP_VERSION}","prefs":${updatePrefsJson(prefs)}}""")
        } else {
            sendJson(
                ex,
                200,
                """{"ok":true,"currentVersion":"${escapeJson(info.currentVersion)}","latestVersion":"${escapeJson(info.latestVersion)}","releaseName":"${escapeJson(info.releaseName)}","releaseNotes":"${escapeJson(info.releaseNotes)}","htmlUrl":"${escapeJson(info.htmlUrl)}","assetName":"${escapeJson(info.assetName)}","assetUrl":"${escapeJson(info.assetUrl)}","assetSizeBytes":${info.assetSizeBytes},"isUpdateAvailable":${info.isUpdateAvailable},"skipped":${prefs.skippedVersion == info.latestVersion},"downloadInProgress":${DesktopUpdater.downloadInProgress},"downloadPercent":${DesktopUpdater.downloadPercent},"downloadedPath":"${escapeJson(dl?.file?.absolutePath.orEmpty())}","downloadedMessage":"${escapeJson(dl?.message.orEmpty())}","prefs":${updatePrefsJson(prefs)}}""",
            )
        }
    }

    server.createContext("/api/kiradrop/update/download") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val info = DesktopUpdater.latestCheck ?: DesktopUpdater.checkLatestRelease().getOrNull()
        if (info == null) {
            sendJson(ex, 400, """{"ok":false,"error":"No release metadata available. Check for updates first."}""")
            return@createContext
        }
        val res = DesktopUpdater.downloadReleaseAsset(info)
        res.fold(
            onSuccess = { dl ->
                sendJson(
                    ex,
                    200,
                    """{"ok":true,"path":"${escapeJson(dl.file.absolutePath)}","sizeBytes":${dl.sizeBytes},"sha256Verified":${dl.sha256Verified ?: "null"},"message":"${escapeJson(dl.message)}"}""",
                )
            },
            onFailure = { e ->
                sendJson(ex, 500, """{"ok":false,"error":"${escapeJson(e.message ?: "Download failed.")}"}""")
            },
        )
    }

    server.createContext("/api/kiradrop/update/skip") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        val version = parseJsonString(body, "version").orEmpty().trim()
        val saved = DesktopUpdater.savePrefs(DesktopUpdater.loadPrefs().copy(skippedVersion = version))
        sendJson(ex, 200, updatePrefsJson(saved))
    }

    server.createContext("/api/kiradrop/geo/state") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        sendJson(ex, 200, geoRelay.stateJson())
    }

    server.createContext("/api/kiradrop/geo/join") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        val rawHash = parseJsonString(body, "geohash").orEmpty()
        val relay = parseJsonString(body, "relayUrl")
        geoRelay.join(rawHash, relay).fold(
            onSuccess = { hash -> sendJson(ex, 200, """{"ok":true,"geohash":"$hash","state":${geoRelay.stateJson()}}""") },
            onFailure = { e -> sendJson(ex, 400, """{"ok":false,"error":"${escapeJson(e.message ?: "Invalid geohash")}"}""") },
        )
    }

    server.createContext("/api/kiradrop/geo/leave") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        geoRelay.leave(parseJsonString(body, "geohash").orEmpty())
        sendJson(ex, 200, """{"ok":true,"state":${geoRelay.stateJson()}}""")
    }

    server.createContext("/api/kiradrop/geo/send") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        if (!ex.requestMethod.equals("POST", ignoreCase = true)) {
            sendJson(ex, 405, """{"error":"Method not allowed"}""")
            return@createContext
        }
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        val hash = parseJsonString(body, "geohash").orEmpty()
        val text = parseJsonString(body, "text").orEmpty()
        geoRelay.send(hash, text).fold(
            onSuccess = { sendJson(ex, 200, """{"ok":true,"state":${geoRelay.stateJson()}}""") },
            onFailure = { e -> sendJson(ex, 400, """{"ok":false,"error":"${escapeJson(e.message ?: "Send failed")}"}""") },
        )
    }

    server.createContext("/") { ex ->
        if (handleCorsPreflight(ex)) return@createContext
        val html = DesktopWebUi.build(
            alias = alias,
            localIp = localIp,
            port = port,
            fingerprintShort = fingerprint.take(12),
            sharePath = shareDir.absolutePath,
        )
        sendBytes(ex, 200, "text/html; charset=utf-8", html.toByteArray(Charsets.UTF_8))
    }

    server.start()

    // Background silent GitHub Release check & optional auto-download (fails silently offline)
    Thread {
        runCatching {
            Thread.sleep(3_000L)
            val prefs = DesktopUpdater.loadPrefs()
            if (!prefs.autoCheckUpdates) return@runCatching
            val info = DesktopUpdater.checkLatestRelease(prefs.repoSlug).getOrNull() ?: return@runCatching
            if (info.isUpdateAvailable && prefs.skippedVersion != info.latestVersion) {
                println("[UPDATE] New version v${info.latestVersion} available: ${info.htmlUrl}")
                if (prefs.autoUpdateEnabled && info.assetUrl.isNotBlank()) {
                    val dl = DesktopUpdater.downloadReleaseAsset(info).getOrNull()
                    if (dl != null) println("[UPDATE] ${dl.message}")
                }
            }
        }
    }.apply { isDaemon = true }.start()

    // Announce on LocalSend v2 multicast group
    Thread {
        runCatching {
            val announce = """
                {"alias":"${escapeJson(alias)}","version":"2.0","deviceModel":"Desktop JVM","deviceType":"desktop","fingerprint":"$fingerprint","port":$port,"protocol":"http","download":true,"announce":true,"meshPubKey":"$pubKeyB64"}
            """.trimIndent().toByteArray(Charsets.UTF_8)
            val group = InetAddress.getByName("224.0.0.167")
            MulticastSocket().use { sock ->
                while (true) {
                    runCatching { sock.send(DatagramPacket(announce, announce.size, group, port)) }
                    Thread.sleep(10_000L)
                }
            }
        }
    }.apply { isDaemon = true }.start()

    val url = "http://$localIp:$port"
    DesktopLogger.info("kiraDrop Desktop listening on $url (alias: $alias)")
    DesktopLogger.info("Shared folder: ${shareDir.absolutePath}")
    if (smokeTest) {
        val probe = URI("http://127.0.0.1:$port/api/localsend/v2/info").toURL().openConnection() as java.net.HttpURLConnection
        probe.connectTimeout = 3000
        probe.readTimeout = 3000
        val code = probe.responseCode
        val body = probe.inputStream.bufferedReader().use { it.readText() }
        probe.disconnect()
        server.stop(0)
        if (code != 200 || !body.contains(fingerprint.take(12))) {
            error("Smoke test failed: HTTP $code")
        }
        DesktopLogger.info("Smoke test OK (HTTP $code on port $port)")
        kotlin.system.exitProcess(0)
    }
    val guiShown = if (!noGui) {
        DesktopAppWindow.showIfSupported(
            alias = alias,
            localIp = localIp,
            port = port,
            fingerprintShort = fingerprint.take(12),
            shareDir = shareDir,
            onQuit = {
                runCatching { server.stop(0) }
                kotlin.system.exitProcess(0)
            },
        )
    } else false

    if (openBrowser && !noBrowser) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI("http://127.0.0.1:$port"))
            }
        }
    } else if (!guiShown && !noBrowser && !noGui) {
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI("http://127.0.0.1:$port"))
            }
        }
    }
    Thread.currentThread().join()
}

private fun loadStaticAsset(name: String): ByteArray? {
    val fromRes = KiraDropCrypto::class.java.classLoader.getResourceAsStream(name)?.use { it.readBytes() }
    if (fromRes != null) return fromRes
    val fallbacks = listOf(File("web-pwa/$name"), File("cross-platform/web-pwa/$name"))
    return fallbacks.firstOrNull { it.isFile }?.readBytes()
}

private fun detectLanIp(): String = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .filter { it.isUp && !it.isLoopback && !it.isVirtual }
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
        ?.hostAddress
}.getOrNull() ?: "127.0.0.1"

private fun sanitizeName(raw: String): String =
    File(raw).name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "received_file" }

private fun uniqueTargetFile(dir: File, name: String): File {
    var candidate = File(dir, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var n = 2
    while (candidate.exists()) {
        candidate = File(dir, "$base ($n)$ext")
        n++
    }
    return candidate
}

private fun parsePrepareUploadFiles(json: String): List<Pair<String, String>> {
    val idx = json.indexOf("\"files\"")
    if (idx < 0) return emptyList()
    val slice = json.substring(idx)
    val regex = Regex(""""([^"]+)"\s*:\s*\{[^{}]*"fileName"\s*:\s*"((?:\\.|[^"\\])*)"""")
    return regex.findAll(slice).map { match ->
        match.groupValues[1] to match.groupValues[2].replace("\\\"", "\"").replace("\\\\", "\\")
    }.toList()
}

private fun parseQuery(raw: String): Map<String, String> =
    raw.split("&").mapNotNull { part ->
        val idx = part.indexOf('=')
        if (idx <= 0) null
        else runCatching {
            URLDecoder.decode(part.substring(0, idx), "UTF-8") to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
        }.getOrNull()
    }.toMap()

private fun addCors(ex: HttpExchange) {
    ex.responseHeaders.add("Access-Control-Allow-Origin", "*")
    ex.responseHeaders.add("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
    ex.responseHeaders.add("Access-Control-Allow-Headers", "Content-Type")
    ex.responseHeaders.add("Access-Control-Allow-Private-Network", "true")
}

private fun handleCorsPreflight(ex: HttpExchange): Boolean {
    if (!ex.requestMethod.equals("OPTIONS", ignoreCase = true)) return false
    addCors(ex)
    ex.sendResponseHeaders(204, -1)
    ex.close()
    return true
}

private fun sendJson(ex: HttpExchange, code: Int, json: String) {
    sendBytes(ex, code, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
}

private fun sendBytes(ex: HttpExchange, code: Int, contentType: String, bytes: ByteArray) {
    addCors(ex)
    ex.responseHeaders.add("Content-Type", contentType)
    ex.sendResponseHeaders(code, if (bytes.isEmpty()) -1 else bytes.size.toLong())
    if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
}

private fun escapeJson(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

private fun updatePrefsJson(p: DesktopUpdatePrefs): String =
    """{"autoCheckUpdates":${p.autoCheckUpdates},"autoUpdateEnabled":${p.autoUpdateEnabled},"repoSlug":"${escapeJson(p.repoSlug)}","skippedVersion":"${escapeJson(p.skippedVersion)}","lastCheckMs":${p.lastCheckMs}}"""

private fun parseJsonBool(json: String, key: String): Boolean? =
    Regex(""""$key"\s*:\s*(true|false)""", RegexOption.IGNORE_CASE)
        .find(json)?.groupValues?.get(1)?.lowercase()?.toBooleanStrictOrNull()

private fun parseJsonString(json: String, key: String): String? =
    Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""")
        .find(json)?.groupValues?.get(1)
        ?.replace("\\\"", "\"")
        ?.replace("\\\\", "\\")

