package com.emptysol.kiradrop.desktop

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
)

data class DesktopDownloadResult(
    val file: File,
    val sizeBytes: Long,
    val sha256Verified: Boolean?,
    val message: String,
)

/**
 * Pure-JDK GitHub Releases update checker and downloader for kiraDrop Desktop
 * (Linux, Windows, macOS). Uses HTTPS-only requests, validates repo slugs strictly,
 * verifies optional `.sha256` sidecars, and fails silently when offline.
 */
object DesktopUpdater {
    const val APP_VERSION = "2.0.0"
    const val DEFAULT_REPO = "Shubhjn4357/kiradrop"
    const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

    private val repoRegex = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val prefsFile: File = File(System.getProperty("user.home"), ".kiradrop/update-prefs.properties")
    val updatesDir: File = File(System.getProperty("user.home"), "Downloads/kiraDrop/updates")

    @Volatile
    var latestCheck: DesktopUpdateInfo? = null
        private set

    @Volatile
    var lastDownload: DesktopDownloadResult? = null
        private set

    @Volatile
    var lastError: String = ""
        private set

    @Volatile
    var downloadInProgress: Boolean = false
        private set

    @Volatile
    var downloadPercent: Int = 0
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

    fun checkLatestRelease(
        repoSlug: String = loadPrefs().repoSlug,
        currentVersion: String = APP_VERSION,
    ): Result<DesktopUpdateInfo> = runCatching {
        val repo = normalizeRepoSlug(repoSlug)
        val url = "https://api.github.com/repos/$repo/releases/latest"
        var conn = openHttps(url, accept = "application/vnd.github+json")
        var code = conn.responseCode
        var body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()

        // Fallback to latest release/prerelease list when /releases/latest returns 404
        if (code == 404) {
            conn = openHttps("https://api.github.com/repos/$repo/releases?per_page=1", accept = "application/vnd.github+json")
            val listCode = conn.responseCode
            val listBody = (if (listCode in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            conn.disconnect()
            if (listCode in 200..299 && listBody.contains("\"tag_name\"")) {
                code = listCode
                body = listBody
            }
        }

        if (code !in 200..299) {
            val msg = if (code == 404) "No published GitHub release found for $repo." else "GitHub returned HTTP $code."
            lastError = msg
            throw IllegalStateException(msg)
        }

        val tagName = jsonString(body, "tag_name").ifBlank { throw IllegalStateException("Release is missing a version tag.") }
        val latestVersion = tagName.trim().removePrefix("v").removePrefix("V")
        val releaseName = jsonString(body, "name").ifBlank { "kiraDrop $tagName" }
        val releaseNotes = jsonString(body, "body").trim().take(2000)
        val htmlUrl = sanitizeHttpsUrl(jsonString(body, "html_url"))
            .ifBlank { "https://github.com/$repo/releases/latest" }

        val assets = parseAssets(body)
        val chosen = pickAssetForCurrentOs(assets)
        val sha256Asset = chosen?.let { target ->
            assets.firstOrNull {
                it.name.equals("${target.name}.sha256", ignoreCase = true) ||
                    it.name.endsWith(".sha256", ignoreCase = true) && it.name.contains(target.name, ignoreCase = true)
            }
        }

        val info = DesktopUpdateInfo(
            currentVersion = currentVersion,
            latestVersion = latestVersion,
            releaseName = releaseName,
            releaseNotes = releaseNotes,
            htmlUrl = htmlUrl,
            assetName = chosen?.name.orEmpty(),
            assetUrl = chosen?.url.orEmpty(),
            assetSizeBytes = chosen?.size ?: 0L,
            sha256Url = sha256Asset?.url.orEmpty(),
            isUpdateAvailable = isRemoteNewer(currentVersion, latestVersion),
        )
        latestCheck = info
        lastError = ""
        val prefs = loadPrefs()
        savePrefs(prefs.copy(lastCheckMs = System.currentTimeMillis()))
        info
    }.onFailure { err ->
        lastError = err.message ?: "Unable to check updates."
    }

    fun downloadReleaseAsset(info: DesktopUpdateInfo): Result<DesktopDownloadResult> = runCatching {
        if (downloadInProgress) throw IllegalStateException("Download already in progress.")
        val safeUrl = sanitizeHttpsUrl(info.assetUrl)
        if (safeUrl.isBlank()) throw IllegalStateException("No matching desktop asset in this release.")
        val safeName = File(info.assetName).name.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "kiradrop-update-${info.latestVersion}.tar.gz" }

        downloadInProgress = true
        downloadPercent = 0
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
                            downloadPercent = ((written * 100L) / total).toInt().coerceIn(0, 99)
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
                        throw IllegalStateException("SHA-256 checksum mismatch. Download discarded.")
                    }
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            downloadPercent = 100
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

    private fun parseAssets(json: String): List<ReleaseAsset> {
        val start = json.indexOf("\"assets\"")
        if (start < 0) return emptyList()
        val arrStart = json.indexOf('[', start)
        if (arrStart < 0) return emptyList()
        val slice = json.substring(arrStart)
        val out = mutableListOf<ReleaseAsset>()
        var depth = 0
        var objStart = -1
        var inString = false
        var escape = false
        for (i in slice.indices) {
            val ch = slice[i]
            if (escape) { escape = false; continue }
            if (ch == '\\' && inString) { escape = true; continue }
            if (ch == '"') { inString = !inString; continue }
            if (inString) continue
            when (ch) {
                '{' -> { if (depth == 0) objStart = i; depth++ }
                '}' -> {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        val obj = slice.substring(objStart, i + 1)
                        val name = jsonString(obj, "name")
                        val url = sanitizeHttpsUrl(jsonString(obj, "browser_download_url"))
                        val size = jsonLong(obj, "size")
                        if (name.isNotBlank() && url.isNotBlank()) out.add(ReleaseAsset(name, url, size))
                        objStart = -1
                    }
                }
                ']' -> if (depth == 0) break
            }
        }
        return out
    }

