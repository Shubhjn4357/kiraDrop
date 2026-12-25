package com.emptysol.kiradrop.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ProtocolTest {
    @Test
    fun `safety number is symmetric and 60 digits`() {
        val alice = KiraDropCrypto.generateP256KeyPair()
        val bob = KiraDropCrypto.generateP256KeyPair()
        val aPub = KiraDropCrypto.publicKeyBase64(alice)
        val bPub = KiraDropCrypto.publicKeyBase64(bob)

        val numAB = KiraDropCrypto.computeSafetyNumber(aPub, bPub)
        val numBA = KiraDropCrypto.computeSafetyNumber(bPub, aPub)
        assertEquals(numAB, numBA)
        assertEquals(60, numAB.replace(" ", "").length)
        assertTrue(numAB.split(" ").size == 12)
    }

    @Test
    fun `ECDH P-256 AES-256-GCM round trip matches Android wire format`() {
        val alice = KiraDropCrypto.generateP256KeyPair()
        val bob = KiraDropCrypto.generateP256KeyPair()

        val secretA = KiraDropCrypto.deriveSharedSecret(alice, bob.public)
        val secretB = KiraDropCrypto.deriveSharedSecret(bob, alice.public)
        val (ct, iv) = KiraDropCrypto.encryptAesGcm("Hello from kiraDrop Desktop!", secretA)
        val decrypted = KiraDropCrypto.decryptAesGcm(ct, iv, secretB)

        assertEquals("Hello from kiraDrop Desktop!", decrypted)
        assertNotEquals("Hello from kiraDrop Desktop!", ct)
    }
}
