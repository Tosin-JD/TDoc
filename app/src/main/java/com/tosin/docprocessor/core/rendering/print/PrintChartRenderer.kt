package com.tosin.docprocessor.core.rendering.print

import android.graphics.Paint
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.model.ChartType
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** Charts and SmartArt object painting. */
internal class PrintChartRenderer(
    context: PrintRenderContext,
    private val drawings: PrintDrawingRenderer
) {

    fun renderChartObject(
        scope: DrawScope,
        element: DocumentElement.Chart,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            drawRect(
                color = Color(tokens.placeholderBackground),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height)
            )
            drawRect(
                color = Color(tokens.placeholderBorder),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height),
                style = Stroke(width = 1f)
            )
            val values = element.series.flatMap { it.values }.filter { it.isFinite() }
            if (values.isEmpty()) {
                drawings.drawObjectLabel(scope, layoutResult, box)
                return@with
            }
            val textColor = Color(tokens.contentText)
            val gridColor = Color(tokens.placeholderBorder).copy(alpha = 0.55f)
            val axisColor = Color(tokens.secondaryText)

            val showLegend = element.series.size > 1
            val legendWidth = if (showLegend) (box.width * 0.24f).coerceIn(48f, 96f) else 0f
            val titleHeight = if (!element.title.isNullOrBlank()) 16f else 0f
            val yAxisWidth = 26f
            val xAxisHeight = if (element.categories.isNotEmpty() && element.chartType != ChartType.PIE) 16f else 6f

            val plotTop = box.top + 8f + titleHeight
            val plotBottom = (box.top + box.height - xAxisHeight - 4f).coerceAtLeast(plotTop + 10f)
            val plotLeft = box.left + yAxisWidth
            val plotRight = (box.left + box.width - legendWidth - 8f).coerceAtLeast(plotLeft + 10f)
            val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)

            if (!element.title.isNullOrBlank()) {
                drawChartText(
                    scope = this,
                    text = element.title,
                    x = box.left + box.width / 2f,
                    y = box.top + 14f,
                    color = textColor,
                    sizePx = 10f,
                    align = Paint.Align.CENTER,
                    bold = true
                )
            }

            when (element.chartType) {
                ChartType.LINE, ChartType.AREA, ChartType.SCATTER -> {
                    val max = values.maxOrNull() ?: 1.0
                    val min = (values.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val span = (max - min).takeIf { it > 0 } ?: 1.0
                    drawYAxisAndGrid(this, plotLeft, plotTop, plotRight, plotBottom, min, max, axisColor, gridColor)
                    element.series.forEachIndexed { sIdx, ser ->
                        val sColor = chartPaletteColor(sIdx)
                        val points = ser.values.mapIndexedNotNull { index, value ->
                            if (!value.isFinite()) return@mapIndexedNotNull null
                            val px = plotLeft + ((index + 0.5f) / ser.values.size.coerceAtLeast(1)) * plotWidth
                            val py = plotBottom - ((value - min) / span).toFloat() * plotHeight
                            Offset(px, py)
                        }
                        if (element.chartType == ChartType.AREA && points.size >= 2) {
                            val areaPath = Path().apply {
                                moveTo(points.first().x, plotBottom)
                                points.forEach { lineTo(it.x, it.y) }
                                lineTo(points.last().x, plotBottom)
                                close()
                            }
                            drawPath(path = areaPath, color = sColor.copy(alpha = 0.25f), style = Fill)
                        }
                        if (element.chartType == ChartType.LINE || element.chartType == ChartType.AREA) {
                            for (i in 1 until points.size) {
                                drawLine(sColor, points[i - 1], points[i], strokeWidth = 2f)
                            }
                        }
                        val radius = if (element.chartType == ChartType.SCATTER) 3.5f else 3f
                        points.forEach { point ->
                            drawCircle(sColor, radius = radius, center = point)
                        }
                    }
                }

                ChartType.PIE -> {
                    val sum = values.sum().takeIf { it > 0 } ?: 1.0
                    val diameter = minOf(plotWidth - 16f, plotHeight - 8f).coerceAtLeast(1f)
                    val pieLeft = plotLeft + (plotWidth - diameter) / 2f
                    val pieTop = plotTop + (plotHeight - diameter) / 2f
                    var startAngle = -90f
                    values.forEachIndexed { index, value ->
                        if (value <= 0.0) return@forEachIndexed
                        val sweep = ((value / sum) * 360.0).toFloat()
                        drawArc(
                            color = chartPaletteColor(index),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(pieLeft, pieTop),
                            size = Size(diameter, diameter)
                        )
                        startAngle += sweep
                    }
                }

                else -> {
                    val rawMax = values.maxOrNull() ?: 1.0
                    val rawMin = (values.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val niceStep = niceTickStep(rawMax - rawMin)
                    val axisMin = floor(rawMin / niceStep) * niceStep
                    val axisMax = ceil(rawMax / niceStep) * niceStep
                    val span = (axisMax - axisMin).takeIf { it > 0 } ?: 1.0

                    drawYAxisAndGrid(this, plotLeft, plotTop, plotRight, plotBottom, axisMin, axisMax, axisColor, gridColor)

                    val categoryCount = maxOf(
                        element.categories.size,
                        element.series.maxOfOrNull { it.values.size } ?: 1
                    ).coerceAtLeast(1)
                    val seriesCount = element.series.size.coerceAtLeast(1)
                    val groupSlot = plotWidth / categoryCount
                    val groupPadding = groupSlot * 0.18f
                    val barAreaWidth = (groupSlot - groupPadding).coerceAtLeast(2f)
                    val barWidth = (barAreaWidth / seriesCount).coerceAtLeast(2f)

                    for (catIdx in 0 until categoryCount) {
                        val groupLeft = plotLeft + catIdx * groupSlot + groupPadding / 2f
                        element.series.forEachIndexed { sIdx, ser ->
                            val value = ser.values.getOrNull(catIdx) ?: return@forEachIndexed
                            if (!value.isFinite()) return@forEachIndexed
                            val barHeight = ((value - axisMin) / span).toFloat() * plotHeight
                            val barLeft = groupLeft + sIdx * barWidth
                            drawRect(
                                color = chartPaletteColor(sIdx),
                                topLeft = Offset(barLeft, plotBottom - barHeight),
                                size = Size((barWidth * 0.9f).coerceAtLeast(1.5f), barHeight.coerceAtLeast(1f))
                            )
                        }
                        val catLabel = element.categories.getOrNull(catIdx)
                        if (!catLabel.isNullOrBlank()) {
                            drawChartText(
                                scope = this,
                                text = catLabel,
                                x = plotLeft + (catIdx + 0.5f) * groupSlot,
                                y = plotBottom + 11f,
                                color = axisColor,
                                sizePx = 8f,
                                align = Paint.Align.CENTER
                            )
                        }
                    }
                }
            }

            if (showLegend) {
                val legendLeft = plotRight + 8f
                var legendY = plotTop + (plotHeight * 0.25f)
                element.series.forEachIndexed { sIdx, ser ->
                    drawRect(
                        color = chartPaletteColor(sIdx),
                        topLeft = Offset(legendLeft, legendY - 5f),
                        size = Size(6f, 6f)
                    )
                    drawChartText(
                        scope = this,
                        text = ser.name,
                        x = legendLeft + 10f,
                        y = legendY,
                        color = textColor,
                        sizePx = 8f,
                        align = Paint.Align.LEFT
                    )
                    legendY += 13f
                }
            }
        }
    }

    private fun drawYAxisAndGrid(
        scope: DrawScope,
        plotLeft: Float,
        plotTop: Float,
        plotRight: Float,
        plotBottom: Float,
        axisMin: Double,
        axisMax: Double,
        axisColor: Color,
        gridColor: Color
    ) {
        val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)
        val steps = 5
        for (i in 0..steps) {
            val fraction = i.toFloat() / steps
            val y = plotBottom - fraction * plotHeight
            scope.drawLine(
                color = if (i == 0) axisColor else gridColor,
                start = Offset(plotLeft, y),
                end = Offset(plotRight, y),
                strokeWidth = if (i == 0) 1.2f else 0.7f
            )
            val tickVal = axisMin + (axisMax - axisMin) * fraction
            val label = if (tickVal % 1.0 == 0.0) tickVal.toInt().toString() else "%.1f".format(tickVal)
            drawChartText(
                scope = scope,
                text = label,
                x = plotLeft - 4f,
                y = y + 3f,
                color = axisColor,
                sizePx = 8f,
                align = Paint.Align.RIGHT
            )
        }
        scope.drawLine(
            color = axisColor,
            start = Offset(plotLeft, plotTop),
            end = Offset(plotLeft, plotBottom),
            strokeWidth = 1.2f
        )
    }

    private fun drawChartText(
        scope: DrawScope,
        text: String,
        x: Float,
        y: Float,
        color: Color,
        sizePx: Float,
        align: Paint.Align,
        bold: Boolean = false
    ) {
        scope.drawIntoCanvas { canvas ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.toArgb()
                this.textSize = sizePx
                this.textAlign = align
                this.isFakeBoldText = bold
            }
            canvas.nativeCanvas.drawText(text, x, y, paint)
        }
    }

    private fun niceTickStep(range: Double): Double {
        if (range <= 0.0) return 1.0
        val rough = range / 5.0
        val mag = 10.0.pow(floor(log10(rough)))
        val norm = rough / mag
        val nice = when {
            norm <= 1.0 -> 1.0
            norm <= 2.0 -> 2.0
            norm <= 5.0 -> 5.0
            else -> 10.0
        }
        return nice * mag
    }

    private fun chartPaletteColor(index: Int): Color = when (index % 6) {
        0 -> Color(0xFF1565C0)
        1 -> Color(0xFFE65100)
        2 -> Color(0xFFFBC02D)
        3 -> Color(0xFF2E7D32)
        4 -> Color(0xFF6A1B9A)
        else -> Color(0xFF00838F)
    }

    fun renderSmartArtObject(
        scope: DrawScope,
        element: DocumentElement.SmartArt,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens
    ) {
        with(scope) {
            val box = drawings.objectBox(layoutResult, x, y, width, height)
            drawRect(
                color = Color(tokens.placeholderBackground),
                topLeft = Offset(box.left, box.top),
                size = Size(box.width, box.height)
            )
            val nodes = element.nodes.take(8)
            if (nodes.isEmpty()) {
                drawings.drawObjectLabel(scope, layoutResult, box)
                return
            }
            val nodeHeight = (box.height * 0.45f).coerceAtLeast(18f)
            val nodeTop = box.top + (box.height - nodeHeight) / 2f
            val slot = box.width / nodes.size
            val nodeWidth = (slot * 0.72f).coerceAtLeast(24f)
            nodes.forEachIndexed { index, node ->
                val left = box.left + index * slot + (slot - nodeWidth) / 2f
                val color = chartPaletteColor(index % 6)
                drawRoundRect(
                    color = color.copy(alpha = 0.18f),
                    topLeft = Offset(left, nodeTop),
                    size = Size(nodeWidth, nodeHeight),
                    cornerRadius = CornerRadius(6f)
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, nodeTop),
                    size = Size(nodeWidth, nodeHeight),
                    cornerRadius = CornerRadius(6f),
                    style = Stroke(width = 1.5f)
                )
                if (index > 0) {
                    val fromX = left - slot + (slot - nodeWidth) / 2f + nodeWidth
                    drawLine(
                        color = Color(tokens.secondaryText),
                        start = Offset(fromX, nodeTop + nodeHeight / 2f),
                        end = Offset(left - 4f, nodeTop + nodeHeight / 2f),
                        strokeWidth = 1.5f
                    )
                }
            }
            // Node texts are rendered by the mobile editor; print shows the layout
            // structure plus the joined label below the node row.
            val labelBox =
                box.copy(top = box.top + nodeHeight + 8f, height = (box.height - nodeHeight - 8f).coerceAtLeast(0f))
            drawings.drawObjectLabel(scope, layoutResult, labelBox)
        }
    }
}
