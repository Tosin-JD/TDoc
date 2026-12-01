package com.tosin.docprocessor.testing

import android.content.Context
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.repository.ThemeRepository
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.DocumentTemplate
import com.tosin.docprocessor.domain.model.MimeTypes
import com.tosin.docprocessor.domain.model.ThemeMode
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.theme.ThemeViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Reusable instrumented-test setup for editor flows. No Hilt graph is needed:
 * every collaborator is a manual fake and preferences use a unique name per
 * harness instance so parallel tests never share state.
 */
class EditorTestHarness(
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
) {
    val preferencesName = "editor_flow_test_${System.nanoTime()}_${hashCode()}"
    val homePreferences = HomePreferences(
        context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
    )
    val repository = InMemoryDocumentRepository()
    val recentFiles = RecordingRecentFileDao()
    val clipboard = RecordingClipboardGateway()

    fun createViewModel(
        clipboardGateway: ClipboardGateway = clipboard
    ): EditorViewModel = EditorViewModel(
        documentRepository = repository,
        recentFileDao = recentFiles,
        exportAdapter = LegacyDocumentExportAdapter(),
        templateProvider = object : TemplateProvider {
            override fun listTemplates(): List<DocumentTemplate> = emptyList()
        },
        homePreferences = homePreferences,
        clipboardGateway = clipboardGateway
    )

    fun createThemeViewModel(): ThemeViewModel = ThemeViewModel(object : ThemeRepository {
        override fun observeThemeMode(): Flow<ThemeMode> = flowOf(ThemeMode.SYSTEM)
        override suspend fun setThemeMode(mode: ThemeMode) = Unit
    })

    /** Seeds an in-memory "file" with the harness' byte-level document format. */
    fun seed(uri: Uri, fileName: String, elements: List<DocumentElement>) {
        repository.writeBytes(uri, fileName, MimeTypes.DOCX, EditorDocumentBytes.encode(elements))
    }

    fun makeLargeDocument(count: Int, prefix: String = "Print paragraph"): List<DocumentElement> =
        (1..count).map { index ->
            DocumentElement.Paragraph(
                spans = listOf(TextSpan("$prefix ${index.toString().padStart(3, '0')}"))
            )
        }
}
