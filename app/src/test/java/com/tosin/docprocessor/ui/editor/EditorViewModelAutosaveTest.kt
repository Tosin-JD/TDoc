package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import android.net.Uri
import com.tosin.docprocessor.data.draft.DraftRepository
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
import com.tosin.docprocessor.domain.editor.AutosavePolicy
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.testing.FakeSharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelAutosaveTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val eventsSubscribed = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun CoroutineScope.collectEvents(
        viewModel: EditorViewModel
    ): Pair<MutableList<String>, Job> {
        eventsSubscribed.set(false)
        val events = java.util.concurrent.CopyOnWriteArrayList<String>()
        val job = launch(Dispatchers.Default) {
            viewModel.events
                .onSubscription { eventsSubscribed.set(true) }
                .collect { events.add(it) }
        }
        return events to job
    }

    private fun createViewModel(
        repository: DocumentRepository,
        drafts: DraftRepository = FakeDraftRepository()
    ): EditorViewModel {
        val viewModel = EditorViewModel(
            repository,
            FakeRecentFileDao(),
            LegacyDocumentExportAdapter(),
            FakeTemplateProvider(),
            HomePreferences(FakeSharedPreferences()),
            drafts
        )
        viewModel.autosaveDebounceMs = 80
        return viewModel
    }

    private fun openDocument(viewModel: EditorViewModel) {
        viewModel.onFilePicked(FakeUri("content://test/doc.docx"))
        // Wait for the whole load to finish: applyParseResult keeps writing
        // _uiState after documentElements is populated, and those writes can
        // overwrite concurrent edits under Dispatchers.Unconfined.
        awaitCondition {
            viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading
        }
    }

    private fun awaitCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }

    @Test
    fun `document change schedules autosave and updates status`() = runBlocking {
        val repository = FakeDocumentRepository()
        val drafts = FakeDraftRepository()
        val viewModel = createViewModel(repository, drafts)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.enterEditMode()
        viewModel.updateParagraph(0, androidx.compose.ui.text.AnnotatedString("Edited"))
        awaitCondition { drafts.saves.isNotEmpty() }
        awaitCondition {
            viewModel.uiState.value.autosaveStatus == AutosavePolicy.AutosaveStatus.SAVED
        }

        assertEquals("content://test/doc.docx", drafts.saves.single().first)
        assertTrue(viewModel.uiState.value.lastAutosavedAt != null)
        job.cancel()
        Unit
    }

    @Test
    fun `autosave failure updates status to FAILED without crashing`() = runBlocking {
        val repository = FakeDocumentRepository()
        val drafts = FakeDraftRepository(error = RuntimeException("draft io"))
        val viewModel = createViewModel(repository, drafts)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.enterEditMode()
        viewModel.updateParagraph(0, androidx.compose.ui.text.AnnotatedString("Edited"))
        awaitCondition {
            viewModel.uiState.value.autosaveStatus == AutosavePolicy.AutosaveStatus.FAILED
        }

        assertEquals(listOf("content://test/doc.docx"), drafts.attempts)
        job.cancel()
        Unit
    }

    @Test
    fun `read-only document does not autosave`() = runBlocking {
        val repository = FakeDocumentRepository(readOnly = true)
        val drafts = FakeDraftRepository()
        val viewModel = createViewModel(repository, drafts)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.uiState.value.isReadOnly }

        Thread.sleep(300)
        assertTrue(drafts.saves.isEmpty())
        assertEquals(
            AutosavePolicy.AutosaveStatus.IDLE,
            viewModel.uiState.value.autosaveStatus
        )
        job.cancel()
        Unit
    }

    @Test
    fun `flushAutosave runs pending save immediately`() = runBlocking {
        val repository = FakeDocumentRepository()
        val drafts = FakeDraftRepository()
        val viewModel = createViewModel(repository, drafts)
        // Long debounce: the coordinator is lazy, so this is read before the
        // first schedule and the pending save can only run via flush.
        viewModel.autosaveDebounceMs = 60_000
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.enterEditMode()
        viewModel.updateParagraph(0, androidx.compose.ui.text.AnnotatedString("Edited"))
        viewModel.flushAutosave()
        awaitCondition { drafts.saves.isNotEmpty() }

        assertEquals(1, drafts.saves.size)
        job.cancel()
        Unit
    }

    @Test
    fun `explicit save clears autosave status and deletes draft`() = runBlocking {
        val repository = FakeDocumentRepository()
        val drafts = FakeDraftRepository()
        val viewModel = createViewModel(repository, drafts)
        val (events, job) = collectEvents(viewModel)
        awaitCondition { eventsSubscribed.get() }

        openDocument(viewModel)
        awaitCondition { viewModel.documentElements.isNotEmpty() }

        viewModel.enterEditMode()
        viewModel.updateParagraph(0, androidx.compose.ui.text.AnnotatedString("Edited"))
        viewModel.saveCurrentFile()
        awaitCondition { events.any { it == "File saved successfully!" } }
        awaitCondition { drafts.deleted.isNotEmpty() }

        assertTrue(drafts.deleted.contains("content://test/doc.docx"))
        job.cancel()
        Unit
    }

    private class FakeTemplateProvider : TemplateProvider {
        override fun listTemplates(): List<DocumentTemplate> = emptyList()
    }

    private class FakeRecentFileDao : RecentFileDao {
        override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())
        override suspend fun insertFile(file: RecentFile) = Unit
        override suspend fun updateFile(oldUri: String, file: RecentFile) = Unit
        override suspend fun deleteFile(uri: String) = Unit
        override suspend fun pruneOldFiles(): Int = 0
    }

    private class FakeDraftRepository(
        private val error: Throwable? = null
    ) : DraftRepository {
        val saves = java.util.concurrent.CopyOnWriteArrayList<Pair<String, ParsedDocument>>()
        val attempts = java.util.concurrent.CopyOnWriteArrayList<String>()
        val deleted = java.util.concurrent.CopyOnWriteArrayList<String>()

        override suspend fun saveDraft(documentKey: String, document: ParsedDocument) {
            attempts += documentKey
            error?.let { throw it }
            saves += documentKey to document
        }

        override suspend fun loadDraft(documentKey: String): ParsedDocument? = null

        override suspend fun deleteDraft(documentKey: String) {
            deleted += documentKey
        }
    }

    private class FakeDocumentRepository(
        private val readOnly: Boolean = false
    ) : DocumentRepository {
        override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
            return ParseResult(
                document = ParsedDocument(blocks = emptyList(), sourceFormat = SourceFormat.DOCX),
                content = listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("Hello")))),
                sourceMimeType = MimeTypes.DOCX,
                readOnly = readOnly
            )
        }

        override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit
        override suspend fun getFileName(uri: Uri): String = "doc.docx"
        override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()
        override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()
        override suspend fun parseDocument(filePath: String): DocumentData = error("unused")
        override suspend fun createNewDocument(uri: Uri) = Unit
        override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) = Unit
    }
}
