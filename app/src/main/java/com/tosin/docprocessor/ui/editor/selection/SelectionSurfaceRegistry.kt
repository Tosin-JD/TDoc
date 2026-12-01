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
    private val _version = mutableStateOf(0)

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
        records[surfaceKey]?.bounds = bounds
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

    fun snapshot(): List<SelectableSurface> = records.values.map { it.toSurface() }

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
