package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.SelectionRect
import com.tosin.docprocessor.ui.editor.SelectionDragController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Hands a long-press drag on the shared edit surface to
 * [SelectionDragController] and auto-scrolls the list near viewport edges.
 * Uses [PointerEventPass.Initial] so child `BasicTextField`s do not swallow
 * cross-block long-press drags, while leaving normal taps and double-taps
 * unconsumed for child fields.
 */
internal fun Modifier.crossSelectionDrag(
    controller: SelectionDragController?,
    enabled: Boolean,
    listBounds: MutableState<Rect>,
    scope: CoroutineScope,
    onAutoScroll: suspend (Float) -> Unit
): Modifier = pointerInput(controller, enabled, listBounds, scope, onAutoScroll) {
    if (!enabled || controller == null) return@pointerInput
    val edgePx = with(density) { 56.dp.toPx() }
    val maxSpeedPx = with(density) { 14.dp.toPx() }
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
    fun rootPosition(position: Offset): Offset {
        val bounds = listBounds.value
        return Offset(position.x + bounds.left, position.y + bounds.top)
    }

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val downTime = System.currentTimeMillis()
        var longPressed = false
        var active = true

        while (active) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                if (longPressed) {
                    change.consume()
                    controller.end()
                }
                active = false
                break
            }

            if (!longPressed) {
                val moved = (change.position - down.position).getDistance() > touchSlop
                if (moved) {
                    // Normal scroll or child drag before long-press timeout.
                    active = false
                    break
                }
                if (System.currentTimeMillis() - downTime >= longPressTimeoutMs) {
                    longPressed = controller.beginWordSelection(rootPosition(down.position))
                    if (!longPressed) {
                        active = false
                        break
                    }
                    change.consume()
                }
            } else {
                change.consume()
                val bounds = listBounds.value
                if (bounds.height > 0f) {
                    val delta = SelectionRect(
                        bounds.left, bounds.top, bounds.right, bounds.bottom
                    ).autoScrollDelta(change.position.y + bounds.top, edgePx, maxSpeedPx)
                    if (delta != 0f) scope.launch { onAutoScroll(delta) }
                }
                controller.drag(rootPosition(change.position))
            }
        }
    }
}
