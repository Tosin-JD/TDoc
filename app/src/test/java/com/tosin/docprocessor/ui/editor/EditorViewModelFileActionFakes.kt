package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import android.net.Uri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow

/**
 * Fakes for the EditorViewModel file-action suites: a repository recording
 * rename/move/copy/save calls and a DAO recording recent-file inserts/updates.
 */
internal class FileActionFakeDocumentRepository(
    private val readOnly: Boolean = false
) : DocumentRepository {
    var renameCalls = 0
    var moveCalls = 0
    var copyCalls = 0
    var renamedFrom: String? = null
    var renamedTo: String? = null
    var movedToTree: String? = null
    var copiedFrom: String? = null
    var saveError: Throwable? = null
    var saveCalls = 0
    var saveHook: (suspend () -> Unit)? = null
    val savedUris = mutableListOf<String>()
    val savedDocuments = mutableListOf<ParsedDocument>()

    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        return ParseResult(
            document = ParsedDocument(
                blocks = emptyList(),
                sourceFormat = SourceFormat.DOCX
            ),
            content = listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("Hello")))
            ),
            sourceMimeType = MimeTypes.DOCX,
            readOnly = readOnly
        )
    }

    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
        saveCalls++
        saveHook?.invoke()
        saveError?.let { throw it }
        savedUris += uri.toString()
        savedDocuments += document
    }

    override suspend fun getFileName(uri: Uri): String =
        when (uri.toString()) {
            "content://test/doc.docx" -> "doc.docx"
            "content://test/new/out.odt" -> "out.odt"
            "content://test/copy/Copy of doc.docx" -> "Copy of doc.docx"
            else -> uri.toString().substringAfterLast('/')
        }

    override suspend fun getMimeType(uri: Uri): String? = null

    override suspend fun getFileSize(uri: Uri): Long = 0L

    override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()

    override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()

    override suspend fun parseDocument(filePath: String): DocumentData =
        error("Not used in this test")

    override suspend fun createNewDocument(uri: Uri) = Unit

    override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) = Unit

    override suspend fun renameDocument(uri: Uri, newName: String): Uri {
        renameCalls++
        renamedFrom = uri.toString()
        renamedTo = newName
        return FakeUri("content://test/renamed/$newName")
    }

    override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri {
        moveCalls++
        movedToTree = destinationTreeUri.toString()
        return FakeUri("content://test/moved/moved.docx")
    }

    override suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? = FakeUri("content://tree/new/$displayName")

    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long {
        copyCalls++
        copiedFrom = sourceUri.toString()
        return 10L
    }
}

internal class FileActionFakeRecentFileDao : RecentFileDao {
    val inserted = mutableListOf<RecentFile>()
    val updated = mutableListOf<Pair<String, RecentFile>>()

    override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())

    override suspend fun insertFile(file: RecentFile) {
        inserted.add(file)
    }

    override suspend fun updateFile(oldUri: String, file: RecentFile) {
        updated += oldUri to file
    }

    override suspend fun deleteFile(uri: String) = Unit

    override suspend fun pruneOldFiles(): Int = 0
}

internal fun fileActionViewModel(
    repository: DocumentRepository,
    dao: RecentFileDao,
    homePreferences: HomePreferences = HomePreferences(
        com.tosin.docprocessor.testing.FakeSharedPreferences()
    )
) = EditorViewModel(repository, dao, LegacyDocumentExportAdapter(), FakeTemplateProvider(), homePreferences)
