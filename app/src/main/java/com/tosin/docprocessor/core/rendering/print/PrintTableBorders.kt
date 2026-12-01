package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.TableCellLayout
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout

/** Column/cell geometry and border painting for print tables. */
internal class PrintTableBorders(private val context: PrintRenderContext) {

    internal data class CellPaddingPx(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    private data class ResolvedBorder(
        val widthPx: Float,
        val color: Color,
        val style: String?
    )

    fun resolveColumnWidthsPx(tableLayout: TableRenderLayout, width: Float): List<Float> {
        // The heuristic may have more columns than the declared columnCount.
        val maxColumns = tableLayout.rowLayouts.maxOfOrNull { it.cells.size } ?: 0
        val uncovered = List(maxColumns) { column ->
            tableLayout.rowLayouts
                .mapNotNull { it.cells.getOrNull(column) }
                .filter { !it.isCovered }
                .map { it.widthPt }
        }
        val widths = PrintTableGeometry.rawColumnWidthsPx(
            gridWidthsPt = tableLayout.gridColumnWidthsPt,
            columnCount = tableLayout.columnCount,
            uncoveredWidthsPtByColumn = uncovered,
            cellPaddingPt = tableLayout.cellPaddingPt,
            ptToPx = context.unitConverter::ptToPx
        )
        if (widths.isEmpty()) return listOf(width)
        return PrintTableGeometry.scaleToWidth(widths, width)
    }

    fun resolveCellPaddingPx(cell: TableCellLayout, tableLayout: TableRenderLayout): CellPaddingPx {
        val fallback = context.unitConverter.ptToPx(tableLayout.cellPaddingPt)
        fun side(points: Double?): Float =
            points?.takeIf { it >= 0.0 }?.toFloat()?.let(context.unitConverter::ptToPx) ?: fallback

        val margins = cell.margins
        return CellPaddingPx(
            left = side(margins?.left?.widthPoints),
            top = side(margins?.top?.widthPoints),
            right = side(margins?.right?.widthPoints),
            bottom = side(margins?.bottom?.widthPoints)
        )
    }

    fun drawCellBorders(
        scope: DrawScope,
        cell: TableCellLayout,
        table: DocumentElement.Table,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        fallbackColor: Color,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int
    ) {
        with(scope) {
            // Resolved presentations carry shared-edge ownership in paintBorders:
            // only the edges this cell owns are painted and every edge was already
            // resolved against its neighbour, so no table-level fallback applies.
            val paintBorders = cell.paintBorders
            if (paintBorders != null) {
                drawBorderSide(
                    this,
                    paintBorders.top,
                    null,
                    left,
                    top,
                    right,
                    top,
                    fallbackColor,
                    tokens,
                    isDarkMode,
                    backgroundArgb
                )
                drawBorderSide(
                    this,
                    paintBorders.bottom,
                    null,
                    left,
                    bottom,
                    right,
                    bottom,
                    fallbackColor,
                    tokens,
                    isDarkMode,
                    backgroundArgb
                )
                drawBorderSide(
                    this,
                    paintBorders.left,
                    null,
                    left,
                    top,
                    left,
                    bottom,
                    fallbackColor,
                    tokens,
                    isDarkMode,
                    backgroundArgb
                )
                drawBorderSide(
                    this,
                    paintBorders.right,
                    null,
                    right,
                    top,
                    right,
                    bottom,
                    fallbackColor,
                    tokens,
                    isDarkMode,
                    backgroundArgb
                )
                return
            }
            val tableBorders = table.metadata.borders
            val cellBorders = cell.borders
            drawBorderSide(
                this,
                cellBorders?.top,
                tableBorders.top,
                left,
                top,
                right,
                top,
                fallbackColor,
                tokens,
                isDarkMode,
                backgroundArgb
            )
            drawBorderSide(
                this,
                cellBorders?.bottom,
                tableBorders.bottom,
                left,
                bottom,
                right,
                bottom,
                fallbackColor,
                tokens,
                isDarkMode,
                backgroundArgb
            )
            drawBorderSide(
                this,
                cellBorders?.left,
                tableBorders.left,
                left,
                top,
                left,
                bottom,
                fallbackColor,
                tokens,
                isDarkMode,
                backgroundArgb
            )
            drawBorderSide(
                this,
                cellBorders?.right,
                tableBorders.right,
                right,
                top,
                right,
                bottom,
                fallbackColor,
                tokens,
                isDarkMode,
                backgroundArgb
            )
        }
    }

    private fun drawBorderSide(
        scope: DrawScope,
        cellSide: Border?,
        tableSide: Border?,
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        fallbackColor: Color,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int
    ) {
        with(scope) {
            val border = resolveBorder(cellSide, tableSide, fallbackColor, tokens, isDarkMode, backgroundArgb)
                ?: return
            val pathEffect = when (border.style?.lowercase()) {
                "dashed", "dashsmallgap", "dashdotstroke", "dotdash" ->
                    PathEffect.dashPathEffect(floatArrayOf(border.widthPx * 4f, border.widthPx * 3f))

                "dotted", "dot" ->
                    PathEffect.dashPathEffect(floatArrayOf(border.widthPx, border.widthPx * 2f))

                else -> null
            }

            if (border.style?.lowercase() == "double") {
                val inset = border.widthPx * 1.5f
                val dx = if (startX == endX) inset else 0f
                val dy = if (startY == endY) inset else 0f
                val dx2 = if (startX != endX) -inset else 0f
                val dy2 = if (startY != endY) -inset else 0f
                drawLine(border.color, Offset(startX + dx, startY + dy), Offset(endX + dx, endY + dy), border.widthPx)
                drawLine(border.color, Offset(startX + dx2, startY + dy2), Offset(endX + dx2, endY + dy2), border.widthPx)
            } else {
                drawLine(
                    color = border.color,
                    start = Offset(startX, startY),
                    end = Offset(endX, endY),
                    strokeWidth = border.widthPx,
                    pathEffect = pathEffect
                )
            }
        }
    }

    private fun resolveBorder(
        cellSide: Border?,
        tableSide: Border?,
        fallbackColor: Color,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean,
        backgroundArgb: Int
    ): ResolvedBorder? {
        // Unspecified on both levels: paint nothing. Only an explicit border
        // (cell or table) produces a line; there is no theme grid fallback.
        val source = cellSide ?: tableSide ?: return null
        val style = source.style?.lowercase()
        if (style == "nil" || style == "none" || style == "zero") return null
        if (source.widthPoints != null && source.widthPoints <= 0.0) return null

        val widthPt = source.widthPoints?.toFloat() ?: DEFAULT_BORDER_WIDTH_PT
        val color = when {
            source.color.equals("auto", ignoreCase = true) -> fallbackColor
            source.color == null -> Color.Black
            else -> Color(
                PrintPaintSupport.resolveBorderArgb(source.color, tokens, isDarkMode, backgroundArgb)
            )
        }
        return ResolvedBorder(
            widthPx = kotlin.math.max(context.unitConverter.ptToPx(widthPt.coerceAtLeast(0.5f)), 1f),
            color = color,
            style = style
        )
    }

    private companion object {
        const val DEFAULT_BORDER_WIDTH_PT = 0.5f
    }
}
