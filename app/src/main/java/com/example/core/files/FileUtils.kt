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
    data class ChunkResult(val totalReceived: Long, val finalized: SavedFileResult?)

    fun categorySubfolder(mimeType: String, fileName: String): String {
        val m = mimeType.lowercase()
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return when {
            m.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") -> "Photos"
            m.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> "Videos"
            m.startsWith("audio/") || ext in setOf("mp3", "m4a", "wav", "ogg", "flac") -> "Audio"
            ext == "apk" || m == "application/vnd.android.package-archive" -> "APKs"
            ext in setOf("zip", "rar", "7z", "tar", "gz") -> "Archives"
            m.startsWith("text/") || ext in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv") -> "Docs"
            else -> ""
        }
    }

    fun cleanupTempZips(context: Context): Long {
        var freed = 0L
        listOf("folder_zips", "partial_uploads").forEach { name ->
            val dir = File(context.cacheDir, name)
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        val len = file.length()
                        if (file.delete()) freed += len
                    }
                }
            }
        }
        return freed
    }

    fun saveIncomingStream(
        context: Context,
        fileName: String,
        mimeType: String,
        inputStream: InputStream,
        expectedBytes: Long,
        customTreeUri: String = "",
        subfolder: String? = null,
        saveMediaToGallery: Boolean = true,
        onProgress: (Long) -> Unit,
    ): SavedFileResult {
        val safeName = fileName.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "kiradrop_${System.currentTimeMillis()}" }
        val resolvedSubfolder = (subfolder ?: categorySubfolder(mimeType, safeName))
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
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

        // Try user-chosen persistable SAF folder first (creating/reusing auto-sort subfolder when set)
        if (customTreeUri.isNotBlank()) {
            val safSaved = runCatching {
                val tree = Uri.parse(customTreeUri)
                val rootId = android.provider.DocumentsContract.getTreeDocumentId(tree)
                val rootDoc = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
                val targetDoc = if (resolvedSubfolder.isNotEmpty()) {
                    findOrCreateSafSubfolder(context, tree, rootId, rootDoc, resolvedSubfolder) ?: rootDoc
                } else {
                    rootDoc
                }
                val docUri = android.provider.DocumentsContract.createDocument(
                    context.contentResolver,
                    targetDoc,
                    mimeType.ifBlank { "application/octet-stream" },
                    safeName,
                ) ?: return@runCatching null
                context.contentResolver.openOutputStream(docUri)?.use { out -> copyWithProgress(out) }
                    ?: run {
                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, docUri)
                        return@runCatching null
                    }
                docUri.toString()
            }.getOrNull()
            if (safSaved != null) {
                val shaHex = md.digest().joinToString("") { "%02x".format(it) }
                return SavedFileResult(uriString = safSaved, sha256 = shaHex, bytesWritten = total)
            }
            // Fall through to standard MediaStore storage if SAF permission expired or disk unavailable
        }

        val savedUri: String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val lowerMime = mimeType.lowercase()
            val isImage = lowerMime.startsWith("image/")
            val isVideo = lowerMime.startsWith("video/")
            val collectionUri: Uri
            val relPath: String
            val pendingColumn: String
            val nameColumn: String
            val mimeColumn: String
            if (saveMediaToGallery && isImage) {
                collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                relPath = if (resolvedSubfolder.isNotEmpty()) "${Environment.DIRECTORY_PICTURES}/kiraDrop/$resolvedSubfolder"
                else "${Environment.DIRECTORY_PICTURES}/kiraDrop"
                pendingColumn = MediaStore.Images.Media.IS_PENDING
                nameColumn = MediaStore.Images.Media.DISPLAY_NAME
                mimeColumn = MediaStore.Images.Media.MIME_TYPE
            } else if (saveMediaToGallery && isVideo) {
                collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                relPath = if (resolvedSubfolder.isNotEmpty()) "${Environment.DIRECTORY_MOVIES}/kiraDrop/$resolvedSubfolder"
                else "${Environment.DIRECTORY_MOVIES}/kiraDrop"
                pendingColumn = MediaStore.Video.Media.IS_PENDING
                nameColumn = MediaStore.Video.Media.DISPLAY_NAME
                mimeColumn = MediaStore.Video.Media.MIME_TYPE
            } else {
                collectionUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI
                relPath = if (resolvedSubfolder.isNotEmpty()) "${Environment.DIRECTORY_DOWNLOADS}/kiraDrop/$resolvedSubfolder"
                else "${Environment.DIRECTORY_DOWNLOADS}/kiraDrop"
                pendingColumn = MediaStore.Downloads.IS_PENDING
                nameColumn = MediaStore.Downloads.DISPLAY_NAME
                mimeColumn = MediaStore.Downloads.MIME_TYPE
            }
            val values = ContentValues().apply {
                put(nameColumn, safeName)
                put(mimeColumn, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(pendingColumn, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(collectionUri, values)
                ?: throw IllegalStateException("Could not create MediaStore entry")
            try {
                resolver.openOutputStream(uri)?.use { out -> copyWithProgress(out) }
                    ?: throw IllegalStateException("Could not open output stream")
                values.clear()
                values.put(pendingColumn, 0)
                resolver.update(uri, values, null, null)
                uri.toString()
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val base = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "kiraDrop")
            val dir = (if (resolvedSubfolder.isNotEmpty()) File(base, resolvedSubfolder) else base).apply { mkdirs() }
            var dest = File(dir, safeName)
            if (dest.exists()) {
                val stem = safeName.substringBeforeLast('.')
                val ext = safeName.substringAfterLast('.', "")
                dest = File(dir, "${stem}_${System.currentTimeMillis()}" + if (ext.isNotEmpty()) ".$ext" else "")
            }
            FileOutputStream(dest).use { out -> copyWithProgress(out) }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest).toString()
        }

        val shaHex = md.digest().joinToString("") { "%02x".format(it) }
        return SavedFileResult(uriString = savedUri, sha256 = shaHex, bytesWritten = total)
    }

    /**
     * Stages a resumable byte-range chunk in cacheDir/partial_uploads and finalizes into Downloads/kiraDrop
     * once offset + written reaches totalSize.
     */
    private fun findOrCreateSafSubfolder(
        context: Context,
        tree: Uri,
        parentDocId: String,
        parentDocUri: Uri,
        subfolderName: String,
    ): Uri? = runCatching {
        val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val name = cursor.getString(1)
                val mime = cursor.getString(2)
                if (mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR &&
                    name.equals(subfolderName, ignoreCase = true)
                ) {
                    return@runCatching android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, id)
                }
            }
        }
        android.provider.DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            android.provider.DocumentsContract.Document.MIME_TYPE_DIR,
            subfolderName,
        )
    }.getOrNull()

    fun saveResumableChunk(
        context: Context,
        chunkKey: String,
        fileName: String,
        mimeType: String,
        inputStream: InputStream,
        offset: Long,
        chunkLength: Long,
        totalSize: Long,
        customTreeUri: String = "",
        subfolder: String? = null,
        saveMediaToGallery: Boolean = true,
        onProgress: (Long) -> Unit,
    ): ChunkResult {
        val stagingDir = File(context.cacheDir, "partial_uploads").apply { mkdirs() }
        val safeKey = chunkKey.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val partFile = File(stagingDir, "$safeKey.part")
        var written = 0L
        val buffer = ByteArray(64 * 1024)
        java.io.RandomAccessFile(partFile, "rw").use { raf ->
            raf.seek(offset.coerceAtLeast(0L))
            while (chunkLength <= 0L || written < chunkLength) {
                val toRead = if (chunkLength > 0L) minOf(buffer.size.toLong(), chunkLength - written).toInt() else buffer.size
                if (toRead <= 0) break
                val read = inputStream.read(buffer, 0, toRead)
                if (read == -1) break
                raf.write(buffer, 0, read)
                written += read
                onProgress(offset + written)
            }
        }
        val receivedSoFar = maxOf(partFile.length(), offset + written)
        return if (totalSize > 0L && receivedSoFar >= totalSize) {
            val saved = java.io.FileInputStream(partFile).use { fis ->
                saveIncomingStream(
                    context = context,
                    fileName = fileName,
                    mimeType = mimeType,
                    inputStream = fis,
                    expectedBytes = totalSize,
                    customTreeUri = customTreeUri,
                    subfolder = subfolder,
                    saveMediaToGallery = saveMediaToGallery,
                ) { }
            }
            partFile.delete()
            ChunkResult(totalReceived = totalSize, finalized = saved)
        } else {
            ChunkResult(totalReceived = receivedSoFar, finalized = null)
        }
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