    private fun pickAssetForCurrentOs(assets: List<ReleaseAsset>): ReleaseAsset? {
        val nonChecksum = assets.filterNot { it.name.endsWith(".sha256", ignoreCase = true) || it.name.endsWith(".apk", ignoreCase = true) }
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val osKeywords = when {
            os.contains("win") -> listOf("windows", "win")
            os.contains("mac") || os.contains("darwin") -> listOf("macos", "darwin", "mac")
            else -> listOf("linux")
        }
        val exts = when {
            os.contains("win") -> listOf(".exe", ".msi", ".zip")
            os.contains("mac") || os.contains("darwin") -> listOf(".dmg", ".pkg", ".tar.gz")
            else -> listOf(".deb", ".rpm", ".appimage", ".tar.gz")
        }
        val osMatches = nonChecksum.filter { a -> osKeywords.any { k -> a.name.contains(k, ignoreCase = true) } }
        val pool = osMatches.ifEmpty { nonChecksum }
        exts.forEach { ext ->
            pool.firstOrNull { it.name.endsWith(ext, ignoreCase = true) }?.let { return it }
        }
        return pool.firstOrNull { it.name.endsWith(".jar", ignoreCase = true) }
            ?: pool.firstOrNull()
    }

    private fun jsonString(json: String, key: String): String {
        val match = Regex(""""$key"\s*:\s*"((?:\\.|[^"\\])*)"""").find(json) ?: return ""
        val raw = match.groupValues[1]
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'u' -> if (i + 5 < raw.length) {
                        val hex = raw.substring(i + 2, i + 6)
                        hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        i += 4
                    }
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun jsonLong(json: String, key: String): Long =
        Regex(""""$key"\s*:\s*(\d+)""").find(json)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
}
