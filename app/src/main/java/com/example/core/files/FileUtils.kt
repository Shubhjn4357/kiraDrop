package com.example.core.files

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

object FileUtils {

    fun queryQueuedItem(context: Context, uri: Uri): QueuedItem? = runCatching {
        val resolver = context.contentResolver
        var name = "shared_file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        val mime = resolver.getType(uri) ?: guessMimeFromName(name)
        if (size < 0L) {
            resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length >= 0) size = afd.length
            }
        }
        QueuedItem(
            name = name,
            mimeType = mime,
            sizeBytes = size.coerceAtLeast(0L),
            kind = QueuedItemKind.FILE,
            uriString = uri.toString(),
        )
    }.getOrNull()

    fun guessMimeFromName(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4", "mkv", "mov", "webm" -> "video/mp4"
            "mp3", "m4a", "wav", "ogg", "flac" -> "audio/mpeg"
            "pdf" -> "application/pdf"
            "zip", "rar", "7z", "tar", "gz" -> "application/zip"
            "txt", "md", "log", "csv", "json", "xml", "kt", "py", "js" -> "text/plain"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    data class SavedFileResult(val uriString: String, val sha256: String, val bytesWritten: Long)

    fun saveIncomingStream(
        context: Context,
        fileName: String,
        mimeType: String,
        inputStream: InputStream,
        expectedBytes: Long,
        onProgress: (Long) -> Unit,
    ): SavedFileResult {
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "kiradrop_${System.currentTimeMillis()}" }
        val md = MessageDigest.getInstance("SHA-256")
        val dis = DigestInputStream(inputStream, md)
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var lastEmit = 0L

        fun copyWithProgress(out: java.io.OutputStream) {
            while (expectedBytes <= 0L || total < expectedBytes) {
                val toRead = if (expectedBytes > 0L) {
                    minOf(buffer.size.toLong(), expectedBytes - total).toInt()
                } else buffer.size
                if (toRead <= 0) break
                val read = dis.read(buffer, 0, toRead)
                if (read == -1) break
                out.write(buffer, 0, read)
                total += read
                val now = System.currentTimeMillis()
                if (now - lastEmit > 120L) {
                    onProgress(total)
                    lastEmit = now
                }
            }
            out.flush()
            onProgress(total)
        }

        val savedUri: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/kiraDrop")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore download entry")
            try {
                resolver.openOutputStream(uri)?.use { out -> copyWithProgress(out) }
                    ?: throw IllegalStateException("Could not open output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "kiraDrop").apply { mkdirs() }
            var dest = File(dir, safeName)
            if (dest.exists()) {
                val base = safeName.substringBeforeLast('.')
                val ext = safeName.substringAfterLast('.', "")
                dest = File(dir, "${base}_${System.currentTimeMillis()}" + if (ext.isNotEmpty()) ".$ext" else "")
            }
            FileOutputStream(dest).use { out -> copyWithProgress(out) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest).toString()
        }

        val shaHex = md.digest().joinToString("") { "%02x".format(it) }
        return SavedFileResult(uriString = savedUri, sha256 = shaHex, bytesWritten = total)
    }

    fun saveBitmapToCacheAndGetUri(context: Context, bitmap: Bitmap, prefix: String = "fluxdrop_ai"): Uri {
        val dir = File(context.cacheDir, "ai_exports").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun saveBytesToCacheAndGetUri(context: Context, bytes: ByteArray, fileName: String): Uri {
        val dir = File(context.cacheDir, "ai_exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun readTextPreview(context: Context, uriString: String, maxChars: Int = 4000): String? = runCatching {
        val uri = Uri.parse(uriString)
        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            val buf = CharArray(maxChars)
            val count = reader.read(buf, 0, maxChars)
            if (count > 0) String(buf, 0, count) else null
        }
    }.getOrNull()

    fun shareToOtherApps(context: Context, uriString: String, mimeType: String, title: String = "Share via") {
        runCatching {
            val uri = Uri.parse(uriString)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { "*/*" }
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun shareTextToOtherApps(context: Context, text: String, title: String = "Share text via") {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun shareMultipleToOtherApps(
        context: Context,
        uris: List<Uri>,
        mimeType: String = "*/*",
        title: String = "Share via Quick Share / Nearby",
    ) {
        if (uris.isEmpty()) return
        runCatching {
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType.ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun openWithOtherApp(context: Context, uriString: String, mimeType: String): Boolean = runCatching {
        val uri = Uri.parse(uriString)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
