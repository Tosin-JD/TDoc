package com.tosin.docprocessor.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.tosin.docprocessor.domain.browser.BrowserEntry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * SAF folder enumeration via `DocumentsContract` child-document queries
 * (WF-A20). Works for any provider the system tree picker exposes — internal
 * storage, SD card, OTG, and cloud providers alike.
 */
class DocumentBrowserRepositoryImpl @Inject constructor(
    @param:ApplicationContext private val context: Context
) : DocumentBrowserRepository {

    override fun browseChildren(treeUri: Uri, directoryDocumentId: String): List<BrowserEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, directoryDocumentId
        )
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            OpenableColumns.SIZE
        )
        val entries = mutableListOf<BrowserEntry>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val modifiedIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(idIndex)
                val mimeType = if (mimeIndex >= 0 && !cursor.isNull(mimeIndex)) {
                    cursor.getString(mimeIndex)
                } else {
                    ""
                }
                val isDirectory = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
                entries += BrowserEntry(
                    name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        cursor.getString(nameIndex)
                    } else {
                        documentId
                    },
                    documentId = documentId,
                    documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                        .toString(),
                    mimeType = mimeType,
                    isDirectory = isDirectory,
                    sizeBytes = if (!isDirectory && sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        cursor.getLong(sizeIndex).takeIf { it >= 0 }
                    } else {
                        null
                    },
                    lastModified = if (modifiedIndex >= 0 && !cursor.isNull(modifiedIndex)) {
                        cursor.getLong(modifiedIndex).takeIf { it >= 0 }
                    } else {
                        null
                    }
                )
            }
        }
        return entries
    }

    override fun resolveTreeDisplayName(treeUri: Uri): String? {
        val rootId = DocumentsContract.getDocumentId(treeUri) ?: return null
        val documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId)
        return runCatching {
            context.contentResolver.query(
                documentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}
