package com.tosin.docprocessor.domain.rendering.table

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.TableBorderSide
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TableRegionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle

/**
 * Resolves every paintable cell property through the documented precedence
 * chain: `cell direct` > `conditional table-style region` > `table direct/style`
 * > `none`. Also decides which shared edges a cell owns and folds border
 * spacing into padding so both renderers paint the same grid.
 */
internal object TableCellStyleResolver {

    private val NO_PAINT_STYLES = setOf("nil", "none", "zero")

    /** Resolves shading, borders, edge ownership, margins and alignment of one anchor cell. */
    fun resolveCell(
        table: TableStyle,
        anchor: TableGridNormalizer.Anchor,
        rowIndex: Int,
        rowCount: Int,
        columnCount: Int,
        grid: Array<Array<TableGridNormalizer.Anchor?>>,
        spans: List<TextSpan>
    ): TableCellPresentation {
        val cell = anchor.cell
        val style = cell.style
        val regions = applicableRegions(table, anchor, rowIndex, rowCount, columnCount)

        val shading = style.shading
            ?: regions.firstNotNullOfOrNull { it.shading }

        // Conditional table styles can format cell text as well as cell
        // paint. Apply the region run style to each span, while retaining
        // direct run formatting already present on that span as the winner.
        val regionRunStyle = regions.firstNotNullOfOrNull { it.runStyle }
        val styledSpans = if (regionRunStyle == null) spans else spans.map { span ->
            span.applyTableRegionRunStyle(regionRunStyle)
        }

        val borders = CellBorders(
            top = resolveBorderSide(table, regions, style, TableBorderSide.TOP, anchor, exterior = anchor.row == 0),
            right = resolveBorderSide(
                table,
                regions,
                style,
                TableBorderSide.RIGHT,
                anchor,
                exterior = anchor.rightCol == columnCount - 1
            ),
            bottom = resolveBorderSide(
                table,
                regions,
                style,
                TableBorderSide.BOTTOM,
                anchor,
                exterior = anchor.bottomRow == rowCount - 1
            ),
            left = resolveBorderSide(table, regions, style, TableBorderSide.LEFT, anchor, exterior = anchor.col == 0)
        )

        val paintBorders = CellBorders(
            top = paintable(edgeTop(table, anchor, rowIndex, columnCount, grid, borders)),
            right = paintable(if (anchor.rightCol == columnCount - 1) borders.right else null),
            bottom = paintable(if (anchor.bottomRow == rowCount - 1) borders.bottom else null),
            left = paintable(edgeLeft(table, anchor, rowIndex, columnCount, grid, borders))
        )

        val margins = resolveMargins(table, regions, style, borders)

        val horizontalAlign = cell.blocks.firstNotNullOfOrNull { block ->
            when (block) {
                is BlockNode.Paragraph -> block.style.alignment
                is BlockNode.Heading -> block.style.alignment
                else -> null
            }
        } ?: regions.firstNotNullOfOrNull { it.paragraphStyle?.alignment }

        return TableCellPresentation(
            columnIndex = anchor.col,
            colSpan = anchor.colSpan,
            rowSpan = anchor.rowSpan,
            isCovered = false,
            widthPoints = style.widthPoints,
            widthType = style.widthType,
            widthPercent = style.widthPercent,
            shading = shading,
            borders = borders,
            paintBorders = paintBorders,
            margins = margins,
            verticalAlign = style.verticalAlign,
            horizontalAlign = horizontalAlign,
            textDirection = style.textDirection,
            spans = styledSpans
        )
    }

