package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.TableBandFlags
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextWrap
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge

/** Tables (WF-H10): grid, merges, borders, shading, margins, header rows. */
internal class OdtTableSerializer(
    private val context: OdtSerializationContext,
    private val attributes: OdtStyleAttributes,
    private val support: OdtXmlSupport
) {

    /** Grid column index for every cell of every row (spans advance the cursor). */
    private fun tableColumnPositions(rows: List<BlockNode.TableRow>): List<List<Pair<BlockNode.TableCell, Int>>> =
        rows.map { row ->
            var column = 0
            row.cells.map { cell ->
                val position = column
                column += cell.style.gridSpan.coerceAtLeast(1)
                cell to position
            }
        }

    /**
     * Row spans for `VerticalMerge.RESTART` anchors: count the consecutive
     * `CONTINUE` cells that follow at the same grid column.
     */
    private fun tableRowSpans(
        rows: List<BlockNode.TableRow>,
        positions: List<List<Pair<BlockNode.TableCell, Int>>>
    ): Map<Pair<Int, Int>, Int> {
        val byPosition = positions.map { row -> row.associate { it.second to it.first } }
        val spans = mutableMapOf<Pair<Int, Int>, Int>()
        rows.forEachIndexed { rowIndex, row ->
            positions[rowIndex].forEach { (cell, column) ->
                if (cell.style.verticalMerge != VerticalMerge.RESTART) return@forEach
                var span = 1
                var below = rowIndex + 1
                while (below < rows.size &&
                    byPosition[below][column]?.style?.verticalMerge == VerticalMerge.CONTINUE
                ) {
                    span++
                    below++
                }
                if (span > 1) spans[rowIndex to column] = span
            }
        }
        return spans
    }

    fun table(
        node: BlockNode.Table,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String {
        if (node.style.regions.isNotEmpty() || node.style.banding != TableBandFlags()) {
            context.issues += PackageIssue.warning(
                "TABLE_REGIONS_UNSUPPORTED",
                "Conditional table-style regions/banding have no direct ODF equivalent; only base table formatting was exported."
            )
        }
        if (node.style.insideBorders?.hasAny() == true) {
            context.issues += PackageIssue.warning(
                "TABLE_INSIDE_BORDERS_UNSUPPORTED",
                "Interior table borders have no ODF equivalent and were not exported."
            )
        }

        val positions = tableColumnPositions(node.rows)
        val rowSpans = tableRowSpans(node.rows, positions)
        val style = node.style

        return buildString {
            append("<table:table")
            context.automaticStyle("table", tableProperties(style))?.let {
                append(""" table:style-name="${support.attr(it)}"""")
            }
            append(">")
            if (node.gridColumns.isNotEmpty()) {
                append("<table:table-columns>")
                node.gridColumns.forEach { width ->
                    val columnStyle = width?.let {
                        context.automaticStyle(
                            "table-column",
                            """<style:table-column-properties style:column-width="${support.decimal(it)}pt"/>"""
                        )
                    }
                    append("<table:table-column")
                    columnStyle?.let { append(""" table:style-name="${support.attr(it)}"""") }
                    append("/>")
                }
                append("</table:table-columns>")
            }
            style.caption?.takeIf { it.isNotBlank() }?.let {
                append("<table:caption><text:p>${support.text(it)}</text:p></table:caption>")
            }
            style.description?.takeIf { it.isNotBlank() }?.let {
                append("<table:description>${support.text(it)}</table:description>")
            }

            var rowIndex = 0
            while (rowIndex < node.rows.size) {
                val row = node.rows[rowIndex]
                if (row.isHeader) {
                    val end = headerRunEnd(node.rows, rowIndex)
                    append("<table:table-header-rows>")
                    for (r in rowIndex until end) append(
                        tableRow(
                            node.rows[r],
                            r,
                            positions[r],
                            rowSpans,
                            emitter,
                            imagePaths,
                            plan
                        )
                    )
                    append("</table:table-header-rows>")
                    rowIndex = end
                } else {
                    append(
                        tableRow(
                            row,
                            rowIndex,
                            positions[rowIndex],
                            rowSpans,
                            emitter,
                            imagePaths,
                            plan
                        )
                    )
                    rowIndex++
                }
            }
            append("</table:table>")
        }
    }

    private fun headerRunEnd(rows: List<BlockNode.TableRow>, start: Int): Int {
        var end = start
        while (end < rows.size && rows[end].isHeader) end++
        return end
    }

    private fun tableRow(
        row: BlockNode.TableRow,
        rowIndex: Int,
        positioned: List<Pair<BlockNode.TableCell, Int>>,
        rowSpans: Map<Pair<Int, Int>, Int>,
        emitter: OdtFlowEmitter,
        imagePaths: Map<String, String>,
        plan: OdtListPlan
    ): String = buildString {
        append("<table:table-row")
        row.heightPoints?.let { height ->
            context.automaticStyle(
                "table-row",
                """<style:row-properties style:row-height="${support.decimal(height)}pt"/>"""
            )?.let { append(""" table:style-name="${support.attr(it)}"""") }
        }
        append(">")
        positioned.forEach { (cell, column) ->
            if (cell.style.verticalMerge == VerticalMerge.CONTINUE) {
                val coveredStyle = tableCellStyle(cell.style)
                append("<table:covered-table-cell")
                coveredStyle?.let { append(""" table:style-name="${support.attr(it)}"""") }
                append("/>")
                return@forEach
            }
            append("<table:table-cell")
            val gridSpan = cell.style.gridSpan.coerceAtLeast(1)
            if (gridSpan > 1) append(""" table:number-columns-spanned="$gridSpan"""")
            rowSpans[rowIndex to column]?.let { append(""" table:number-rows-spanned="$it"""") }
            cellFormula(cell)?.let { append(""" table:formula="${support.attr(it)}"""") }
            tableCellStyle(cell.style)?.let { append(""" table:style-name="${support.attr(it)}"""") }
            append(">")
            append(emitter.emit(cell.blocks, imagePaths, plan).ifBlank { "<text:p/>" })
            append("</table:table-cell>")
        }
        append("</table:table-row>")
    }

    private fun tableCellStyle(style: CellStyle): String? {
        val properties = buildString {
            style.widthPoints?.let { append(""" style:width="${support.decimal(it)}pt"""") }
            style.verticalAlign?.let {
                val value = when (it) {
                    VerticalCellAlign.TOP -> "top"
                    VerticalCellAlign.CENTER -> "middle"
                    VerticalCellAlign.BOTTOM -> "bottom"
                }
                append(""" style:vertical-align="$value"""")
            }
            support.shadingColor(style.shading?.fill)?.let { append(""" fo:background-color="$it"""") }
            append(attributes.borderAttributes(style.borders, support))
            append(attributes.paddingAttributes(style.margins, support))
            style.horizontalAlign?.let { append(""" fo:text-align="${attributes.textAlign(it)}"""") }
            style.textDirection?.let { append(""" fo:text-direction="${support.attr(it)}"""") }
        }
        val textProperties = if (style.textWrap == TextWrap.NO_WRAP) {
            """<style:text-properties fo:wrap-option="no-wrap"/>"""
        } else ""
        val inner = buildString {
            if (properties.isNotEmpty()) append("<style:table-cell-properties$properties/>")
            append(textProperties)
        }
        return context.automaticStyle("table-cell", inner)
    }

    private fun tableProperties(style: TableStyle): String = buildString {
        style.widthPoints?.let { append(""" style:width="${support.decimal(it)}pt"""") }
        when (style.alignment) {
            TextAlignment.START -> append(""" table:align="start"""")
            TextAlignment.END -> append(""" table:align="end"""")
            TextAlignment.CENTER -> append(""" table:align="center"""")
            else -> Unit
        }
        support.shadingColor(style.shading?.fill)?.let { append(""" fo:background-color="$it"""") }
        append(attributes.borderAttributes(style.borders, support))
        append(attributes.paddingAttributes(style.cellMargins, support))
    }.let { properties ->
        if (properties.isEmpty()) "" else "<style:table-properties$properties/>"
    }

    /** First formula expression found in a cell's inline content (WF-H14). */
    private fun cellFormula(cell: BlockNode.TableCell): String? {
        fun find(node: InlineNode): String? = when (node) {
            is InlineNode.Formula -> node.expression
            is InlineNode.Span -> node.children.firstNotNullOfOrNull(::find)
            is InlineNode.Hyperlink -> node.children.firstNotNullOfOrNull(::find)
            is InlineNode.Revision -> node.children.firstNotNullOfOrNull(::find)
            is InlineNode.ContentControl -> node.children.firstNotNullOfOrNull(::find)
            is InlineNode.Field -> node.result.firstNotNullOfOrNull(::find)
            is InlineNode.Ruby -> (node.base + node.rubyText).firstNotNullOfOrNull(::find)
            else -> null
        }
        cell.blocks.forEach { block ->
            when (block) {
                is BlockNode.Paragraph -> block.inlines.firstNotNullOfOrNull(::find)?.let { return it }
                is BlockNode.Heading -> block.inlines.firstNotNullOfOrNull(::find)?.let { return it }
                else -> Unit
            }
        }
        return null
    }
}
