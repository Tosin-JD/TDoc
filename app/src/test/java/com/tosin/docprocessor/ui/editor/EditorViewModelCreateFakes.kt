package com.tosin.docprocessor.ui.editor

import android.net.Uri
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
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
 * Fakes for the EditorViewModel create/template suites: a repository that
 * records create calls, a DAO that records inserts, and a template provider
 * with a single resume template.
 */
internal class CreateFakeDocumentRepository(
    private val createError: Throwable? = null
) : DocumentRepository {
    var createCalled = false
    var createCalls = 0
    var readCalls = 0
    var templateCreateCalls = 0
    var lastTemplate: DocumentTemplate? = null

    override suspend fun createNewDocument(uri: Uri) {
        createCalled = true
        createCalls++
        createError?.let { throw it }
    }

    override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) {
        createCalled = true
        templateCreateCalls++
        lastTemplate = template
        createError?.let { throw it }
    }

    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        readCalls++
        val block = BlockNode.Paragraph(listOf(InlineNode.Text("Hello")))
        return ParseResult(
            document = ParsedDocument(
                blocks = listOf(block),
                sourceFormat = SourceFormat.DOCX
            ),
            content = listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("Hello")))
            ),
            sourceMimeType = MimeTypes.DOCX
        )
    }

    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit

    override suspend fun getFileName(uri: Uri): String = "New.docx"

    override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()

    override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()

    override suspend fun parseDocument(filePath: String): DocumentData =
        error("Not used in this test")
}

internal class CreateFakeTemplateProvider : TemplateProvider {
    private val templates = listOf(
        DocumentTemplate(
            id = "resume-docx",
            name = "Resume",
            description = "One-page resume",
            category = "Resumes",
            mimeType = MimeTypes.DOCX,
            assetPath = "templates/resume.docx",
            suggestedFileName = "Resume.docx"
        )
    )

    override fun listTemplates(): List<DocumentTemplate> = templates
}

internal class CreateFakeRecentFileDao : RecentFileDao {
    val inserted = mutableListOf<RecentFile>()

    override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())

    override suspend fun insertFile(file: RecentFile) {
        inserted.add(file)
    }

    override suspend fun updateFile(oldUri: String, file: RecentFile) {
        inserted.removeAll { it.uri == oldUri || it.uri == file.uri }
        inserted.add(file)
    }

    override suspend fun deleteFile(uri: String) = Unit

    override suspend fun pruneOldFiles(): Int = 0
}
