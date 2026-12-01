package com.tosin.docprocessor.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.tosin.docprocessor.domain.model.ChartType
import com.tosin.docprocessor.domain.model.DocumentElement
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val CHART_PALETTE = listOf(
    Color(0xFF1565C0),
    Color(0xFFE65100),
    Color(0xFFFBC02D),
    Color(0xFF2E7D32),
    Color(0xFF6A1B9A),
    Color(0xFF00838F)
)

private fun paletteColor(index: Int): Color = CHART_PALETTE[index % CHART_PALETTE.size]

/**
 * Renders a chart preview supporting BAR, LINE, AREA, SCATTER, and PIE charts
 * with axes, gridlines, category labels, and a series/slice legend.
 */
@Composable
internal fun ChartPreview(chart: DocumentElement.Chart) {
    val textColor = MaterialTheme.colorScheme.onSurface
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = chart.title?.takeIf { it.isNotBlank() } ?: "Chart",
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            val values = chart.series.flatMap { it.values }.filter { it.isFinite() }
            if (values.isEmpty()) return@Canvas

            val showLegend = if (chart.chartType == ChartType.PIE) {
                chart.categories.isNotEmpty()
            } else {
                chart.series.size > 1
            }
            val legendWidth = if (showLegend) (size.width * 0.26f).coerceIn(64f, 120f) else 0f
            val yAxisWidth = if (chart.chartType == ChartType.PIE) 8f else 36f
            val xAxisHeight = if (chart.categories.isNotEmpty() && chart.chartType != ChartType.PIE) 22f else 8f

            val plotTop = 8f
            val plotBottom = (size.height - xAxisHeight).coerceAtLeast(plotTop + 12f)
            val plotLeft = yAxisWidth
            val plotRight = (size.width - legendWidth - 8f).coerceAtLeast(plotLeft + 12f)
            val plotHeight = (plotBottom - plotTop).coerceAtLeast(1f)
            val plotWidth = (plotRight - plotLeft).coerceAtLeast(1f)

            when (chart.chartType) {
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
                            color = paletteColor(index),
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = true,
                            topLeft = Offset(pieLeft, pieTop),
                            size = Size(diameter, diameter)
                        )
                        startAngle += sweep
                    }
                }

                ChartType.LINE, ChartType.AREA, ChartType.SCATTER -> {
                    val rawMax = values.maxOrNull() ?: 1.0
                    val rawMin = (values.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val niceStep = niceTickStep(rawMax - rawMin)
                    val axisMin = floor(rawMin / niceStep) * niceStep
                    val axisMax = ceil(rawMax / niceStep) * niceStep
                    val span = (axisMax - axisMin).takeIf { it > 0 } ?: 1.0

                    drawYAxisAndGrid(plotLeft, plotTop, plotRight, plotBottom, axisMin, axisMax, axisColor, gridColor)

                    val categoryCount = maxOf(
                        chart.categories.size,
                        chart.series.maxOfOrNull { it.values.size } ?: 1
                    ).coerceAtLeast(1)

                    chart.series.forEachIndexed { sIdx, ser ->
                        val sColor = paletteColor(sIdx)
                        val points = ser.values.mapIndexedNotNull { index, value ->
                            if (!value.isFinite()) return@mapIndexedNotNull null
                            val px = plotLeft + ((index + 0.5f) / categoryCount) * plotWidth
                            val py = plotBottom - ((value - axisMin) / span).toFloat() * plotHeight
                            Offset(px, py)
                        }

                        if (chart.chartType == ChartType.AREA && points.size >= 2) {
                            val areaPath = Path().apply {
                                moveTo(points.first().x, plotBottom)
                                points.forEach { lineTo(it.x, it.y) }
                                lineTo(points.last().x, plotBottom)
                                close()
                            }
                            drawPath(path = areaPath, color = sColor.copy(alpha = 0.25f), style = Fill)
                        }

                        if (chart.chartType == ChartType.LINE || chart.chartType == ChartType.AREA) {
                            for (i in 1 until points.size) {
                                drawLine(sColor, points[i - 1], points[i], strokeWidth = 3f)
                            }
                        }

                        val radius = if (chart.chartType == ChartType.SCATTER) 5f else 4f
                        points.forEach { pt ->
                            drawCircle(sColor, radius = radius, center = pt)
                        }
                    }

                    drawXAxisLabels(chart.categories, categoryCount, plotLeft, plotWidth, plotBottom, axisColor)
                }

                ChartType.BAR -> {
                    val rawMax = values.maxOrNull() ?: 1.0
                    val rawMin = (values.minOrNull() ?: 0.0).coerceAtMost(0.0)
                    val niceStep = niceTickStep(rawMax - rawMin)
                    val axisMin = floor(rawMin / niceStep) * niceStep
                    val axisMax = ceil(rawMax / niceStep) * niceStep
                    val span = (axisMax - axisMin).takeIf { it > 0 } ?: 1.0

                    drawYAxisAndGrid(plotLeft, plotTop, plotRight, plotBottom, axisMin, axisMax, axisColor, gridColor)

                    val categoryCount = maxOf(
                        chart.categories.size,
                        chart.series.maxOfOrNull { it.values.size } ?: 1
                    ).coerceAtLeast(1)
                    val seriesCount = chart.series.size.coerceAtLeast(1)
                    val groupSlot = plotWidth / categoryCount
                    val groupPadding = groupSlot * 0.18f
                    val barAreaWidth = (groupSlot - groupPadding).coerceAtLeast(2f)
                    val barWidth = (barAreaWidth / seriesCount).coerceAtLeast(2f)

                    for (catIdx in 0 until categoryCount) {
                        val groupLeft = plotLeft + catIdx * groupSlot + groupPadding / 2f
                        chart.series.forEachIndexed { sIdx, ser ->
                            val value = ser.values.getOrNull(catIdx) ?: return@forEachIndexed
                            if (!value.isFinite()) return@forEachIndexed
                            val barHeight = ((value - axisMin) / span).toFloat() * plotHeight
                            val barLeft = groupLeft + sIdx * barWidth
                            drawRect(
                                color = paletteColor(sIdx),
                                topLeft = Offset(barLeft, plotBottom - barHeight),
                                size = Size((barWidth * 0.9f).coerceAtLeast(2f), barHeight.coerceAtLeast(1f))
                            )
                        }
                    }

                    drawXAxisLabels(chart.categories, categoryCount, plotLeft, plotWidth, plotBottom, axisColor)
                }
            }

            if (showLegend) {
                val legendLeft = plotRight + 10f
                var legendY = plotTop + 16f
                val items = if (chart.chartType == ChartType.PIE) {
                    chart.categories.take(6)
                } else {
                    chart.series.map { it.name }.take(6)
                }
                items.forEachIndexed { idx, label ->
                    drawRect(
                        color = paletteColor(idx),
                        topLeft = Offset(legendLeft, legendY - 8f),
                        size = Size(8f, 8f)
                    )
                    drawTextLabel(
                        text = label,
                        x = legendLeft + 12f,
                        y = legendY,
                        color = textColor,
                        sizePx = 11f * density,
                        align = Paint.Align.LEFT
                    )
                    legendY += 16f * density.coerceAtLeast(1f)
                }
            }
        }
    }
}

