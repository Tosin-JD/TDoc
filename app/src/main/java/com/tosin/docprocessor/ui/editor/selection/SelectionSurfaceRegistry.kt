package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect as ComposeRect
import androidx.compose.ui.text.TextLayoutResult
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.TextFlowSelectionPolicy
import com.tosin.docprocessor.domain.editor.LineBox
import com.tosin.docprocessor.domain.editor.SelectableSurface
import com.tosin.docprocessor.domain.editor.SelectionAnchor
import com.tosin.docprocessor.domain.editor.SelectionPoint
import com.tosin.docprocessor.domain.editor.SelectionRect
import com.tosin.docprocessor.domain.editor.TextHit
import com.tosin.docprocessor.domain.layout.LayoutFragment

/**
 * UI-side adapter between Compose text fields and the pure
 * [CrossSelectionPolicy] geometry helpers.
 *
 * It holds no document state and never mutates a document: it only retains the
 * latest measured geometry for each live editable surface so a drag can be
 * translated into document content offsets and back into highlight rectangles.
 */
class SelectionSurfaceRegistry {

    private data class Record(
        val surfaceKey: String,
        val elementId: String,
        val elementIndex: Int,
        val kind: DocumentSelection.Kind,
        var bounds: SelectionRect,
        var layout: TextLayoutResult?,
        var fieldLength: Int,
        val fieldOffsetStart: Int,
        val contentStart: Int,
        val contentEnd: Int,
        val offsetBase: Int
    ) {
        fun toSurface(): SelectableSurface {
            val lines = layout?.toLineBoxes()
                ?: listOf(
                    LineBox(
                        start = 0,
                        end = fieldLength.coerceAtLeast(0),
                        top = 0f,
                        bottom = bounds.height.coerceAtLeast(0f),
                        left = 0f,
                        right = bounds.width.coerceAtLeast(0f)
                    )
                )
            return SelectableSurface(
                surfaceKey = surfaceKey,
                elementId = elementId,
                elementIndex = elementIndex,
                kind = kind,
                bounds = bounds,
                lines = lines,
                fieldLength = fieldLength,
                fieldOffsetStart = fieldOffsetStart,
                contentStart = contentStart,
                contentEnd = contentEnd,
                offsetBase = offsetBase
            )
        }
    }

    private val records = LinkedHashMap<String, Record>()
    private var layoutFragmentsProvider: () -> List<LayoutFragment> = { emptyList() }
    private val _version = mutableStateOf(0)

    /** Supplies layout-derived fragments for uncomposed/offscreen pages. */
    fun setLayoutFragmentsProvider(provider: () -> List<LayoutFragment>) {
        layoutFragmentsProvider = provider
        bumpVersion()
    }

    /** Incremented whenever geometry changes so overlays can recompose. */
    val version: State<Int> get() = _version

    private fun bumpVersion() {
        _version.value++
    }

    /** Registers or refreshes the measured layout of one surface. */
    fun registerLayout(
        surfaceKey: String,
        elementId: String,
        elementIndex: Int,
        kind: DocumentSelection.Kind,
        layout: TextLayoutResult,
        fieldLength: Int,
        fieldOffsetStart: Int = 0,
        contentStart: Int = 0,
        contentEnd: Int = fieldLength,
        offsetBase: Int = 0
    ) {
        val existing = records[surfaceKey]
        // Registration happens from layout/positioning callbacks. Bumping the
        // version unconditionally would invalidate composition from inside the
        // layout phase and re-enter it forever, so identical reports are no-ops.
        if (existing != null &&
            existing.elementId == elementId &&
            existing.elementIndex == elementIndex &&
            existing.kind == kind &&
            existing.layout contentMatches layout &&
            existing.fieldLength == fieldLength &&
            existing.fieldOffsetStart == fieldOffsetStart &&
            existing.contentStart == contentStart &&
            existing.contentEnd == contentEnd &&
            existing.offsetBase == offsetBase
        ) {
            return
        }
        records[surfaceKey] = Record(
            surfaceKey = surfaceKey,
            elementId = elementId,
            elementIndex = elementIndex,
            kind = kind,
            bounds = existing?.bounds ?: SelectionRect(0f, 0f, 0f, 0f),
            layout = layout,
            fieldLength = fieldLength,
            fieldOffsetStart = fieldOffsetStart,
            contentStart = contentStart,
            contentEnd = contentEnd,
            offsetBase = offsetBase
        )
        bumpVersion()
    }

