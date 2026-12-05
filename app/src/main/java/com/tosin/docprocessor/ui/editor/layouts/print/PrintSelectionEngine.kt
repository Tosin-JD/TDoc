package com.tosin.docprocessor.ui.editor.layouts.print

import android.text.Layout
import android.text.StaticLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.tosin.docprocessor.domain.editor.PrintSelectionPolicy
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter

/**
 * Read-only text selection for canvas-rendered print pages (WF-C32).
 *
 * The paginator retains an [StaticLayout] per [PositionedElement] in
 * [LayoutResult.TextLayout]; this engine maps page-point touch coordinates to
 * `(element, offset)` points, orders them via [PrintSelectionPolicy], exposes
 * per-line highlight rectangles in the renderer's pixel space, and extracts
 * the selected plain text for copying.
 *
 * Selection is confined to the elements of a single [PageView] (one page);
 * cross-page selection is a documented limitation.
 */
class PrintSelectionEngine(
    private val orderedElements: () -> List<PositionedElement>,
    private val unitConverter: UnitConverter
) {
    /** One selection endpoint: a positioned element plus a layout-text offset. */
    class Point internal constructor(
        val element: PositionedElement,
        val offset: Int
    ) {
        val key: String get() = element.elementId
        override fun equals(other: Any?): Boolean =
            other is Point && element.elementId == other.element.elementId &&
                    offset == other.offset

        override fun hashCode(): Int = 31 * element.elementId.hashCode() + offset
    }

    var anchor: Point? by mutableStateOf(null)
        private set
    var focus: Point? by mutableStateOf(null)
        private set

    val hasSelection: Boolean
        get() {
            val a = anchor
            val f = focus
            return a != null && f != null && a != f
        }

    private val order: Map<String, Int>
        get() = orderedElements().mapIndexed { i, e -> e.elementId to i }.toMap()

    private fun policyPoint(p: Point) = PrintSelectionPolicy.Point(p.key, p.offset)

    val range: PrintSelectionPolicy.Range?
        get() {
            val a = anchor ?: return null
            val f = focus ?: return null
            return PrintSelectionPolicy.ordered(policyPoint(a), policyPoint(f), order)
        }

    fun begin(xPt: Float, yPt: Float) {
        val hit = hitTest(xPt, yPt) ?: run { clear(); return }
        // Long-press selects the word under the finger; dragging then extends
        // the selection from that word's start.
        val (start, end) = wordBounds(hit.element, hit.offset)
        anchor = Point(hit.element, start)
        focus = Point(hit.element, end)
    }

    fun update(xPt: Float, yPt: Float) {
        val a = anchor ?: return
        focus = hitTest(xPt, yPt) ?: Point(a.element, a.elementTextLength())
    }

    fun clear() {
        anchor = null
        focus = null
    }

    // ------------------------------------------------------------------
    // Hit testing
    // ------------------------------------------------------------------

    /**
     * Maps a page-point position to the topmost text element under it.
     * Elements without a retained [StaticLayout] (images, tables, …) are not
     * selectable in this pass.
     */
    fun hitTest(xPt: Float, yPt: Float): Point? = hitTestIn(orderedElements(), xPt, yPt)

    /**
     * Hit-tests an explicit candidate list in reverse (topmost-first) order.
     * Edit-mode taps pass only the editable body text elements so story
     * blocks (page headers/footers/notes) can never become edit targets
     * (TODO10A A.2).
     */
    fun hitTestIn(candidates: List<PositionedElement>, xPt: Float, yPt: Float): Point? {
        val pxPerPt = unitConverter.ptToPx(1f)
        for (element in candidates.asReversed()) {
            if (!element.bounds.contains(xPt, yPt)) continue
            val layout = textLayout(element) ?: continue
            val localX = ((xPt - element.bounds.left) * pxPerPt)
                .coerceIn(0f, layout.width.toFloat())
            val localY = ((yPt - element.bounds.top) * pxPerPt)
                .coerceIn(0f, (layout.height - 1).coerceAtLeast(0).toFloat())
            val line = layout.getLineForVertical(localY.toInt())
            val offset = layout.getOffsetForHorizontal(line, localX)
                .coerceIn(0, layout.text.length)
            return Point(element, offset)
        }
        return null
    }

    // ------------------------------------------------------------------
    // Highlight geometry (renderer pixel space, pre-display-scale)
    // ------------------------------------------------------------------

    /**
     * Per-line highlight rectangles for the current selection, in the same
     * pixel space the [com.tosin.docprocessor.core.rendering.PrintElementRenderer]
     * draws into (i.e. `unitConverter.ptToPx` units, before `displayScale`).
     */
    fun highlightRects(): List<Rect> {
        val range = range?.takeUnless { PrintSelectionPolicy.isCollapsed(it) } ?: return emptyList()
        val rects = mutableListOf<Rect>()
        for (element in orderedElements()) {
            val key = element.elementId
            if (!PrintSelectionPolicy.intersects(range, key, order)) continue
            val layout = textLayout(element) ?: continue
            val text = layout.text.toString()
            val slice = PrintSelectionPolicy.elementSlice(range, key, text) ?: continue
            if (slice.isEmpty()) continue

            // Offset window inside this element's layout text.
            val from: Int
            val to: Int
            when {
                key == range.start.elementKey && key == range.end.elementKey -> {
                    from = PrintSelectionPolicy.clampOffset(range.start.offset, text.length)
                    to = PrintSelectionPolicy.clampOffset(range.end.offset, text.length)
                }

                key == range.start.elementKey -> {
                    from = PrintSelectionPolicy.clampOffset(range.start.offset, text.length)
                    to = text.length
                }

                key == range.end.elementKey -> {
                    from = 0
                    to = PrintSelectionPolicy.clampOffset(range.end.offset, text.length)
                }

                else -> {
                    from = 0
                    to = text.length
                }
            }
            if (to <= from) continue

            val originX = unitConverter.ptToPx(element.bounds.left)
            val originY = unitConverter.ptToPx(element.bounds.top)
            val maxX = unitConverter.ptToPx(element.bounds.right)
            val maxY = unitConverter.ptToPx(element.bounds.bottom)

            var line = layout.getLineForVertical(0)
            while (line < layout.lineCount) {
                val lineStart = layout.getLineStart(line)
                val lineEnd = layout.getLineEnd(line)
                val selStart = maxOf(from, lineStart)
                val selEnd = minOf(to, lineEnd)
                if (selStart < selEnd) {
                    val x1 = minOf(
                        layout.getPrimaryHorizontal(selStart),
                        layout.getPrimaryHorizontal(selEnd)
                    )
                    val x2 = maxOf(
                        layout.getSecondaryHorizontal(selStart),
                        layout.getSecondaryHorizontal(selEnd)
                    )
                    val left = (originX + minOf(x1, x2)).coerceIn(originX, maxX)
                    val right = (originX + maxOf(x1, x2)).coerceIn(originX, maxX)
                    val top = (originY + layout.getLineTop(line)).coerceIn(originY, maxY)
                    val bottom = (originY + layout.getLineBottom(line)).coerceIn(originY, maxY)
                    if (right > left && bottom > top) {
                        rects += Rect(left, top, right, bottom)
                    }
                }
                if (lineEnd >= to) break
                line++
            }
        }
        return rects
    }

    /** Plain text of the current selection, or null when nothing is selected. */
    fun selectedText(): String? {
        val range = range?.takeUnless { PrintSelectionPolicy.isCollapsed(it) } ?: return null
        val parts = mutableListOf<String>()
        for (element in orderedElements()) {
            val key = element.elementId
            if (!PrintSelectionPolicy.intersects(range, key, order)) continue
            val layout = textLayout(element) ?: continue
            val slice = PrintSelectionPolicy.elementSlice(range, key, layout.text.toString())
                ?: continue
            if (slice.isNotEmpty()) parts += slice
        }
        return PrintSelectionPolicy.joinText(parts).ifEmpty { null }
    }

    // ------------------------------------------------------------------

    private fun textLayout(element: PositionedElement): StaticLayout? =
        (element.layoutResult as? LayoutResult.TextLayout)?.layout

    private fun Point.elementTextLength(): Int =
        textLayout(element)?.text?.length ?: 0

    /** Expands [offset] to the surrounding word boundaries in the layout text. */
    private fun wordBounds(element: PositionedElement, offset: Int): Pair<Int, Int> {
        val text = textLayout(element)?.text ?: return offset to offset
        val length = text.length
        val clamped = offset.coerceIn(0, length)
        if (length == 0) return 0 to 0

        val boundaries = sortedSetOf(0, length)
        val iterator = java.text.BreakIterator.getWordInstance().apply {
            setText(text.toString())
        }
        iterator.first()
        while (true) {
            val boundary = iterator.next()
            if (boundary == java.text.BreakIterator.DONE || boundary > length) break
            boundaries += boundary
        }
        val edges = boundaries.toList()

        // Region containing the caret: [prevEdge, nextEdge). A caret exactly on
        // an interior boundary prefers the word before it (Word-like).
        val nextIndex = edges.indexOfFirst { it >= clamped }
        val start: Int
        val end: Int
        when {
            nextIndex <= 0 -> {
                start = edges.first()
                end = edges.getOrElse(1) { length }
            }

            edges[nextIndex] == clamped && nextIndex > 0 -> {
                start = edges[nextIndex - 1]
                end = clamped
            }

            else -> {
                start = edges[nextIndex - 1]
                end = edges[nextIndex]
            }
        }
        return start.coerceIn(0, length) to end.coerceIn(0, length)
    }
}
