package com.tosin.docprocessor.ui.editor.selection

import android.text.StaticLayout
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import kotlin.math.max
import kotlin.math.min

/**
 * TODO10C C.1/C.2/C.4 — live registry of print-layout text fragments.
 *
 * Print surfaces are [com.tosin.docprocessor.domain.model.layout.PositionedElement]s
 * painted on a canvas — not Compose items — so they cannot use
 * [SelectionSurfaceRegistry] (`TextLayoutResult`, root px). This registry is
 * the print adapter feeding the same [DocumentSelectionController]: it stores
 * one record per positioned fragment, maps root-space points through the
 * page's display transform into the fragment's retained `StaticLayout`
 * coordinate space, and converts layout offsets into logical document
 * offsets via the TODO10A fragment conventions
 * (`PrintFragmentResolver.layoutOffsetToDocument`).
 *
 * Coordinate spaces (single conversion each, TODO10C §C.3.2):
 * - **root px** — gesture positions after adding the layout root origin;
 *   what [hitTest]/[highlightRects] speak.
 * - **canvas px** — `unitConverter.ptToPx(pt)` units the paginator's
 *   `StaticLayout`s and `CanvasBlockPainter` draw in (pre-`displayScale`).
 * - **layout px** — offsets inside one fragment's `StaticLayout` text.
 *
 * A [PageFrame] maps canvas px → root px: `root = origin + scale * canvas`,
 * where `scale = ancestorScale * displayScale` (ancestor scale covers the
 * LazyColumn zoom `graphicsLayer`; `displayScale` is the fit-to-page scale).
 * Records hold only fragment-local data; the frame is refreshed separately
 * so scrolling/zooming never re-registers fragments.
 *
 * Selection identity stays logical: fragments of one paragraph share
 * `elementId`; per-fragment `[logicalStart, logicalEnd)` ranges partition
 * the element's content offsets, so a drag across a page break inside one
 * paragraph yields a single [DocumentSelection.Range].
 */
class PrintSurfaceRegistry {

    /**
     * Minimal text-layout metric surface over the paginator's retained
     * `StaticLayout`. An interface (not the concrete class) keeps offset
     * mapping and rect projection unit-testable on the JVM.
     */
    interface TextMetrics {
        val text: String
        val widthPx: Int
        val heightPx: Int
        val lineCount: Int
        fun lineForVertical(yPx: Int): Int
        fun offsetForHorizontal(line: Int, xPx: Float): Int
        fun lineStart(line: Int): Int
        fun lineEnd(line: Int): Int
        fun lineTop(line: Int): Int
        fun lineBottom(line: Int): Int
        fun primaryHorizontal(offset: Int): Float
        fun secondaryHorizontal(offset: Int): Float
    }

    /** [TextMetrics] backed by the retained Android [StaticLayout]. */
    class StaticLayoutMetrics(private val layout: StaticLayout) : TextMetrics {
        override val text: String get() = layout.text.toString()
        override val widthPx: Int get() = layout.width
        override val heightPx: Int get() = layout.height
        override val lineCount: Int get() = layout.lineCount
        override fun lineForVertical(yPx: Int): Int = layout.getLineForVertical(yPx)
        override fun offsetForHorizontal(line: Int, xPx: Float): Int =
            layout.getOffsetForHorizontal(line, xPx)

        override fun lineStart(line: Int): Int = layout.getLineStart(line)
        override fun lineEnd(line: Int): Int = layout.getLineEnd(line)
        override fun lineTop(line: Int): Int = layout.getLineTop(line)
        override fun lineBottom(line: Int): Int = layout.getLineBottom(line)
        override fun primaryHorizontal(offset: Int): Float = layout.getPrimaryHorizontal(offset)
        override fun secondaryHorizontal(offset: Int): Float = layout.getSecondaryHorizontal(offset)
    }

