package com.example.core.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packages a user-selected SAF folder tree into a compressed ZIP archive with zero extra dependencies.
 */
object FolderZipHelper {

    fun zipFolderTree(context: Context, treeUri: Uri): QueuedItem? = runCatching {
        val resolver = context.contentResolver
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        var folderName = "folder"
        resolver.query(rootDocUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() }?.let { folderName = it }
        }
        val safeName = folderName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outDir = File(context.cacheDir, "folder_zips").apply { mkdirs() }
        val zipFile = File(outDir, "${safeName}_${System.currentTimeMillis() % 10000}.zip")
        var fileCount = 0

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            fileCount = addChildrenRecursively(context, treeUri, rootDocId, "", zos)
        }

        if (fileCount == 0 || !zipFile.exists()) {
            zipFile.delete()
            return@runCatching null
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zipFile)
        QueuedItem(
            name = "${safeName}.zip",
            mimeType = "application/zip",
            sizeBytes = zipFile.length(),
            kind = QueuedItemKind.FILE,
            uriString = uri.toString(),
        )
    }.getOrNull()

    private fun addChildrenRecursively(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        relativePrefix: String,
        zos: ZipOutputStream,
    ): Int {
        val resolver = context.contentResolver
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        var count = 0
        val buffer = ByteArray(64 * 1024)
        resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val docId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: "item"
                val mime = cursor.getString(2).orEmpty()
                val entryPath = if (relativePrefix.isEmpty()) name else "$relativePrefix/$name"
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    count += addChildrenRecursively(context, treeUri, docId, entryPath, zos)
                } else {
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    runCatching {
                        resolver.openInputStream(fileUri)?.use { input ->
                            zos.putNextEntry(ZipEntry(entryPath))
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                zos.write(buffer, 0, read)
                            }
                            zos.closeEntry()
                            count++
                        }
                    }
                }
            }
        }
        return count
    }
}
