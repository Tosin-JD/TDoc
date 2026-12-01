package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import com.tosin.docprocessor.data.clipboard.ClipboardContent
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.ExportDocumentPolicy
import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.PasteMode
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.testing.EditorTestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-U12: Save As, export, paste-mode and print/large-document state flows. */
class EditorFileActionsFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun saveAsWritesANewFileAndClearsDirtyState() {
        val harness = EditorTestHarness()
        val source = Uri.parse("content://test/source_${System.nanoTime()}.docx")
        val destination = Uri.parse("content://test/copy_${System.nanoTime()}.docx")
        harness.seed(
            source,
            "source.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("copy me"))))
        )
        val viewModel = harness.createViewModel()
        mount(harness, source, viewModel)

        composeTestRule.runOnIdle { viewModel.saveAs(destination, DocumentOutputTarget.DOCX) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            harness.repository.bytesFor(destination)?.isNotEmpty() == true &&
                !viewModel.uiState.value.isSaving
        }
        assertEquals("copy me", paragraphText(viewModel))
        assertFalse(viewModel.uiState.value.hasUnsavedChanges)
        assertEquals("copy.docx", viewModel.uiState.value.documentData?.filename)
        assertTrue(harness.repository.decoded(destination).singleText().contains("copy me"))
    }

    @Test
    fun exportCreatesDocumentInTreeWithSelectedFormat() {
        val harness = EditorTestHarness()
        val source = Uri.parse("content://test/export_src_${System.nanoTime()}.docx")
        val tree = Uri.parse("content://test/tree_${System.nanoTime()}")
        harness.seed(
            source,
            "export.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("export me"))))
        )
        val viewModel = harness.createViewModel()
        mount(harness, source, viewModel)

        composeTestRule.runOnIdle {
            viewModel.exportCurrentDocument(tree, ExportDocumentPolicy.ExportChoice.HTML)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            harness.repository.createInTreeCalls.any { it.second == "export.html" } &&
                harness.repository.bytesFor(Uri.parse("$tree/export.html"))?.isNotEmpty() == true
        }
    }

    @Test
    fun plainTextPasteReplacesTheActiveSelection() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/paste_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "paste.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("Hello world"))))
        )
        val viewModel = harness.createViewModel()
        mount(harness, uri, viewModel)

        enterEditMode(viewModel)
        val paragraphId = viewModel.documentElements.first().id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(paragraphId, 0, 5))
            viewModel.pasteWithMode(
                ClipboardContent(plainText = "Goodbye", html = null, tdocPayload = null),
                PasteMode.PLAIN_TEXT
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            paragraphText(viewModel).contains("Goodbye")
        }
        assertTrue(paragraphText(viewModel).contains("Goodbye"))
        assertTrue(viewModel.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun largeDocumentLoadsAndPrintPageStateTracksNavigation() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/large_${System.nanoTime()}.docx")
        val elements = harness.makeLargeDocument(150)
        harness.seed(uri, "large.docx", elements)
        val viewModel = harness.createViewModel()
        mount(harness, uri, viewModel)

        assertEquals(150, viewModel.documentElements.size)
        composeTestRule.runOnIdle {
            viewModel.onPrintPageChanged(currentPage = 12, pageCount = 40)
        }
        assertEquals(12, viewModel.uiState.value.pageLayout.currentPage)
        assertEquals(40, viewModel.uiState.value.pageLayout.pageCount)

        // Out-of-range values are clamped rather than corrupting page state.
        composeTestRule.runOnIdle { viewModel.onPrintPageChanged(999, 3) }
        assertEquals(3, viewModel.uiState.value.pageLayout.currentPage)
        assertEquals(3, viewModel.uiState.value.pageLayout.pageCount)
    }

    private fun enterEditMode(viewModel: EditorViewModel) {
        // Enter edit mode through the ViewModel; the compose rule drives idle sync.
        composeTestRule.runOnIdle { viewModel.enterEditMode() }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
    }

    private fun mount(harness: EditorTestHarness, uri: Uri, viewModel: EditorViewModel) {
        composeTestRule.setContent {
            MaterialTheme {
                EditorScreen(
                    openDocumentUri = uri,
                    viewModel = viewModel,
                    themeViewModel = harness.createThemeViewModel(),
                    onCloseRequest = {}
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.documentElements.isNotEmpty() && !viewModel.uiState.value.isLoading
        }
    }

    private fun paragraphText(viewModel: EditorViewModel): String =
        viewModel.documentElements.filterIsInstance<DocumentElement.Paragraph>()
            .joinToString(" ") { it.spans.joinToString("") { span -> span.text } }

    private fun List<DocumentElement>.singleText(): String = filterIsInstance<DocumentElement.Paragraph>()
        .joinToString(" ") { it.spans.joinToString("") { span -> span.text } }
}