    /** One positioned text fragment registered for selection. */
    class Record(
        val surfaceKey: String,
        /** Logical element id — shared by all fragments of one element. */
        val elementId: String,
        val kind: DocumentSelection.Kind,
        /** Logical content length (list label excluded). */
        val contentLength: Int,
        val pageIndex: Int,
        /** Index inside `PageModel.elements`; fragments of one element are adjacent. */
        val orderInPage: Int,
        /** Fragment bounds in canvas px (`ptToPx` space, pre-displayScale). */
        val canvasBounds: SelectionRect,
        /** Logical offset where this fragment's content begins. */
        val logicalStart: Int,
        /** Logical offset where this fragment's content ends (exclusive). */
        val logicalEnd: Int,
        /** Label chars at the start of this fragment's layout text (0 for continuations). */
        val labelPrefixInLayout: Int,
        val metrics: TextMetrics?
    ) {
        /** Layout-text offset → logical content offset (TODO10A convention). */
        fun contentOffsetOf(layoutOffset: Int): Int =
            (logicalStart + (layoutOffset - labelPrefixInLayout).coerceAtLeast(0))
                .coerceIn(0, contentLength)

        /** Logical content offset → layout-text offset (inverse of [contentOffsetOf]). */
        fun layoutOffsetOf(contentOffset: Int): Int =
            labelPrefixInLayout + (contentOffset - logicalStart)

        /** `[logicalStart, logicalEnd)` coverage of this fragment. */
        fun coversLogical(offset: Int): Boolean = offset in logicalStart until logicalEnd
    }

    /** Result of a hit-test: the fragment plus both offset spaces. */
    class Hit(
        val record: Record,
        val layoutOffset: Int,
        override val contentOffset: Int
    ) : SelectionAnchor {
        override val elementId: String get() = record.elementId
    }

    /** Canvas-px → root-px transform for one page. */
    class PageFrame(
        val rootLeft: Float,
        val rootTop: Float,
        /** `ancestorScale * displayScale`: canvas px → root px. */
        val scale: Float
    )

    private val records = LinkedHashMap<String, Record>()
    private val frames = HashMap<Int, PageFrame>()
    private val _version = mutableStateOf(0)

    /** Incremented on any geometry change so overlays can recompose. */
    val version: State<Int> get() = _version

    private fun bumpVersion() {
        _version.value++
    }

    /**
     * Registers or refreshes the canvas→root transform of page [pageIndex].
     * [rootLeft]/[rootTop] are the page surface's `boundsInRoot().topLeft`
     * (already includes LazyColumn scroll + zoom); [scale] is
     * `ancestorScale * displayScale` where `ancestorScale` is
     * `boundsInRoot().width / surfaceWidthPx`.
     */
    fun updatePageFrame(pageIndex: Int, rootLeft: Float, rootTop: Float, scale: Float) {
        val existing = frames[pageIndex]
        if (existing != null &&
            kotlin.math.abs(existing.rootLeft - rootLeft) < 0.5f &&
            kotlin.math.abs(existing.rootTop - rootTop) < 0.5f &&
            kotlin.math.abs(existing.scale - scale) < 0.001f
        ) {
            return
        }
        frames[pageIndex] = PageFrame(rootLeft, rootTop, scale)
        bumpVersion()
    }

    fun removePageFrame(pageIndex: Int) {
        if (frames.remove(pageIndex) != null) bumpVersion()
    }

