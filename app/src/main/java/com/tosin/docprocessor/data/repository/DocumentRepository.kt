package com.tosin.docprocessor.data.repository

import android.net.Uri
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.AtomicWritePolicy
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentTemplate
import kotlinx.coroutines.flow.Flow

interface DocumentRepository {
    suspend fun readDocumentFromUri(uri: Uri): ParseResult
    suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument)

    /**
     * Same write as [saveDocumentToUri], plus whether the provider allowed an
     * atomic sibling swap or only a direct in-place write (WF-A27).
     */
    suspend fun saveDocumentToUriReporting(
        uri: Uri,
        document: ParsedDocument
    ): AtomicWritePolicy.Report {
        saveDocumentToUri(uri, document)
        return AtomicWritePolicy.Report(AtomicWritePolicy.Strategy.TRUNCATE_IN_PLACE)
    }

    suspend fun getFileName(uri: Uri): String

    /** Provider-reported MIME type; null when the provider can't say. */
    suspend fun getMimeType(uri: Uri): String? = null

    /** Best-effort file size in bytes; 0 when the provider can't report one. */
    suspend fun getFileSize(uri: Uri): Long = 0L
    fun loadDocument(filePath: String): Flow<DocumentData> =
        throw UnsupportedOperationException(
            "Legacy flat document loading was removed; use readDocumentFromUri."
        )
    fun saveDocument(document: DocumentData): Flow<Unit> =
        throw UnsupportedOperationException(
            "Legacy flat document saving was removed; use saveDocumentToUri."
        )
    suspend fun parseDocument(filePath: String): DocumentData
    suspend fun createNewDocument(uri: Uri)
    suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate)

    /**
     * SAF rename (WF-A21). Returns the (possibly new) document URI. Throws
     * [UnsupportedOperationException] when the provider cannot rename.
     */
    suspend fun renameDocument(uri: Uri, newName: String): Uri =
        throw UnsupportedOperationException("Rename is not supported")

    /** Deletes a provider document; false means the provider declined the operation. */
    suspend fun deleteDocument(uri: Uri): Boolean =
        throw UnsupportedOperationException("Delete is not supported")

    /**
     * SAF move into the folder identified by [destinationTreeUri] (WF-A23).
     * Returns the document's URI at its new location.
     */
    suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri =
        throw UnsupportedOperationException("Move is not supported")

    /**
     * Creates an empty document inside a picked SAF tree (WF-A24 export
     * destination). Returns the new document URI, or null when the provider
     * refuses the requested MIME/name combination.
     */
    suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? = null

    /**
     * Streams [sourceUri] bytes verbatim into [destUri] (WF-A22 copy, WF-A24
     * same-format export). Returns the number of bytes written.
     */
    suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long =
        throw UnsupportedOperationException("Copy is not supported")
}
