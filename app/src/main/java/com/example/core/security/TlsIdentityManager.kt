package com.example.core.security

import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Generates persistent device identity fingerprints (SHA-256 of ephemeral/keypair public key),
 * AES-256-GCM envelope helpers for end-to-end encrypted payloads, and discovers local IPv4 addresses.
 */
object TlsIdentityManager {

    fun generateDeviceFingerprint(): String {
        return runCatching {
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(256, SecureRandom())
            val keyPair = kpg.generateKeyPair()
            val hash = MessageDigest.getInstance("SHA-256").digest(keyPair.public.encoded)
            hash.joinToString("") { "%02X".format(it) }
        }.getOrElse {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            bytes.joinToString("") { "%02X".format(it) }
        }
    }

    fun generateAesKey(): SecretKey {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256, SecureRandom())
        return kg.generateKey()
    }

    fun encryptAesGcm(plain: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plain)
        return iv + encrypted
    }

    fun decryptAesGcm(envelope: ByteArray, key: SecretKey): ByteArray {
        require(envelope.size > 12) { "Invalid encrypted payload" }
        val iv = envelope.copyOfRange(0, 12)
        val cipherText = envelope.copyOfRange(12, envelope.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    fun getLocalIpv4Addresses(): List<String> {
        val addresses = mutableListOf<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (!host.startsWith("169.254.")) {
                            addresses.add(host)
                        }
                    }
                }
            }
        }
        return addresses.distinct().sortedByDescending {
            when {
                it.startsWith("192.168.") -> 3
                it.startsWith("10.") -> 2
                it.startsWith("172.") -> 1
                else -> 0
            }
        }
    }

    fun primaryLocalIp(): String = getLocalIpv4Addresses().firstOrNull() ?: "127.0.0.1"

    fun formatFingerprintGrouped(fp: String): String {
        val clean = fp.uppercase().filter { it.isLetterOrDigit() }
        return clean.chunked(4).take(8).joinToString(" ")
    }
}