    /**
     * Registers or refreshes one fragment. Identical reports are no-ops so
     * per-layout-pass registration does not re-enter composition.
     */
    @Suppress("LongParameterList")
    fun registerFragment(
        surfaceKey: String,
        elementId: String,
        kind: DocumentSelection.Kind,
        contentLength: Int,
        pageIndex: Int,
        orderInPage: Int,
        canvasBounds: SelectionRect,
        logicalStart: Int,
        logicalEnd: Int,
        labelPrefixInLayout: Int,
        metrics: TextMetrics?
    ) {
        val existing = records[surfaceKey]
        if (existing != null &&
            existing.elementId == elementId &&
            existing.kind == kind &&
            existing.contentLength == contentLength &&
            existing.pageIndex == pageIndex &&
            existing.orderInPage == orderInPage &&
            existing.logicalStart == logicalStart &&
            existing.logicalEnd == logicalEnd &&
            existing.labelPrefixInLayout == labelPrefixInLayout &&
            existing.metrics === metrics &&
            existing.canvasBounds.approximatelyEquals(canvasBounds)
        ) {
            return
        }
        records[surfaceKey] = Record(
            surfaceKey = surfaceKey,
            elementId = elementId,
            kind = kind,
            contentLength = contentLength,
            pageIndex = pageIndex,
            orderInPage = orderInPage,
            canvasBounds = canvasBounds,
            logicalStart = logicalStart,
            logicalEnd = logicalEnd,
            labelPrefixInLayout = labelPrefixInLayout,
            metrics = metrics
        )
        bumpVersion()
    }

    fun unregister(surfaceKey: String) {
        if (records.remove(surfaceKey) != null) bumpVersion()
    }

    /** Drops this page's fragment records whose keys are not in [validKeys]. */
    fun retainPage(pageIndex: Int, validKeys: Set<String>) {
        val removed = records.values
            .filter { it.pageIndex == pageIndex && it.surfaceKey !in validKeys }
            .map { it.surfaceKey }
        if (removed.isNotEmpty()) {
            removed.forEach { records.remove(it) }
            bumpVersion()
        }
    }

    /** Drops every record and frame of [pageIndex] (page left the window). */
    fun unregisterPage(pageIndex: Int) {
        var removed = frames.remove(pageIndex) != null
        val keys = records.values.filter { it.pageIndex == pageIndex }.map { it.surfaceKey }
        keys.forEach { if (records.remove(it) != null) removed = true }
        if (removed) bumpVersion()
    }

    /** All registered fragments of [elementId] in document order. */
    fun fragmentsOf(elementId: String): List<Record> =
        records.values
            .filter { it.elementId == elementId }
            .sortedWith(compareBy({ it.pageIndex }, { it.orderInPage }, { it.surfaceKey }))

    /** All live fragments sorted by page, then position on the page. */
    fun surfacesInDocumentOrder(): List<Record> =
        records.values.sortedWith(compareBy({ it.pageIndex }, { it.orderInPage }, { it.surfaceKey }))

    fun surface(surfaceKey: String): Record? = records[surfaceKey]

    // ------------------------------------------------------------------
    // Hit testing (root px → fragment + logical offset)
    // ------------------------------------------------------------------

    /**
     * Maps a root-space point to the topmost registered fragment. Returns
     * null outside every fragment (margins, non-text elements, unregistered
     * pages). Only body text fragments are registered (C.1.5: header/footer
     * stories are excluded from Phase-2 selection).
     */
    fun hitTest(rootX: Float, rootY: Float): Hit? {
        for (record in records.values.toList().asReversed()) {
            val frame = frames[record.pageIndex] ?: continue
            val left = frame.rootLeft + frame.scale * record.canvasBounds.left
            val top = frame.rootTop + frame.scale * record.canvasBounds.top
            val right = frame.rootLeft + frame.scale * record.canvasBounds.right
            val bottom = frame.rootTop + frame.scale * record.canvasBounds.bottom
            if (rootX < left || rootX > right || rootY < top || rootY > bottom) continue
            val metrics = record.metrics ?: continue
            // canvas px → layout px (single conversion; mirrors
            // PrintSelectionEngine.hitTestIn's pt→px math).
            val canvasX = (rootX - frame.rootLeft) / frame.scale
            val canvasY = (rootY - frame.rootTop) / frame.scale
            val localX = (canvasX - record.canvasBounds.left)
                .coerceIn(0f, metrics.widthPx.toFloat())
            val localY = (canvasY - record.canvasBounds.top)
                .coerceIn(0f, (metrics.heightPx - 1).coerceAtLeast(0).toFloat())
            val line = metrics.lineForVertical(localY.toInt())
            val layoutOffset = metrics.offsetForHorizontal(line, localX)
                .coerceIn(0, metrics.text.length)
            return Hit(record, layoutOffset, record.contentOffsetOf(layoutOffset))
        }
        return null
    }

