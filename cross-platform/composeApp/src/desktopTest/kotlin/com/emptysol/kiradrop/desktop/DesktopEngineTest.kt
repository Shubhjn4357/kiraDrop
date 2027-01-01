package com.emptysol.kiradrop.desktop

import com.emptysol.kiradrop.shared.model.ActiveTransfer
import com.emptysol.kiradrop.shared.model.AppSettings
import com.emptysol.kiradrop.shared.model.GeoChannelState
import com.emptysol.kiradrop.shared.model.IncomingTransferRequest
import com.emptysol.kiradrop.shared.model.MeshMessage
import com.emptysol.kiradrop.shared.model.PeerDevice
import com.emptysol.kiradrop.shared.model.QueuedItem
import com.emptysol.kiradrop.shared.model.QueuedItemKind
import com.emptysol.kiradrop.shared.model.SendOutcome
import com.emptysol.kiradrop.shared.model.TransferHistoryRecord
import com.emptysol.kiradrop.shared.platform.PlatformCallbacks
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopEngineTest {
    @Test
    fun loopbackTransferRoundTripWorksWithQuickSave() = runBlocking {
        val tempDir = Files.createTempDirectory("kiradrop-test-rx").toFile()
        try {
            var boundPort = 0
            val finished = mutableListOf<ActiveTransfer>()
            val cb = object : PlatformCallbacks {
                override fun onServerState(running: Boolean, localIp: String, port: Int, fingerprint: String, error: String?) {
                    boundPort = port
                }
                override fun onPeersUpdated(peers: List<PeerDevice>) {}
                override fun onScanningChanged(scanning: Boolean) {}
                override fun onIncomingPrompt(request: IncomingTransferRequest) {}
                override fun onIncomingRemoved(sessionId: String) {}
                override fun onTransferProgress(transfer: ActiveTransfer) {}
                override fun onTransferFinished(transfer: ActiveTransfer) {
                    finished.add(transfer)
                }
                override fun onHistoryAdded(record: TransferHistoryRecord) {}
                override fun onMeshMessage(msg: MeshMessage) {}
                override fun onGeoStatesChanged(states: List<GeoChannelState>) {}
                override fun onBanner(message: String) {}
            }

            val receiver = DesktopLanEngine(
                callbacks = cb,
                initialSettings = AppSettings(
                    deviceAlias = "Test Receiver",
                    port = 54391,
                    quickSave = true,
                    saveFolder = tempDir.absolutePath,
                ),
            )
            val sender = DesktopLanEngine(
                callbacks = cb,
                initialSettings = AppSettings(
                    deviceAlias = "Test Sender",
                    port = 54392,
                    quickSave = true,
                    saveFolder = tempDir.absolutePath,
                ),
            )

            receiver.start(receiver.settings)
            sender.start(sender.settings)
            try {
                assertTrue(boundPort >= 54391)
                val targetPeer = sender.addManualPeer("127.0.0.1:${receiver.boundPort}", receiver.boundPort).getOrThrow()
                assertEquals("Test Receiver", targetPeer.alias)

                val noteItem = QueuedItem(
                    id = "note-1",
                    name = "hello.txt",
                    sizeBytes = 14,
                    mimeType = "text/plain",
                    kind = QueuedItemKind.TEXT,
                    textPayload = "hello kiradrop",
                )
                val outcome = sender.sendItems(targetPeer, listOf(noteItem), pin = null)
                assertTrue(outcome is SendOutcome.Success)
                assertEquals(1, outcome.count)

                val saved = File(tempDir, "hello.txt")
                assertTrue(saved.isFile)
                assertEquals("hello kiradrop", saved.readText())
                assertTrue(finished.isNotEmpty())
            } finally {
                sender.stop()
                receiver.stop()
            }
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun updaterSkipsAndroidReleasesAndSelectsCurrentOsInstaller() {
        val payload = """
            [
              {
                "tag_name": "v2.5.0",
                "draft": false,
                "name": "Android Only",
                "html_url": "https://github.com/Shubhjn4357/kiradrop/releases/tag/v2.5.0",
                "assets": [
                  { "name": "kiradrop-arm64-v8a-v2.5.0.apk", "browser_download_url": "https://github.com/Shubhjn4357/kiradrop/releases/download/v2.5.0/app.apk", "size": 1000 }
                ]
              },
              {
                "tag_name": "v2.4.0",
                "draft": false,
                "name": "Desktop & Web",
                "html_url": "https://github.com/Shubhjn4357/kiradrop/releases/tag/v2.4.0",
                "assets": [
                  { "name": "kiradrop-web-pwa-v2.4.0.tar.gz", "browser_download_url": "https://github.com/Shubhjn4357/kiradrop/releases/download/v2.4.0/web.tar.gz", "size": 200 },
                  { "name": "kiraDrop-windows-2.4.0.exe", "browser_download_url": "https://github.com/Shubhjn4357/kiradrop/releases/download/v2.4.0/win.exe", "size": 300 },
                  { "name": "kiraDrop-macos-2.4.0.dmg", "browser_download_url": "https://github.com/Shubhjn4357/kiradrop/releases/download/v2.4.0/mac.dmg", "size": 400 },
                  { "name": "kiraDrop-linux-2.4.0.deb", "browser_download_url": "https://github.com/Shubhjn4357/kiradrop/releases/download/v2.4.0/linux.deb", "size": 500 }
                ]
              }
            ]
        """.trimIndent()

        val linuxInfo = DesktopUpdater.selectReleaseFromJson(payload, osName = "Linux", currentVersion = "2.0.0")
        assertEquals("2.4.0", linuxInfo?.latestVersion)
        assertEquals("kiraDrop-linux-2.4.0.deb", linuxInfo?.assetName)
        assertTrue(linuxInfo?.isUpdateAvailable == true)

        val winInfo = DesktopUpdater.selectReleaseFromJson(payload, osName = "Windows 11", currentVersion = "2.0.0")
        assertEquals("kiraDrop-windows-2.4.0.exe", winInfo?.assetName)

        val macInfo = DesktopUpdater.selectReleaseFromJson(payload, osName = "Mac OS X", currentVersion = "2.0.0")
        assertEquals("kiraDrop-macos-2.4.0.dmg", macInfo?.assetName)
    }

    @Test
    fun desktopAndSimpleQrEncodersDecodeCleanlyAcrossVersions() {
        val payloads = listOf(
            "http://192.168.1.50:53317",
            "https://shubhjn4357.github.io/kiradrop/app.html?mode=p2p&room=KIRA88&host=192.168.43.1&port=53317",
            "kiradrop://pair?url=http://192.168.43.10:53317&fp=0123456789abcdef&alias=Workstation%20Desktop",
            "kiradrop://pair?url=https://192.168.1.105:53317&fp=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef&alias=VeryLongStudioDeviceName-2026-MacBookPro",
        )
        val bridge = DesktopPlatformBridge()
        val reader = com.google.zxing.qrcode.QRCodeReader()

        fun decodeMatrix(m: com.emptysol.kiradrop.shared.model.QrMatrix): String {
            val scale = 4
            val w = m.size * scale
            val pixels = IntArray(w * w) { 0xFFFFFFFF.toInt() }
            for (y in 0 until m.size) {
                for (x in 0 until m.size) {
                    if (m.get(x, y)) {
                        for (dy in 0 until scale) {
                            for (dx in 0 until scale) {
                                pixels[(y * scale + dy) * w + (x * scale + dx)] = 0xFF000000.toInt()
                            }
                        }
                    }
                }
            }
            val src = com.google.zxing.RGBLuminanceSource(w, w, pixels)
            val bmp = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(src))
            return reader.decode(bmp).text
        }

        for (p in payloads) {
            val desk = kotlin.test.assertNotNull(bridge.generateQrMatrix(p), "Desktop QR null for $p")
            assertEquals(p, decodeMatrix(desk))

            val simple = kotlin.test.assertNotNull(
                com.emptysol.kiradrop.shared.protocol.SimpleQrEncoder.encode(p),
                "SimpleQrEncoder null for $p",
            )
            assertEquals(p, decodeMatrix(simple))
        }
    }
}
