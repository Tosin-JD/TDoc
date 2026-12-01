package com.tosin.docprocessor.core.rendering.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.roundToInt
import com.tosin.docprocessor.core.color.DocumentColorTokens
import com.tosin.docprocessor.core.color.DocumentTextColorResolver
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.LayoutResult
import com.tosin.docprocessor.domain.model.layout.TableCellLayout
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout

/** Three-pass table painting plus the structural grid fallback. */
internal class PrintTableRenderer(
    private val context: PrintRenderContext,
    private val borders: PrintTableBorders
) {

    private data class CellFrame(
        val cell: TableCellLayout,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    )

    fun renderTable(
        scope: DrawScope,
        element: DocumentElement.Table,
        layoutResult: LayoutResult,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean
    ) {
        with(scope) {
            val tableLayout = (layoutResult as? LayoutResult.TableLayout)?.layout
            if (tableLayout == null || tableLayout.rowLayouts.isEmpty()) {
                renderTableGridFallback(scope, element, x, y, width, height, tokens, isDarkMode)
                return
            }

            // Table-level document shading resolved for the current theme; absent
            // shading stays transparent.
            val pageBg = tokens.pageBackground
            val tableShadingSource = element.presentation?.shading?.fill
                ?: element.metadata.shadingColor
            val tableFill = DocumentTextColorResolver.resolveBackgroundColor(
                tableShadingSource, tokens, isDarkMode, pageBg
            )
            tableFill?.let { argb ->
                drawRect(
                    color = Color(argb),
                    topLeft = Offset(x, y),
                    size = Size(width, height)
                )
            }
            val underTable = tableFill ?: pageBg

            val autoColor = Color(DocumentTextColorResolver.resolvePlainTextColor(tokens, isDarkMode))

            val columnWidthsPx = borders.resolveColumnWidthsPx(tableLayout, width)
            val columnLefts = FloatArray(columnWidthsPx.size + 1)
            columnLefts[0] = x
            for (column in columnWidthsPx.indices) {
                columnLefts[column + 1] = columnLefts[column] + columnWidthsPx[column]
            }

            val rowTops = FloatArray(tableLayout.rowLayouts.size + 1)
            rowTops[0] = y
            for (rowIndex in tableLayout.rowLayouts.indices) {
                val next = rowTops[rowIndex] + context.unitConverter.ptToPx(tableLayout.rowLayouts[rowIndex].heightPt)
                rowTops[rowIndex + 1] = next.coerceAtMost(y + height)
            }

            // Resolve every visible cell's frame once, then paint in three passes —
            // backgrounds, borders, text — so a later cell's background can never
            // overdraw a neighbour's border stroke (Word paints borders on top of
            // shading). Covered (merge continuation) cells are skipped entirely;
            // the anchor draws its full region.
            val frames = buildList {
                tableLayout.rowLayouts.forEachIndexed { rowIndex, rowLayout ->
                    rowLayout.cells.forEachIndexed { columnIndex, cell ->
                        if (cell.isCovered) return@forEachIndexed
                        if (columnIndex >= columnWidthsPx.size) return@forEachIndexed

                        val colSpan = cell.colSpan.coerceIn(1, columnWidthsPx.size - columnIndex)
                        val rowSpan = cell.rowSpan.coerceIn(1, tableLayout.rowLayouts.size - rowIndex)
                        val left = columnLefts[columnIndex]
                        val right = columnLefts[columnIndex + colSpan]
                        val top = rowTops[rowIndex]
                        val bottom = rowTops[(rowIndex + rowSpan).coerceAtMost(tableLayout.rowLayouts.size)]
                        val cellWidthPx = (right - left).coerceAtLeast(0f)
                        val cellHeightPx = (bottom - top).coerceAtLeast(0f)
                        if (cellWidthPx <= 0f || cellHeightPx <= 0f) return@forEachIndexed
                        add(CellFrame(cell, left, top, right, bottom))
                    }
                }
            }

            // Pass 1: cell backgrounds over the table shading.
            frames.forEach { frame ->
                frame.cell.backgroundColor?.let { hex ->
                    DocumentTextColorResolver.resolveBackgroundColor(
                        hex, tokens, isDarkMode, underTable
                    )?.let { argb ->
                        drawRect(
                            color = Color(argb),
                            topLeft = Offset(frame.left, frame.top),
                            size = Size(frame.right - frame.left, frame.bottom - frame.top)
                        )
                    }
                }
            }

            // Pass 2: borders on top of every background.
            frames.forEach { frame ->
                val cellFill = DocumentTextColorResolver.resolveBackgroundColor(
                    frame.cell.backgroundColor, tokens, isDarkMode, underTable
                ) ?: underTable
                borders.drawCellBorders(
                    scope = scope,
                    cell = frame.cell,
                    table = element,
                    left = frame.left,
                    top = frame.top,
                    right = frame.right,
                    bottom = frame.bottom,
                    fallbackColor = autoColor,
                    tokens = tokens,
                    isDarkMode = isDarkMode,
                    backgroundArgb = cellFill
                )
            }

            // Pass 3: rich text + cell drawings, clipped to each cell's padding box.
            frames.forEach { frame ->
                val cell = frame.cell
                if (cell.text.isBlank() && cell.drawings.isEmpty()) return@forEach
                val layout = cell.layout

                val padding = borders.resolveCellPaddingPx(cell, tableLayout)
                val innerLeft = frame.left + padding.left
                val innerTop = frame.top + padding.top
                val innerWidth = ((frame.right - frame.left) - padding.left - padding.right).coerceAtLeast(0f)
                val innerHeight = ((frame.bottom - frame.top) - padding.top - padding.bottom).coerceAtLeast(0f)
                val contentHeightPx = context.unitConverter.ptToPx(cell.contentHeightPt)
                val verticalOffset = when (cell.verticalAlignment) {
                    VerticalCellAlign.CENTER ->
                        ((innerHeight - contentHeightPx) / 2f).coerceAtLeast(0f)

                    VerticalCellAlign.BOTTOM ->
                        (innerHeight - contentHeightPx).coerceAtLeast(0f)

                    VerticalCellAlign.TOP -> 0f
                }

                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.save()
                    canvas.nativeCanvas.clipRect(
                        innerLeft,
                        innerTop,
                        innerLeft + innerWidth,
                        innerTop + innerHeight
                    )
                    canvas.nativeCanvas.translate(innerLeft, innerTop + verticalOffset)
                    layout?.draw(canvas.nativeCanvas)

                    // WF-T7: cell drawings stack below the text flow. The
                    // canvas is already translated to the cell's content
                    // origin, so coordinates here are relative to it.
                    var drawingTop = (layout?.height ?: 0) +
                            context.unitConverter.ptToPx(4f)
                    cell.drawings.forEach { drawing ->
                        renderCellDrawing(scope, drawing, 0f, drawingTop)
                        drawingTop += context.unitConverter.ptToPx(drawing.heightPt) +
                                context.unitConverter.ptToPx(4f)
                    }
                    canvas.nativeCanvas.restore()
                }
            }
        }
    }

    /**
     * Paints a cell drawing (WF-T7). Only [DocumentElement.Image] has a
     * bounded decode path today; other frame-modelled kinds keep their
     * measured space but paint nothing yet.
     */
    private fun renderCellDrawing(
        scope: DrawScope,
        drawing: com.tosin.docprocessor.domain.model.layout.CellDrawing,
        x: Float,
        y: Float
    ) {
        val element = drawing.element
        if (element !is DocumentElement.Image) return
        val widthPx = context.unitConverter.ptToPx(drawing.widthPt)
        val heightPx = context.unitConverter.ptToPx(drawing.heightPt)
        val bitmap = context.decodeImageBitmap(
            element.sourceUri,
            widthPx.roundToInt().coerceAtLeast(1),
            heightPx.roundToInt().coerceAtLeast(1)
        ) ?: return
        with(scope) {
            drawImage(
                image = bitmap.asImageBitmap(),
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(bitmap.width, bitmap.height),
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize(widthPx.roundToInt(), heightPx.roundToInt())
            )
        }
    }

    /** Structural fallback: only document-authored table shading. */
    private fun renderTableGridFallback(
        scope: DrawScope,
        element: DocumentElement.Table,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        tokens: DocumentColorTokens,
        isDarkMode: Boolean
    ) {
        with(scope) {
            val tableShading = element.presentation?.shading?.fill
                ?: element.metadata.shadingColor
            DocumentTextColorResolver.resolveBackgroundColor(
                tableShading, tokens, isDarkMode, tokens.pageBackground
            )?.let { argb ->
                drawRect(
                    color = Color(argb),
                    topLeft = Offset(x, y),
                    size = Size(width, height)
                )
            }
        }
    }
}