    /** Updates the root bounds of a surface registered earlier. */
    fun registerBounds(surfaceKey: String, bounds: SelectionRect) {
        val record = records[surfaceKey] ?: return
        // Sub-pixel jitter between measure passes must not invalidate
        // composition, or the surface would keep re-registering itself.
        if (record.bounds.approximatelyEquals(bounds)) return
        record.bounds = bounds
        bumpVersion()
    }

    /**
     * Legacy adapter: creates a one-line surface when no Compose layout has
     * been reported yet (used by print fragments before their first layout).
     */
    fun registerBounds(
        surfaceKey: String,
        elementId: String,
        elementIndex: Int,
        kind: DocumentSelection.Kind,
        bounds: SelectionRect,
        fieldLength: Int,
        contentStart: Int,
        contentEnd: Int,
        offsetBase: Int
    ) {
        val existing = records[surfaceKey]
        if (existing != null &&
            existing.elementId == elementId &&
            existing.elementIndex == elementIndex &&
            existing.kind == kind &&
            existing.bounds.approximatelyEquals(bounds) &&
            existing.fieldLength == fieldLength &&
            existing.contentStart == contentStart &&
            existing.contentEnd == contentEnd &&
            existing.offsetBase == offsetBase
        ) {
            return
        }
        records[surfaceKey] = Record(
            surfaceKey = surfaceKey,
            elementId = elementId,
            elementIndex = elementIndex,
            kind = kind,
            bounds = bounds,
            layout = existing?.layout,
            fieldLength = fieldLength,
            fieldOffsetStart = existing?.fieldOffsetStart ?: 0,
            contentStart = contentStart,
            contentEnd = contentEnd,
            offsetBase = offsetBase
        )
        bumpVersion()
    }

    fun unregister(surfaceKey: String) {
        if (records.remove(surfaceKey) != null) bumpVersion()
    }

    fun snapshot(): List<SelectableSurface> {
        val liveSurfaces = records.values.map { it.toSurface() }
        val liveKeys = liveSurfaces.mapTo(HashSet()) { "${it.elementId}:${it.contentStart}:${it.contentEnd}" }
        val layoutSurfaces = layoutFragmentsProvider().mapIndexedNotNull { index, fragment ->
            val start = fragment.modelStart.utf16Offset
            val end = fragment.modelEnd.utf16Offset
            val key = "${fragment.blockId}:$start:$end"
            if (key in liveKeys) return@mapIndexedNotNull null
            val width = (fragment.bounds.right - fragment.bounds.left).coerceAtLeast(0f)
            val height = (fragment.bounds.bottom - fragment.bounds.top).coerceAtLeast(0f)
            val length = (end - start).coerceAtLeast(0)
            SelectableSurface(
                surfaceKey = "layout:${fragment.pageIndex}:${fragment.blockId}:$start",
                elementId = fragment.blockId,
                elementIndex = index,
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                bounds = SelectionRect(
                    left = fragment.bounds.left,
                    top = fragment.bounds.top,
                    right = fragment.bounds.right,
                    bottom = fragment.bounds.bottom
                ),
                lines = listOf(
                    LineBox(
                        start = 0,
                        end = length,
                        top = 0f,
                        bottom = height,
                        left = 0f,
                        right = width
                    )
                ),
                fieldLength = length,
                fieldOffsetStart = 0,
                contentStart = start,
                contentEnd = end,
                offsetBase = start
            )
        }
        return liveSurfaces + layoutSurfaces
    }

