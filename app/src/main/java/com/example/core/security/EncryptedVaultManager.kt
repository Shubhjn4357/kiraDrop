package com.example.core.security

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class VaultItem(
    val id: String,
    val originalName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val storedAtMs: Long,
)

/**
 * Encrypted local vault storing sensitive received/imported files with AES-256-GCM.
 * Uses Android Keystore hardware-backed master key when available (and falls back
 * cleanly on JVM unit test environments without AndroidKeyStore).
 */
class EncryptedVaultManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val vaultDir = File(appContext.filesDir, "kiradrop_vault").apply { mkdirs() }
    private val indexFile = File(vaultDir, "index.json")
    private val fallbackKeyFile = File(vaultDir, ".local_key.bin")
    private val rng = SecureRandom()

    private val _items = MutableStateFlow<List<VaultItem>>(loadIndex())
    val items: StateFlow<List<VaultItem>> = _items.asStateFlow()

    private val secretKey: SecretKey by lazy { getOrCreateMasterKey() }

    fun importFromUri(uri: Uri): VaultItem? = runCatching {
        val (name, mime, size) = queryUriMeta(uri)
        val input = appContext.contentResolver.openInputStream(uri) ?: return null
        input.use { stream ->
            encryptAndSave(name, mime, size, stream)
        }
    }.getOrNull()

    fun encryptAndSave(
        originalName: String,
        mimeType: String,
        declaredSize: Long,
        inputStream: InputStream,
    ): VaultItem? = runCatching {
        val id = UUID.randomUUID().toString()
        val plaintext = inputStream.readBytes()
        if (plaintext.size > MAX_VAULT_FILE_BYTES) return null

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)

        val blobFile = File(vaultDir, "$id.enc")
        blobFile.outputStream().use { out ->
            out.write(iv.size)
            out.write(iv)
            out.write(ciphertext)
        }

        val item = VaultItem(
            id = id,
            originalName = originalName.ifBlank { "vault_file" },
            mimeType = mimeType.ifBlank { "application/octet-stream" },
            sizeBytes = if (declaredSize > 0L) declaredSize else plaintext.size.toLong(),
            storedAtMs = System.currentTimeMillis(),
        )
        val updated = listOf(item) + _items.value
        saveIndex(updated)
        _items.value = updated
        item
    }.getOrNull()

    fun decryptBytes(id: String): ByteArray? = runCatching {
        val blobFile = File(vaultDir, "$id.enc")
        if (!blobFile.exists()) return null
        val raw = blobFile.readBytes()
        if (raw.size < 2) return null
        val ivLen = raw[0].toInt() and 0xFF
        if (raw.size <= 1 + ivLen) return null
        val iv = raw.copyOfRange(1, 1 + ivLen)
        val ct = raw.copyOfRange(1 + ivLen, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        cipher.doFinal(ct)
    }.getOrNull()

    fun decryptToStream(id: String, out: OutputStream): Boolean {
        val bytes = decryptBytes(id) ?: return false
        return runCatching {
            out.use { it.write(bytes) }
            true
        }.getOrDefault(false)
    }

    fun decryptToTempShareFile(item: VaultItem): File? {
        val bytes = decryptBytes(item.id) ?: return null
        return runCatching {
            val shareDir = File(appContext.cacheDir, "vault_share").apply { mkdirs() }
            val safeName = item.originalName.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val file = File(shareDir, safeName)
            file.writeBytes(bytes)
            file
        }.getOrNull()
    }

    fun deleteItem(id: String) {
        runCatching { File(vaultDir, "$id.enc").delete() }
        val updated = _items.value.filterNot { it.id == id }
        saveIndex(updated)
        _items.value = updated
    }

    fun clearTempShareCache() {
        runCatching { File(appContext.cacheDir, "vault_share").deleteRecursively() }
    }

    private fun queryUriMeta(uri: Uri): Triple<String, String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        val mime = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0) name = c.getString(ni) ?: name
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        }
        return Triple(name, mime, size)
    }

    private fun loadIndex(): List<VaultItem> = runCatching {
        if (!indexFile.exists()) return emptyList()
        val arr = JSONArray(indexFile.readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            VaultItem(
                id = o.optString("id"),
                originalName = o.optString("name", "file"),
                mimeType = o.optString("mime", "application/octet-stream"),
                sizeBytes = o.optLong("size", 0L),
                storedAtMs = o.optLong("ts", 0L),
            )
        }
    }.getOrDefault(emptyList())

    private fun saveIndex(items: List<VaultItem>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.originalName)
                    put("mime", item.mimeType)
                    put("size", item.sizeBytes)
                    put("ts", item.storedAtMs)
                })
            }
            indexFile.writeText(arr.toString())
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keystoreKey = runCatching {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            kg.init(
                KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            kg.generateKey()
        }.getOrNull()
        if (keystoreKey != null) return keystoreKey

        // Fallback solely for Robolectric / non-Keystore JVM test hosts
        val raw = if (fallbackKeyFile.exists()) {
            fallbackKeyFile.readBytes()
        } else {
            ByteArray(32).also {
                rng.nextBytes(it)
                runCatching { fallbackKeyFile.writeBytes(it) }
            }
        }
        return SecretKeySpec(raw, "AES")
    }

    companion object {
        private const val KEYSTORE_ALIAS = "kiradrop_vault_aes256_key"
        private const val MAX_VAULT_FILE_BYTES = 25 * 1024 * 1024 // 25 MB in-memory cap per encrypted vault entry

        fun hashPin(pin: String, saltB64: String? = null): Pair<String, String> {
            val salt = if (saltB64.isNullOrBlank()) {
                ByteArray(16).also { SecureRandom().nextBytes(it) }
            } else {
                Base64.decode(saltB64, Base64.NO_WRAP)
            }
            val saltEncoded = Base64.encodeToString(salt, Base64.NO_WRAP)
            val digest = MessageDigest.getInstance("SHA-256").digest(salt + pin.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(digest, Base64.NO_WRAP) to saltEncoded
        }

        fun verifyPin(pin: String, storedHash: String, storedSalt: String): Boolean {
            if (storedHash.isBlank() || storedSalt.isBlank()) return false
            val (computed, _) = hashPin(pin, storedSalt)
            return MessageDigest.isEqual(computed.toByteArray(), storedHash.toByteArray())
        }
    }
}
