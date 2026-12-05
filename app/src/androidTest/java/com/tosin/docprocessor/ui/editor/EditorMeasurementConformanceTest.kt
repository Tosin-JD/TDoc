package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TODO10E E.4/E.5 — mobile measurement conformance lock-in.
 *
 * For each surface kind, activating the edit field and projecting a
 * selection must not change the painted bounds (active `ThumbTextField`
 * layout must agree with the inactive `TextMeasurer` layout within the
 * E.3 tolerances — measured zero-drift on device for the parity fixtures).
 * Fixture matrix per TODO10E E.1/E.5: styled runs, list label, hidden text,
 * heading style.
 */
class EditorMeasurementConformanceTest : EditorScreenTestSupport() {

    private fun enterEditMode(viewModel: EditorViewModel) {
        composeTestRule.onNodeWithContentDescription("Edit document").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
    }

    private fun assertBoundsStable(
        viewModel: EditorViewModel,
        tag: String,
        selection: DocumentSelection.Range? = null
    ) {
        val node = composeTestRule.onNodeWithTag(tag)
        val before = node.getBoundsInRoot()

        node.performTouchInput { click(center) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeEditingElementId != null ||
                    viewModel.uiState.value.activeSelection != null
        }
        val focused = node.getBoundsInRoot()
        assertEquals(
            "width changed on focus for $tag",
            (before.right - before.left).value, (focused.right - focused.left).value, 0.5f
        )
        assertEquals(
            "height changed on focus for $tag",
            (before.bottom - before.top).value, (focused.bottom - focused.top).value, 0.5f
        )

        if (selection != null) {
            composeTestRule.runOnIdle { viewModel.setActiveSelection(selection) }
            composeTestRule.waitUntil(timeoutMillis = 5_000) {
                viewModel.uiState.value.activeSelection == selection
            }
            val selected = node.getBoundsInRoot()
            assertEquals(
                "width changed on selection for $tag",
                (before.right - before.left).value, (selected.right - selected.left).value, 0.5f
            )
            assertEquals(
                "height changed on selection for $tag",
                (before.bottom - before.top).value, (selected.bottom - selected.top).value, 0.5f
            )
        }
    }

    @Test
    fun styledRunsKeepBoundsOnFocusAndSelection() {
        val paragraph = DocumentElement.Paragraph(
            spans = listOf(
                TextSpan("Normal, "),
                TextSpan("bold run ", isBold = true),
                TextSpan("italic run ", isItalic = true),
                TextSpan("red run ", color = "#FF0000"),
                TextSpan("sized run ", fontSize = 20f),
                TextSpan("and a tail long enough to wrap around the mobile width.")
            )
        )
        val viewModel = setContent(
            content = listOf(paragraph, DocumentElement.Paragraph(spans = listOf(TextSpan("After."))))
        )
        enterEditMode(viewModel)
        assertBoundsStable(
            viewModel,
            "mobile-paragraph-${paragraph.id}",
            DocumentSelection.Range(paragraph.id, 0, 12)
        )
    }

    @Test
    fun listLabelParagraphKeepsBoundsOnFocusAndSelection() {
        val paragraph = DocumentElement.Paragraph(
            spans = listOf(TextSpan("First list item text that is reasonably long.")),
            listLabel = "1."
        )
        val viewModel = setContent(
            content = listOf(paragraph, DocumentElement.Paragraph(spans = listOf(TextSpan("After."))))
        )
        enterEditMode(viewModel)
        assertBoundsStable(
            viewModel,
            "mobile-paragraph-${paragraph.id}",
            DocumentSelection.Range(paragraph.id, 0, 10)
        )
    }

    @Test
    fun hiddenTextParagraphKeepsBoundsOnFocusAndSelection() {
        val paragraph = DocumentElement.Paragraph(
            spans = listOf(
                TextSpan("Visible lead. "),
                TextSpan("Hidden middle run. ", isHidden = true),
                TextSpan("Visible tail long enough to wrap if needed.")
            )
        )
        val viewModel = setContent(
            content = listOf(paragraph, DocumentElement.Paragraph(spans = listOf(TextSpan("After."))))
        )
        enterEditMode(viewModel)
        assertBoundsStable(
            viewModel,
            "mobile-paragraph-${paragraph.id}",
            DocumentSelection.Range(paragraph.id, 0, 14)
        )
    }

    @Test
    fun selectionAndBoundsSurviveReflowEdit() {
        // E.4 invalidation: editing text reflows the paragraph; the node
        // must remain measurable and its width stable (height may grow).
        val paragraph = DocumentElement.Paragraph(
            spans = listOf(TextSpan("Reflow me please."))
        )
        val viewModel = setContent(
            content = listOf(
                paragraph,
                DocumentElement.Paragraph(spans = listOf(TextSpan("Follower.")))
            )
        )
        enterEditMode(viewModel)
        val tag = "mobile-paragraph-${paragraph.id}"
        val node = composeTestRule.onNodeWithTag(tag)
        val before = node.getBoundsInRoot()

        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(DocumentSelection.Range(paragraph.id, 0, 6))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeSelection ==
                    DocumentSelection.Range(paragraph.id, 0, 6)
        }

        val longer = "Reflow me please. " + "extra words to force a wrap. ".repeat(4)
        composeTestRule.runOnIdle {
            viewModel.updateParagraph(
                index = 0,
                newContent = androidx.compose.ui.text.AnnotatedString(longer)
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            (viewModel.documentElements[0] as DocumentElement.Paragraph)
                .spans.joinToString("") { it.text } == longer
        }
        composeTestRule.waitForIdle()

        val after = composeTestRule.onNodeWithTag(tag).getBoundsInRoot()
        assertEquals(
            "width changed after reflow for $tag",
            (before.right - before.left).value, (after.right - after.left).value, 0.5f
        )
        // Reflow must have happened — height grew or stayed consistent with
        // the longer text, never collapsed to zero.
        assertTrue(
            "height collapsed after reflow for $tag",
            (after.bottom - after.top).value > 0f
        )
    }

    @Test
    fun headingKeepsBoundsOnFocus() {
        val heading = DocumentElement.SectionHeader(id = "h1", text = "A styled heading", level = 1)
        val viewModel = setContent(
            content = listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("Before."))),
                heading,
                DocumentElement.Paragraph(spans = listOf(TextSpan("After.")))
            )
        )
        enterEditMode(viewModel)
        composeTestRule.onNodeWithText("A styled heading").assertIsDisplayed()
        // Headings have no editable field on mobile; assert bounds stability
        // under selection projection only (no focus activation expected).
        val node = composeTestRule.onNodeWithTag("mobile-heading-${heading.id}")
        val before = node.getBoundsInRoot()
        composeTestRule.runOnIdle {
            viewModel.setActiveSelection(
                DocumentSelection.Range(heading.id, 0, 5)
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeSelection ==
                    DocumentSelection.Range(heading.id, 0, 5)
        }
        val selected = node.getBoundsInRoot()
        assertEquals(
            (before.right - before.left).value, (selected.right - selected.left).value, 0.5f
        )
        assertEquals(
            (before.bottom - before.top).value, (selected.bottom - selected.top).value, 0.5f
        )
    }
}
