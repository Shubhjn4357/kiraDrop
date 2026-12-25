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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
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

    /**
     * Exports all Vault entries into a portable passphrase-encrypted backup archive
     * (`KDVLT1` header + salt + IV + AES-256-GCM(ZIP)) that restores safely on any device.
     */
    fun exportPortableBackup(passphrase: String, outputStream: OutputStream): Int {
        require(passphrase.length >= 4) { "Passphrase must be at least 4 characters" }
        val currentItems = _items.value
        if (currentItems.isEmpty()) return 0

        val zipBytes = ByteArrayOutputStream().use { baos ->
            val manifest = JSONArray()
            ZipOutputStream(baos).use { zos ->
                currentItems.forEach { item ->
                    val plain = decryptBytes(item.id) ?: return@forEach
                    val entryName = "files/${item.id}.bin"
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(plain)
                    zos.closeEntry()
                    manifest.put(JSONObject().apply {
                        put("id", item.id)
                        put("name", item.originalName)
                        put("mime", item.mimeType)
                        put("size", plain.size.toLong())
                        put("ts", item.storedAtMs)
                    })
                }
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.finish()
            }
            baos.toByteArray()
        }

        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val key = derivePassphraseKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(zipBytes)

        outputStream.use { out ->
            out.write(PORTABLE_MAGIC)
            out.write(salt.size)
            out.write(salt)
            out.write(iv.size)
            out.write(iv)
            out.write(ciphertext)
            out.flush()
        }
        return currentItems.size
    }

    /**
     * Restores a portable `KDVLT1` passphrase-encrypted archive into this device's Keystore Vault.
     * Validates entry names against path traversal and skips duplicates by original id if already present.
     */
    fun restorePortableBackup(passphrase: String, inputStream: InputStream): Result<Int> = runCatching {
        val raw = inputStream.use { it.readBytes() }
        require(raw.size > PORTABLE_MAGIC.size + 4) { "Invalid backup file" }
        val header = raw.copyOfRange(0, PORTABLE_MAGIC.size)
        require(header.contentEquals(PORTABLE_MAGIC)) { "Unsupported backup format (expected passphrase archive)" }

        var offset = PORTABLE_MAGIC.size
        val saltLen = raw[offset++].toInt() and 0xFF
        require(saltLen in 8..64 && offset + saltLen < raw.size) { "Corrupted salt header" }
        val salt = raw.copyOfRange(offset, offset + saltLen)
        offset += saltLen

        val ivLen = raw[offset++].toInt() and 0xFF
        require(ivLen in 12..32 && offset + ivLen < raw.size) { "Corrupted IV header" }
        val iv = raw.copyOfRange(offset, offset + ivLen)
        offset += ivLen

        val ciphertext = raw.copyOfRange(offset, raw.size)
        val key = derivePassphraseKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val zipBytes = runCatching { cipher.doFinal(ciphertext) }
            .getOrElse { error("Incorrect passphrase or corrupted backup") }

        val entriesMap = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name
                if (entry.isDirectory || name.contains("..") || name.startsWith("/")) continue
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = zis.read(tmp)
                    if (read == -1) break
                    total += read
                    if (total > MAX_VAULT_FILE_BYTES) error("Archive entry exceeds safe size limit")
                    buf.write(tmp, 0, read)
                }
                entriesMap[name] = buf.toByteArray()
                zis.closeEntry()
            }
        }

        val manifestRaw = entriesMap["manifest.json"]?.toString(Charsets.UTF_8)
            ?: error("Backup archive missing manifest")
        val manifest = JSONArray(manifestRaw)
        var restored = 0
        val existingIds = _items.value.map { it.id }.toSet()

        for (i in 0 until manifest.length()) {
            val obj = manifest.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            if (id.isEmpty() || id in existingIds) continue
            val payload = entriesMap["files/$id.bin"] ?: continue
            val safeName = obj.optString("name", "restored_file").replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val mime = obj.optString("mime", "application/octet-stream")
            val saved = encryptAndSave(safeName, mime, payload.size.toLong(), ByteArrayInputStream(payload))
            if (saved != null) restored++
        }
        restored
    }

    private fun derivePassphraseKey(passphrase: String, salt: ByteArray): SecretKey {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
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
        private const val PBKDF2_ITERATIONS = 120_000
        private val PORTABLE_MAGIC = "KDVLT1".toByteArray(Charsets.US_ASCII)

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
