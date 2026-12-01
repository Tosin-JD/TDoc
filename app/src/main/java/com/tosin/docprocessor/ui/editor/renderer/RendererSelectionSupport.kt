package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.domain.editor.CaretDirection
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.ui.editor.LocalSelectionDragController
import com.tosin.docprocessor.ui.editor.SelectionDragController
import com.tosin.docprocessor.ui.editor.selection.toSelectionRect

/** Slice of a document selection that belongs to [elementId], if any. */
internal fun rendererSelectionSlice(
    selection: DocumentSelection?,
    elementId: String
): DocumentSelection.Range? = when (selection) {
    is DocumentSelection.Range -> selection.takeIf { it.elementId == elementId }
    is DocumentSelection.Parts -> selection.sliceFor(elementId)
    null -> null
}

/** Stable per-field key; print fragments use their own fragment ids. */
internal fun rendererSurfaceKey(elementId: String): String = "mobile:$elementId"

/**
 * Projects a document selection onto a field selection, or collapses the field
 * when a multi-element selection moved elsewhere. IME compositions are never
 * disturbed; [toFieldOffset] maps content offsets to renderer field offsets.
 */
internal fun applyRendererSelectionSlice(
    value: TextFieldValue,
    activeSelection: DocumentSelection?,
    elementId: String,
    toFieldOffset: (Int) -> Int = { it }
): TextFieldValue {
    if (value.composition != null) return value
    val slice = rendererSelectionSlice(activeSelection, elementId)
    if (slice != null) {
        val range = TextRange(toFieldOffset(slice.min), toFieldOffset(slice.max))
        if (value.selection != range) return value.copy(selection = range)
    } else if (activeSelection is DocumentSelection.Parts && !value.selection.collapsed) {
        return value.copy(selection = TextRange(value.selection.min))
    }
    return value
}

/** Feeds a freshly measured Compose text layout into the shared registry. */
internal fun reportRendererTextLayout(
    controller: SelectionDragController,
    surfaceKey: String,
    elementId: String,
    elementIndex: Int,
    kind: DocumentSelection.Kind,
    layout: TextLayoutResult,
    bounds: Rect,
    fieldLength: Int,
    fieldOffsetStart: Int,
    contentStart: Int,
    contentEnd: Int,
    offsetBase: Int
) {
    if (layout.layoutInput.text.length < fieldLength) return
    controller.registry.registerLayout(
        surfaceKey = surfaceKey,
        elementId = elementId,
        elementIndex = elementIndex,
        kind = kind,
        layout = layout,
        fieldLength = fieldLength,
        fieldOffsetStart = fieldOffsetStart,
        contentStart = contentStart,
        contentEnd = contentEnd,
        offsetBase = offsetBase
    )
    controller.registry.registerBounds(surfaceKey, bounds.toSelectionRect())
}

/**
 * Continues a handle drag in document content offsets. A selection slice
 * supplies the stationary end directly; otherwise the field's own selection is
 * mapped through [toContentOffset].
 */
internal fun reportRendererHandleDrag(
    controller: SelectionDragController,
    surfaceKey: String,
    elementId: String,
    slice: DocumentSelection.Range?,
    fieldSelection: TextRange,
    position: Offset,
    endpoint: Int,
    toContentOffset: (Int) -> Int = { it }
) {
    val offset = if (slice != null) {
        if (endpoint == -1) slice.max else slice.min
    } else {
        toContentOffset(if (endpoint == -1) fieldSelection.max else fieldSelection.min)
    }
    controller.drag(
        position = position,
        anchor = CrossSelectionPolicy.Anchor(elementId = elementId, offset = offset),
        endpoint = endpoint,
        anchorSurfaceKey = surfaceKey
    )
}

/** Requests cross-block caret movement; false leaves the key to the field. */
internal fun reportRendererNavigationKey(
    controller: SelectionDragController,
    surfaceKey: String,
    elementId: String,
    value: TextFieldValue,
    direction: CaretDirection,
    toContentOffset: (Int) -> Int = { it }
): Boolean {
    if (!value.selection.collapsed) return false
    return controller.moveCaret(
        elementId = elementId,
        contentOffset = toContentOffset(value.selection.min),
        direction = direction,
        surfaceKey = surfaceKey
    )
}

/** Disposes a mobile surface registration when its row leaves composition. */
@Composable
internal fun rendererSelectionDragModifier(surfaceKey: String): Modifier {
    val controller = LocalSelectionDragController.current
    DisposableEffect(surfaceKey, controller) {
        onDispose { controller?.registry?.unregister(surfaceKey) }
    }
    return Modifier
}