    private fun TextSpan.applyTableRegionRunStyle(
        regionStyle: com.tosin.docprocessor.domain.document.model.style.TextStyle
    ): TextSpan = copy(
        isBold = if (regionStyle.bold == false) false else isBold || regionStyle.bold == true,
        isItalic = if (regionStyle.italic == false) false else isItalic || regionStyle.italic == true,
        isUnderline = regionStyle.underline?.let { it != com.tosin.docprocessor.domain.document.model.style.UnderlineKind.NONE }
            ?: isUnderline,
        underlineKind = regionStyle.underline ?: underlineKind,
        underlineColor = regionStyle.underlineColor ?: underlineColor,
        isStrikethrough = regionStyle.strike ?: isStrikethrough,
        strikeKind = regionStyle.strikeKind ?: strikeKind,
        strikeColor = regionStyle.strikeColor ?: strikeColor,
        fontFamily = regionStyle.fontAscii ?: fontFamily,
        fontHAnsi = regionStyle.fontHAnsi ?: fontHAnsi,
        fontEastAsia = regionStyle.fontEastAsia ?: fontEastAsia,
        fontComplexScript = regionStyle.fontComplexScript ?: fontComplexScript,
        fontSize = regionStyle.fontSizePoints?.toFloat() ?: fontSize,
        // TextSpan colour uses null to mean inherit. It does not record
        // whether a run's colour was explicitly authored, so a region colour
        // must be used as the fallback here.
        color = color ?: regionStyle.color,
        colorTheme = regionStyle.colorTheme ?: colorTheme,
        colorThemeTint = regionStyle.colorThemeTint ?: colorThemeTint,
        colorThemeShade = regionStyle.colorThemeShade ?: colorThemeShade,
        highlightColor = regionStyle.highlight ?: highlightColor,
        shading = regionStyle.shading ?: shading,
        characterSpacing = regionStyle.letterSpacingPoints?.let { (it * 20.0).toInt() } ?: characterSpacing,
        kerningPoints = regionStyle.kerningPoints?.toFloat() ?: kerningPoints,
        positionPoints = regionStyle.positionPoints?.toFloat() ?: positionPoints,
        language = regionStyle.language ?: language,
        isRtl = regionStyle.rightToLeft ?: isRtl,
        hasShadow = regionStyle.shadow ?: hasShadow,
        hasOutline = regionStyle.outline ?: hasOutline,
        isEmbossed = regionStyle.emboss ?: isEmbossed,
        isEngraved = regionStyle.imprint ?: isEngraved,
        isSmallCaps = regionStyle.smallCaps ?: isSmallCaps,
        isAllCaps = regionStyle.caps ?: isAllCaps
    )

    /**
     * Region precedence follows the OOXML `w:tblStylePr` ordering: corner
     * cells, then first/last row/column, then horizontal and vertical bands.
     * Earlier regions win per property.
     */
    private fun applicableRegions(
        table: TableStyle,
        anchor: TableGridNormalizer.Anchor,
        rowIndex: Int,
        rowCount: Int,
        columnCount: Int
    ): List<TableRegionStyle> {
        if (table.regions.isEmpty()) return emptyList()
        val look = table.look
        val firstRow = look.firstRow && rowIndex == 0
        val lastRow = look.lastRow && anchor.bottomRow == rowCount - 1
        val firstCol = look.firstColumn && anchor.col == 0
        val lastCol = look.lastColumn && anchor.rightCol == columnCount - 1
        val band1Horz = !look.noHorizontalBanding && !firstRow && !lastRow && rowIndex % 2 == 0
        val band2Horz = !look.noHorizontalBanding && !firstRow && !lastRow && rowIndex % 2 == 1
        val band1Vert = !look.noVerticalBanding && !firstCol && !lastCol && anchor.col % 2 == 0
        val band2Vert = !look.noVerticalBanding && !firstCol && !lastCol && anchor.col % 2 == 1

        val order = buildList {
            if (firstRow && firstCol) add(TableRegion.NORTHWEST_CELL)
            if (firstRow && lastCol) add(TableRegion.NORTHEAST_CELL)
            if (lastRow && firstCol) add(TableRegion.SOUTHWEST_CELL)
            if (lastRow && lastCol) add(TableRegion.SOUTHEAST_CELL)
            if (firstRow) add(TableRegion.FIRST_ROW)
            if (lastRow) add(TableRegion.LAST_ROW)
            if (firstCol) add(TableRegion.FIRST_COLUMN)
            if (lastCol) add(TableRegion.LAST_COLUMN)
            if (band1Horz) add(TableRegion.BAND1_HORIZONTAL)
            if (band2Horz) add(TableRegion.BAND2_HORIZONTAL)
            if (band1Vert) add(TableRegion.BAND1_VERTICAL)
            if (band2Vert) add(TableRegion.BAND2_VERTICAL)
        }
        return order.mapNotNull(table.regions::get)
    }

    /**
     * Resolves one border side: cell direct > conditional regions > table
     * level. Table-level lookup uses [exterior] to choose outer borders vs
     * `insideH`/`insideV` interior borders.
     */
    private fun resolveBorderSide(
        table: TableStyle,
        regions: List<TableRegionStyle>,
        cell: CellStyle,
        side: TableBorderSide,
        anchor: TableGridNormalizer.Anchor,
        exterior: Boolean
    ): Border? {
        cell.borders.side(side)?.let { return it }
        regions.firstNotNullOfOrNull { it.borders.side(side) }?.let { return it }
        if (exterior) return table.borders.side(side)
        // insideBorders maps top/bottom -> insideH and left/right -> insideV.
        // An omitted inside edge remains absent; an outer border does not
        // implicitly become a border between cells.
        val insideSide = when (side) {
            TableBorderSide.TOP, TableBorderSide.BOTTOM -> TableBorderSide.TOP
            TableBorderSide.LEFT, TableBorderSide.RIGHT -> TableBorderSide.LEFT
        }
        return table.insideBorders?.side(insideSide)
    }

