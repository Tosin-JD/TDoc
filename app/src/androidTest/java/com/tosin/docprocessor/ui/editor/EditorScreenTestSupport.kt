package com.tosin.docprocessor.ui.editor

import android.content.Context
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.entities.RecentFile
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.repository.ThemeRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.editor.SelectionSerializer
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.ThemeMode
import com.tosin.docprocessor.ui.theme.ThemeViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule

/** Shared compose harness for [EditorScreen] instrumented tests. */
abstract class EditorScreenTestSupport {

    @get:Rule
    val composeTestRule = createComposeRule()

    fun setContent(
        readOnly: Boolean = false,
        withDiagnostics: Boolean = false,
        clipboardGateway: ClipboardGateway? = null,
        content: List<DocumentElement>? = null,
        onClose: () -> Unit = {}
    ): EditorViewModel {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val viewModel = EditorViewModel(
            documentRepository = FakeDocumentRepository(readOnly, withDiagnostics, content),
            recentFileDao = FakeRecentFileDao(),
            exportAdapter = LegacyDocumentExportAdapter(),
            templateProvider = object : TemplateProvider {
                override fun listTemplates(): List<DocumentTemplate> = emptyList()
            },
            homePreferences = HomePreferences(
                context.getSharedPreferences("editor_screen_test_${System.nanoTime()}", Context.MODE_PRIVATE)
            ),
            clipboardGateway = clipboardGateway ?: com.tosin.docprocessor.data.clipboard.NoopClipboardGateway
        )
        val themeViewModel = ThemeViewModel(object : ThemeRepository {
            override fun observeThemeMode(): Flow<ThemeMode> = flowOf(ThemeMode.SYSTEM)
            override suspend fun setThemeMode(mode: ThemeMode) = Unit
        })
        val uri = Uri.parse("content://test/doc.docx")

        composeTestRule.setContent {
            MaterialTheme {
                EditorScreen(
                    openDocumentUri = uri,
                    viewModel = viewModel,
                    themeViewModel = themeViewModel,
                    onCloseRequest = onClose
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading
        }
        return viewModel
    }
}

internal class RecordingClipboardGateway : ClipboardGateway {
    var lastPayload: SelectionSerializer.ClipboardPayload? = null
        private set

    override fun setSelection(payload: SelectionSerializer.ClipboardPayload) {
        lastPayload = payload
    }

    override fun read(): ClipboardContent? =
        lastPayload?.let {
            ClipboardContent(plainText = it.plainText, html = it.html, tdocPayload = null)
        }

    override fun plainText(): String? = lastPayload?.plainText

    override fun htmlText(): String? = lastPayload?.html
}

internal class FakeRecentFileDao : RecentFileDao {
    override fun getRecentFiles() = MutableStateFlow<List<RecentFile>>(emptyList())
    override suspend fun insertFile(file: RecentFile) = Unit
    override suspend fun updateFile(oldUri: String, file: RecentFile) = Unit
    override suspend fun deleteFile(uri: String) = Unit
    override suspend fun pruneOldFiles(): Int = 0
}

internal class FakeDocumentRepository(
    private val readOnly: Boolean,
    private val withDiagnostics: Boolean,
    private val contentOverride: List<DocumentElement>? = null
) : DocumentRepository {
    override suspend fun readDocumentFromUri(uri: Uri): ParseResult = ParseResult(
        document = ParsedDocument(sourceFormat = SourceFormat.DOCX),
        content = contentOverride ?: listOf(
            DocumentElement.Paragraph(spans = listOf(TextSpan("Hello"))),
            DocumentElement.SectionHeader(id = "h1", text = "Heading", level = 1)
        ),
        diagnostics = if (withDiagnostics) {
            listOf(ParseDiagnostic(ParseDiagnostic.Severity.WARNING, "minor issue"))
        } else {
            emptyList()
        },
        sourceMimeType = MimeTypes.DOCX,
        readOnly = readOnly
    )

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
        treeUri: Uri, displayName: String, mimeType: String
    ): Uri? = null

    override suspend fun copyDocument(sourceUri: Uri, destUri: Uri): Long = 0L
}
