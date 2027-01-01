package com.example.core.security

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocketFactory
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class TlsBundle(
    val sslContext: SSLContext,
    val serverSocketFactory: SSLServerSocketFactory,
    val fingerprintSha256: String,
)

/**
 * Pure-Kotlin self-signed X.509 v3 EC P-256 certificate generator and TLS 1.2/1.3 socket factory.
 * Zero external crypto libraries (no BouncyCastle needed); compatible with Android API 24–37 and JVM tests.
 */
object TlsCertificateFactory {

    private const val KEYSTORE_FILE = "kiradrop_tls_identity.p12"
    private const val KEY_ALIAS = "kiradrop_tls"
    private const val PREFS_NAME = "kiradrop_tls_meta"
    private const val KEY_STORE_PASS = "store_pass"
    private const val KEY_STORE_PASS_ENC = "store_pass_enc"
    private const val KEK_ALIAS = "kiradrop_tls_kek"

    @Volatile
    private var cachedBundle: TlsBundle? = null

    @Synchronized
    fun getOrCreateServerTls(context: Context): TlsBundle {
        cachedBundle?.let { return it }

        val ksFile = File(context.filesDir, KEYSTORE_FILE)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val password = loadOrCreateKeystorePassword(prefs)
        val passChars = password.toCharArray()

        val keyStore = KeyStore.getInstance("PKCS12")
        val loaded = if (ksFile.exists()) {
            runCatching {
                FileInputStream(ksFile).use { keyStore.load(it, passChars) }
                keyStore.getCertificate(KEY_ALIAS) is X509Certificate &&
                    keyStore.getKey(KEY_ALIAS, passChars) != null
            }.getOrDefault(false)
        } else false

        if (!loaded) {
            keyStore.load(null, passChars)
            val keyPair = generateEcKeyPair()
            val cert = generateSelfSignedX509Certificate(keyPair)
            keyStore.setKeyEntry(KEY_ALIAS, keyPair.private, passChars, arrayOf(cert))
            runCatching {
                FileOutputStream(ksFile).use { keyStore.store(it, passChars) }
            }
        }

        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
            init(keyStore, passChars)
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, SecureRandom())
        }
        val cert = keyStore.getCertificate(KEY_ALIAS) as X509Certificate
        val certFp = sha256Hex(cert.encoded)

        val bundle = TlsBundle(
            sslContext = sslContext,
            serverSocketFactory = sslContext.serverSocketFactory,
            fingerprintSha256 = certFp,
        )
        cachedBundle = bundle
        return bundle
    }

    /**
     * Builds an OkHttp-compatible SSLSocketFactory + X509TrustManager for LAN peer-to-peer TLS.
     * Supports self-signed LocalSend v2 / kiraDrop peer certificates and exposes SHA-256 verification.
     */
    fun createLanClientTls(expectedFingerprintSha256: String? = null): Pair<SSLSocketFactory, X509TrustManager> {
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                if (chain.isNullOrEmpty()) {
                    throw java.security.cert.CertificateException("Peer presented empty certificate chain")
                }
                val leaf = chain[0]
                leaf.checkValidity()
                if (!expectedFingerprintSha256.isNullOrBlank()) {
                    val actual = sha256Hex(leaf.encoded)
                    val cleanExpected = expectedFingerprintSha256.uppercase().filter { it.isLetterOrDigit() }
                    // Pin check when caller supplies a real 64-char X.509 cert fingerprint
                    if (cleanExpected.length == 64 && actual != cleanExpected) {
                        // Allow LocalSend v2 apps whose discovery fingerprint hashes public key instead of full cert
                        val pubKeyFp = sha256Hex(leaf.publicKey.encoded)
                        if (pubKeyFp != cleanExpected) {
                            throw java.security.cert.CertificateException("Peer certificate fingerprint mismatch")
                        }
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        }
        return sslContext.socketFactory to trustManager
    }

    val lanHostnameVerifier = HostnameVerifier { _, session ->
        // LAN devices are addressed by raw dynamic IPv4; peer identity is verified via certificate fingerprint.
        session.isValid
    }

    private fun loadOrCreateKeystorePassword(prefs: android.content.SharedPreferences): String {
        val enc = prefs.getString(KEY_STORE_PASS_ENC, null)
        if (!enc.isNullOrBlank()) {
            unwrapWithKeystore(enc)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        val legacyPlain = prefs.getString(KEY_STORE_PASS, null)?.takeIf { it.isNotBlank() }
        val resolved = legacyPlain ?: ByteArray(24).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        val wrapped = wrapWithKeystore(resolved)
        if (wrapped != null) {
            prefs.edit().putString(KEY_STORE_PASS_ENC, wrapped).remove(KEY_STORE_PASS).apply()
        } else if (legacyPlain == null) {
            prefs.edit().putString(KEY_STORE_PASS, resolved).apply()
        }
        return resolved
    }

    private fun getOrCreateKek(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEK_ALIAS, null) as? SecretKey)?.let { return@runCatching it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                KEK_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        kg.generateKey()
    }.getOrNull()

    private fun wrapWithKeystore(plaintext: String): String? = runCatching {
        val key = getOrCreateKek() ?: return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ct.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ct, 0, packed, 1 + iv.size, ct.size)
        Base64.encodeToString(packed, Base64.NO_WRAP)
    }.getOrNull()

    private fun unwrapWithKeystore(encoded: String): String? = runCatching {
        val key = getOrCreateKek() ?: return null
        val packed = Base64.decode(encoded, Base64.NO_WRAP)
        if (packed.size < 2) return null
        val ivLen = packed[0].toInt() and 0xFF
        if (packed.size <= 1 + ivLen) return null
        val iv = packed.copyOfRange(1, 1 + ivLen)
        val ct = packed.copyOfRange(1 + ivLen, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it) }

    private fun generateEcKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(256, SecureRandom())
        return kpg.generateKeyPair()
    }

    /**
     * Minimal ASN.1 DER encoder for a valid self-signed X.509 v3 certificate (SHA256withECDSA).
     */
    private fun generateSelfSignedX509Certificate(keyPair: KeyPair): X509Certificate {
        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60 * 60 * 1000)
        val notAfter = Date(now + 10L * 365 * 24 * 60 * 60 * 1000)
        val serial = BigInteger(128, SecureRandom()).abs().max(BigInteger.ONE)

        // OID 1.2.840.10045.4.3.2 (ecdsa-with-SHA256)
        val sigAlgId = derSequence(derOid(byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x04, 0x03, 0x02)))
        // CN=kiraDrop
        val name = derSequence(
            derSet(
                derSequence(
                    derOid(byteArrayOf(0x55, 0x04, 0x03)), // commonName
                    derUtf8String("kiraDrop"),
                ),
            ),
        )
        val validity = derSequence(derGeneralizedTime(notBefore), derGeneralizedTime(notAfter))
        val version = derContext(0, derInteger(BigInteger.valueOf(2))) // v3
        val subjectPublicKeyInfo = keyPair.public.encoded

        // BasicConstraints extension (CA = FALSE)
        val basicConstraintsExt = derSequence(
            derOid(byteArrayOf(0x55, 0x1D, 0x13)),
            derOctetString(derSequence()),
        )
        val extensions = derContext(3, derSequence(basicConstraintsExt))

        val tbsCertificate = derSequence(
            version,
            derInteger(serial),
            sigAlgId,
            name, // issuer
            validity,
            name, // subject
            subjectPublicKeyInfo,
            extensions,
        )

        val signature = Signature.getInstance("SHA256withECDSA").run {
            initSign(keyPair.private)
            update(tbsCertificate)
            sign()
        }

        val fullCertDer = derSequence(
            tbsCertificate,
            sigAlgId,
            derBitString(signature),
        )

        val cf = CertificateFactory.getInstance("X.509")
        return cf.generateCertificate(ByteArrayInputStream(fullCertDer)) as X509Certificate
    }

    private fun derLength(len: Int): ByteArray {
        if (len < 0x80) return byteArrayOf(len.toByte())
        val out = ByteArrayOutputStream()
        var v = len
        val stack = ArrayDeque<Byte>()
        while (v > 0) {
            stack.addFirst((v and 0xFF).toByte())
            v = v ushr 8
        }
        out.write(0x80 or stack.size)
        stack.forEach { out.write(it.toInt()) }
        return out.toByteArray()
    }

    private fun derWrap(tag: Int, content: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(tag)
        out.write(derLength(content.size))
        out.write(content)
        return out.toByteArray()
    }

    private fun derSequence(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return derWrap(0x30, out.toByteArray())
    }

    private fun derSet(vararg parts: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        parts.forEach { out.write(it) }
        return derWrap(0x31, out.toByteArray())
    }

    private fun derContext(tagNumber: Int, content: ByteArray): ByteArray =
        derWrap(0xA0 or tagNumber, content)

    private fun derInteger(value: BigInteger): ByteArray =
        derWrap(0x02, value.toByteArray())

    private fun derBitString(bytes: ByteArray): ByteArray {
        val content = ByteArray(bytes.size + 1)
        content[0] = 0x00
        System.arraycopy(bytes, 0, content, 1, bytes.size)
        return derWrap(0x03, content)
    }

    private fun derOctetString(bytes: ByteArray): ByteArray = derWrap(0x04, bytes)

    private fun derOid(encodedOidBytes: ByteArray): ByteArray = derWrap(0x06, encodedOidBytes)

    private fun derUtf8String(text: String): ByteArray =
        derWrap(0x0C, text.toByteArray(Charsets.UTF_8))

    private fun derGeneralizedTime(date: Date): ByteArray {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return derWrap(0x18, fmt.format(date).toByteArray(Charsets.US_ASCII))
    }
}
