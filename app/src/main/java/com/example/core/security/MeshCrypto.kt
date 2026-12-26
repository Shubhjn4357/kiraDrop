package com.example.core.security

import android.content.Context
import android.util.Base64
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Real per-peer End-to-End Encryption for kiraDrop Mesh Chat and Clipboard Sync.
 * Uses ECDH (NIST P-256) key agreement -> SHA-256 derived 256-bit key -> AES-256-GCM
 * with a fresh 12-byte random IV per message. Relay nodes only see opaque ciphertext.
 */
class MeshCrypto(context: Context) {
    private val keyFile = File(context.applicationContext.filesDir, "kiradrop_mesh_ecdh_p256.bin")
    private val rng = SecureRandom()

    val keyPair: KeyPair by lazy { loadOrGenerateKeyPair() }

    val publicKeyBase64: String
        get() = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)

    data class EncryptedPayload(val ciphertextB64: String, val ivB64: String)

    fun encryptForPeer(plaintext: String, peerPublicKeyB64: String): EncryptedPayload? = runCatching {
        val secretKey = deriveSharedKey(peerPublicKeyB64) ?: return null
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        EncryptedPayload(
            ciphertextB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
        )
    }.getOrNull()

    fun decryptFromPeer(
        ciphertextB64: String,
        ivB64: String,
        peerPublicKeyB64: String,
    ): String? = runCatching {
        val secretKey = deriveSharedKey(peerPublicKeyB64) ?: return null
        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(ciphertextB64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.getOrNull()

    fun signData(canonical: String): String = runCatching {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(keyPair.private)
        sig.update(canonical.toByteArray(Charsets.UTF_8))
        Base64.encodeToString(sig.sign(), Base64.NO_WRAP)
    }.getOrDefault("")

    fun verifyData(canonical: String, signatureB64: String, peerPublicKeyB64: String): Boolean = runCatching {
        if (signatureB64.isBlank() || peerPublicKeyB64.isBlank()) return false
        val peerBytes = Base64.decode(peerPublicKeyB64, Base64.NO_WRAP)
        val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initVerify(peerPub)
        sig.update(canonical.toByteArray(Charsets.UTF_8))
        sig.verify(Base64.decode(signatureB64, Base64.NO_WRAP))
    }.getOrDefault(false)

    private fun deriveSharedKey(peerPublicKeyB64: String): SecretKeySpec? = runCatching {
        if (peerPublicKeyB64.isBlank()) return null
        val peerBytes = Base64.decode(peerPublicKeyB64, Base64.NO_WRAP)
        val peerPub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(keyPair.private)
        agreement.doPhase(peerPub, true)
        val sharedSecret = agreement.generateSecret()
        val digest = MessageDigest.getInstance("SHA-256").digest(sharedSecret + "kiradrop-mesh-e2e-v1".toByteArray())
        SecretKeySpec(digest, "AES")
    }.getOrNull()

    private fun loadOrGenerateKeyPair(): KeyPair {
        val loaded = runCatching {
            if (!keyFile.exists()) return@runCatching null
            val lines = keyFile.readLines()
            if (lines.size < 2) return@runCatching null
            val kf = KeyFactory.getInstance("EC")
            val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(lines[0], Base64.NO_WRAP)))
            val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(lines[1], Base64.NO_WRAP)))
            KeyPair(pub, priv)
        }.getOrNull()
        if (loaded != null) return loaded

        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), rng)
        val generated = kpg.generateKeyPair()
        runCatching {
            val privB64 = Base64.encodeToString(generated.private.encoded, Base64.NO_WRAP)
            val pubB64 = Base64.encodeToString(generated.public.encoded, Base64.NO_WRAP)
            keyFile.writeText("$privB64\n$pubB64")
        }
        return generated
    }

    fun safetyNumberFor(peerPublicKeyB64: String): String =
        computeSafetyNumber(publicKeyBase64, peerPublicKeyB64)

    companion object {
        /**
         * Symmetric 60-digit safety number (12 groups of 5 digits) derived from
         * the sorted SHA-256 digest of both peers' EC P-256 public keys.
         */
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
    }
}

