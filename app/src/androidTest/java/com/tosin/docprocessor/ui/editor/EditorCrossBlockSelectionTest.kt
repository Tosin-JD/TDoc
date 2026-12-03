package com.tosin.docprocessor.ui.editor

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Instrumented coverage for the unified mobile text flow gestures. */
class EditorCrossBlockSelectionTest : EditorScreenTestSupport() {

    private fun enterEditMode(viewModel: EditorViewModel) {
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
    }

    @Test
    fun longPressDragSelectsAcrossParagraphAndHeading() {
        val viewModel = setContent()
        enterEditMode(viewModel)
        val paragraph = viewModel.documentElements[0]
        val heading = viewModel.documentElements[1]

        dragFromTextToText("Hello", "Heading")

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val selection = viewModel.uiState.value.activeSelection
            selection is DocumentSelection.Parts && selection.parts.size == 2
        }
        val selection = viewModel.uiState.value.activeSelection as DocumentSelection.Parts
        assertEquals(listOf(paragraph.id, heading.id), selection.parts.map { it.elementId })
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, selection.parts[1].kind)
        composeTestRule.onNodeWithTag("selection-highlight-overlay").assertIsDisplayed()
        composeTestRule.onNodeWithText("Copy").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cut").assertIsDisplayed()
    }

    @Test
    fun leftArrowAtHeadingStartMovesCaretToParagraphEnd() {
        val viewModel = setContent()
        enterEditMode(viewModel)
        val paragraph = viewModel.documentElements[0]

        composeTestRule.onNodeWithText("Heading").performTouchInput {
            click(Offset(1f, center.y))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val selection = viewModel.uiState.value.activeSelection
            selection?.collapsed == true && selection.elementId == viewModel.documentElements[1].id
        }
        composeTestRule.onNodeWithText("Heading").performKeyPress(
            KeyEvent(AndroidKeyEvent(AndroidKeyEvent.ACTION_DOWN, AndroidKeyEvent.KEYCODE_DPAD_LEFT))
        )

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            val selection = viewModel.uiState.value.activeSelection
            selection?.collapsed == true && selection.elementId == paragraph.id
        }
        val state = viewModel.uiState.value
        assertEquals(11, state.activeSelection!!.min)
        assertEquals(paragraph.id, state.pendingFocusElementId)
        assertEquals(11, state.pendingFocusOffset)
        assertTrue(state.hasUnsavedChanges.not())
    }

    @Test
    fun focusingAndSelectingParagraphKeepsItsBoundsAndTextVisible() {
        val viewModel = setContent()
        enterEditMode(viewModel)
        val paragraph = viewModel.documentElements[0]
        val node = composeTestRule.onNodeWithTag("mobile-paragraph-${paragraph.id}")
        val before = node.getBoundsInRoot()

        node.performTouchInput { click(center) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeEditingElementId == paragraph.id
        }
        composeTestRule.onNodeWithText("Hello").assertIsDisplayed()
        val focused = node.getBoundsInRoot()

        assertEquals((before.right - before.left).value, (focused.right - focused.left).value, 0.5f)
        assertEquals((before.bottom - before.top).value, (focused.bottom - focused.top).value, 0.5f)

        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection.Range(paragraph.id, 1, 4)
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeSelection ==
                    DocumentSelection.Range(paragraph.id, 1, 4)
        }
        val selected = node.getBoundsInRoot()
        assertEquals((before.right - before.left).value, (selected.right - selected.left).value, 0.5f)
        assertEquals((before.bottom - before.top).value, (selected.bottom - selected.top).value, 0.5f)
        composeTestRule.onNodeWithText("Hello").assertIsDisplayed()
    }

    @Test
    fun selectionHandlesUseLargeAccessibleTargetsAcrossBlocks() {
        val viewModel = setContent()
        enterEditMode(viewModel)
        composeTestRule.runOnIdle {
            val paragraph = viewModel.documentElements[0]
            val heading = viewModel.documentElements[1]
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

        composeTestRule.onNodeWithTag("selection-handle--1")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(72.dp)
            .assertHeightIsAtLeast(72.dp)
        composeTestRule.onNodeWithTag("selection-handle-1")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(72.dp)
            .assertHeightIsAtLeast(72.dp)
    }

    private fun dragFromTextToText(source: String, target: String) {
        val list = composeTestRule.onNodeWithTag("mobile-editor-list")
        val listBounds = list.getBoundsInRoot()
        val sourceCenter = centerInPx(composeTestRule.onNodeWithText(source).getBoundsInRoot())
        val targetCenter = centerInPx(composeTestRule.onNodeWithText(target).getBoundsInRoot())
        val listOrigin = with(composeTestRule.density) {
            Offset(listBounds.left.toPx(), listBounds.top.toPx())
        }
        val start = sourceCenter - listOrigin
        val end = targetCenter - listOrigin
        list.performTouchInput {
            down(start)
            advanceEventTime(600)
            moveTo(end, 40)
            moveTo(end, 40)
            up()
        }
    }

    private fun centerInPx(bounds: DpRect): Offset = with(composeTestRule.density) {
        Offset(
            ((bounds.left + bounds.right) / 2f).toPx(),
            ((bounds.top + bounds.bottom) / 2f).toPx()
        )
    }
}
