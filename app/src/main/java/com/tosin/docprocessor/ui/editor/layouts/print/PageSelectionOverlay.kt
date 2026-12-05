package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.model.layout.layout
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.ui.editor.selection.PrintSurfaceRegistry

/* Canvas decorations painted above the page content. */

/** WF-C32: preview selection highlight, drawn in the scaled canvas space. */
internal fun DrawScope.drawSelectionHighlight(rects: List<Rect>, color: Color) {
    rects.forEach { rect ->
        drawRect(
            color = color,
            topLeft = rect.topLeft,
            size = Size(rect.width, rect.height)
        )
    }
}

/**
 * TODO10C C.4 — draw-only overlay painting per-line selection rects for every
 * registered print fragment covered by [selection], across all pages.
 * Rects arrive in root pixels; [origin] is this canvas's root-space origin.
 * Mounted as a sibling after the page LazyColumn so it draws above page
 * content; it has no pointer input.
 */
@Composable
internal fun PrintSelectionHighlightLayer(
    registry: PrintSurfaceRegistry,
    selection: DocumentSelection?,
    origin: Offset,
    color: Color,
    modifier: Modifier = Modifier
) {
    // Read the version state so geometry changes (scroll/zoom/repagination)
    // recompose this layer.
    @Suppress("UNUSED_EXPRESSION")
    registry.version.value
    if (selection == null || selection.collapsed) return
    Canvas(modifier = modifier) {
        registry.highlightRects(selection).forEach { rect ->
            drawRect(
                color = color,
                topLeft = Offset(rect.left - origin.x, rect.top - origin.y),
                size = Size(
                    (rect.right - rect.left).coerceAtLeast(0f),
                    (rect.bottom - rect.top).coerceAtLeast(0f)
                )
            )
        }
    }
}

/** WF-B29: selection outlines around non-text objects. */
internal fun DrawScope.drawObjectHandles(
    elements: List<PositionedElement>,
    unitConverter: UnitConverter
) {
    val handleColor = Color(0xFF6750A4)
    elements.forEach { positioned ->
        val element = positioned.element
        if (element is DocumentElement.Image ||
            element is DocumentElement.Drawing ||
            element is DocumentElement.EmbeddedObject ||
            element is DocumentElement.Table
        ) {
            drawRect(
                color = handleColor,
                topLeft = Offset(
                    unitConverter.ptToPx(positioned.bounds.left),
                    unitConverter.ptToPx(positioned.bounds.top)
                ),
                size = Size(
                    unitConverter.ptToPx(positioned.bounds.width()),
                    unitConverter.ptToPx(positioned.bounds.height())
                ),
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}
