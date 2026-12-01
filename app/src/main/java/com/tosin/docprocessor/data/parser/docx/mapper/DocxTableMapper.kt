package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.w
import com.tosin.docprocessor.data.parser.common.wAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.data.parser.docx.resolve.DocxBorderProperties
import com.tosin.docprocessor.data.parser.docx.resolve.DocxParagraphProperties
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableLookFlags
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import org.w3c.dom.Element

/** Maps `w:tbl`/`w:tr`/`w:tc` into a nested [BlockNode.Table]. */
class DocxTableMapper(
    private val context: DocxMapContext,
    private val blockMapper: DocxBlockMapper
) {

    fun parseTable(table: Element): BlockNode.Table {
        val tblPr = table.wFirst("tblPr")
        DocxChangeMarkers.warnUnhandled(tblPr, context.diagnostics, "w:tblPr")
        val styleId = tblPr?.wFirst("tblStyle")?.wAttr("val")
        val tblBorders = tblPr?.wFirst("tblBorders")
        val localBorders = DocxBorderProperties.parseCellBorders(tblBorders)
        val localInsideBorders = DocxBorderProperties.parseInsideBorders(tblBorders)
        val resolved = if (styleId != null) {
            context.styles.tableStyle(styleId)
        } else {
            context.styles.tableStyle(null)
        }
        val localMargins = DocxBorderProperties.parseCellMargins(tblPr?.wFirst("tblCellMar"))
        val tblW = authoredWidth(tblPr?.wFirst("tblW"))
        val style = resolved.copy(
            styleId = styleId ?: resolved.styleId,
            alignment = DocxParagraphProperties.alignment(tblPr?.wFirst("jc")?.wAttr("val"))
                ?: resolved.alignment,
            widthPoints = tblW?.points ?: resolved.widthPoints,
            widthType = tblW?.type ?: resolved.widthType,
            widthPercent = tblW?.percent ?: resolved.widthPercent,
            // Direct formatting wins per side; unspecified sides keep the
            // inherited table-style value (including explicit `nil` markers).
            borders = resolved.borders.overlay(localBorders),
            insideBorders = localInsideBorders ?: resolved.insideBorders,
            cellMargins = mergeNullable(resolved.cellMargins, localMargins),
            shading = tblPr?.wFirst("shd")?.let {
                com.tosin.docprocessor.data.parser.docx.resolve.shadingOf(it)
                    ?.let(context.theme::resolveShading)
            } ?: resolved.shading,
            layout = tblPr?.wFirst("tblLayout")?.wAttr("type") ?: resolved.layout,
            caption = tblPr?.wFirst("tblCaption")?.wAttr("val") ?: resolved.caption,
            description = tblPr?.wFirst("tblDescription")?.wAttr("val") ?: resolved.description,
            look = parseTableLook(tblPr?.wFirst("tblLook"))
        )
        val gridColumns = table.w("tblGrid").firstOrNull()
            ?.w("gridCol")
            ?.map { Units.twipsToPoints(it.wAttr("w")?.toIntOrNull()) }
            .orEmpty()
        val rows = table.w("tr").map { parseRow(it) }
        context.diagnostics.info("w:tbl", "Mapped table with ${rows.size} rows")
        return BlockNode.Table(
            style = style,
            gridColumns = gridColumns,
            rows = rows,
            anchor = SourceAnchor(context.part, "w:tbl")
        )
    }

    /**
     * Interprets `w:tblW`/`w:tcW` (ECMA-376 §17.4.63/§17.4.66): `w:w` units
     * depend on `w:type` — `dxa` twips, `pct` fiftieths of a percent,
     * `auto`/`nil` carry no width. A missing `w:type` is treated as `dxa`
     * to preserve behaviour for generators that omit it.
     */
    private data class AuthoredWidth(
        val points: Double?,
        val type: String?,
        val percent: Double?
    )

    private fun authoredWidth(element: Element?): AuthoredWidth? {
        element ?: return null
        val type = element.wAttr("type")?.lowercase()
        val raw = element.wAttr("w")?.toIntOrNull()
        return when (type) {
            "pct" -> AuthoredWidth(null, "pct", raw?.let { it / 50.0 })
            "auto", "nil" -> AuthoredWidth(null, type, null)
            else -> AuthoredWidth(
                points = raw?.let { Units.twipsToPoints(it) },
                type = type ?: "dxa",
                percent = null
            )
        }
    }

    /** Per-side merge for nullable [CellBorders] (cell margins). */
    private fun mergeNullable(base: CellBorders?, over: CellBorders?): CellBorders? = when {
        over == null -> base
        base == null -> over
        else -> base.overlay(over)
    }

    private fun parseRow(row: Element): BlockNode.TableRow {
        val trPr = row.wFirst("trPr")
        DocxChangeMarkers.warnUnhandled(trPr, context.diagnostics, "w:trPr")
        val isHeader = trPr?.wFirst("tblHeader") != null
        val trHeight = trPr?.wFirst("trHeight")
        val height = Units.twipsToPoints(trHeight?.wAttr("val")?.toIntOrNull())
        // Canonical OOXML spelling is camelCase (`atLeast`); normalise
        // defensively so downstream `equals("atLeast")` checks stay simple.
        val heightRule = when (trHeight?.wAttr("hRule")?.lowercase()) {
            "auto" -> "auto"
            "exact" -> "exact"
            "atleast" -> "atLeast"
            else -> trHeight?.wAttr("hRule")
        }
        val cantSplit = trPr?.wFirst("cantSplit") != null
        val cells = collapseHorizontalMerge(row.w("tc").map { parseCellWithMerge(it) })
        return BlockNode.TableRow(
            cells = cells,
            isHeader = isHeader,
            heightPoints = height,
            heightRule = heightRule,
            cantSplit = cantSplit,
            anchor = SourceAnchor(context.part, "w:tr")
        )
    }

    private data class CellWithMerge(val cell: BlockNode.TableCell, val hMerge: String?)

    /**
     * `w:hMerge` marks the anchor (`restart`) and its covered cells
     * (`continue`/`cont`); covered cells are dropped and counted into the
     * anchor's grid span, mirroring how `w:vMerge` is handled.
     */
    private fun collapseHorizontalMerge(cells: List<CellWithMerge>): List<BlockNode.TableCell> {
        val output = mutableListOf<BlockNode.TableCell>()
        var anchorIndex = -1
        var spanned = 0
        for (entry in cells) {
            when (entry.hMerge) {
                "restart" -> {
                    flushHorizontalSpan(output, anchorIndex, spanned)
                    output += entry.cell
                    anchorIndex = output.lastIndex
                    spanned = 0
                }

                "continue", "cont" -> {
                    if (anchorIndex >= 0) spanned++
                    else {
                        context.diagnostics.warning(
                            "w:hMerge", "continuation cell without a restart anchor treated as an ordinary cell"
                        )
                        output += entry.cell
                    }
                }

                else -> {
                    flushHorizontalSpan(output, anchorIndex, spanned)
                    output += entry.cell
                    anchorIndex = -1
                    spanned = 0
                }
            }
        }
        flushHorizontalSpan(output, anchorIndex, spanned)
        return output
    }

    private fun flushHorizontalSpan(cells: MutableList<BlockNode.TableCell>, anchorIndex: Int, spanned: Int) {
        if (anchorIndex >= 0 && spanned > 0) {
            val anchor = cells[anchorIndex]
            cells[anchorIndex] = anchor.copy(
                style = anchor.style.copy(gridSpan = anchor.style.gridSpan + spanned)
            )
        }
    }

    private fun parseCellWithMerge(cell: Element): CellWithMerge {
        val tcPr = cell.wFirst("tcPr")
        // ECMA-376: `w:hMerge` without `w:val` continues the previous merge;
        // only an explicit `w:val` of "restart" opens a new horizontal span.
        val hMerge = tcPr?.wFirst("hMerge")?.wAttr("val")
            ?: if (tcPr?.wFirst("hMerge") != null) "continue" else null
        return CellWithMerge(parseCell(cell), hMerge)
    }

    private fun parseCell(cell: Element): BlockNode.TableCell {
        val tcPr = cell.wFirst("tcPr")
        DocxChangeMarkers.warnUnhandled(tcPr, context.diagnostics, "w:tcPr")
        val gridSpan = tcPr?.wFirst("gridSpan")?.wAttr("val")?.toIntOrNull() ?: 1
        val vMerge = when (val element = tcPr?.wFirst("vMerge")) {
            null -> VerticalMerge.NONE
            else -> if (element.wAttr("val") == null || element.wAttr("val") == "continue") {
                VerticalMerge.CONTINUE
            } else VerticalMerge.RESTART
        }
        val tcW = authoredWidth(tcPr?.wFirst("tcW"))
        val style = CellStyle(
            widthPoints = tcW?.points,
            widthType = tcW?.type,
            widthPercent = tcW?.percent,
            gridSpan = gridSpan,
            verticalMerge = vMerge,
            borders = DocxBorderProperties.parseCellBorders(tcPr?.wFirst("tcBorders")),
            margins = DocxBorderProperties.parseCellMargins(tcPr?.wFirst("tcMar")),
            shading = tcPr?.wFirst("shd")?.let {
                com.tosin.docprocessor.data.parser.docx.resolve.shadingOf(it)
                    ?.let(context.theme::resolveShading)
            },
            verticalAlign = when (tcPr?.wFirst("vAlign")?.wAttr("val")?.lowercase()) {
                "top" -> VerticalCellAlign.TOP
                "center" -> VerticalCellAlign.CENTER
                "bottom" -> VerticalCellAlign.BOTTOM
                else -> null
            },
            textDirection = tcPr?.wFirst("textDirection")?.wAttr("val")
        )
        return BlockNode.TableCell(
            blocks = blockMapper.parseBlocks(cell),
            style = style,
            anchor = SourceAnchor(context.part, "w:tc")
        )
    }

    companion object {
        internal fun parseTableLook(tblLook: Element?): TableLookFlags {
            if (tblLook == null) return TableLookFlags.Default
            val mask = tblLook.wAttr("val")?.toIntOrNull(16) ?: 0
            fun flag(attr: String, bit: Int, default: Boolean): Boolean {
                return when (tblLook.wAttr(attr)) {
                    "1", "true", "on" -> true
                    "0", "false", "off" -> false
                    else -> if (mask != 0) (mask and bit) != 0 else default
                }
            }
            return TableLookFlags(
                firstRow = flag("firstRow", 0x0020, true),
                lastRow = flag("lastRow", 0x0040, false),
                firstColumn = flag("firstColumn", 0x0080, true),
                lastColumn = flag("lastColumn", 0x0100, false),
                noHorizontalBanding = flag("noHBand", 0x0200, false),
                noVerticalBanding = flag("noVBand", 0x0400, true)
            )
        }
    }
}
