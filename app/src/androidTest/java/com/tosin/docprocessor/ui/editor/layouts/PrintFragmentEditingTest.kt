package com.tosin.docprocessor.ui.editor.layouts

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.EditorMode
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.DefaultLayoutEngine
import com.tosin.docprocessor.domain.pagination.IncrementalLayoutOps
import com.tosin.docprocessor.domain.pagination.IncrementalPaginator
import com.tosin.docprocessor.domain.pagination.PaginationEngineFactory
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.testing.EditorTestHarness
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.layouts.print.PrintLayout
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * TODO10A A.1/A.2/A.5/A.6 instrumented coverage for print-layout editing.
 *
 * Assertions stay on editor state and mounted-field geometry rather than
 * pixel-perfect screenshots (TODO10A A.8 risk note).
 */
class PrintFragmentEditingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /** Long enough to overflow a page and force a paragraph split. */
    private val longParagraphText =
        "The quick brown fox jumps over the lazy dog. ".repeat(260).trim()

    private fun seedSplitDocument(harness: EditorTestHarness): Uri {
        val uri = Uri.parse("content://test/frag_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "frag.docx",
            listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan(longParagraphText)))
            )
        )
        return uri
    }

    private fun composePrintLayout(viewModel: EditorViewModel) {
        composeTestRule.setContent {
            val uiState by viewModel.uiState.collectAsState()
            MaterialTheme {
                PrintLayout(
                    viewModel = viewModel,
                    focusRequester = remember { FocusRequester() },
                    isEditable = uiState.editorMode == EditorMode.EDIT,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    private fun loadAndEdit(
        harness: EditorTestHarness,
        uri: Uri
    ): EditorViewModel {
        val viewModel = harness.createViewModel()
        // The harness defaults to LayoutEngine.Noop (empty pages); attach the
        // same engine stack production wires in LayoutModule.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val paginator = PaginationEngineFactory(context)
            .createPaginator(useIncrementalUpdates = true) as IncrementalPaginator
        viewModel.attachLayoutEngine(
            DefaultLayoutEngine(paginator, paginator as IncrementalLayoutOps)
        )
        composePrintLayout(viewModel)
        composeTestRule.runOnIdle { viewModel.onFilePicked(uri) }
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            viewModel.documentElements.isNotEmpty() &&
                    !viewModel.uiState.value.isLoading
        }
        // Production paginates when PrintLayout composes with the document
        // already loaded; this harness composes first, so request the pass
        // explicitly (same call the composition LaunchedEffect makes).
        composeTestRule.runOnIdle { viewModel.requestLayout(force = true) }
        composeTestRule.waitUntil(timeoutMillis = 15_000) {
            viewModel.layoutPages.value.isNotEmpty()
        }
        composeTestRule.runOnIdle { viewModel.enterEditMode() }
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        return viewModel
    }

    /** First positioned fragment with fragmentIndex > 0 across all pages. */
    private fun firstContinuationFragment(viewModel: EditorViewModel): PositionedElement? =
        viewModel.layoutPages.value
            .flatMap { it.elements }
            .firstOrNull { it.isFragment && it.fragmentIndex > 0 }

    private fun waitForContinuationFragment(viewModel: EditorViewModel): PositionedElement {
        composeTestRule.waitUntil(timeoutMillis = 15_000) {
            firstContinuationFragment(viewModel) != null
        }
        return firstContinuationFragment(viewModel)!!
    }

    /** Scrolls the page list until the page node exists in the composition. */
    private fun awaitPageNode(pageIndex: Int) {
        val tag = "print-page-$pageIndex"
        repeat(10) {
            val exists = composeTestRule.onAllNodesWithTag(tag)
                .fetchSemanticsNodes().isNotEmpty()
            if (exists) return
            composeTestRule.onRoot().performTouchInput { swipeUp() }
        }
        composeTestRule.onNodeWithTag(tag).assertExists()
    }

    /**
     * Converts a page-point position into the page surface's local pixel
     * offset, mirroring the gesture layer's `toPagePt` inverse.
     */
    private fun pagePointToLocalPx(
        viewModel: EditorViewModel,
        pageIndex: Int,
        xPt: Float,
        yPt: Float
    ): Offset {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val unitConverter = UnitConverter(context)
        val node = composeTestRule.onNodeWithTag("print-page-$pageIndex")
        val nodeBounds = node.fetchSemanticsNode().boundsInRoot
        val page = viewModel.layoutPages.value.first { it.index == pageIndex }
        val pxPerPt = unitConverter.ptToPx(1f)
        val displayScale = min(
            nodeBounds.width / unitConverter.ptToPx(page.dimensions.width),
            nodeBounds.height / unitConverter.ptToPx(page.dimensions.height)
        ) * ((viewModel.printScalePercent ?: 100) / 100f)
        return Offset(
            x = (xPt * pxPerPt * displayScale).toFloat(),
            y = (yPt * pxPerPt * displayScale).toFloat()
        )
    }

    @Test
    fun tappingContinuationFragmentActivatesItAndPlacesCaretInsideItsRange() {
        val harness = EditorTestHarness()
        val uri = seedSplitDocument(harness)
        val viewModel = loadAndEdit(harness, uri)

        val fragment = waitForContinuationFragment(viewModel)
        awaitPageNode(fragment.pageIndex)

        // Tap the vertical middle of the continuation fragment's bounds —
        // safely inside its text on any line.
        val tap = pagePointToLocalPx(
            viewModel,
            fragment.pageIndex,
            fragment.bounds.centerX(),
            fragment.bounds.centerY()
        )
        composeTestRule.onNodeWithTag("print-page-${fragment.pageIndex}")
            .performTouchInput { click(tap) }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeEditingElementId == fragment.logicalElementId
        }
        val selection = viewModel.uiState.value.activeSelection
        assertTrue(selection is DocumentSelection.Range)
        val caret = (selection as DocumentSelection.Range).end

        // The caret must land inside THIS fragment's master range — the
        // pre-fix code always resolved to the first fragment (A.1).
        val labelOffset = 0 // non-list paragraph: rendered == master coords
        val masterStart = fragment.charStart - labelOffset
        val masterEnd = fragment.charEnd - labelOffset
        assertTrue(
            "caret $caret not in [$masterStart, $masterEnd]",
            caret in masterStart..masterEnd
        )

        // The mounted editor must be positioned on the continuation fragment's
        // page, not the first fragment's page (A.1 mount correctness).
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasSetTextAction())
                .fetchSemanticsNodes().isNotEmpty()
        }
        val fieldBounds = composeTestRule.onNode(hasSetTextAction())
            .getBoundsInRoot()
        val pageBounds = composeTestRule
            .onNodeWithTag("print-page-${fragment.pageIndex}")
            .getBoundsInRoot()
        // Field vertically centered inside the tapped page.
        val fieldCenterY = (fieldBounds.top + fieldBounds.bottom).value / 2
        val pageCenterY = (pageBounds.top + pageBounds.bottom).value / 2
        assertTrue(
            "editor field is not on the continuation fragment's page",
            kotlin.math.abs(fieldCenterY - pageCenterY) <
                    (pageBounds.bottom - pageBounds.top).value / 2
        )
    }

    @Test
    fun ctrlAProducesDocumentPartsSelectionInPrintEdit() {
        val harness = EditorTestHarness()
        // Parts requires >1 text-bearing block; a single paragraph yields a
        // Range via SelectionGranularityPolicy.singleOrParts.
        val uri = Uri.parse("content://test/parts_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "parts.docx",
            listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan(longParagraphText))),
                DocumentElement.Paragraph(spans = listOf(TextSpan("Tail paragraph.")))
            )
        )
        val viewModel = loadAndEdit(harness, uri)
        waitForContinuationFragment(viewModel)

        composeTestRule.runOnIdle { viewModel.requestSelectAll() }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeSelection is DocumentSelection.Parts
        }
        val parts = viewModel.uiState.value.activeSelection as DocumentSelection.Parts
        // Whole-document select-all covers the single paragraph block.
        assertTrue(parts.parts.isNotEmpty())
    }

    @Test
    fun typingBurstInPrintFieldCoalescesIntoSingleUndo() {
        val harness = EditorTestHarness()
        val shortText = "Burst test paragraph."
        val uri = Uri.parse("content://test/burst_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "burst.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan(shortText))))
        )
        val viewModel = loadAndEdit(harness, uri)

        // Activate the paragraph through the same path a tap uses.
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            viewModel.layoutPages.value
                .flatMap { it.elements }
                .any { it.element is DocumentElement.Paragraph }
        }
        val paragraph = viewModel.layoutPages.value
            .flatMap { it.elements }
            .first { it.element is DocumentElement.Paragraph }
        composeTestRule.runOnIdle {
            viewModel.focusCaretAt(
                paragraph.logicalElementId,
                0,
                DocumentSelection.Kind.PARAGRAPH_TEXT
            )
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodes(hasSetTextAction())
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Three rapid commits through the fragment-edit path — the same
        // funnel typing takes (updateParagraphFragment → commitSpansUpdate).
        composeTestRule.runOnIdle {
            repeat(3) { step ->
                viewModel.updateParagraph(
                    index = 0,
                    newContent = androidx.compose.ui.text.AnnotatedString(
                        shortText + "!".repeat(step + 1)
                    )
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.canUndo
        }

        composeTestRule.runOnIdle { viewModel.undo() }

        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.documentElements.isNotEmpty()
        }
        val restored = (viewModel.documentElements[0] as DocumentElement.Paragraph)
            .spans.joinToString("") { it.text }
        assertEquals(shortText, restored)
    }
}
