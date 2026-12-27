package com.emptysol.kiradrop.desktop

import com.emptysol.kiradrop.shared.model.UpdateInfo
import com.emptysol.kiradrop.shared.protocol.AppBuildInfo
import com.emptysol.kiradrop.shared.protocol.ProtocolCodec
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

data class DesktopUpdatePrefs(
    val autoCheckUpdates: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val repoSlug: String = DesktopUpdater.DEFAULT_REPO,
    val skippedVersion: String = "",
    val lastCheckMs: Long = 0L,
)

data class DesktopUpdateInfo(
    val currentVersion: String,
    val latestVersion: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val assetName: String,
    val assetUrl: String,
    val assetSizeBytes: Long,
    val sha256Url: String,
    val isUpdateAvailable: Boolean,
) {
    fun toShared(): UpdateInfo = UpdateInfo(
        currentVersion = currentVersion,
        latestVersion = latestVersion,
        releaseName = releaseName,
        releaseNotes = releaseNotes,
        htmlUrl = htmlUrl,
        assetName = assetName,
        assetUrl = assetUrl,
        assetSizeBytes = assetSizeBytes,
        sha256Url = sha256Url,
        isUpdateAvailable = isUpdateAvailable,
    )
}

data class DesktopDownloadResult(
    val file: File,
    val sizeBytes: Long,
    val sha256Verified: Boolean?,
    val message: String,
)

object DesktopUpdater {
    const val APP_VERSION = AppBuildInfo.VERSION
    const val DEFAULT_REPO = "Shubhjn4357/kiradrop"

    private val repoRegex = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val prefsFile: File = File(System.getProperty("user.home"), ".kiradrop/update-prefs.properties")
    val updatesDir: File = File(System.getProperty("user.home"), "Downloads/kiraDrop/updates")

    @Volatile var latestCheck: DesktopUpdateInfo? = null
        private set
    @Volatile var lastDownload: DesktopDownloadResult? = null
        private set
    @Volatile var lastError: String = ""
        private set
    @Volatile var downloadInProgress: Boolean = false
        private set
    @Volatile var downloadPercent: Int = 0
        private set

    @Synchronized
    fun loadPrefs(): DesktopUpdatePrefs {
        if (!prefsFile.isFile) return DesktopUpdatePrefs()
        return runCatching {
            val p = Properties()
            prefsFile.inputStream().use { p.load(it) }
            DesktopUpdatePrefs(
                autoCheckUpdates = p.getProperty("autoCheckUpdates", "true").toBooleanStrictOrNull() ?: true,
                autoUpdateEnabled = p.getProperty("autoUpdateEnabled", "true").toBooleanStrictOrNull() ?: true,
                repoSlug = normalizeRepoSlug(p.getProperty("repoSlug", DEFAULT_REPO)),
                skippedVersion = p.getProperty("skippedVersion", "").trim(),
                lastCheckMs = p.getProperty("lastCheckMs", "0").toLongOrNull() ?: 0L,
            )
        }.getOrDefault(DesktopUpdatePrefs())
    }

    @Synchronized
    fun savePrefs(prefs: DesktopUpdatePrefs): DesktopUpdatePrefs {
        val clean = prefs.copy(repoSlug = normalizeRepoSlug(prefs.repoSlug))
        runCatching {
            prefsFile.parentFile?.mkdirs()
            val p = Properties().apply {
                setProperty("autoCheckUpdates", clean.autoCheckUpdates.toString())
                setProperty("autoUpdateEnabled", clean.autoUpdateEnabled.toString())
                setProperty("repoSlug", clean.repoSlug)
                setProperty("skippedVersion", clean.skippedVersion)
                setProperty("lastCheckMs", clean.lastCheckMs.toString())
            }
            prefsFile.outputStream().use { p.store(it, "kiraDrop Desktop update preferences") }
        }
        return clean
    }

    fun normalizeRepoSlug(raw: String?): String {
        val trimmed = raw.orEmpty()
            .trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trimEnd('/')
            .removeSuffix(".git")
        return if (trimmed.matches(repoRegex)) trimmed else DEFAULT_REPO
    }

