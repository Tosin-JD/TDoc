package com.tosin.docprocessor.domain.rendering.table

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableAnchor
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign

/**
 * Renderer-ready, fully resolved table presentation.
 *
 * This is the single style-resolution contract shared by the mobile Compose
 * renderer and the print paginator/renderer. Every paintable property has
 * already gone through the precedence chain
 * `cell direct` > `conditional table-style region` > `table direct/style` >
 * `none`, so consumers never invent document styling and never substitute
 * application theme tokens.
 *
 * All measurements are in points; colours are the authored hex strings.
 */
data class TablePresentation(
    val columnCount: Int,
    /** Table width in points (`w:tblW`/`style:width`); null = auto. */
    val widthPoints: Double?,
    /** `w:tblW@w:type`: `dxa` / `pct` / `auto` / `nil`; null = unspecified. */
    val widthType: String? = null,
    /** Percentage width when [widthType] is `pct` (0–100 scale). */
    val widthPercent: Double? = null,
    val alignment: TextAlignment?,
    /** Table-level shading painted behind the whole grid. Null = transparent. */
    val shading: Shading?,
    /** Resolved outer table borders (explicit `nil`/`none` preserved). */
    val borders: CellBorders,
    /** Resolved interior borders (`insideH`/`insideV`); null = none specified. */
    val insideBorders: CellBorders?,
    /** Resolved table default cell margins in points. */
    val cellMargins: CellBorders?,
    /** Table layout hint (`w:tblLayout` type: `fixed`/`autofit`); null = auto. */
    val layout: String? = null,
    /** Source grid column widths in points; may contain nulls. */
    val gridColumnWidthsPt: List<Double?>,
    val caption: String?,
    val description: String?,
    val rows: List<TableRowPresentation>,
    /** Anchor/float model (WF-H17); INLINE by default. */
    val anchor: TableAnchor = TableAnchor()
) {
    val isEmpty: Boolean get() = rows.isEmpty() || columnCount == 0
}

/**
 * Slices a resolved presentation for a page break after [rowsThatFit] rows.
 * Mirrors how document rows are split: the continuation fragment repeats the
 * first [repeatHeaderRows] rows (the `w:tblHeader` run) so their resolved
 * borders, shading and margins stay aligned with the repeated header.
 */
fun TablePresentation.splitForContinuation(
    rowsThatFit: Int,
    repeatHeaderRows: Int
): Pair<TablePresentation, TablePresentation> {
    fun split(values: List<TableRowPresentation>): Pair<List<TableRowPresentation>, List<TableRowPresentation>> {
        if (values.isEmpty()) return emptyList<TableRowPresentation>() to emptyList()
        val first = values.take(rowsThatFit)
        val remaining = buildList {
            addAll(values.take(repeatHeaderRows.coerceAtMost(values.size)))
            addAll(values.drop(rowsThatFit))
        }
        return first to remaining
    }
    val (firstRows, remainingRows) = split(rows)
    return copy(rows = firstRows) to copy(rows = remainingRows)
}

/** One dense table row; [cells] has exactly [TablePresentation.columnCount] entries. */
data class TableRowPresentation(
    val isHeader: Boolean,
    val heightPoints: Double?,
    /** Dense grid: exactly [TablePresentation.columnCount] entries per row. */
    val cells: List<TableCellPresentation>
)

