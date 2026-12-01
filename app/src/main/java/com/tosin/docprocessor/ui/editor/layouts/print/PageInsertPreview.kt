package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Live rectangle shown while dragging out a new object in Print Layout. */
@Composable
internal fun PageInsertPreview(start: Offset?, end: Offset?) {
    if (start == null || end == null) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            color = Color(0x556750A4),
            topLeft = Offset(
                minOf(start.x, end.x),
                minOf(start.y, end.y)
            ),
            size = Size(
                kotlin.math.abs(end.x - start.x),
                kotlin.math.abs(end.y - start.y)
            ),
            style = Stroke(width = 2.dp.toPx())
        )
    }
}
