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
}
