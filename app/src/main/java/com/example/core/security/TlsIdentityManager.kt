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

    private data class InterfaceIpv4(
        val interfaceName: String,
        val ip: String,
        val iface: NetworkInterface,
        val priority: Int,
    )

    private fun interfacePriority(name: String, ip: String): Int {
        val lower = name.lowercase()
        val isCellularOrTunnel = lower.startsWith("rmnet") ||
            lower.startsWith("ccmni") ||
            lower.startsWith("pdp") ||
            lower.startsWith("wwan") ||
            lower.startsWith("clat") ||
            lower.startsWith("v4-") ||
            lower.startsWith("tun") ||
            lower.startsWith("tap") ||
            lower.startsWith("ppp") ||
            lower.startsWith("wg") ||
            lower.startsWith("dummy")
        if (isCellularOrTunnel) return -10

        val ifaceRank = when {
            lower.startsWith("ap") || lower.startsWith("swlan") || lower.startsWith("softap") -> 50
            lower.startsWith("p2p") -> 45
            lower.startsWith("wlan") || lower.startsWith("wifi") -> 40
            lower.startsWith("eth") || lower.startsWith("en") -> 35
            lower.startsWith("rndis") || lower.startsWith("usb") -> 30
            else -> 15
        }
        val subnetRank = when {
            ip.startsWith("192.168.") -> 4
            ip.startsWith("10.") -> 3
            ip.startsWith("172.") -> 2
            else -> 1
        }
        return ifaceRank + subnetRank
    }

    private fun discoverInterfaceIpv4s(): List<InterfaceIpv4> {
        val found = mutableListOf<InterfaceIpv4>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return emptyList()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.orEmpty()
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (!host.startsWith("169.254.") && !host.startsWith("127.")) {
                            found += InterfaceIpv4(
                                interfaceName = name,
                                ip = host,
                                iface = intf,
                                priority = interfacePriority(name, host),
                            )
                        }
                    }
                }
            }
        }
        return found.sortedByDescending { it.priority }
    }

    fun getLocalIpv4Addresses(): List<String> {
        val entries = discoverInterfaceIpv4s()
        val lanOnly = entries.filter { it.priority > 0 }.map { it.ip }.distinct()
        return if (lanOnly.isNotEmpty()) lanOnly else entries.map { it.ip }.distinct()
    }

    fun getLanIpCandidates(): List<String> = getLocalIpv4Addresses()

    fun getLanMulticastInterfaces(): List<NetworkInterface> {
        val entries = discoverInterfaceIpv4s()
        val lan = entries.filter { it.priority > 0 }.map { it.iface }.distinctBy { it.name }
        return lan.filter { runCatching { it.supportsMulticast() }.getOrDefault(false) }
    }

    fun primaryLocalIp(): String = getLocalIpv4Addresses().firstOrNull() ?: "127.0.0.1"

    fun formatFingerprintGrouped(fp: String): String {
        val clean = fp.uppercase().filter { it.isLetterOrDigit() }
        return clean.chunked(4).take(8).joinToString(" ")
    }
}