private fun DrawScope.drawYAxisAndGrid(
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
    val steps = 4
    for (i in 0..steps) {
        val fraction = i.toFloat() / steps
        val y = plotBottom - fraction * plotHeight
        drawLine(
            color = if (i == 0) axisColor else gridColor,
            start = Offset(plotLeft, y),
            end = Offset(plotRight, y),
            strokeWidth = if (i == 0) 1.5f else 0.8f
        )
        val tickVal = axisMin + (axisMax - axisMin) * fraction
        val label = if (tickVal % 1.0 == 0.0) tickVal.toInt().toString() else "%.1f".format(tickVal)
        drawTextLabel(
            text = label,
            x = plotLeft - 6f,
            y = y + 4f,
            color = axisColor,
            sizePx = 10f * density,
            align = Paint.Align.RIGHT
        )
    }
    drawLine(
        color = axisColor,
        start = Offset(plotLeft, plotTop),
        end = Offset(plotLeft, plotBottom),
        strokeWidth = 1.5f
    )
}

private fun DrawScope.drawXAxisLabels(
    categories: List<String>,
    categoryCount: Int,
    plotLeft: Float,
    plotWidth: Float,
    plotBottom: Float,
    axisColor: Color
) {
    val slot = plotWidth / categoryCount.coerceAtLeast(1)
    for (catIdx in 0 until categoryCount) {
        val label = categories.getOrNull(catIdx)
        if (!label.isNullOrBlank()) {
            drawTextLabel(
                text = label,
                x = plotLeft + (catIdx + 0.5f) * slot,
                y = plotBottom + 15f * density.coerceAtLeast(1f),
                color = axisColor,
                sizePx = 10f * density,
                align = Paint.Align.CENTER
            )
        }
    }
}

private fun DrawScope.drawTextLabel(
    text: String,
    x: Float,
    y: Float,
    color: Color,
    sizePx: Float,
    align: Paint.Align
) {
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            this.textSize = sizePx
            this.textAlign = align
        }
        canvas.nativeCanvas.drawText(text, x, y, paint)
    }
}

private fun niceTickStep(range: Double): Double {
    if (range <= 0.0) return 1.0
    val rough = range / 4.0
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
