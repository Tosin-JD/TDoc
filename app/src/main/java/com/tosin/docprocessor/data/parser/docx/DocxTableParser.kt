package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.data.parser.internal.models.TableMetadata
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.model.DocumentElement
import org.w3c.dom.Element

/**
 * Builds the legacy [DocumentElement.Table] projection from a `w:tbl`, including
 * direct/TableGrid borders, per-cell metadata, merged cells and grid widths.
 */
internal class DocxTableParser {

    /** Returns null for a table with no non-empty rows. */
    fun parseTable(table: Element): DocumentElement.Table? {
        val tblPr = table.firstChild("tblPr")
        val tableStyleId = tblPr?.firstChild("tblStyle")?.attribute("val")
        val shadingColor = tblPr?.firstChild("shd")?.attribute("fill")
            ?: tblPr?.firstChild("shading")?.attribute("fill")

        val tblBorders = tblPr?.firstChild("tblBorders")
        fun parseBorderSide(side: String): Border? {
            val b = tblBorders?.firstChild(side) ?: return null
            val style = b.attribute("val")
            if (style == "nil" || style == "none" || style == "zero") return null
            val sz = b.attribute("sz")?.toIntOrNull() ?: 4
            val color = b.attribute("color")?.takeUnless { it.equals("auto", true) }
            return Border(style = style ?: "single", widthPoints = sz / 8.0, color = color)
        }

        val directTableBorders = CellBorders(
            top = parseBorderSide("top"),
            left = parseBorderSide("left"),
            bottom = parseBorderSide("bottom"),
            right = parseBorderSide("right")
        )
        // An absent border is unspecified/transparent. Table style inheritance
        // is resolved by the rich parser; do not synthesize TableGrid lines in
        // this legacy projection.
        val tableBorders = directTableBorders

        val gridColumnWidthsPt = table.firstChild("tblGrid")
            ?.children("gridCol")
            ?.mapNotNull { col ->
                col.attribute("w")?.toIntOrNull()?.let { it / 20f }
            }
            .orEmpty()

        // Rows without cells are dropped below; filter up front so the
        // per-row metric lists stay index-aligned with [rows].
        val tableRows = table.children("tr").filter { it.children("tc").isNotEmpty() }
        // `w:tblHeader` marks a contiguous run of leading rows (WF-T5).
        val headerRowCount = tableRows.takeWhile {
            it.firstChild("trPr")?.firstChild("tblHeader") != null
        }.size

        val rowMetadata = mutableListOf<List<TableCellMetadata>>()
        val richRows = mutableListOf<List<RichTableCell>>()
        val rows = tableRows.map { row ->
            val cellsMetadata = mutableListOf<TableCellMetadata>()
            val richCells = mutableListOf<RichTableCell>()
            val cells = row.children("tc").map { cell ->
                val cellProperties = cell.firstChild("tcPr")
                val gridSpan = cellProperties?.firstChild("gridSpan")?.attribute("val")?.toIntOrNull() ?: 1
                val hMerge = cellProperties?.firstChild("hMerge")?.attribute("val")
                val vMerge = cellProperties?.firstChild("vMerge")?.attribute("val")
                val cellShd = cellProperties?.firstChild("shd")?.attribute("fill")
                cellsMetadata += TableCellMetadata(
                    gridSpan = gridSpan.takeIf { it > 1 },
                    horizontalMerge = hMerge,
                    verticalMerge = vMerge,
                    shadingColor = cellShd,
                    nestedTableCount = cell.children("tbl").size
                )
                val text = cell.descendants("p")
                    .mapNotNull { paragraph ->
                        val t = paragraph.descendants("t").joinToString("") { it.textContent.orEmpty() }
                            .ifBlank {
                                paragraph.descendants("tab").joinToString("") { "\t" } +
                                        paragraph.descendants("br").joinToString("") { "\n" }
                            }
                        t.takeIf { it.isNotBlank() }
                    }
                    .joinToString("\n")

                val tcBorders = cellProperties?.firstChild("tcBorders")
                fun parseTcBorder(side: String): Border? {
                    val b = tcBorders?.firstChild(side) ?: return null
                    val style = b.attribute("val")
                    if (style == "nil" || style == "none" || style == "zero") return null
                    val sz = b.attribute("sz")?.toIntOrNull() ?: 4
                    val color = b.attribute("color")?.takeUnless { it.equals("auto", true) }
                    return Border(style = style ?: "single", widthPoints = sz / 8.0, color = color)
                }

                val cellBorderOverrides = if (tcBorders != null) {
                    CellBorders(
                        top = parseTcBorder("top"),
                        left = parseTcBorder("left"),
                        bottom = parseTcBorder("bottom"),
                        right = parseTcBorder("right")
                    )
                } else null

                val isCovered = hMerge == "continue" || vMerge == "continue"
                richCells += RichTableCell(
                    spans = listOf(TextSpan(text = text)),
                    colSpan = gridSpan,
                    rowSpan = 1,
                    isCovered = isCovered,
                    backgroundColor = cellShd,
                    borders = cellBorderOverrides ?: tableBorders
                )
                text
            }
            rowMetadata += cellsMetadata
            richRows += richCells
            cells
        }.filter { row -> row.isNotEmpty() }

        return if (rows.isEmpty()) null else DocumentElement.Table(
            rows = rows,
            hasHeader = headerRowCount > 0,
            repeatHeaderRows = headerRowCount,
            rowHeightRules = tableRows.map {
                when (it.firstChild("trPr")?.firstChild("trHeight")?.attribute("hRule")?.lowercase()) {
                    "auto" -> "auto"
                    "exact" -> "exact"
                    "atleast" -> "atLeast"
                    else -> it.firstChild("trPr")?.firstChild("trHeight")?.attribute("hRule")
                } ?: "atLeast"
            },
            rowCantSplit = tableRows.map {
                it.firstChild("trPr")?.firstChild("cantSplit") != null
            },
            rowHeightsPt = tableRows.map {
                it.firstChild("trPr")?.firstChild("trHeight")?.attribute("val")
                    ?.toIntOrNull()?.let { twips -> twips / 20f } ?: 0f
            },
            metadata = TableMetadata(
                styleId = tableStyleId,
                shadingColor = shadingColor,
                borders = tableBorders,
                rows = rowMetadata
            ),
            richRows = richRows,
            gridColumnWidthsPt = gridColumnWidthsPt
        )
    }
}