    // ------------------------------------------------------------------
    // Highlight geometry (root px, same space as hitTest)
    // ------------------------------------------------------------------

    /**
     * Per-line highlight rectangles for every slice of [selection], in root
     * pixels. Fragments of one logical element are handled independently:
     * the logical `[min, max)` slice is intersected with each fragment's
     * `[logicalStart, logicalEnd)` and converted back to layout-text offsets
     * before the per-line `StaticLayout` walk (same math as
     * `PrintSelectionEngine.highlightRects`, generalized to a fragment
     * window). Parts on unregistered (offscreen) pages produce no rects.
     */
    fun highlightRects(selection: DocumentSelection): List<Rect> {
        if (selection.collapsed) return emptyList()
        val slices = CrossSelectionPolicy.slices(selection)
        val result = mutableListOf<Rect>()
        slices.values.forEach { slice ->
            if (slice.collapsed) return@forEach
            fragmentsOf(slice.elementId).forEach { record ->
                val metrics = record.metrics ?: return@forEach
                val frame = frames[record.pageIndex] ?: return@forEach
                val overlapStart = max(slice.min, record.logicalStart)
                val overlapEnd = min(slice.max, record.logicalEnd)
                if (overlapStart >= overlapEnd) return@forEach
                val from = record.layoutOffsetOf(overlapStart)
                    .coerceIn(0, metrics.text.length)
                val to = record.layoutOffsetOf(overlapEnd)
                    .coerceIn(0, metrics.text.length)
                if (to <= from) return@forEach

                val originX = record.canvasBounds.left
                val originY = record.canvasBounds.top
                val maxX = record.canvasBounds.right
                val maxY = record.canvasBounds.bottom

                var line = metrics.lineForVertical(0)
                while (line < metrics.lineCount) {
                    val lineStart = metrics.lineStart(line)
                    val lineEnd = metrics.lineEnd(line)
                    val selStart = max(from, lineStart)
                    val selEnd = min(to, lineEnd)
                    if (selStart < selEnd) {
                        val x1 = min(
                            metrics.primaryHorizontal(selStart),
                            metrics.primaryHorizontal(selEnd)
                        )
                        val x2 = max(
                            metrics.secondaryHorizontal(selStart),
                            metrics.secondaryHorizontal(selEnd)
                        )
                        val left = (originX + min(x1, x2)).coerceIn(originX, maxX)
                        val right = (originX + max(x1, x2)).coerceIn(originX, maxX)
                        val top = (originY + metrics.lineTop(line)).coerceIn(originY, maxY)
                        val bottom = (originY + metrics.lineBottom(line)).coerceIn(originY, maxY)
                        if (right > left && bottom > top) {
                            result += Rect(
                                left = frame.rootLeft + frame.scale * left,
                                top = frame.rootTop + frame.scale * top,
                                right = frame.rootLeft + frame.scale * right,
                                bottom = frame.rootTop + frame.scale * bottom
                            )
                        }
                    }
                    if (lineEnd >= to) break
                    line++
                }
            }
        }
        return result
    }
}

private fun SelectionRect.approximatelyEquals(other: SelectionRect): Boolean =
    kotlin.math.abs(left - other.left) < 0.5f &&
            kotlin.math.abs(top - other.top) < 0.5f &&
            kotlin.math.abs(right - other.right) < 0.5f &&
            kotlin.math.abs(bottom - other.bottom) < 0.5f
