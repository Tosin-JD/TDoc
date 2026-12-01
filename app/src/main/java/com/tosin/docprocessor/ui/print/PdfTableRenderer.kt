package com.tosin.docprocessor.ui.print

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.model.layout.TableCellLayout
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout
import com.tosin.docprocessor.domain.pagination.UnitConverter

/** Draws table cells, their StaticLayout text and resolved cell borders. */
internal class PdfTableRenderer(
    private val unitConverter: UnitConverter,
    private val pxPerPt: Float
) {

    fun drawTable(
        layout: TableRenderLayout,
        bounds: RectF, canvas: Canvas
    ) {
        var rowTop = bounds.top
        layout.rowLayouts.forEach { row ->
            var colLeft = bounds.left
            row.cells.forEach { cell ->
                val cellWidth = cell.widthPt
                drawTableCell(
                    cell, RectF(colLeft, rowTop, colLeft + cellWidth, rowTop + row.heightPt), canvas
                )
                colLeft += cellWidth
            }
            rowTop += row.heightPt
        }
    }

    private fun drawTableCell(cell: TableCellLayout, rect: RectF, canvas: Canvas) {
        if (cell.isCovered) return
        // `rect` already spans the full row height and the cell's grid width
        // (colSpan/rowSpan continuation cells are skipped via isCovered).
        val box = rect

        cell.backgroundColor?.let { hex ->
            PdfRenderSupport.parseColor("#$hex")?.let { canvas.drawRect(box, Paint().apply { color = it }) }
        }

        val padding = 2f
        val textLeft = box.left + padding
        val textTop = box.top + padding
        val availHeight = (box.height() - padding * 2).coerceAtLeast(0f)

        cell.layout?.let { static ->
            val textHeightPt = unitConverter.pxToPt(static.height.toFloat())
            val yOffset = when (cell.verticalAlignment) {
                VerticalCellAlign.CENTER -> (availHeight - textHeightPt).coerceAtLeast(0f) / 2f
                VerticalCellAlign.BOTTOM -> (availHeight - textHeightPt).coerceAtLeast(0f)
                else -> 0f
            }
            PdfRenderSupport.drawStaticLayout(static, textLeft, textTop + yOffset, pxPerPt, canvas)
        }

        val borders = cell.paintBorders ?: cell.borders
        borders?.let {
            drawCellBorders(canvas, it, box, cell.margins)
        }
    }

    private fun drawCellBorders(
        canvas: Canvas, borders: CellBorders, box: RectF,
        margins: CellBorders? = null
    ) {
        fun side(border: Border?, x1: Float, y1: Float, x2: Float, y2: Float) {
            if (border == null || border.style.equals("none", true) ||
                (border.widthPoints ?: 0.0) <= 0.0
            ) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (border.widthPoints ?: 0.5).toFloat().coerceAtLeast(0.25f)
                color = if (border.color.equals("auto", ignoreCase = true) || border.color == null) {
                    Color.BLACK
                } else {
                    PdfRenderSupport.parseColor(border.color) ?: Color.BLACK
                }
            }
            canvas.drawLine(x1, y1, x2, y2, paint)
        }
        side(borders.top, box.left, box.top, box.right, box.top)
        side(borders.bottom, box.left, box.bottom, box.right, box.bottom)
        side(borders.left, box.left, box.top, box.left, box.bottom)
        side(borders.right, box.right, box.top, box.right, box.bottom)
    }
}
