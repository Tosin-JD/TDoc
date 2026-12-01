package com.tosin.docprocessor.ui.editor

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.testing.EditorTestHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** WF-U12: typing + formatting history driven through the editor toolbar. */
class EditorUndoRedoFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun typingThenBoldCanBeUndoneTwiceAndRedone() {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/undo_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "undo.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan("Hello"))))
        )
        val viewModel = harness.createViewModel()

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
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        composeTestRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Redo").assertIsNotEnabled()

        composeTestRule.onNodeWithText("Hello").performTextInput("!")
        composeTestRule.waitUntil(timeoutMillis = 5_000) { textOf(viewModel) == "Hello!" }
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection(viewModel.documentElements.first().id, 0, 5)
            )
        }
        composeTestRule.onNodeWithContentDescription("Bold").performClick()
        composeTestRule.runOnIdle {
            assertTrue(firstSpan(viewModel).isBold)
            assertTrue(viewModel.uiState.value.canUndo)
        }

        composeTestRule.onNodeWithContentDescription("Undo").assertIsEnabled().performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello!", textOf(viewModel))
            assertFalse(firstSpan(viewModel).isBold)
            assertTrue(viewModel.uiState.value.canRedo)
        }

        composeTestRule.onNodeWithContentDescription("Undo").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello", textOf(viewModel))
            assertFalse(viewModel.uiState.value.canUndo)
        }
        composeTestRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Redo").assertIsEnabled()

        composeTestRule.onNodeWithContentDescription("Redo").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello!", textOf(viewModel))
            assertFalse(firstSpan(viewModel).isBold)
            assertTrue(viewModel.uiState.value.canRedo)
        }

        composeTestRule.onNodeWithContentDescription("Redo").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello!", textOf(viewModel))
            assertTrue(firstSpan(viewModel).isBold)
            assertFalse(viewModel.uiState.value.canRedo)
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        }
        composeTestRule.onNodeWithContentDescription("Redo").assertIsNotEnabled()
    }

    private fun textOf(viewModel: EditorViewModel): String =
        (viewModel.documentElements.first() as DocumentElement.Paragraph)
            .spans.joinToString("") { it.text }

    private fun firstSpan(viewModel: EditorViewModel) =
        (viewModel.documentElements.first() as DocumentElement.Paragraph).spans.first()
}
