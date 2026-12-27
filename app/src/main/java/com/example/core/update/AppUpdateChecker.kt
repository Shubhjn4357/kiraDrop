package com.example.core.update

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.core.protocol.FluxProtocol
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class ReleaseUpdateInfo(
    val tagName: String,
    val version: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val downloadUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val sha256Url: String,
    val isNewer: Boolean,
)

data class DownloadedUpdateResult(
    val fileName: String,
    val savedLocation: String,
    val uriString: String,
    val sha256Actual: String,
    val sha256Expected: String,
    val checksumVerified: Boolean?,
)

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val currentVersion: String, val checkedAtMs: Long) : UpdateUiState
    data class Available(val info: ReleaseUpdateInfo) : UpdateUiState
    data class Downloading(val info: ReleaseUpdateInfo, val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : UpdateUiState
    data class Ready(val info: ReleaseUpdateInfo, val result: DownloadedUpdateResult) : UpdateUiState
    data class Error(val message: String) : UpdateUiState
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object NeedsUnknownSourcesPermission : InstallLaunchResult
    data class Failed(val reason: String) : InstallLaunchResult
}

object AppUpdateChecker {
    private val REPO_PATTERN = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000

    fun normalizeRepoSlug(raw: String?): String {
        val clean = raw.orEmpty()
            .trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .trimEnd('/')
            .removeSuffix(".git")
        return if (REPO_PATTERN.matches(clean)) clean else FluxProtocol.DEFAULT_GITHUB_REPO
    }

    fun isValidRepoSlug(repoSlug: String): Boolean = REPO_PATTERN.matches(normalizeRepoSlug(repoSlug))

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore("-").substringBefore("+")

