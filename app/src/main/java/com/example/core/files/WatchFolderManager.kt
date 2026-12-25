package com.example.core.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.core.model.QueuedItem
import com.example.core.model.QueuedItemKind

/**
 * Inspects a user-selected persistable SAF folder for newly added files without
 * requiring broad storage permissions.
 */
object WatchFolderManager {

    data class FoundFile(
        val key: String,
        val item: QueuedItem,
    )

    fun scanNewFiles(
        context: Context,
        treeUriString: String,
        seenKeys: Set<String>,
    ): List<FoundFile> = runCatching {
        if (treeUriString.isBlank()) return@runCatching emptyList()
        val treeUri = Uri.parse(treeUriString)
        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val out = mutableListOf<FoundFile>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
            val idIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = c.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            while (c.moveToNext()) {
                val mime = if (mimeIdx >= 0) c.getString(mimeIdx).orEmpty() else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val docId = if (idIdx >= 0) c.getString(idIdx).orEmpty() else continue
                val name = if (nameIdx >= 0) c.getString(nameIdx).orEmpty() else "file"
                val size = if (sizeIdx >= 0) c.getLong(sizeIdx) else 0L
                val mod = if (modIdx >= 0) c.getLong(modIdx) else 0L
                val key = "$docId:$size:$mod"
                if (key in seenKeys || size <= 0L) continue
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                out += FoundFile(
                    key = key,
                    item = QueuedItem(
                        name = name,
                        mimeType = mime.ifBlank { "application/octet-stream" },
                        sizeBytes = size,
                        kind = QueuedItemKind.FILE,
                        uriString = docUri.toString(),
                    ),
                )
            }
        }
        out
    }.getOrDefault(emptyList())
}
