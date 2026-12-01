package com.tosin.docprocessor.ui.editor.layouts.print

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Horizontal ruler shown above print pages (WF-B26). Ticks mark quarter-inch
 * increments across the printable width; margin guides are drawn when the
 * document supplies section margins via [marginFraction].
 */
@Composable
fun PrintRuler(
    pageWidthPt: Float,
    marginLeftPt: Float = 0f,
    marginRightPt: Float = 0f,
    modifier: Modifier = Modifier
) {
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant
    val marginColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val w = size.width
        val h = size.height
        if (pageWidthPt <= 0f || w <= 0f) return@Canvas
        val pxPerPt = w / pageWidthPt
        val left = marginLeftPt * pxPerPt
        val right = w - marginRightPt * pxPerPt

        // Margin guides.
        drawLine(marginColor, Offset(left, 0f), Offset(left, h), strokeWidth = 1.dp.toPx())
        drawLine(marginColor, Offset(right, 0f), Offset(right, h), strokeWidth = 1.dp.toPx())

        // Quarter-inch ticks: 72pt = 1in.
        var pt = 0f
        while (pt <= pageWidthPt) {
            val x = pt * pxPerPt
            val isInch = (pt % 72f) < 0.01f
            val tickHeight = if (isInch) h * 0.6f else h * 0.35f
            drawLine(
                tickColor,
                Offset(x, h - tickHeight),
                Offset(x, h),
                strokeWidth = if (isInch) 1.5.dp.toPx() else 1.dp.toPx()
            )
            pt += 18f // 0.25in
        }
    }
}
