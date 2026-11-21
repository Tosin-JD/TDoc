package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import android.net.Uri
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Covers the open, save and close paths delegated to the document lifecycle component. */
@OptIn(ExperimentalCoroutinesApi::class)
class DocumentLifecycleTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `onFilePicked and closeDocument manage open document state`() = runBlocking {
        val viewModel = createViewModel()
        val uri = FakeUri("content://test/doc.docx")

        viewModel.onFilePicked(uri)
        awaitCondition { viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading }

        assertEquals(uri, viewModel.currentDocumentUri.value)
        assertEquals("doc.docx", viewModel.uiState.value.documentData?.filename)
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)

        viewModel.closeDocument()

        assertTrue(viewModel.documentElements.isEmpty())
        assertNull(viewModel.currentDocumentUri.value)
        assertNull(viewModel.uiState.value.documentData)
        assertFalse(viewModel.uiState.value.canUndo)
    }

    @Test
    fun `saveCurrentFile writes the open document and clears dirty state`() = runBlocking {
        val repository = FakeLifecycleRepository()
        val viewModel = createViewModel(repository)
        val uri = FakeUri("content://test/doc.docx")

        viewModel.onFilePicked(uri)
        awaitCondition { viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading }

        viewModel.saveCurrentFile()
        awaitCondition { repository.saveCalls == 1 && !viewModel.uiState.value.isSaving }

        assertEquals(uri.toString(), repository.savedUris.single())
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
    }

    private fun createViewModel(
        repository: DocumentRepository = FakeLifecycleRepository()
    ) = EditorViewModel(
        repository,
        FakeRecentFileDao(),
        LegacyDocumentExportAdapter(),
        FakeTemplateProvider(),
        HomePreferences(FakeSharedPreferences())
    )

    private fun awaitCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }

    /** Records save calls while returning a small openable document for lifecycle tests. */
    private class FakeLifecycleRepository : DocumentRepository {
        var saveCalls = 0
        val savedUris = mutableListOf<String>()

        override suspend fun readDocumentFromUri(uri: Uri) = ParseResult(
            document = ParsedDocument(sourceFormat = SourceFormat.DOCX),
            content = listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("Hello")))
            ),
            sourceMimeType = MimeTypes.DOCX
        )

        override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) {
            saveCalls++
            savedUris += uri.toString()
        }

        override suspend fun getFileName(uri: Uri): String = "doc.docx"

        override fun loadDocument(filePath: String) = emptyFlow<DocumentData>()

        override fun saveDocument(document: DocumentData) = emptyFlow<Unit>()

        override suspend fun parseDocument(filePath: String): DocumentData = error("Not used")

        override suspend fun createNewDocument(uri: Uri) = Unit

        override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) = Unit
    }

    /** Discards recents writes because lifecycle tests do not assert on them. */
    private class FakeRecentFileDao : RecentFileDao {
        override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())

        override suspend fun insertFile(file: RecentFile) = Unit

        override suspend fun updateFile(oldUri: String, file: RecentFile) = Unit

        override suspend fun deleteFile(uri: String) = Unit

        override suspend fun pruneOldFiles(): Int = 0
    }

    /** Reports an empty template catalog for lifecycle tests. */
    private class FakeTemplateProvider : TemplateProvider {
        override fun listTemplates(): List<DocumentTemplate> = emptyList()
    }
}
