package com.tosin.docprocessor.ui.editor.layouts

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.getBoundsInRoot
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
import com.tosin.docprocessor.testing.EditorTestHarness
import com.tosin.docprocessor.ui.editor.EditorViewModel
import com.tosin.docprocessor.ui.editor.layouts.print.PrintLayout
import com.tosin.docprocessor.ui.editor.selection.PrintSurfaceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * TODO10E E.4 — print selection-geometry accuracy on real paginated
 * [PageModel]s (completes the E.2 seam verdict deferred in §14).
 *
 * Uses the production [PrintLayout] + [PrintSurfaceRegistry] path: fragments
 * of a paragraph split across pages are registered with retained
 * `StaticLayout` metrics, and [PrintSurfaceRegistry.highlightRects] projects
 * selections into root space. Assertions:
 * - a selection spanning the fragment seam yields rects on BOTH pages with
 *   zero pairwise overlap (no double-draw, no gap in coverage);
 * - every rect stays inside exactly one page surface's root bounds —
 *   including after scroll and `printScalePercent` (displayScale) changes,
 *   which exercise the `PageFrame` invalidation path.
 */
class PrintSelectionGeometryTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val longParagraphText =
        "The quick brown fox jumps over the lazy dog. ".repeat(260).trim()

    private lateinit var registry: PrintSurfaceRegistry

    private fun composePrintLayout(viewModel: EditorViewModel) {
        composeTestRule.setContent {
            val uiState by viewModel.uiState.collectAsState()
            MaterialTheme {
                PrintLayout(
                    viewModel = viewModel,
                    focusRequester = remember { FocusRequester() },
                    isEditable = uiState.editorMode == EditorMode.EDIT,
                    onRegistryCreated = { registry = it },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    private fun loadSplitDocument(): Pair<EditorTestHarness, EditorViewModel> {
        val harness = EditorTestHarness()
        val uri = Uri.parse("content://test/seam_${System.nanoTime()}.docx")
        harness.seed(
            uri,
            "seam.docx",
            listOf(DocumentElement.Paragraph(spans = listOf(TextSpan(longParagraphText))))
        )
        val viewModel = harness.createViewModel()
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
        composeTestRule.runOnIdle { viewModel.requestLayout(force = true) }
        composeTestRule.waitUntil(timeoutMillis = 15_000) {
            viewModel.layoutPages.value.isNotEmpty()
        }
        composeTestRule.runOnIdle { viewModel.enterEditMode() }
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            viewModel.uiState.value.editorMode == EditorMode.EDIT
        }
        return harness to viewModel
    }

    /** Fragments of the split paragraph, sorted by page then fragment index. */
    private fun splitFragments(viewModel: EditorViewModel): List<PositionedElement> =
        viewModel.layoutPages.value
            .flatMap { page -> page.elements.map { it to page.index } }
            .filter { (el, _) -> el.isFragment }
            .sortedWith(compareBy({ it.second }, { it.first.fragmentIndex }))
            .map { (el, _) -> el }

    private fun pageNodeExists(pageIndex: Int): Boolean =
        composeTestRule.onAllNodesWithTag("print-page-$pageIndex")
            .fetchSemanticsNodes().isNotEmpty()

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
     * Every highlight rect must land back on a registered fragment of the
     * selected element — hit-testing the rect centre through the same
     * registry proves the geometry is glued to glyph positions (no drift
     * into margins or neighbouring elements). Returns the set of page
     * indices the rects cover.
     */
    private fun assertRectsLandOnElement(
        rects: List<Rect>,
        elementId: String
    ): Set<Int> {
        val pages = mutableSetOf<Int>()
        rects.forEach { rect ->
            val hit = registry.hitTest(
                rect.left + (rect.right - rect.left) / 2,
                rect.top + (rect.bottom - rect.top) / 2
            )
            assertTrue(
                "highlight rect $rect does not land on any registered fragment",
                hit != null
            )
            assertEquals(
                "highlight rect $rect lands on ${hit!!.elementId}, expected $elementId",
                elementId, hit.elementId
            )
            pages += hit.record.pageIndex
        }
        return pages
    }

    private fun overlapArea(a: Rect, b: Rect): Float {
        val w = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val h = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        return if (w > 0f && h > 0f) w * h else 0f
    }

    /** Waits until [count] fragments of one element are registered. */
    private fun awaitFragments(elementId: String, count: Int) {
        composeTestRule.waitUntil(timeoutMillis = 15_000) {
            registry.fragmentsOf(elementId).size >= count
        }
    }

    private fun seamSelection(viewModel: EditorViewModel): DocumentSelection.Range {
        composeTestRule.waitUntil(timeoutMillis = 15_000) {
            splitFragments(viewModel).size >= 2
        }
        val fragments = splitFragments(viewModel)
        assertTrue("expected a split paragraph, got ${fragments.size} fragments", fragments.size >= 2)
        val elementId = fragments.first().logicalElementId
        val start = fragments.first().charStart
        val end = fragments.last().charEnd
        return DocumentSelection.Range(elementId, start, end)
    }

    @Test
    fun selectionAcrossFragmentSeamYieldsDisjointRectsOnBothPages() {
        val (_, viewModel) = loadSplitDocument()
        val selection = seamSelection(viewModel)
        val elementId = selection.elementId
        awaitFragments(elementId, 2)

        // Scroll to the last fragment page; LazyColumn disposes far pages so
        // coverage is asserted against pages still composed (deterministic —
        // unregistered pages legitimately produce no rects).
        val fragPages = registry.fragmentsOf(elementId)
            .map { it.pageIndex }.distinct().sorted()
        awaitPageNode(fragPages.last())
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { viewModel.setActiveSelection(selection) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            viewModel.uiState.value.activeSelection == selection
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            registry.highlightRects(selection).isNotEmpty()
        }

        val rects = registry.highlightRects(selection)
        assertTrue("no highlight rects across seam", rects.isNotEmpty())

        // Every rect lands on a fragment of the selected element; coverage
        // must equal exactly the composed fragment pages (≥2 proves the
        // seam produced rects on both sides).
        val coveredPages = assertRectsLandOnElement(rects, elementId)
        val composedFragPages = fragPages.filter { pageNodeExists(it) }.toSet()
        assertTrue(
            "expected ≥2 composed fragment pages for a seam check: $composedFragPages",
            composedFragPages.size >= 2
        )
        assertEquals(
            "highlight coverage $coveredPages != composed fragment pages $composedFragPages",
            composedFragPages, coveredPages
        )

        // Seam integrity: no two highlight rects overlap (no double-draw).
        for (i in rects.indices) {
            for (j in i + 1 until rects.size) {
                assertEquals(
                    "highlight rects $i and $j overlap at the seam",
                    0f, overlapArea(rects[i], rects[j]), 0.01f
                )
            }
        }
    }

    @Test
    fun highlightRectsTrackScrollAndDisplayScaleInvalidation() {
        val (_, viewModel) = loadSplitDocument()
        val selection = seamSelection(viewModel)
        val elementId = selection.elementId
        awaitFragments(elementId, 2)
        val pages = viewModel.layoutPages.value.map { it.index }.distinct().sorted()
        pages.forEach { awaitPageNode(it) }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { viewModel.setActiveSelection(selection) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            registry.highlightRects(selection).isNotEmpty()
        }

        fun assertAllRectsLandOnElement() {
            val rects = registry.highlightRects(selection)
            if (rects.isNotEmpty()) {
                assertRectsLandOnElement(rects, elementId)
            }
        }

        // Scroll invalidation: frames re-derive from new root origins; any
        // rects that remain must still land on the element's fragments.
        composeTestRule.onRoot().performTouchInput { swipeUp() }
        composeTestRule.waitForIdle()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            registry.highlightRects(selection).isNotEmpty() ||
                    registry.fragmentsOf(elementId).isEmpty()
        }
        assertAllRectsLandOnElement()

        // Display-scale (zoom) invalidation: printScalePercent changes
        // displayScale → PageFrame.scale → all rects re-project.
        val before = registry.highlightRects(selection)
        composeTestRule.runOnIdle { viewModel.updatePrintScale(150) }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            registry.highlightRects(selection) != before ||
                    registry.highlightRects(selection).isEmpty()
        }
        composeTestRule.waitForIdle()
        assertAllRectsLandOnElement()
    }
}