    /** Resolves a point using Compose glyph geometry when a layout is available. */
    fun hitTest(point: SelectionPoint): TextHit? {
        val surface = TextFlowSelectionPolicy.resolveSurface(snapshot(), point) ?: return null
        val layout = records[surface.surfaceKey]?.layout
        val local = Offset(point.x - surface.bounds.left, point.y - surface.bounds.top)
        val fieldOffset = if (layout != null) {
            layout.getOffsetForPosition(local).coerceIn(0, surface.fieldLength)
        } else {
            TextFlowSelectionPolicy.fieldOffsetAt(surface, point)
        }
        return TextHit(
            surface = surface,
            fieldOffset = fieldOffset,
            contentOffset = surface.fieldToContent(fieldOffset)
        )
    }

    fun highlightRects(selection: DocumentSelection): List<SelectionRect> =
        TextFlowSelectionPolicy.highlightRects(snapshot(), selection)

    fun caretRect(selection: DocumentSelection): SelectionRect? =
        TextFlowSelectionPolicy.caretRect(snapshot(), selection)

    /** Returns the root-space caret-sized rect at the start of [selection]. */
    fun startHandleRect(selection: DocumentSelection): SelectionRect? {
        val (el, off, kind) = when (selection) {
            is DocumentSelection.Range -> Triple(selection.elementId, selection.min, selection.kind)
            is DocumentSelection.Parts -> {
                val first = selection.parts.firstOrNull() ?: return null
                Triple(first.elementId, first.min, first.kind)
            }
        }
        return caretRect(DocumentSelection.Range(elementId = el, start = off, end = off, kind = kind))
    }

    /** Returns the root-space caret-sized rect at the end of [selection]. */
    fun endHandleRect(selection: DocumentSelection): SelectionRect? {
        val (el, off, kind) = when (selection) {
            is DocumentSelection.Range -> Triple(selection.elementId, selection.max, selection.kind)
            is DocumentSelection.Parts -> {
                val last = selection.parts.lastOrNull() ?: return null
                Triple(last.elementId, last.max, last.kind)
            }
        }
        return caretRect(DocumentSelection.Range(elementId = el, start = off, end = off, kind = kind))
    }

    fun anchorFrom(elementId: String, offset: Int, surfaceKey: String? = null): SelectionAnchor? =
        TextFlowSelectionPolicy.anchorFrom(snapshot(), elementId, offset, surfaceKey)
}

/**
 * Text layout equality that survives re-measurement.
 *
 * A `TextLayoutResult` is a fresh object on every measure pass, so identity
 * comparison would make every re-measure look like a change and re-invalidate
 * composition in a loop. What hit-testing actually depends on is the text, the
 * measured size and the line breaks.
 */
/** Sub-pixel tolerance for geometry equality. */
private fun SelectionRect.approximatelyEquals(other: SelectionRect): Boolean =
    kotlin.math.abs(left - other.left) < 0.5f &&
        kotlin.math.abs(top - other.top) < 0.5f &&
        kotlin.math.abs(right - other.right) < 0.5f &&
        kotlin.math.abs(bottom - other.bottom) < 0.5f

private infix fun TextLayoutResult?.contentMatches(other: TextLayoutResult?): Boolean {
    if (this === other) return true
    if (this == null || other == null) return false
    if (lineCount != other.lineCount) return false
    if (size != other.size) return false
    if (layoutInput.text.length != other.layoutInput.text.length) return false
    if (layoutInput.text != other.layoutInput.text) return false
    for (line in 0 until lineCount) {
        if (getLineStart(line) != other.getLineStart(line)) return false
        if (getLineEnd(line) != other.getLineEnd(line)) return false
        if (getLineTop(line) != other.getLineTop(line)) return false
    }
    return true
}

internal fun ComposeRect.toSelectionRect(): SelectionRect =
    SelectionRect(left, top, right, bottom)

internal fun Offset.toSelectionPoint(): SelectionPoint = SelectionPoint(x, y)

internal fun TextLayoutResult.toLineBoxes(): List<LineBox> =
    (0 until lineCount).map { index ->
        val start = getLineStart(index)
        val end = getLineEnd(index)
        LineBox(
            start = start,
            end = end,
            top = getLineTop(index).toFloat(),
            bottom = getLineBottom(index).toFloat(),
            left = getLineLeft(index),
            right = getLineRight(index)
        )
    }
