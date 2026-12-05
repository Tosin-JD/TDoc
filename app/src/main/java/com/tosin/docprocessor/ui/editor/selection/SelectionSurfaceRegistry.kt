package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import kotlin.math.abs

/**
 * TODO10B B.1 — live registry of every rendered mobile text surface.
 *
 * Decision record: this registry superseded the `MobileLayoutSnapshot`/
 * `MobileLayoutRevisionCache` DTOs, which were deleted in TODO10F as dead
 * code. `TextLayoutResult` gives exact `getOffsetForPosition`/
 * `getBoundingBox` queries that the snapshot's fraction-based `hitTestUtf16`
 * could not, and a live registry tolerates per-frame scroll/reflow updates
 * that immutable snapshots could not.
 *
 * The registry holds geometry only — no text content, no spans, no
 * mutation. Records are keyed by stable surface key (`"mobile:$elementId"`),
 * survive recomposition, and die on dispose. All coordinates are root-space
 * pixels (matching `LayoutCoordinates.boundsInRoot()`).
 *
 * TODO10E E.3 — measurement ownership contract:
 * Each surface registers the layout that *painted* it; selection geometry
 * (hit-test, highlight rects) derives from that registered layout. The
 * active field's caret derives from the field's own `onTextLayout`.
 * Ownership per surface kind:
 * - Mobile paragraph/heading/cell: Compose `TextLayoutResult` everywhere —
 *   one engine, drift bounded by [SelectionGeometryTolerance].
 * - Print fragment: Android `StaticLayout` owns paint + selection geometry
 *   (see `PrintSurfaceRegistry`); the Compose `BasicTextField` owns only
 *   the caret — divergence beyond [SelectionGeometryTolerance] is a defect.
 * Do not unify the engines; divergence is measured, not eliminated.
 */
class SelectionSurfaceRegistry {

    /**
     * TODO10D D.2 — identity of a table-cell surface. [tableId] is the flat
     * `DocumentElement.Table.id` (cells are not flat elements, so
     * [Record.elementId] carries the owning table's id and [cell] carries
     * the grid address).
     */
    data class CellRef(val tableId: String, val row: Int, val column: Int)

    /**
     * One rendered text surface. [bounds] is the surface's hit area in root
     * pixels; [layoutLeft]/[layoutTop] is the origin of the
     * [TextLayoutResult] coordinate space inside that area, also in root
     * pixels (paragraph/heading text is drawn below row padding).
     * [cell] is non-null for table-cell surfaces (TODO10D D.2).
     */
    class Record(
        val surfaceKey: String,
        val elementId: String,
        val elementIndex: Int,
        val kind: DocumentSelection.Kind,
        val contentLength: Int,
        val labelPrefixLength: Int,
        var bounds: SelectionRect,
        var layoutLeft: Float,
        var layoutTop: Float,
        var layout: TextLayoutResult?,
        val cell: CellRef? = null
    ) {
        /** Rendered (field/model) offset → content offset (label excluded). */
        fun contentOffsetOf(renderedOffset: Int): Int =
            (renderedOffset - labelPrefixLength).coerceIn(0, contentLength)

        /** Content offset → rendered (field/model) offset. */
        fun renderedOffsetOf(contentOffset: Int): Int =
            (contentOffset + labelPrefixLength).coerceIn(0, Int.MAX_VALUE)
    }

    /** Result of a hit-test: the surface plus both offset spaces. */
    data class Hit(
        val record: Record,
        val renderedOffset: Int,
        override val contentOffset: Int
    ) : SelectionAnchor {
        override val elementId: String get() = record.elementId
    }

    private val records = LinkedHashMap<String, Record>()
    private val _version = mutableStateOf(0)

    /** Incremented on any geometry change so overlays can recompose. */
    val version: State<Int> get() = _version

    private fun bumpVersion() {
        _version.value++
    }

