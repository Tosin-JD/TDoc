package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-B2/B5/B6 instrumented coverage for the editor shell. */
class EditorScreenTest : EditorScreenTestSupport() {

    @Test
    fun opensDocumentAndShowsTitle() {
        setContent()
        composeTestRule.onNodeWithText("doc.docx").assertIsDisplayed()
    }

    @Test
    fun fabEntersEditModeAndCheckReturnsToPreview() {
        setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.onNodeWithContentDescription("Finish Editing").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("Finish Editing").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasContentDescription("Edit document")
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun editModeTypingUpdatesParagraphModel() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }

        composeTestRule.onNodeWithText("Hello").performTextInput("!")

        composeTestRule.runOnIdle {
            val text = (viewModel.documentElements[0] as DocumentElement.Paragraph)
                .spans.joinToString("") { it.text }
            assertEquals(6, text.length)
            assertTrue(text.contains("Hello"))
            assertTrue(text.contains("!"))
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        }
    }

    @Test
    fun undoRedoAddAndCommentsAreDisabledUntilImplemented() {
        setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.onNodeWithContentDescription("Undo").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Redo").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Add").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription("Comments").assertIsNotEnabled()
    }

    @Test
    fun overflowMenuExposesFileActions() {
        setContent()
        composeTestRule.onNodeWithContentDescription("More options").performClick()
        composeTestRule.onNodeWithText("Save As…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Rename").assertIsDisplayed()
        composeTestRule.onNodeWithText("Make a copy").assertIsDisplayed()
        composeTestRule.onNodeWithText("Export…").assertIsDisplayed()
        composeTestRule.onNodeWithText("Move").assertIsDisplayed()
        composeTestRule.onNodeWithText("Add to starred").assertIsDisplayed()
        composeTestRule.onNodeWithText("Print Layout").assertIsDisplayed()
    }

    @Test
    fun previewSaveActionIsEnabledForWritableDocument() {
        setContent()
        composeTestRule.onNodeWithContentDescription("Save").assertIsEnabled()
    }

    @Test
    fun previewSaveActionIsDisabledForReadOnlyDocument() {
        setContent(readOnly = true)
        composeTestRule.onNodeWithContentDescription("Save").assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription(
            "Editing unavailable: read-only document"
        ).assertIsDisplayed()
    }

    @Test
    fun diagnosticsChipOpensReportSheet() {
        setContent(withDiagnostics = true)
        composeTestRule.onNodeWithText("1 warning(s)").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("Import report").assertIsDisplayed()
    }

    @Test
    fun readOnlyDocumentCannotEnterEditMode() {
        setContent(readOnly = true)
        composeTestRule.onNodeWithContentDescription(
            "Editing unavailable: read-only document"
        ).performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(
                androidx.compose.ui.test.hasText("read-only", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
