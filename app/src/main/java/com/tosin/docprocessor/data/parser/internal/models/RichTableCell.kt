package com.tosin.docprocessor.data.parser.internal.models

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign

/**
 * A table cell carrying styled text [spans] (preserving font family, size,
 * bold, italic, color, etc.) and structural metadata (colspan, vMerge,
 * shading, borders, padding and alignment). Used by the rich rendering paths
 * in both PrintPaginator / PrintElementRenderer and the mobile Compose table.
 */
data class RichTableCell(
    val spans: List<TextSpan>,
    val metadata: TableCellMetadata = TableCellMetadata(),
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    /** True when this grid position is covered by an incoming hMerge or vMerge. */
    val isCovered: Boolean = false,
    /** Hex colour without the leading `#`, e.g. `D9E2F3`. */
    val backgroundColor: String? = null,
    val borders: CellBorders? = null,
    /** Cell padding/margins in points, resolved from `w:tcMar`. */
    val margins: CellBorders? = null,
    val verticalAlignment: VerticalCellAlign = VerticalCellAlign.TOP,
    val horizontalAlignment: TextAlignment = TextAlignment.START,
    val widthPoints: Float? = null,
    /** `w:tcW@w:type`: `dxa` / `pct` / `auto` / `nil`; null = unspecified. */
    val widthType: String? = null,
    /** Percentage width when [widthType] is `pct` (0–100 scale). */
    val widthPercent: Float? = null,
    /** Cell text wrapping (WF-H16): "nowrap" keeps text on one line; null = auto. */
    val textWrap: String? = null,
    /**
     * Original rich blocks of the cell (WF-T7): nested tables, text boxes and
     * other block content that [spans] flattens away. Empty for cells built
     * without the rich document model.
     */
    val blocks: List<BlockNode> = emptyList(),
    /**
     * Drawing elements extracted from the cell's inline content (WF-T7):
     * images, shapes and charts that would otherwise be dropped because cell
     * layout only measures [spans].
     */
    val drawings: List<DocumentElement> = emptyList()
)
