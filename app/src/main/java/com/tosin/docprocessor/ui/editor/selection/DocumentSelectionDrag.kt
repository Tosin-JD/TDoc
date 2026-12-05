package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange

/** Events emitted by [documentSelectionDrag]. */
sealed interface DocumentSelectionDragEvent {
    /** Long-press recognized on a text surface; [hit] is non-null. */
    data class Begin(val hit: SelectionAnchor) : DocumentSelectionDragEvent

    /**
     * Pointer moved during an active selection drag. [hit] is null when the
     * pointer is outside every surface (caller keeps last valid focus).
     * [scrollDeltaPx] is a signed edge auto-scroll request in pixels, or 0.
     */
    data class Move(
        val position: Offset,
        val hit: SelectionAnchor?,
        val scrollDeltaPx: Float
    ) : DocumentSelectionDragEvent

    /** Drag ended (pointer up). */
    data object End : DocumentSelectionDragEvent

    /** Gesture cancelled (pointer cancelled / composition lost). */
    data object Cancel : DocumentSelectionDragEvent
}

/**
 * TODO10B B.4/B.7 — document-level long-press-drag selection detector.
 *
 * Taps and scrolls are never consumed: [awaitLongPressOrCancellation]
 * returns null when the pointer moves past touch slop first, leaving
 * LazyColumn scroll and tap-to-caret untouched. Only after long-press
 * recognition are move events consumed.
 *
 * Edge auto-scroll is *requested* via [DocumentSelectionDragEvent.Move]
 * .scrollDeltaPx (suspend scroll calls are not allowed inside the pointer
 * input scope); the caller applies it on its own coroutine.
 *
 * @param hitTest converts a point in this modifier's local coordinate space
 *   into a platform-neutral [SelectionAnchor] (mobile: root px → registry;
 *   print: page-local px → root px → fragment registry).
 * @param viewportHeightPx current viewport height in the detector's local
 *   coordinate space (pixels).
 * @param autoScrollEdgePx distance from viewport edge that triggers scroll.
 * @param autoScrollMaxPx maximum scroll delta per move event.
 * @param onEvent gesture lifecycle events.
 */
fun Modifier.documentSelectionDrag(
    hitTest: (Offset) -> SelectionAnchor?,
    viewportHeightPx: () -> Float,
    autoScrollEdgePx: Float,
    autoScrollMaxPx: Float,
    onEvent: (DocumentSelectionDragEvent) -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val longPress = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        val position = longPress.position

        val initialHit = hitTest(position)
        if (initialHit == null) return@awaitEachGesture
        onEvent(DocumentSelectionDragEvent.Begin(initialHit))

        var lastPosition = position
        while (true) {
            val change = awaitMoveOrEnd(down.id) ?: break
            lastPosition = change.position
            if (change.positionChange() != Offset.Zero) change.consume()

            var scrollDelta = 0f
            val viewportHeight = viewportHeightPx()
            if (viewportHeight > 0f) {
                val distanceToEdge = minOf(lastPosition.y, viewportHeight - lastPosition.y)
                if (distanceToEdge < autoScrollEdgePx) {
                    val direction = if (lastPosition.y < viewportHeight / 2f) -1f else 1f
                    val intensity = 1f - (distanceToEdge / autoScrollEdgePx).coerceIn(0f, 1f)
                    scrollDelta = direction * autoScrollMaxPx * intensity
                }
            }
            onEvent(
                DocumentSelectionDragEvent.Move(
                    position = lastPosition,
                    hit = hitTest(lastPosition),
                    scrollDeltaPx = scrollDelta
                )
            )
        }
        onEvent(DocumentSelectionDragEvent.End)
    }
}

/**
 * Polls pointer events on the Initial pass until the pointer moves or is
 * released. [awaitDragOrCancellation] cannot be used: it waits for touch
 * slop, which a stationary long-press never crosses again.
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.awaitMoveOrEnd(pointerId: PointerId): PointerInputChange? {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == pointerId } ?: return null
        if (!change.pressed) return null
        if (change.positionChange() != Offset.Zero ||
            change.previousPosition != change.position
        ) {
            return change
        }
        // Stationary events are skipped.
    }
}
