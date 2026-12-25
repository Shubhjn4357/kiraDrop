package com.example.core.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ZipEntryInfo(
    val name: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
)

/**
 * Zero-dependency on-device tools for image optimization (EXIF stripping),
 * merging images into a PDF, and inspecting/extracting ZIP archives safely.
 */
object MediaAndArchiveTools {

    fun compressImageAndStripExif(
        context: Context,
        item: QueuedItem,
        maxDimension: Int = 1920,
        jpegQuality: Int = 82,
    ): Result<QueuedItem> = runCatching {
        val uri = Uri.parse(requireNotNull(item.uriString) { "No URI for image" })
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        require(origW > 0 && origH > 0) { "Unable to decode image dimensions" }

        var sample = 1
        while (origW / (sample * 2) >= maxDimension || origH / (sample * 2) >= maxDimension) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Failed to decode image")

        val scale = minOf(1f, maxDimension.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
        val finalBitmap = if (scale < 0.99f) {
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val outDir = File(context.cacheDir, "optimized").apply { mkdirs() }
        val baseName = item.name.substringBeforeLast('.').ifBlank { "image" }
        val outFile = File(outDir, "${baseName}_clean_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(outFile).use { fos ->
            // Re-encoding bitmap strips all EXIF, GPS, and camera metadata.
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(40, 95), fos)
        }
        finalBitmap.recycle()

        QueuedItem(
            name = "${baseName}_clean.jpg",
            mimeType = "image/jpeg",
            sizeBytes = outFile.length(),
            kind = QueuedItemKind.FILE,
            uriString = Uri.fromFile(outFile).toString(),
        )
    }

    fun mergeImagesToPdf(
        context: Context,
        images: List<QueuedItem>,
        outputName: String = "kiraDrop_images.pdf",
    ): Result<QueuedItem> = runCatching {
        require(images.isNotEmpty()) { "Select at least one image" }
        val doc = PdfDocument()
        try {
            var added = 0
            images.forEach { item ->
                val uriStr = item.uriString ?: return@forEach
                val uri = Uri.parse(uriStr)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@forEach
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) {
                    sample *= 2
                }
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@forEach

                val pageWidth = 595 // A4 points
                val pageHeight = 842
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, added + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 24f
                val availW = pageWidth - margin * 2
                val availH = pageHeight - margin * 2
                val ratio = minOf(availW / bmp.width.toFloat(), availH / bmp.height.toFloat())
                val drawW = (bmp.width * ratio).toInt()
                val drawH = (bmp.height * ratio).toInt()
                val left = ((pageWidth - drawW) / 2)
                val top = ((pageHeight - drawH) / 2)
                val scaled = Bitmap.createScaledBitmap(bmp, drawW.coerceAtLeast(1), drawH.coerceAtLeast(1), true)
                canvas.drawBitmap(scaled, left.toFloat(), top.toFloat(), null)
                if (scaled !== bmp) scaled.recycle()
                bmp.recycle()
                doc.finishPage(page)
                added++
            }
            require(added > 0) { "No readable images found" }

            val outDir = File(context.cacheDir, "generated_pdfs").apply { mkdirs() }
            val safeName = outputName.replace(Regex("[^A-Za-z0-9._-]"), "_").let {
                if (it.lowercase().endsWith(".pdf")) it else "$it.pdf"
            }
            val outFile = File(outDir, safeName)
            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }

            QueuedItem(
                name = safeName,
                mimeType = "application/pdf",
                sizeBytes = outFile.length(),
                kind = QueuedItemKind.FILE,
                uriString = Uri.fromFile(outFile).toString(),
            )
        } finally {
            doc.close()
        }
    }

    fun listZipEntries(context: Context, uriString: String, maxEntries: Int = 80): List<ZipEntryInfo> {
        val entries = mutableListOf<ZipEntryInfo>()
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null && entries.size < maxEntries) {
                        entries += ZipEntryInfo(
                            name = entry.name,
                            sizeBytes = entry.size.coerceAtLeast(0L),
                            isDirectory = entry.isDirectory,
                        )
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }
        }
        return entries
    }

    fun extractZipToCache(context: Context, uriString: String, archiveTitle: String): Result<File> = runCatching {
        val uri = Uri.parse(uriString)
        val baseName = archiveTitle.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "archive" }
        val targetDir = File(context.cacheDir, "extracted/${baseName}_${System.currentTimeMillis() % 100000}").apply {
            mkdirs()
        }
        val canonicalTarget = targetDir.canonicalPath + File.separator
        var extractedCount = 0
        var totalWritten = 0L
        val maxTotalBytes = 150L * 1024L * 1024L // 150 MB safety cap

        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zis ->
                val buffer = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                while (entry != null && extractedCount < 200) {
                    val outFile = File(targetDir, entry.name)
                    // Protect against Zip Slip path traversal
                    if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                        zis.closeEntry()
                        entry = zis.nextEntry
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                totalWritten += read
                                require(totalWritten <= maxTotalBytes) { "Archive exceeds 150 MB extraction limit" }
                                fos.write(buffer, 0, read)
                            }
                        }
                        extractedCount++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: error("Could not open archive")
        require(extractedCount > 0) { "No extractable files inside archive" }
        targetDir
    }

    fun displayNameForUri(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull().orEmpty().ifBlank { "file" }
}