    /**
     * Registers or refreshes a surface's measured layout. [bounds] is the
     * hit area; [layoutLeft]/[layoutTop] locate the text layout inside it.
     * Identical reports are no-ops (registration fires from layout
     * callbacks; unconditional bumps would re-enter composition).
     */
    fun registerLayout(
        surfaceKey: String,
        elementId: String,
        elementIndex: Int,
        kind: DocumentSelection.Kind,
        contentLength: Int,
        labelPrefixLength: Int,
        bounds: SelectionRect,
        layoutLeft: Float,
        layoutTop: Float,
        layout: TextLayoutResult?,
        cell: CellRef? = null
    ) {
        val existing = records[surfaceKey]
        if (existing != null &&
            existing.elementId == elementId &&
            existing.elementIndex == elementIndex &&
            existing.kind == kind &&
            existing.contentLength == contentLength &&
            existing.labelPrefixLength == labelPrefixLength &&
            existing.cell == cell &&
            existing.layout contentMatches layout &&
            existing.bounds.approximatelyEquals(bounds) &&
            abs(existing.layoutLeft - layoutLeft) < 0.5f &&
            abs(existing.layoutTop - layoutTop) < 0.5f
        ) {
            return
        }
        records[surfaceKey] = Record(
            surfaceKey = surfaceKey,
            elementId = elementId,
            elementIndex = elementIndex,
            kind = kind,
            contentLength = contentLength,
            labelPrefixLength = labelPrefixLength,
            bounds = bounds,
            layoutLeft = layoutLeft,
            layoutTop = layoutTop,
            layout = layout,
            cell = cell
        )
        bumpVersion()
    }

    /** Updates only the hit bounds of an already-registered surface. */
    fun updateBounds(surfaceKey: String, bounds: SelectionRect) {
        val record = records[surfaceKey] ?: return
        if (record.bounds.approximatelyEquals(bounds)) return
        record.bounds = bounds
        bumpVersion()
    }

    fun unregister(surfaceKey: String) {
        if (records.remove(surfaceKey) != null) bumpVersion()
    }

    /** Drops records whose keys are not in [validKeys] (LazyColumn churn). */
    fun retainOnly(validKeys: Set<String>) {
        val removed = records.keys.filter { it !in validKeys }
        if (removed.isNotEmpty()) {
            removed.forEach { records.remove(it) }
            bumpVersion()
        }
    }

    /** All live surfaces sorted by document order (cells included, TODO10D). */
    fun surfacesInDocumentOrder(): List<Record> =
        records.values.sortedWith(compareBy({ it.elementIndex }, { it.surfaceKey }))

    fun surface(elementId: String): Record? =
        records.values.firstOrNull { it.elementId == elementId && it.cell == null }

    /**
     * Hit-tests a root-space point for *document-level* selection.
     * Cell surfaces (TODO10D D.2/D.5) are geometry-only for now: they are
     * excluded so a drag over a table keeps the pre-Phase-3 behaviour
     * (no document selection) until cross-cell selection lands.
     */
    fun hitTest(rootX: Float, rootY: Float): Hit? {
        val record = records.values.firstOrNull {
            it.cell == null && it.bounds.contains(rootX, rootY)
        } ?: return null
        val layout = record.layout ?: return null
        val local = Offset(rootX - record.layoutLeft, rootY - record.layoutTop)
        val rendered = layout.getOffsetForPosition(local)
            .coerceIn(0, layout.layoutInput.text.length)
        val content = record.contentOffsetOf(rendered)
        return Hit(record, rendered, content)
    }

