package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.domain.pagination.UnitConverter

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

/** TODO2 Phase 4: a blinking-free caret rectangle painted in the canvas pass. */
internal fun DrawScope.drawTextCursor(x: Float, y: Float, height: Float, color: Color) {
    drawRect(
        color = color,
        topLeft = Offset(x, y),
        size = Size(1.5.dp.toPx(), height)
    )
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