    fun compareVersions(remote: String, current: String): Int {
        val rParts = normalizeVersion(remote).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val cParts = normalizeVersion(current).split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size, 3)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun fetchGitHubJson(endpoint: String, currentVersion: String): Pair<Int, String> {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "${FluxProtocol.APP_BRAND}-Updater/$currentVersion")
        }
        val code = conn.responseCode
        val body = try {
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        } finally {
            conn.disconnect()
        }
        return code to body
    }

    suspend fun checkLatestRelease(
        repoSlug: String,
        currentVersion: String = FluxProtocol.APP_VERSION,
    ): Result<ReleaseUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepo = normalizeRepoSlug(repoSlug)
            val (code, body) = fetchGitHubJson(
                "https://api.github.com/repos/$cleanRepo/releases?per_page=30",
                currentVersion,
            )
            if (code == 404) error("No GitHub release published yet for $cleanRepo")
            if (code !in 200..299) error("GitHub API returned HTTP $code")

            val releases = JSONArray(body)
            var matchedRelease: JSONObject? = null
            var bestApkUrl = ""
            var bestApkName = ""
            var bestApkSize = 0L
            var shaUrl = ""

            for (rIdx in 0 until releases.length()) {
                val rel = releases.optJSONObject(rIdx) ?: continue
                if (rel.optBoolean("draft", false)) continue
                val assets = rel.optJSONArray("assets") ?: continue

                var relApkUrl = ""
                var relApkName = ""
                var relApkSize = 0L
                var relShaUrl = ""

                for (i in 0 until assets.length()) {
                    val a = assets.optJSONObject(i) ?: continue
                    val name = a.optString("name").trim()
                    val url = a.optString("browser_download_url").trim()
                    if (!url.startsWith("https://")) continue
                    val lower = name.lowercase()
                    if (lower.endsWith(".apk") && !lower.contains("debug")) {
                        if (relApkUrl.isEmpty() || "arm64" in lower || "release" in lower) {
                            if (relApkUrl.isEmpty() || !relApkName.lowercase().contains("arm64")) {
                                relApkUrl = url
                                relApkName = name
                                relApkSize = a.optLong("size", 0L)
                            }
                        }
                    } else if (lower.endsWith(".apk") && relApkUrl.isEmpty()) {
                        relApkUrl = url
                        relApkName = name
                        relApkSize = a.optLong("size", 0L)
                    } else if (lower.endsWith(".apk.sha256") || (lower.endsWith(".sha256") && ("arm64" in lower || "android" in lower || "apk" in lower))) {
                        relShaUrl = url
                    }
                }

                if (relApkUrl.isNotBlank()) {
                    matchedRelease = rel
                    bestApkUrl = relApkUrl
                    bestApkName = relApkName
                    bestApkSize = relApkSize
                    shaUrl = relShaUrl
                    break
                }
            }

            val json = matchedRelease ?: error("No Android APK release found yet for $cleanRepo")
            val tagName = json.optString("tag_name").trim().ifBlank { error("Missing release tag") }
            val version = normalizeVersion(tagName)
            val htmlUrl = json.optString("html_url").trim()
                .ifBlank { "https://github.com/$cleanRepo/releases" }
            require(htmlUrl.startsWith("https://")) { "Release URL must use HTTPS" }

            ReleaseUpdateInfo(
                tagName = tagName,
                version = version,
                title = json.optString("name").trim().ifBlank { "kiraDrop $tagName" },
                notes = json.optString("body").trim().take(2400),
                htmlUrl = htmlUrl,
                publishedAt = json.optString("published_at").take(10),
                downloadUrl = bestApkUrl,
                assetName = bestApkName.ifBlank { "kiraDrop-$version.apk" },
                assetSizeBytes = bestApkSize,
                sha256Url = shaUrl,
                isNewer = compareVersions(version, currentVersion) > 0,
            )
        }
    }

    suspend fun downloadUpdateApk(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (progress: Float, downloaded: Long, total: Long) -> Unit,
    ): Result<DownloadedUpdateResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(info.downloadUrl.startsWith("https://")) { "No direct HTTPS APK asset in this release" }
            val safeName = info.assetName.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "kiraDrop-${info.version}.apk" }
            val updatesDir = File(context.filesDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            File(context.cacheDir, "updates").listFiles()?.forEach { runCatching { it.delete() } }
            val apkFile = File(updatesDir, safeName)

            val conn = (URL(info.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "${FluxProtocol.APP_BRAND}-Updater/${FluxProtocol.APP_VERSION}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                error("Download failed (HTTP $code)")
            }

            val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.assetSizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(apkFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var read = input.read(buf)
                    while (read >= 0) {
                        output.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        downloaded += read
                        val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                        onProgress(frac, downloaded, total)
                        read = input.read(buf)
                    }
                    output.flush()
                }
            }
            conn.disconnect()

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            val expectedSha = if (info.sha256Url.startsWith("https://")) {
                fetchExpectedSha256(info.sha256Url)
            } else ""
            val verified: Boolean? = if (expectedSha.isNotBlank()) {
                actualSha.equals(expectedSha, ignoreCase = true)
            } else null
            if (verified == false) {
                apkFile.delete()
                error("SHA-256 checksum mismatch — download removed for safety")
            }

            var savedLocation = "App updates / Ready to install"
            // Always keep the FileProvider URI for Android PackageInstaller (MediaStore URIs fail on API 29+).
            val uriString = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            ).toString()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/kiraDrop")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (destUri != null) {
                    runCatching {
                        resolver.openOutputStream(destUri)?.use { out ->
                            apkFile.inputStream().use { inp -> inp.copyTo(out) }
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(destUri, values, null, null)
                        savedLocation = "Downloads/kiraDrop/$safeName"
                    }
                }
            }

            DownloadedUpdateResult(
                fileName = safeName,
                savedLocation = savedLocation,
                uriString = uriString,
                sha256Actual = actualSha,
                sha256Expected = expectedSha,
                checksumVerified = verified,
            )
        }
    }

    private fun fetchExpectedSha256(url: String): String = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = CONNECT_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "${FluxProtocol.APP_BRAND}-Updater/${FluxProtocol.APP_VERSION}")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching ""
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            val match = Regex("\\b([A-Fa-f0-9]{64})\\b").find(text)
            match?.groupValues?.get(1)?.lowercase().orEmpty()
        } finally {
            conn.disconnect()
        }
    }.getOrDefault("")

    fun openExternalUrl(context: Context, url: String) {
        if (!url.startsWith("https://")) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun openDownloadedFile(context: Context, uriString: String): InstallLaunchResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return if (runCatching { context.startActivity(settingsIntent) }.isSuccess) {
                InstallLaunchResult.NeedsUnknownSourcesPermission
            } else {
                InstallLaunchResult.Failed("Enable 'Install unknown apps' for ${FluxProtocol.APP_BRAND} in Settings.")
            }
        }

        val resolvedUri = resolveInstallableApkUri(context, uriString)
            ?: return InstallLaunchResult.Failed("Update APK file not found — tap Check now to download again.")

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(resolvedUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri("APK", resolvedUri)
        }
        if (runCatching { context.startActivity(viewIntent) }.isSuccess) {
            return InstallLaunchResult.Launched
        }

        @Suppress("DEPRECATION")
        val legacyInstallIntent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
            data = resolvedUri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_RETURN_RESULT, false)
            clipData = ClipData.newRawUri("APK", resolvedUri)
        }
        if (runCatching { context.startActivity(legacyInstallIntent) }.isSuccess) {
            return InstallLaunchResult.Launched
        }

        return InstallLaunchResult.Failed("Could not open APK installer — open it from Downloads/kiraDrop.")
    }

    private fun resolveInstallableApkUri(context: Context, uriString: String): Uri? {
        val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
        val authority = "${context.packageName}.fileprovider"
        if (parsed != null && parsed.scheme == "content" && parsed.authority == authority) {
            return parsed
        }
        val latestLocalApk = listOf(
            File(context.filesDir, "updates"),
            File(context.cacheDir, "updates"),
        )
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) && it.length() > 0L }
            .maxByOrNull { it.lastModified() }
        if (latestLocalApk != null) {
            return runCatching { FileProvider.getUriForFile(context, authority, latestLocalApk) }.getOrNull()
        }
        return parsed
    }
}
