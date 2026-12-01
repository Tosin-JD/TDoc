package com.tosin.docprocessor.testing

import android.net.Uri
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.data.repository.DocumentRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.util.concurrent.ConcurrentHashMap

/**
 * Fake repository backed by an in-memory URI → bytes map. Saves go through the
 * production [LegacyElementAdapter] so the bytes reflect real editor state.
 */
class InMemoryDocumentRepository : DocumentRepository {
    data class StoredFile(
        val fileName: String,
        val mimeType: String,
        val bytes: ByteArray
    )

    private val files = ConcurrentHashMap<String, StoredFile>()
    private val adapter = LegacyElementAdapter()

    val saveCalls = mutableListOf<Uri>()
    val createInTreeCalls = mutableListOf<Triple<Uri, String, String>>()
    val copyCalls = mutableListOf<Pair<Uri, Uri>>()
    val renameCalls = mutableListOf<Pair<Uri, String>>()
    val moveCalls = mutableListOf<Pair<Uri, Uri>>()

    fun writeBytes(uri: Uri, fileName: String, mimeType: String, bytes: ByteArray) {
        files[uri.toString()] = StoredFile(fileName, mimeType, bytes)
    }

    fun bytesFor(uri: Uri): ByteArray? = files[uri.toString()]?.bytes

    fun decoded(uri: Uri): List<DocumentElement> = bytesFor(uri)?.let(EditorDocumentBytes::decode)
        ?: emptyList()

    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        val stored = files[uri.toString()]
            ?: throw IllegalArgumentException("No in-memory document for $uri")
        return ParseResult(
            document = ParsedDocument(sourceFormat = SourceFormat.DOCX),
            content = EditorDocumentBytes.decode(stored.bytes),
            sourceMimeType = stored.mimeType,
            readOnly = false
        )
    }

    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
        val previous = files[uri.toString()]
        writeBytes(
            uri,
            previous?.fileName ?: uri.lastPathSegment.orEmpty(),
            previous?.mimeType ?: MimeTypes.DOCX,
            EditorDocumentBytes.encode(adapter.adapt(document))
        )
        saveCalls += uri
    }

    override suspend fun getFileName(uri: Uri): String =
        files[uri.toString()]?.fileName ?: uri.lastPathSegment.orEmpty()

    override suspend fun getMimeType(uri: Uri): String? =
        files[uri.toString()]?.mimeType ?: MimeTypes.DOCX

    override suspend fun getFileSize(uri: Uri): Long =
        files[uri.toString()]?.bytes?.size?.toLong() ?: 0L

    override fun loadDocument(filePath: String): Flow<DocumentData> = flowOf(DocumentData())

    override fun saveDocument(document: DocumentData): Flow<Unit> = flowOf(Unit)

    override suspend fun parseDocument(filePath: String): DocumentData = DocumentData()

    override suspend fun createNewDocument(uri: Uri) {
        writeBytes(uri, uri.lastPathSegment.orEmpty(), MimeTypes.DOCX, ByteArray(0))
    }

    override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) =
        createNewDocument(uri)

    override suspend fun renameDocument(uri: Uri, newName: String): Uri {
        renameCalls += uri to newName
        val stored = files[uri.toString()] ?: error("No in-memory document for $uri")
        val renamed = childUri(uri, newName)
        files.remove(uri.toString())
        writeBytes(renamed, newName, stored.mimeType, stored.bytes)
        return renamed
    }

    override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri {
        moveCalls += uri to destinationTreeUri
        val stored = files[uri.toString()] ?: error("No in-memory document for $uri")
        val moved = childUri(destinationTreeUri, stored.fileName)
        files.remove(uri.toString())
        writeBytes(moved, stored.fileName, stored.mimeType, stored.bytes)
        return moved
    }

    override suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? {
        val uri = childUri(treeUri, displayName)
        createInTreeCalls += Triple(treeUri, displayName, mimeType)
        writeBytes(uri, displayName, mimeType, ByteArray(0))
        return uri
    }

    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long {
        val bytes = files[sourceUri.toString()]?.bytes ?: error("No bytes for $sourceUri")
        val stored = files[sourceUri.toString()]!!
        writeBytes(destUri, stored.fileName, stored.mimeType, bytes)
        copyCalls += sourceUri to destUri
        return bytes.size.toLong()
    }

    private fun childUri(parent: Uri, displayName: String): Uri =
        Uri.parse("${parent.toString().trimEnd('/')}/$displayName")
}
