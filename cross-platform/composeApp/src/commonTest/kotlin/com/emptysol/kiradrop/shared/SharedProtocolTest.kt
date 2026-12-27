package com.emptysol.kiradrop.shared

import com.emptysol.kiradrop.shared.model.DevicePlatform
import com.emptysol.kiradrop.shared.model.DiscoveryChannel
import com.emptysol.kiradrop.shared.protocol.ProtocolCodec
import com.emptysol.kiradrop.shared.protocol.SimpleQrEncoder
import com.emptysol.kiradrop.shared.protocol.SmartConnectParser
import com.emptysol.kiradrop.shared.protocol.SmartTargetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedProtocolTest {
    @Test
    fun smartConnectParsesAllSupportedFormats() {
        val ipTarget = SmartConnectParser.parseSmart("192.168.1.42:53317")
        assertNotNull(ipTarget)
        assertEquals(SmartTargetKind.LOCAL_DEVICE, ipTarget.kind)
        assertEquals("192.168.1.42", ipTarget.host)
        assertEquals(53317, ipTarget.port)

        val pairLink = SmartConnectParser.parseSmart("kiradrop://pair?url=https://10.0.0.5:53317&fp=abc123&alias=Pixel")
        assertNotNull(pairLink)
        assertEquals(SmartTargetKind.LOCAL_DEVICE, pairLink.kind)
        assertEquals("https", pairLink.protocol)
        assertEquals("10.0.0.5", pairLink.host)

        val roomLink = SmartConnectParser.parseSmart("https://kiradrop.app/transfer?room=KIRA99")
        assertNotNull(roomLink)
        assertEquals(SmartTargetKind.P2P_ROOM, roomLink.kind)
        assertEquals("KIRA99", roomLink.roomCode)

        val geoLink = SmartConnectParser.parseSmart("#tdr1y")
        assertNotNull(geoLink)
        assertEquals(SmartTargetKind.GEOHASH_CHANNEL, geoLink.kind)
        assertEquals("tdr1y", geoLink.geohash)
    }

    @Test
    fun peerJsonRoundTripIgnoresSelfFingerprint() {
        val raw = ProtocolCodec.buildInfoJson(
            alias = "Pixel 9",
            deviceModel = "Pixel 9 Pro",
            deviceType = DevicePlatform.MOBILE,
            fingerprint = "peer-fp-1",
            port = 53317,
            protocol = "https",
        )
        assertNull(ProtocolCodec.parsePeerJson(raw, "192.168.1.22", DiscoveryChannel.MULTICAST, "peer-fp-1"))

        val peer = ProtocolCodec.parsePeerJson(raw, "192.168.1.22", DiscoveryChannel.MULTICAST, "other-fp")
        assertNotNull(peer)
        assertEquals("Pixel 9", peer.alias)
        assertEquals(DevicePlatform.MOBILE, peer.deviceType)
        assertEquals("https://192.168.1.22:53317", peer.baseUrl)
    }

    @Test
    fun simpleQrEncoderProducesSquareMatrix() {
        val matrix = SimpleQrEncoder.encode("http://192.168.1.50:53317")
        assertNotNull(matrix)
        assertTrue(matrix.size >= 21)
        assertEquals(matrix.size * matrix.size, matrix.modules.size)
    }
}
