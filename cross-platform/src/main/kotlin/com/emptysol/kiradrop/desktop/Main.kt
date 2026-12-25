package com.emptysol.kiradrop.desktop

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID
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

fun main(args: Array<String>) {
    val port = args.firstOrNull { it.startsWith("--port=") }?.substringAfter("=")?.toIntOrNull() ?: 53317
    val alias = args.firstOrNull { it.startsWith("--alias=") }?.substringAfter("=")?.takeIf { it.isNotBlank() }
        ?: (System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: "kiraDrop Desktop")
    val shareDir = File(System.getProperty("user.home"), "Downloads/kiraDrop").apply { mkdirs() }
    val keyPair = KiraDropCrypto.generateP256KeyPair()
    val pubKeyB64 = KiraDropCrypto.publicKeyBase64(keyPair)
    val fingerprint = MessageDigest.getInstance("SHA-256")
        .digest((pubKeyB64 + UUID.randomUUID()).toByteArray())
        .joinToString("") { "%02x".format(it) }

    val server = HttpServer.create(InetSocketAddress(port), 0)
    server.executor = Executors.newCachedThreadPool()

    server.createContext("/api/localsend/v2/info") { ex ->
        val json = """
            {"alias":"${escapeJson(alias)}","version":"2.0","deviceModel":"Desktop JVM","deviceType":"desktop","fingerprint":"$fingerprint","download":true,"meshPubKey":"$pubKeyB64"}
        """.trimIndent()
        sendJson(ex, 200, json)
    }

    server.createContext("/api/localsend/v2/register") { ex ->
        ex.requestBody.readBytes()
        val json = """
            {"alias":"${escapeJson(alias)}","version":"2.0","deviceModel":"Desktop JVM","deviceType":"desktop","fingerprint":"$fingerprint","download":true,"meshPubKey":"$pubKeyB64"}
        """.trimIndent()
        sendJson(ex, 200, json)
    }

    server.createContext("/api/kiradrop/mesh-chat") { ex ->
        val body = ex.requestBody.readBytes().toString(Charsets.UTF_8)
        if (body.isNotBlank()) println("[MESH] $body")
        sendJson(ex, 200, """{"ok":true}""")
    }

    server.createContext("/") { ex ->
        val files = shareDir.listFiles()?.filter { it.isFile }.orEmpty()
        val listHtml = if (files.isEmpty()) {
            "<p style='opacity:.7'>Place files in <code>${escapeHtml(shareDir.absolutePath)}</code> to share them on your LAN.</p>"
        } else {
            files.joinToString("\n") { f ->
                "<li><strong>${escapeHtml(f.name)}</strong> (${f.length()} bytes)</li>"
            }.let { "<ul>$it</ul>" }
        }
        val html = """
            <!doctype html><html><head><meta charset="utf-8"><title>kiraDrop Desktop</title>
            <style>body{background:#18140F;color:#F3EDE2;font-family:system-ui,sans-serif;max-width:680px;margin:48px auto;padding:0 16px}
            .card{background:#231D16;border-radius:20px;padding:24px;border:1px solid #3A3024}
            h1{color:#E5C687;margin-top:0}code{color:#E5C687}</style></head>
            <body><div class="card"><h1>kiraDrop Desktop</h1>
            <p>Alias: <strong>${escapeHtml(alias)}</strong> · Port: <code>$port</code></p>
            <p>Fingerprint: <code>${fingerprint.take(16)}…</code></p>
            <h3>Shared Folder</h3>$listHtml</div></body></html>
        """.trimIndent()
        val bytes = html.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
        ex.sendResponseHeaders(200, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    server.start()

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

    println("kiraDrop Desktop listening on http://0.0.0.0:$port (alias: $alias)")
    println("Shared folder: ${shareDir.absolutePath}")
    Thread.currentThread().join()
}

private fun sendJson(ex: HttpExchange, code: Int, json: String) {
    val bytes = json.toByteArray(Charsets.UTF_8)
    ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
    ex.responseHeaders.add("Access-Control-Allow-Origin", "*")
    ex.sendResponseHeaders(code, bytes.size.toLong())
    ex.responseBody.use { it.write(bytes) }
}

private fun escapeJson(s: String): String =
    s.replace("\\", "\\\\").replace("\"", "\\\"")

private fun escapeHtml(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
