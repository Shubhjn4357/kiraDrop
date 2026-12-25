package com.example.core.files

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import java.io.File
import java.io.FileOutputStream

/**
 * Splits large queued files into numbered `.part001`, `.part002` chunks for flaky Wi-Fi hotspots
 * and rejoins selected `.part*` files back into the original file under Downloads/kiraDrop.
 */
object SplitFileHelper {

    fun splitQueuedItem(
        context: Context,
        item: QueuedItem,
        chunkSizeMb: Int,
    ): Result<List<QueuedItem>> = runCatching {
        val uriStr = item.uriString ?: error("Cannot split text item")
        val uri = Uri.parse(uriStr)
        val chunkBytes = chunkSizeMb.coerceAtLeast(1).toLong() * 1024L * 1024L
        if (item.sizeBytes <= chunkBytes) {
            return@runCatching listOf(item)
        }
        val dir = File(context.cacheDir, "split_parts").apply { mkdirs() }
        val buf = ByteArray(64 * 1024)
        val parts = mutableListOf<QueuedItem>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            var partIndex = 1
            var remainingInChunk = chunkBytes
            var outFile = File(dir, "${safeName(item.name)}.part${partIndex.toString().padStart(3, '0')}")
            var out = FileOutputStream(outFile)
            var partWritten = 0L
            try {
                while (true) {
                    val toRead = minOf(buf.size.toLong(), remainingInChunk).toInt()
                    val read = input.read(buf, 0, toRead)
                    if (read == -1) break
                    out.write(buf, 0, read)
                    partWritten += read
                    remainingInChunk -= read
                    if (remainingInChunk == 0L) {
                        out.flush()
                        out.close()
                        parts += fileToQueuedItem(context, outFile, partWritten)
                        partIndex++
                        remainingInChunk = chunkBytes
                        outFile = File(dir, "${safeName(item.name)}.part${partIndex.toString().padStart(3, '0')}")
                        out = FileOutputStream(outFile)
                        partWritten = 0L
                    }
                }
                out.flush()
                out.close()
                if (partWritten > 0L) {
                    parts += fileToQueuedItem(context, outFile, partWritten)
                } else {
                    outFile.delete()
                }
            } catch (e: Exception) {
                runCatching { out.close() }
                outFile.delete()
                throw e
            }
        } ?: error("Cannot read source file")
        parts
    }

    fun rejoinParts(
        context: Context,
        partUris: List<Uri>,
    ): Result<String> = runCatching {
        require(partUris.isNotEmpty()) { "Select at least two .part files to rejoin" }
        val resolved = partUris.map { uri ->
            val name = FileUtils.queryQueuedItem(context, uri)?.name ?: uri.lastPathSegment.orEmpty()
            name to uri
        }.sortedBy { it.first.lowercase() }

        val firstName = resolved.first().first
        val outputName = firstName
            .replace(Regex("\\.part\\d+$", RegexOption.IGNORE_CASE), "")
            .ifBlank { "rejoined_${System.currentTimeMillis()}" }

        val buf = ByteArray(64 * 1024)
        fun copyAll(out: java.io.OutputStream) {
            resolved.forEach { (_, uri) ->
                context.contentResolver.openInputStream(uri)?.use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                    }
                } ?: error("Cannot read part $uri")
            }
            out.flush()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, outputName)
                put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/kiraDrop/Rejoined")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create destination file")
            try {
                resolver.openOutputStream(target)?.use { copyAll(it) } ?: error("Could not write file")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(target, values, null, null)
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "kiraDrop/Rejoined").apply { mkdirs() }
            val dest = File(dir, outputName)
            FileOutputStream(dest).use { copyAll(it) }
        }
        outputName
    }

    private fun fileToQueuedItem(context: Context, file: File, size: Long): QueuedItem {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return QueuedItem(
            name = file.name,
            mimeType = "application/octet-stream",
            sizeBytes = size,
            kind = QueuedItemKind.FILE,
            uriString = uri.toString(),
        )
    }

    private fun safeName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }
}
