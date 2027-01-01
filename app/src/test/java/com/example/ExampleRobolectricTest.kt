package com.example

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.core.files.HistoryCodec
import com.example.core.protocol.PairingLinkParser
import com.example.core.security.MeshCrypto
import com.example.data.TransferRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `destinations list has no nulls`() {
        val routes = FluxDestination.all.map { it.route }
        assertEquals(listOf("receive", "send", "mesh", "settings"), routes)
        assertTrue(routes.all { it.isNotBlank() })
    }

    @Test
    fun `launch splash renders and transitions cleanly without crash`() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("launch_splash_screen").performClick()
        composeTestRule.waitForIdle()
        val hasOnboarding = composeTestRule.onAllNodesWithTag("onboarding_screen").fetchSemanticsNodes().isNotEmpty()
        val hasNav = composeTestRule.onAllNodesWithTag("nav_receive").fetchSemanticsNodes().isNotEmpty()
        val stillSplash = composeTestRule.onAllNodesWithTag("launch_splash_screen").fetchSemanticsNodes().isNotEmpty()
        assertTrue("Expected splash, onboarding, or main nav to render", hasOnboarding || hasNav || stillSplash)
    }

    @Test
    fun `self-signed X509 TLS certificate and SSLContext generate cleanly`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val bundle = com.example.core.security.TlsCertificateFactory.getOrCreateServerTls(context)
        assertEquals(64, bundle.fingerprintSha256.length)
        val (clientFactory, trustManager) = com.example.core.security.TlsCertificateFactory.createLanClientTls(bundle.fingerprintSha256)
        assertTrue(clientFactory.defaultCipherSuites.isNotEmpty())
        assertTrue(trustManager.acceptedIssuers.isEmpty())
    }

    @Test
    fun `smart subfolder sorting and transfer controller work cleanly`() {
        assertEquals("Photos", com.example.core.files.FileUtils.categorySubfolder("image/jpeg", "pic.jpg"))
        assertEquals("Videos", com.example.core.files.FileUtils.categorySubfolder("video/mp4", "clip.mp4"))
        assertEquals("Docs", com.example.core.files.FileUtils.categorySubfolder("application/pdf", "report.pdf"))
        assertEquals("APKs", com.example.core.files.FileUtils.categorySubfolder("application/octet-stream", "app.apk"))
        assertEquals("Archives", com.example.core.files.FileUtils.categorySubfolder("application/zip", "folder.zip"))

        val id = "test-transfer-1"
        com.example.core.service.TransferController.resetForNewTransfer(id)
        assertTrue(!com.example.core.service.TransferController.isPaused(id))
        assertTrue(com.example.core.service.TransferController.togglePause(id))
        assertTrue(com.example.core.service.TransferController.isPaused(id))
        assertTrue(!com.example.core.service.TransferController.togglePause(id))
        com.example.core.service.TransferController.cancel(id)
        assertTrue(com.example.core.service.TransferController.isCancelled(id))
        com.example.core.service.TransferController.resetForNewTransfer(id)
        assertTrue(!com.example.core.service.TransferController.isCancelled(id))
    }

    @Test
    fun `pairing link parser and history json codec round trip`() {
        val parsed = PairingLinkParser.parse("kiradrop://pair?url=https://192.168.43.1:53317&fp=abc123&alias=Pixel+9")
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed?.host)
        assertEquals(53317, parsed?.port)
        assertEquals("https", parsed?.protocol)
        assertEquals("abc123", parsed?.fingerprint)
        assertEquals("Pixel 9", parsed?.alias)

        val records = listOf(
            TransferRecordEntity(
                fileName = "demo.pdf",
                mimeType = "application/pdf",
                sizeBytes = 2048L,
                direction = "SEND",
                status = "COMPLETED",
                peerAlias = "Laptop",
                peerPlatform = "Windows / macOS",
                peerIp = "192.168.1.50",
            )
        )
        val json = HistoryCodec.encodeToJson(records)
        val decoded = HistoryCodec.decodeFromJson(json)
        assertEquals(1, decoded.size)
        assertEquals("demo.pdf", decoded.first().fileName)
        assertEquals("SEND", decoded.first().direction)
    }

    @Test
    fun `mesh crypto ECDH P-256 AES-256-GCM encrypts and rejects wrong key`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val sender = MeshCrypto(context)
        val recipientKpg = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }
        val recipientKp = recipientKpg.generateKeyPair()
        val wrongKp = recipientKpg.generateKeyPair()

        val recipientPubB64 = android.util.Base64.encodeToString(recipientKp.public.encoded, android.util.Base64.NO_WRAP)
        val wrongPubB64 = android.util.Base64.encodeToString(wrongKp.public.encoded, android.util.Base64.NO_WRAP)

        val secretMsg = "Hello encrypted kiraDrop mesh!"
        val encrypted = sender.encryptForPeer(secretMsg, recipientPubB64)
        assertNotNull(encrypted)

        // Derive the exact same shared secret from the recipient's private key and sender's public key
        val peerAgreement = javax.crypto.KeyAgreement.getInstance("ECDH")
        peerAgreement.init(recipientKp.private)
        peerAgreement.doPhase(sender.keyPair.public, true)
        val shared = peerAgreement.generateSecret()
        val aesKey = javax.crypto.spec.SecretKeySpec(
            java.security.MessageDigest.getInstance("SHA-256").digest(shared + "kiradrop-mesh-e2e-v1".toByteArray()),
            "AES",
        )
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        val iv = android.util.Base64.decode(encrypted!!.ivB64, android.util.Base64.NO_WRAP)
        val ct = android.util.Base64.decode(encrypted.ciphertextB64, android.util.Base64.NO_WRAP)
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, aesKey, javax.crypto.spec.GCMParameterSpec(128, iv))
        val plaintext = String(cipher.doFinal(ct), Charsets.UTF_8)
        assertEquals(secretMsg, plaintext)

        // Decrypting with the wrong peer public key must fail cleanly (return null)
        val failed = sender.decryptFromPeer(encrypted.ciphertextB64, encrypted.ivB64, wrongPubB64)
        assertNull(failed)
    }

    @Test
    fun `safety number is symmetric and encrypted vault round trips cleanly`() {
        val kpg = java.security.KeyPairGenerator.getInstance("EC").apply {
            initialize(java.security.spec.ECGenParameterSpec("secp256r1"))
        }
        val pubA = android.util.Base64.encodeToString(kpg.generateKeyPair().public.encoded, android.util.Base64.NO_WRAP)
        val pubB = android.util.Base64.encodeToString(kpg.generateKeyPair().public.encoded, android.util.Base64.NO_WRAP)
        val snAB = MeshCrypto.computeSafetyNumber(pubA, pubB)
        val snBA = MeshCrypto.computeSafetyNumber(pubB, pubA)
        assertEquals(snAB, snBA)
        assertEquals(60, snAB.replace(" ", "").length)
        assertEquals(12, snAB.split(" ").size)

        val (hash, salt) = com.example.core.security.EncryptedVaultManager.hashPin("4829")
        assertTrue(com.example.core.security.EncryptedVaultManager.verifyPin("4829", hash, salt))
        assertTrue(!com.example.core.security.EncryptedVaultManager.verifyPin("1234", hash, salt))

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val vault = com.example.core.security.EncryptedVaultManager(context)
        val secretBytes = "Top secret kiraDrop vault document".toByteArray(Charsets.UTF_8)
        val saved = vault.encryptAndSave("secret.txt", "text/plain", secretBytes.size.toLong(), secretBytes.inputStream())
        assertNotNull(saved)
        val decrypted = vault.decryptBytes(saved!!.id)
        assertEquals("Top secret kiraDrop vault document", decrypted?.toString(Charsets.UTF_8))
        vault.deleteItem(saved.id)
        assertNull(vault.decryptBytes(saved.id))
    }

    @Test
    fun `web qr room parsing rejects bare public domains and matches webrtc relay topic`() {
        val webQr = PairingLinkParser.parseSmart("https://shubhjn4357.github.io/kiradrop/app.html?mode=p2p&room=KIRA88")
        assertNotNull(webQr)
        assertEquals(com.example.core.protocol.SmartTargetKind.P2P_ROOM, webQr?.kind)
        assertEquals("KIRA88", webQr?.roomCode)
        assertEquals("", webQr?.host)

        val barePublic = PairingLinkParser.parseSmart("https://shubhjn4357.github.io/kiradrop/app.html")
        assertNull(barePublic)

        val hotspotTarget = PairingLinkParser.parseSmart("http://192.168.43.1:53317")
        assertNotNull(hotspotTarget)
        assertEquals(com.example.core.protocol.SmartTargetKind.LOCAL_DEVICE, hotspotTarget?.kind)
        assertEquals("192.168.43.1", hotspotTarget?.host)

        val topic = com.example.core.network.WebRtcDataDropManager.relayTopic("kira88")
        assertTrue(topic.startsWith("kiradrop-p2p-"))
        assertEquals("kiradrop-p2p-".length + 20, topic.length)
        assertEquals(topic, com.example.core.network.WebRtcDataDropManager.relayTopic("KIRA88"))
    }

    @Test
    fun `qr bitmap decoder handles inverted, low contrast, center crop, and rotated barcodes`() {
        val qrPayload = "kiradrop://pair?url=http://192.168.43.1:53317&fp=0123456789abcdef&alias=Web+Host"
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
            qrPayload,
            com.google.zxing.BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(
                com.google.zxing.EncodeHintType.MARGIN to 4,
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
            ),
        )
        val scale = 6
        val qrSize = matrix.width * scale
        // Render centered inside a 960x720 simulated camera frame with noisy background border
        val frameW = 960
        val frameH = 720
        val offX = (frameW - qrSize) / 2
        val offY = (frameH - qrSize) / 2
        val frameLum = ByteArray(frameW * frameH) { i -> ((i * 37) % 90 + 60).toByte() }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                val lumVal = (if (matrix.get(x, y)) 15 else 245).toByte()
                for (dy in 0 until scale) {
                    for (dx in 0 until scale) {
                        frameLum[(offY + y * scale + dy) * frameW + (offX + x * scale + dx)] = lumVal
                    }
                }
            }
        }
        assertEquals(qrPayload, com.example.ui.components.QrBitmapDecoder.decodeLuminance(frameLum, frameW, frameH))

        // Inverted + low contrast (washed-out dim OLED screen: 40..95)
        val dimInverted = IntArray(qrSize * qrSize) { 0xFF282828.toInt() }
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                val v = if (matrix.get(x, y)) 95 else 40
                val argb = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                for (dy in 0 until scale) {
                    for (dx in 0 until scale) {
                        dimInverted[(y * scale + dy) * qrSize + (x * scale + dx)] = argb
                    }
                }
            }
        }
        assertEquals(qrPayload, com.example.ui.components.QrBitmapDecoder.decodeArgb(dimInverted, qrSize, qrSize))

        // Portrait rotated Code-128 1D barcode
        val codePayload = "KIRA88"
        val barMatrix = com.google.zxing.MultiFormatWriter().encode(codePayload, com.google.zxing.BarcodeFormat.CODE_128, 220, 60)
        val rotW = barMatrix.height + 40
        val rotH = barMatrix.width + 40
        val rotLum = ByteArray(rotW * rotH) { 245.toByte() }
        for (y in 0 until barMatrix.height) {
            for (x in 0 until barMatrix.width) {
                if (barMatrix.get(x, y)) {
                    rotLum[(x + 20) * rotW + (y + 20)] = 10.toByte()
                }
            }
        }
        assertEquals(codePayload, com.example.ui.components.QrBitmapDecoder.decodeLuminance(rotLum, rotW, rotH))
        assertEquals(qrPayload, com.example.ui.components.QrBitmapDecoder.decodeLiveFrame(frameLum, frameW, frameH, 0L))
        assertEquals(codePayload, com.example.ui.components.QrBitmapDecoder.decodeLiveFrame(rotLum, rotW, rotH, 2L))
    }
}