    fun isRemoteNewer(current: String, remote: String): Boolean {
        val c = parseSemver(current)
        val r = parseSemver(remote)
        val len = maxOf(c.size, r.size)
        for (i in 0 until len) {
            val cv = c.getOrElse(i) { 0 }
            val rv = r.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun parseSemver(v: String): List<Int> {
        val clean = v.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")
        return clean.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    }

    /**
     * Scans recent GitHub Releases and selects the newest non-draft release containing
     * a native installer for the current Desktop OS (never selecting Android APK-only releases).
     */
    fun checkLatestRelease(
        repoSlug: String = loadPrefs().repoSlug,
        currentVersion: String = APP_VERSION,
    ): Result<DesktopUpdateInfo> = runCatching {
        val repo = normalizeRepoSlug(repoSlug)
        val conn = openHttps("https://api.github.com/repos/$repo/releases?per_page=30", accept = "application/vnd.github+json")
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()

        if (code !in 200..299) {
            val msg = if (code == 404) "No published GitHub release found for $repo." else "GitHub returned HTTP $code."
            lastError = msg
            throw IllegalStateException(msg)
        }

        val info = selectReleaseFromJson(body, repo = repo, currentVersion = currentVersion)
            ?: throw IllegalStateException("No desktop installer release found yet for this OS.")
        latestCheck = info
        lastError = ""
        val prefs = loadPrefs()
        savePrefs(prefs.copy(lastCheckMs = System.currentTimeMillis()))
        info
    }.onFailure { err ->
        lastError = err.message ?: "Unable to check updates."
    }

    internal fun selectReleaseFromJson(
        body: String,
        repo: String = DEFAULT_REPO,
        currentVersion: String = APP_VERSION,
        osName: String = System.getProperty("os.name").orEmpty(),
    ): DesktopUpdateInfo? {
        val releases = ProtocolCodec.json.parseToJsonElement(body).jsonArray
        for (relEl in releases) {
            val rel = relEl.jsonObject
            if (rel["draft"]?.jsonPrimitive?.booleanOrNull == true) continue
            val tagName = rel["tag_name"]?.jsonPrimitive?.content.orEmpty().trim()
            if (tagName.isBlank()) continue
            val latestVersion = tagName.removePrefix("v").removePrefix("V")
            val releaseName = rel["name"]?.jsonPrimitive?.content.orEmpty().ifBlank { "kiraDrop $tagName" }
            val releaseNotes = rel["body"]?.jsonPrimitive?.content.orEmpty().trim().take(2000)
            val htmlUrl = sanitizeHttpsUrl(rel["html_url"]?.jsonPrimitive?.content.orEmpty())
                .ifBlank { "https://github.com/$repo/releases" }

            val assets = rel["assets"]?.jsonArray.orEmpty().mapNotNull { aEl ->
                val a = aEl.jsonObject
                val name = a["name"]?.jsonPrimitive?.content.orEmpty().trim()
                val url = sanitizeHttpsUrl(a["browser_download_url"]?.jsonPrimitive?.content.orEmpty())
                val size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L
                if (name.isNotBlank() && url.isNotBlank()) ReleaseAsset(name, url, size) else null
            }

            val chosen = pickAssetForOs(assets, osName) ?: continue
            val sha256Asset = assets.firstOrNull {
                it.name.equals("${chosen.name}.sha256", ignoreCase = true) ||
                    (it.name.endsWith(".sha256", ignoreCase = true) && it.name.contains(chosen.name, ignoreCase = true))
            }

            return DesktopUpdateInfo(
                currentVersion = currentVersion,
                latestVersion = latestVersion,
                releaseName = releaseName,
                releaseNotes = releaseNotes,
                htmlUrl = htmlUrl,
                assetName = chosen.name,
                assetUrl = chosen.url,
                assetSizeBytes = chosen.size,
                sha256Url = sha256Asset?.url.orEmpty(),
                isUpdateAvailable = isRemoteNewer(currentVersion, latestVersion),
            )
        }
        return null
    }

    fun downloadFromSharedInfo(info: UpdateInfo, onProgress: (Int) -> Unit = {}): Result<DesktopDownloadResult> =
        downloadReleaseAsset(
            DesktopUpdateInfo(
                currentVersion = info.currentVersion,
                latestVersion = info.latestVersion,
                releaseName = info.releaseName,
                releaseNotes = info.releaseNotes,
                htmlUrl = info.htmlUrl,
                assetName = info.assetName,
                assetUrl = info.assetUrl,
                assetSizeBytes = info.assetSizeBytes,
                sha256Url = info.sha256Url,
                isUpdateAvailable = info.isUpdateAvailable,
            ),
            onProgress = onProgress,
        )

    fun downloadReleaseAsset(
        info: DesktopUpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): Result<DesktopDownloadResult> = runCatching {
        if (downloadInProgress) throw IllegalStateException("Download already in progress.")
        val safeUrl = sanitizeHttpsUrl(info.assetUrl)
        if (safeUrl.isBlank()) throw IllegalStateException("No matching desktop installer in this release.")
        val safeName = File(info.assetName).name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "kiradrop-update-${info.latestVersion}" }

        downloadInProgress = true
        downloadPercent = 0
        onProgress(0)
        try {
            updatesDir.mkdirs()
            val outFile = File(updatesDir, safeName)
            val tmpFile = File(updatesDir, "$safeName.part")
            val conn = openHttps(safeUrl, accept = "application/octet-stream")
            if (conn.responseCode !in 200..299) {
                val c = conn.responseCode
                conn.disconnect()
                throw IllegalStateException("Download failed (HTTP $c).")
            }
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.assetSizeBytes
            val md = MessageDigest.getInstance("SHA-256")
            var written = 0L
            var lastReportedPct = -1
            conn.inputStream.buffered().use { input ->
                tmpFile.outputStream().buffered().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        md.update(buf, 0, read)
                        written += read
                        if (total > 0) {
                            val pct = ((written * 100L) / total).toInt().coerceIn(0, 99)
                            downloadPercent = pct
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
            conn.disconnect()
            val actualHex = md.digest().joinToString("") { "%02x".format(it) }

            val shaUrl = sanitizeHttpsUrl(info.sha256Url)
            var verified: Boolean? = null
            if (shaUrl.isNotBlank()) {
                val expected = runCatching { fetchExpectedSha256(shaUrl) }.getOrNull()
                if (!expected.isNullOrBlank()) {
                    verified = expected.equals(actualHex, ignoreCase = true)
                    if (verified == false) {
                        tmpFile.delete()
                        throw IllegalStateException("SHA-256 checksum mismatch.")
                    }
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            downloadPercent = 100
            onProgress(100)
            val result = DesktopDownloadResult(
                file = outFile,
                sizeBytes = written,
                sha256Verified = verified,
                message = when (verified) {
                    true -> "Saved & SHA-256 verified: ${outFile.absolutePath}"
                    false -> "Checksum mismatch"
                    null -> "Saved to ${outFile.absolutePath}"
                },
            )
            lastDownload = result
            lastError = ""
            result
        } finally {
            downloadInProgress = false
        }
    }.onFailure { err ->
        lastError = err.message ?: "Download failed."
    }

    private fun fetchExpectedSha256(url: String): String? {
        val conn = openHttps(url, accept = "text/plain")
        if (conn.responseCode !in 200..299) {
            conn.disconnect()
            return null
        }
        val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        return Regex("\\b[a-fA-F0-9]{64}\\b").find(text)?.value?.lowercase()
    }

    private fun openHttps(rawUrl: String, accept: String): HttpURLConnection {
        val uri = URI(sanitizeHttpsUrl(rawUrl))
        val conn = uri.toURL().openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 8000
        conn.readTimeout = 25000
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "kiraDrop-Desktop/$APP_VERSION")
        conn.setRequestProperty("Accept", accept)
        return conn
    }

    private fun sanitizeHttpsUrl(raw: String): String {
        val u = raw.trim()
        return if (u.startsWith("https://", ignoreCase = true)) u else ""
    }

    private data class ReleaseAsset(val name: String, val url: String, val size: Long)

    private fun pickAssetForOs(assets: List<ReleaseAsset>, rawOs: String = System.getProperty("os.name").orEmpty()): ReleaseAsset? {
        val candidates = assets.filterNot {
            val l = it.name.lowercase()
            l.endsWith(".sha256") || l.endsWith(".apk") || l.contains("web-pwa") || l.contains("ios")
        }
        val os = rawOs.lowercase()
        val osKeywords = when {
            os.contains("win") -> listOf("windows", "win")
            os.contains("mac") || os.contains("darwin") -> listOf("macos", "darwin", "mac")
            else -> listOf("linux")
        }
        val exts = when {
            os.contains("win") -> listOf(".exe", ".msi")
            os.contains("mac") || os.contains("darwin") -> listOf(".dmg", ".pkg")
            else -> listOf(".deb", ".rpm", ".appimage")
        }
        val osMatches = candidates.filter { a -> osKeywords.any { k -> a.name.contains(k, ignoreCase = true) } }
        exts.forEach { ext ->
            osMatches.firstOrNull { it.name.endsWith(ext, ignoreCase = true) }?.let { return it }
        }
        return null
    }
}
