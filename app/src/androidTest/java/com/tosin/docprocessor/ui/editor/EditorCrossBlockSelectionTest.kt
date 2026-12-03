package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Instrumented coverage for mobile edit-mode selection geometry.
 *
 * TODO1 removed the custom cross-block selection layer; selection is now the
 * `ThumbTextField` default. What remains covered here is that focusing or
 * projecting a selection never changes a paragraph's rendered bounds.
 */
class EditorCrossBlockSelectionTest : EditorScreenTestSupport() {

    private fun enterEditMode(viewModel: EditorViewModel) {
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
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
}