    /**
     * Per-line highlight rectangles (root-space pixels) for every slice of
     * [selection] whose surface is registered. Parts whose surface is
     * scrolled off simply produce no rects.
     */
    fun highlightRects(selection: DocumentSelection): List<Rect> {
        val slices = CrossSelectionPolicy.slices(selection)
        val result = mutableListOf<Rect>()
        slices.values.forEach { slice ->
            val record = surface(slice.elementId) ?: return@forEach
            val layout = record.layout ?: return@forEach
            if (slice.collapsed) return@forEach
            val renderedStart = record.renderedOffsetOf(slice.min)
                .coerceIn(0, layout.layoutInput.text.length)
            val renderedEnd = record.renderedOffsetOf(slice.max)
                .coerceIn(0, layout.layoutInput.text.length)
            if (renderedStart >= renderedEnd) return@forEach
            layout.selectionLineRects(renderedStart, renderedEnd).forEach { line ->
                result += Rect(
                    left = record.layoutLeft + line.left,
                    top = record.layoutTop + line.top,
                    right = record.layoutLeft + line.right,
                    bottom = record.layoutTop + line.bottom
                )
            }
        }
        return result
    }

    /** Convenience for tests/diagnostics: content text length check. */
    fun contentLengthOf(elementId: String): Int? = surface(elementId)?.contentLength
}

/**
 * Per-line rects (layout-local pixels) covering text offsets
 * `[start, end)`. `TextLayoutResult.getBoundingBox` only accepts a single
 * offset on this Compose version, so line boxes are assembled from line
 * metrics + `getHorizontalPosition` for partial first/last lines.
 */
private fun TextLayoutResult.selectionLineRects(start: Int, end: Int): List<Rect> {
    val textLength = layoutInput.text.length
    val clampedStart = start.coerceIn(0, textLength)
    val clampedEnd = end.coerceIn(0, textLength)
    val result = mutableListOf<Rect>()
    for (line in 0 until lineCount) {
        val lineStart = getLineStart(line)
        val lineEnd = getLineEnd(line).coerceAtMost(textLength)
        // A line is covered when the selection intersects [lineStart, lineEnd);
        // an empty line (lineStart == lineEnd, e.g. a blank line) is covered
        // when the selection strictly contains its position.
        val covered = if (lineStart == lineEnd) {
            clampedStart <= lineStart && clampedEnd > lineStart
        } else {
            clampedStart < lineEnd && clampedEnd > lineStart
        }
        if (!covered) continue
        val selStart = maxOf(clampedStart, lineStart)
        val selEnd = minOf(clampedEnd, maxOf(lineEnd, lineStart + 1))
        val left = if (selStart <= lineStart) {
            getLineLeft(line)
        } else {
            getHorizontalPosition(selStart, true)
        }
        val right = if (selEnd >= lineEnd) {
            getLineRight(line)
        } else {
            getHorizontalPosition(selEnd, true)
        }
        result += Rect(
            left = minOf(left, right),
            top = getLineTop(line),
            right = maxOf(left, right),
            bottom = getLineBottom(line)
        )
    }
    return result
}

/**
 * TODO10D D.2 — ambient registry for table-cell surfaces inside
 * `TableGrid`/`CellText`, which sit below the layout that owns the registry
 * instance. Null in print mode and in tests that do not provide one.
 */
val LocalSelectionSurfaceRegistry = compositionLocalOf<SelectionSurfaceRegistry?> { null }

private fun SelectionRect.contains(x: Float, y: Float): Boolean =
    x >= left && x <= right && y >= top && y <= bottom

private fun SelectionRect.approximatelyEquals(other: SelectionRect): Boolean =
    abs(left - other.left) < 0.5f &&
            abs(top - other.top) < 0.5f &&
            abs(right - other.right) < 0.5f &&
            abs(bottom - other.bottom) < 0.5f

/**
 * Text layout equality that survives re-measurement: a fresh
 * `TextLayoutResult` per pass must not invalidate composition forever.
 */
private infix fun TextLayoutResult?.contentMatches(other: TextLayoutResult?): Boolean {
    if (this === other) return true
    if (this == null || other == null) return false
    if (lineCount != other.lineCount) return false
    if (size != other.size) return false
    if (layoutInput.text != other.layoutInput.text) return false
    for (line in 0 until lineCount) {
        if (getLineStart(line) != other.getLineStart(line)) return false
        if (getLineEnd(line) != other.getLineEnd(line)) return false
        if (getLineTop(line) != other.getLineTop(line)) return false
    }
    return true
}
