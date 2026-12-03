package com.tosin.docprocessor.ui.editor

import android.net.FakeUri
import android.net.Uri
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.clipboard.NoopClipboardGateway
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.OutlineEntry
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.pagination.LayoutEngine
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
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/**
 * Shared setup, helpers and fakes for the split EditorViewModel behaviour suites.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class EditorViewModelTestSupport {

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
    }

    @After
    fun tearDown() {
        // Leave the test Main dispatcher installed: ViewModel flow collectors can
        // resume on Default after this callback, and uninstalling here produces
        // cross-test UncaughtExceptionsBeforeTest failures.
    }

    protected val eventsSubscribed = java.util.concurrent.atomic.AtomicBoolean(false)

    protected fun CoroutineScope.collectEvents(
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

    protected fun createViewModel(
        repository: DocumentRepository = FakeDocumentRepository(),
        dao: RecentFileDao = FakeRecentFileDao(),
        homePreferences: HomePreferences = HomePreferences(FakeSharedPreferences()),
        clipboardGateway: ClipboardGateway = NoopClipboardGateway,
        injectedLayoutEngine: LayoutEngine = LayoutEngine.Noop,
        crashReporter: CrashReporter = NoopCrashReporter
    ) = EditorViewModel(
        repository, dao, LegacyDocumentExportAdapter(), FakeTemplateProvider(),
        homePreferences, clipboardGateway = clipboardGateway,
        injectedLayoutEngine = injectedLayoutEngine,
        crashReporter = crashReporter
    )

    protected fun openDocument(
        viewModel: EditorViewModel,
        uri: Uri = FakeUri("content://test/doc.docx")
    ) {
        viewModel.onFilePicked(uri)
        awaitCondition {
            viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading
        }
    }

    protected fun awaitCondition(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10)
        }
    }

    protected fun paragraphText(element: DocumentElement): String =
        (element as DocumentElement.Paragraph).spans.joinToString("") { it.text }
}

internal class RecordingClipboardGateway : ClipboardGateway {
    var lastPayload: SelectionSerializer.ClipboardPayload? = null
        private set

    override fun setSelection(payload: SelectionSerializer.ClipboardPayload) {
        lastPayload = payload
    }

    override fun read(): com.tosin.docprocessor.data.clipboard.ClipboardContent? =
        lastPayload?.let {
            com.tosin.docprocessor.data.clipboard.ClipboardContent(
                plainText = it.plainText, html = it.html, tdocPayload = null
            )
        }

    override fun plainText(): String? = lastPayload?.plainText

    override fun htmlText(): String? = lastPayload?.html
}

internal class CountingLayoutEngine(private val pageCount: Int = 1) : LayoutEngine {
    var updates = 0
        private set

    override fun paginate(
        data: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean,
        revision: com.tosin.docprocessor.domain.layout.LayoutRevision?
    ): LayoutEngine.Snapshot = LayoutEngine.Snapshot(
        pages = (0 until pageCount).map { index ->
            PageModel(
                index = index,
                dimensions = dimensions,
                elements = emptyList(),
                stableKey = "page-$index"
            )
        },
        estimatedPageCount = pageCount,
        isFinal = true,
        revision = revision
    )

    override fun update(
        previous: LayoutEngine.Snapshot?,
        previousData: DocumentData?,
        currentData: DocumentData,
        dimensions: PageDimensions,
        isDarkMode: Boolean,
        revision: com.tosin.docprocessor.domain.layout.LayoutRevision?
    ): LayoutEngine.Snapshot {
        updates++
        return paginate(currentData, dimensions, isDarkMode, revision)
    }

    override fun estimate(data: DocumentData, dimensions: PageDimensions): Int = pageCount
    override fun invalidate() = Unit
    override fun stats(): LayoutEngine.Stats = LayoutEngine.Stats(fullRuns = updates)
}

internal class FakeTemplateProvider : TemplateProvider {
    override fun listTemplates(): List<DocumentTemplate> = emptyList()
}

internal class FakeRecentFileDao : RecentFileDao {
    override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())

    override suspend fun insertFile(file: RecentFile) = Unit

    override suspend fun updateFile(oldUri: String, file: RecentFile) = Unit

    override suspend fun deleteFile(uri: String) = Unit

    override suspend fun pruneOldFiles(): Int = 0
}

internal class FakeDocumentRepository(
    private val readOnly: Boolean = false,
    private val readError: Throwable? = null
) : DocumentRepository {
    override suspend fun readDocumentFromUri(uri: Uri): ParseResult {
        readError?.let { throw it }
        return ParseResult(
            document = ParsedDocument(
                sourceFormat = SourceFormat.DOCX,
                outline = listOf(OutlineEntry("Intro", 1))
            ),
            content = listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("Hello world"))),
                DocumentElement.SectionHeader(id = "h1", text = "Heading", level = 1)
            ),
            diagnostics = listOf(
                ParseDiagnostic(ParseDiagnostic.Severity.WARNING, "minor issue")
            ),
            sourceMimeType = MimeTypes.DOCX,
            readOnly = readOnly
        )
    }

    override suspend fun saveDocumentToUri(uri: Uri, document: ParsedDocument) = Unit

    override suspend fun getFileName(uri: Uri): String = "doc.docx"

    override suspend fun getMimeType(uri: Uri): String? = MimeTypes.DOCX

    override suspend fun getFileSize(uri: Uri): Long = 0L

    override fun loadDocument(filePath: String): Flow<DocumentData> = emptyFlow()

    override fun saveDocument(document: DocumentData): Flow<Unit> = emptyFlow()

    override suspend fun parseDocument(filePath: String): DocumentData =
        error("Not used in this test")

    override suspend fun createNewDocument(uri: Uri) = Unit

    override suspend fun createDocumentFromTemplate(uri: Uri, template: DocumentTemplate) = Unit

    override suspend fun renameDocument(uri: Uri, newName: String): Uri = uri

    override suspend fun moveDocument(uri: Uri, destinationTreeUri: Uri): Uri = uri

    override suspend fun createDocumentInTree(
        treeUri: Uri,
        displayName: String,
        mimeType: String
    ): Uri? = null

    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long = 0L
}
