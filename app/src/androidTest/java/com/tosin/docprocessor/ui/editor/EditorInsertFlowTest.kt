package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentBreakPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.InsertObjectKind
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.testing.EditorTestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-U12: insert toolbar command and break/image/object insert flows. */
class EditorInsertFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun insertTableButtonAddsTableAfterActiveBlock() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/insert_table_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "insert.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("anchor"))))
        )
        val viewModel = harness.createViewModel()
        mount(harness, uri, viewModel)

        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val anchorId = viewModel.documentElements.first().id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(anchorId, 0, 0))
        }

        // The edit top bar exposes a dedicated 2x2 table button.
        composeTestRule.onNodeWithContentDescription("Insert table").performClick()
        composeTestRule.runOnIdle {
            val table = viewModel.documentElements.filterIsInstance<DocumentElement.Table>().single()
            assertEquals(2, table.rows.size)
            assertTrue(table.rows.all { it.size == 2 })
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
            assertTrue(viewModel.uiState.value.canUndo)
        }
    }

    @Test
    fun breakImageAndObjectInsertCommandsAppendElementsAndUndoRevertsThem() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/insert_objects_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "objects.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("body"))))
        )
        val viewModel = harness.createViewModel()
        mount(harness, uri, viewModel)

        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val anchorId = viewModel.documentElements.first().id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(anchorId, 0, 0))
            viewModel.insertBreak(DocumentBreakPolicy.BreakKind.PAGE)
            viewModel.insertImage("content://test/picture", altText = "Picture")
            viewModel.insertObject(InsertObjectKind.TEXT_BOX)
        }
        composeTestRule.runOnIdle {
            assertTrue(viewModel.documentElements.any { it is DocumentElement.PageBreak })
            assertTrue(viewModel.documentElements.any { it is DocumentElement.Image })
            assertTrue(viewModel.documentElements.any { it is DocumentElement.TextBox })
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        }

        composeTestRule.onNodeWithContentDescription("Undo").performClick()
        composeTestRule.runOnIdle {
            assertTrue(viewModel.documentElements.none { it is DocumentElement.TextBox })
            assertTrue(viewModel.documentElements.any { it is DocumentElement.Image })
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
}