    /** Top edge: own resolved top, else the bottom border of the cell above. */
    private fun edgeTop(
        table: TableStyle,
        anchor: TableGridNormalizer.Anchor,
        rowIndex: Int,
        columnCount: Int,
        grid: Array<Array<TableGridNormalizer.Anchor?>>,
        borders: CellBorders
    ): Border? {
        borders.top?.let { return it }
        if (rowIndex == 0) return null
        val above = grid[rowIndex - 1][anchor.col] ?: return null
        if (above === anchor || above.covered) {
            // Covered positions belong to the same anchor; no shared edge here.
            return null
        }
        return aboveResolvedBottom(above, table, grid, rowIndex - 1, columnCount)
    }

    private fun aboveResolvedBottom(
        above: TableGridNormalizer.Anchor,
        table: TableStyle,
        grid: Array<Array<TableGridNormalizer.Anchor?>>,
        rowIndex: Int,
        columnCount: Int
    ): Border? {
        // Recompute the above anchor's bottom border in its own context.
        val rowCount = grid.size
        val regions = applicableRegions(table, above, rowIndex, rowCount, columnCount)
        return resolveBorderSide(
            table, regions, above.cell.style, TableBorderSide.BOTTOM, above,
            exterior = above.bottomRow == rowCount - 1
        )
    }

    /** Left edge: own resolved left, else the right border of the left neighbour. */
    private fun edgeLeft(
        table: TableStyle,
        anchor: TableGridNormalizer.Anchor,
        rowIndex: Int,
        columnCount: Int,
        grid: Array<Array<TableGridNormalizer.Anchor?>>,
        borders: CellBorders
    ): Border? {
        borders.left?.let { return it }
        if (anchor.col == 0) return null
        val left = grid[rowIndex][anchor.col - 1] ?: return null
        if (left === anchor || left.covered) return null
        val regions = applicableRegions(table, left, rowIndex, grid.size, columnCount)
        return resolveBorderSide(
            table, regions, left.cell.style, TableBorderSide.RIGHT, left,
            exterior = left.rightCol == columnCount - 1
        )
    }

    /** Converts a resolved border to a paint instruction; null = do not draw. */
    private fun paintable(border: Border?): Border? {
        if (border == null) return null
        val style = border.style?.lowercase()
        if (style != null && style in NO_PAINT_STYLES) return null
        if (border.widthPoints != null && border.widthPoints <= 0.0) return null
        return border
    }

    /**
     * Resolves cell padding per side. A border's `space` (OOXML `w:space`,
     * the gap between the border stroke and cell content) is folded into the
     * side's padding so both renderers honour it without extra plumbing.
     */
    private fun resolveMargins(
        table: TableStyle,
        regions: List<TableRegionStyle>,
        cell: CellStyle,
        borders: CellBorders
    ): CellBorders {
        fun side(s: TableBorderSide): Border? {
            // Border spacing only applies to borders that can actually paint.
            val border = borders.side(s)
            val borderStyle = border?.style?.lowercase()
            val space = if (
                border != null &&
                (borderStyle == null || borderStyle !in NO_PAINT_STYLES) &&
                (border.widthPoints == null || border.widthPoints!! > 0.0)
            ) border.space ?: 0.0 else 0.0
            cell.margins?.side(s)?.widthPoints?.let { return Border(widthPoints = it + space) }
            regions.firstNotNullOfOrNull { it.cellMargins?.side(s)?.widthPoints }?.let {
                return Border(widthPoints = it + space)
            }
            return table.cellMargins?.side(s)?.widthPoints?.let { Border(widthPoints = it + space) }
        }
        return CellBorders(
            top = side(TableBorderSide.TOP),
            right = side(TableBorderSide.RIGHT),
            bottom = side(TableBorderSide.BOTTOM),
            left = side(TableBorderSide.LEFT)
        )
    }

    /** Unoccupied grid position; renderers paint nothing. */
    fun emptyCell(column: Int): TableCellPresentation = TableCellPresentation(
        columnIndex = column,
        colSpan = 1,
        rowSpan = 1,
        isCovered = false,
        widthPoints = null,
        shading = null,
        borders = CellBorders(),
        paintBorders = CellBorders(),
        margins = CellBorders(),
        verticalAlign = null,
        horizontalAlign = null,
        textDirection = null,
        spans = emptyList()
    )

    /** Placeholder inside a horizontal/vertical merge; renderers must skip it. */
    fun coveredCell(column: Int): TableCellPresentation =
        emptyCell(column).copy(isCovered = true)
}