/** Fully resolved presentation of one logical grid cell. */
data class TableCellPresentation(
    val columnIndex: Int,
    val colSpan: Int,
    val rowSpan: Int,
    /** True for hMerge/vMerge continuation positions — renderers must skip. */
    val isCovered: Boolean,
    val widthPoints: Double?,
    /** `w:tcW@w:type`: `dxa` / `pct` / `auto` / `nil`; null = unspecified. */
    val widthType: String? = null,
    /** Percentage width when [widthType] is `pct` (0–100 scale). */
    val widthPercent: Double? = null,
    /**
     * Resolved cell shading (cell direct > conditional region). Null fill or
     * null shading paints nothing; the table-level [TablePresentation.shading]
     * remains visible underneath.
     */
    val shading: Shading?,
    /**
     * Resolved per-side borders after the full precedence chain. Sides may
     * carry explicit no-paint markers (`style` = nil/none/zero or
     * `widthPoints <= 0`); a null side means nothing was specified anywhere.
     */
    val borders: CellBorders,
    /**
     * The subset of [borders] edges this cell is responsible for painting,
     * after the shared-edge ownership rule (a cell owns its top and left
     * edges; bottom/right edges are painted by the neighbouring cell or, on
     * the table boundary, by this cell). Covered placeholders are empty.
     */
    val paintBorders: CellBorders,
    /** Resolved cell padding per side in points; null side = renderer default. */
    val margins: CellBorders,
    val verticalAlign: VerticalCellAlign?,
    val horizontalAlign: TextAlignment?,
    val textDirection: String?,
    val spans: List<TextSpan>
)

/**
 * Converts a rich [BlockNode.Table] into a [TablePresentation].
 *
 * Pure and Compose-free: usable from JVM unit tests, the mobile renderer and
 * the print pipeline. Merge/grid normalization (gridSpan, vMerge) is
 * consolidated here so every consumer sees the same dense grid.
 */
object TablePresentationResolver {

    /**
     * @param spansFor extracts styled text spans for a cell. The legacy
     *   adapter supplies its inline-walk; tests may pass `{ emptyList() }`.
     */
    fun resolve(
        table: BlockNode.Table,
        spansFor: (BlockNode.TableCell) -> List<TextSpan> = { emptyList() }
    ): TablePresentation {
        val anchors = TableGridNormalizer.placeAnchors(table)
        if (anchors.isEmpty()) {
            return TablePresentation(
                columnCount = 0,
                widthPoints = table.style.widthPoints,
                widthType = table.style.widthType,
                widthPercent = table.style.widthPercent,
                alignment = table.style.alignment,
                shading = table.style.shading,
                borders = table.style.borders,
                insideBorders = table.style.insideBorders,
                cellMargins = table.style.cellMargins,
                layout = table.style.layout,
                gridColumnWidthsPt = table.gridColumns,
                caption = table.style.caption,
                description = table.style.description,
                rows = emptyList(),
                anchor = table.style.anchor ?: TableAnchor()
            )
        }

        val rowCount = table.rows.size
        val columnCount = anchors.maxOf { it.col + it.colSpan }
        val grid = TableGridNormalizer.buildGrid(anchors, rowCount, columnCount)

        val rows = table.rows.mapIndexed { rowIndex, row ->
            val cells = (0 until columnCount).map { column ->
                val anchor = grid[rowIndex][column]
                when {
                    anchor == null -> TableCellStyleResolver.emptyCell(column)
                    // Positions inside an anchor's span (h or v) are covered.
                    anchor.covered || anchor.row != rowIndex || anchor.col != column ->
                        TableCellStyleResolver.coveredCell(column)

                    else -> TableCellStyleResolver.resolveCell(
                        table = table.style,
                        anchor = anchor,
                        rowIndex = rowIndex,
                        rowCount = rowCount,
                        columnCount = columnCount,
                        grid = grid,
                        spans = spansFor(anchor.cell)
                    )
                }
            }
            TableRowPresentation(
                isHeader = row.isHeader,
                heightPoints = row.heightPoints,
                cells = cells
            )
        }

        return TablePresentation(
            columnCount = columnCount,
            widthPoints = table.style.widthPoints,
            widthType = table.style.widthType,
            widthPercent = table.style.widthPercent,
            alignment = table.style.alignment,
            shading = table.style.shading,
            borders = table.style.borders,
            insideBorders = table.style.insideBorders,
            cellMargins = table.style.cellMargins,
            layout = table.style.layout,
            gridColumnWidthsPt = table.gridColumns,
            caption = table.style.caption,
            description = table.style.description,
            rows = rows,
            anchor = table.style.anchor ?: TableAnchor()
        )
    }
}
