package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.CrossSelectionPolicy
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.editor.SelectionRect
import com.tosin.docprocessor.ui.editor.SelectionDragController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Renders huge, thumb-friendly selection and caret handles on the shared
 * document overlay so they are never clipped by individual block bounds and
 * can be dragged seamlessly across paragraphs, headers, and other blocks.
 */
@Composable
internal fun SelectionHandleOverlay(
    registry: SelectionSurfaceRegistry,
    selection: DocumentSelection?,
    controller: SelectionDragController?,
    origin: Offset,
    listBounds: Rect,
    scope: CoroutineScope,
    onAutoScroll: suspend (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selection == null || controller == null) return
    val version by registry.version
    val density = LocalDensity.current
    // Keep the interaction target large without letting it participate in
    // text layout: this box is hosted by the document overlay, not a row.
    val touchSizeDp = 80.dp
    val touchSizePx = with(density) { touchSizeDp.toPx() }
    val edgePx = with(density) { 56.dp.toPx() }
    val maxSpeedPx = with(density) { 14.dp.toPx() }
    val handleColor = MaterialTheme.colorScheme.primary
    val handleBorderColor = MaterialTheme.colorScheme.onPrimary

    val latestSelection by rememberUpdatedState(selection)
    val latestOrigin by rememberUpdatedState(origin)
    val latestListBounds by rememberUpdatedState(listBounds)

    val handles = remember(selection, version, origin) {
        if (selection.collapsed) {
            listOfNotNull(
                registry.caretRect(selection)?.let { rect ->
                    HandleSpec(
                        endpoint = 0,
                        localRect = rect.translated(-origin.x, -origin.y),
                        label = "Move cursor"
                    )
                }
            )
        } else {
            listOfNotNull(
                registry.startHandleRect(selection)?.let { rect ->
                    HandleSpec(
                        endpoint = -1,
                        localRect = rect.translated(-origin.x, -origin.y),
                        label = "Adjust selection start"
                    )
                },
                registry.endHandleRect(selection)?.let { rect ->
                    HandleSpec(
                        endpoint = 1,
                        localRect = rect.translated(-origin.x, -origin.y),
                        label = "Adjust selection end"
                    )
                }
            )
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        handles.forEach { spec ->
            val boxLeft = spec.localRect.left - touchSizePx / 2f
            // Center the target over the visual handle. Keeping the caret at
            // the top edge made the lower half of the target feel detached.
            val boxTop = spec.localRect.bottom - touchSizePx * 0.18f
            Box(
                modifier = Modifier
                    .offset { IntOffset(boxLeft.roundToInt(), boxTop.roundToInt()) }
                    .size(touchSizeDp)
                    .testTag("selection-handle-${spec.endpoint}")
                    .semantics { contentDescription = spec.label }
                    .pointerInput(controller, spec.endpoint) {
                        var anchor = selectionAnchorFor(latestSelection, spec.endpoint)
                        var currentRoot = Offset.Zero
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            down.consume()
                            val sel = latestSelection
                            anchor = selectionAnchorFor(sel, spec.endpoint)
                            val currentSpecRect = when (spec.endpoint) {
                                -1 -> registry.startHandleRect(sel)
                                1 -> registry.endHandleRect(sel)
                                else -> registry.caretRect(sel)
                            }
                            currentRoot = if (currentSpecRect != null) {
                                Offset(currentSpecRect.left, currentSpecRect.bottom)
                            } else {
                                Offset(boxLeft + latestOrigin.x, boxTop + latestOrigin.y)
                            }
                            var dragging = true
                            while (dragging) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    controller.end()
                                    dragging = false
                                } else {
                                    val delta = change.position - change.previousPosition
                                    if (delta != Offset.Zero) {
                                        change.consume()
                                        currentRoot += delta
                                        val bounds = latestListBounds
                                        if (bounds.height > 0f) {
                                            val scroll = SelectionRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
                                                .autoScrollDelta(currentRoot.y, edgePx, maxSpeedPx)
                                            if (scroll != 0f) scope.launch { onAutoScroll(scroll) }
                                        }
                                        controller.drag(currentRoot, anchor, spec.endpoint)
                                    }
                                }
                            }
                        }
                    }
            ) {
                ThumbHandleGraphic(
                    endpoint = spec.endpoint,
                    color = handleColor,
                    borderColor = handleBorderColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

private fun selectionAnchorFor(
    selection: DocumentSelection,
    endpoint: Int
): CrossSelectionPolicy.Anchor {
    val (startEl, startOff, endEl, endOff) = when (selection) {
        is DocumentSelection.Range -> listOf(
            selection.elementId to selection.min,
            selection.elementId to selection.max
        ).let { (s, e) -> Quad(s.first, s.second, e.first, e.second) }

        is DocumentSelection.Parts -> {
            val first = selection.parts.firstOrNull()
            val last = selection.parts.lastOrNull()
            Quad(
                first?.elementId ?: selection.elementId,
                first?.min ?: selection.min,
                last?.elementId ?: selection.elementId,
                last?.max ?: selection.max
            )
        }
    }
    return when (endpoint) {
        -1 -> CrossSelectionPolicy.Anchor(endEl, endOff)
        else -> CrossSelectionPolicy.Anchor(startEl, startOff)
    }
}

private data class Quad(
    val startEl: String,
    val startOff: Int,
    val endEl: String,
    val endOff: Int
)

private data class HandleSpec(
    val endpoint: Int,
    val localRect: SelectionRect,
    val label: String
)

@Composable
private fun ThumbHandleGraphic(
    endpoint: Int,
    color: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val centerX = size.width / 2f
        val knobRadius = 14.dp.toPx()
        val stemWidth = 3.5.dp.toPx()
        val stemHeight = 8.dp.toPx()
        val knobCenterY = stemHeight + knobRadius

        // Stem connecting the text baseline to the thumb knob.
        drawRect(
            color = color,
            topLeft = Offset(centerX - stemWidth / 2f, 0f),
            size = androidx.compose.ui.geometry.Size(stemWidth, stemHeight + 2.dp.toPx())
        )

        // Subtle teardrop/pointer tip at the top-center for clear alignment.
        val tipPath = Path().apply {
            moveTo(centerX, 0f)
            when (endpoint) {
                -1 -> {
                    lineTo(centerX + knobRadius * 0.7f, knobCenterY - knobRadius * 0.3f)
                    lineTo(centerX, knobCenterY)
                }

                1 -> {
                    lineTo(centerX, knobCenterY)
                    lineTo(centerX - knobRadius * 0.7f, knobCenterY - knobRadius * 0.3f)
                }

                else -> {
                    lineTo(centerX + knobRadius * 0.55f, knobCenterY - knobRadius * 0.25f)
                    lineTo(centerX - knobRadius * 0.55f, knobCenterY - knobRadius * 0.25f)
                }
            }
            close()
        }
        drawPath(tipPath, color = color)

        // Large thumb-friendly circular grip.
        drawCircle(
            color = borderColor,
            radius = knobRadius + 1.5.dp.toPx(),
            center = Offset(centerX, knobCenterY)
        )
        drawCircle(
            color = color,
            radius = knobRadius,
            center = Offset(centerX, knobCenterY)
        )
    }
}
