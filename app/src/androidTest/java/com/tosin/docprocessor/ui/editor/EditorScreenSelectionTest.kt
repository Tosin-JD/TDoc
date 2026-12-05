package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Selection toolbar, clipboard and long-press coverage for [EditorScreen]. */
class EditorScreenSelectionTest : EditorScreenTestSupport() {

    @Test
    fun selectionToolbarAppearsForNonCollapsedSelection() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection(viewModel.documentElements[0].id, 0, 5)
            )
        }
        composeTestRule.onNodeWithText("Copy").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cut").assertIsDisplayed()
        composeTestRule.onNodeWithText("Paste").assertIsDisplayed()
        composeTestRule.onNodeWithText("Select").assertIsDisplayed()
        composeTestRule.onNodeWithText("Select all").assertIsDisplayed()
    }

    @Test
    fun selectionToolbarHiddenForCollapsedSelection() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection(viewModel.documentElements[0].id, 2, 2)
            )
        }
        composeTestRule.onNodeWithText("Copy").assertDoesNotExist()
    }

    @Test
    fun selectParagraphViaToolbarCoversWholeBlock() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val paragraphId = viewModel.documentElements[0].id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(paragraphId, 2, 2))
        }
        // Collapsed caret alone does not show the toolbar; expand via VM then
        // use the Select submenu after establishing a non-collapsed range.
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(paragraphId, 0, 1))
        }
        composeTestRule.onNodeWithText("Select").performClick()
        composeTestRule.onNodeWithText("Paragraph").performClick()
        composeTestRule.runOnIdle {
            val selection = viewModel.uiState.value.activeSelection
            assertNotNull(selection)
            assertEquals(paragraphId, selection!!.elementId)
            assertEquals(0, selection.min)
            assertEquals(5, selection.max) // "Hello"
        }
    }

    @Test
    fun selectAllViaToolbarCoversDocumentBody() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection(viewModel.documentElements[0].id, 0, 5)
            )
        }
        composeTestRule.onNodeWithText("Select all").performClick()
        composeTestRule.runOnIdle {
            val selection = viewModel.uiState.value.activeSelection
            assertTrue(selection is DocumentSelection.Parts)
            assertEquals(2, (selection as DocumentSelection.Parts).parts.size)
        }
    }

    @Test
    fun selectAllFromHeadingStillSelectsTheWholeDocument() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val heading = viewModel.documentElements[1]
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection(heading.id, 0, 1, DocumentSelection.Kind.HEADING_TEXT)
            )
        }

        composeTestRule.onNodeWithText("Select all").performClick()

        composeTestRule.runOnIdle {
            val parts = (viewModel.uiState.value.activeSelection as DocumentSelection.Parts).parts
            assertEquals(viewModel.documentElements[0].id, parts.first().elementId)
            assertEquals(heading.id, parts.last().elementId)
            assertEquals(0, parts.first().start)
            assertEquals(5, parts.first().end)
            assertEquals(0, parts.last().start)
            assertEquals(7, parts.last().end)
        }
    }

    @Test
    fun copyAndCutWriteClipboardAndCutRemovesText() {
        val clipboard = RecordingClipboardGateway()
        val viewModel = setContent(clipboardGateway = clipboard)
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val paragraphId = viewModel.documentElements[0].id
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection(paragraphId, 0, 5))
        }
        composeTestRule.onNodeWithText("Copy").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello", clipboard.lastPayload?.plainText)
            assertTrue(clipboard.lastPayload!!.html.contains("<p>Hello</p>"))
        }

        composeTestRule.onNodeWithText("Cut").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello", clipboard.lastPayload?.plainText)
            val text = (viewModel.documentElements[0] as DocumentElement.Paragraph)
                .spans.joinToString("") { it.text }
            assertEquals("", text)
            assertTrue(viewModel.uiState.value.hasUnsavedChanges)
        }
    }

    @Test
    fun multiBlockSelectionCopyJoinsBlocksWithNewline() {
        val clipboard = RecordingClipboardGateway()
        val viewModel = setContent(clipboardGateway = clipboard)
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        val paragraph = viewModel.documentElements[0]
        val heading = viewModel.documentElements[1]
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection.Parts(
                    listOf(
                        DocumentSelection.Range(paragraph.id, 0, 5),
                        DocumentSelection.Range(
                            heading.id, 0, 7, DocumentSelection.Kind.HEADING_TEXT
                        )
                    )
                )
            )
        }
        composeTestRule.onNodeWithText("Copy").performClick()
        composeTestRule.runOnIdle {
            assertEquals("Hello\nHeading", clipboard.lastPayload?.plainText)
            assertTrue(clipboard.lastPayload!!.html.contains("<p>Hello</p>"))
            assertTrue(clipboard.lastPayload!!.html.contains("<h1>Heading</h1>"))
        }
    }

    @Test
    fun previewModeKeepsNativeSelectionAndHidesEditOverlay() {
        setContent()
        composeTestRule.onNodeWithTag("mobile-editor-list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("selection-highlight-overlay").assertDoesNotExist()
        composeTestRule.onNodeWithText("Hello").assertIsDisplayed()
        composeTestRule.onNodeWithText("Heading").assertIsDisplayed()
    }

    @Test
    fun longPressReportsNonCollapsedActiveSelection() {
        val viewModel = setContent()
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        // TODO10B: inactive paragraphs paint via Canvas (no semantics text
        // node); the selection surface is the tagged paragraph row.
        composeTestRule.onNodeWithTag("mobile-paragraph-${viewModel.documentElements[0].id}")
            .performTouchInput { longClick() }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val selection = viewModel.uiState.value.activeSelection
            selection != null && !selection.collapsed
        }
        composeTestRule.runOnIdle {
            val selection = viewModel.uiState.value.activeSelection!!
            assertEquals(viewModel.documentElements[0].id, selection.elementId)
            assertEquals(0, selection.min)
            assertEquals(5, selection.max)
        }
    }
}
