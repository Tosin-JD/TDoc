package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TableCellMetadata
import com.tosin.docprocessor.data.parser.internal.models.TableMetadata
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.pagination.table.TableMergeResolver
import com.tosin.docprocessor.domain.rendering.table.TablePresentationResolver

/** Table element, cell span flattening and cell horizontal alignment. */
internal class LegacyTableProjector(
    private val spans: LegacySpanProjector,
    private val text: LegacyTextExtractor
) {

    /**
     * Projects [node] into a flat table. [stableId] is the rich block's
     * path-derived identity; using it keeps table identity stable across
     * projection rebuilds so pagination caches and page keys do not churn
     * (P5-T11).
     */
    fun table(node: BlockNode.Table, stableId: String? = null): DocumentElement.Table {
        val rows = node.rows.map { row ->
            row.cells.map { cell -> text.plainText(cell.blocks) }
        }
        val rawRichRows = node.rows.map { row ->
            row.cells.map { cell ->
                RichTableCell(
                    spans = cellSpans(cell.blocks),
                    metadata = TableCellMetadata(
                        gridSpan = cell.style.gridSpan,
                        verticalMerge = cell.style.verticalMerge.name.lowercase(),
                        shadingColor = cell.style.shading?.fill
                    ),
                    colSpan = cell.style.gridSpan.coerceAtLeast(1),
                    rowSpan = 1,
                    isCovered = false,
                    backgroundColor = cell.style.shading?.fill?.removePrefix("#"),
                    borders = cell.style.borders,
                    margins = cell.style.margins,
                    verticalAlignment = cell.style.verticalAlign ?: VerticalCellAlign.TOP,
                    horizontalAlignment = cellHorizontalAlignment(cell.blocks),
                    widthPoints = cell.style.widthPoints?.toFloat(),
                    widthType = cell.style.widthType,
                    widthPercent = cell.style.widthPercent?.toFloat(),
                    blocks = cell.blocks,
                    drawings = cellDrawings(cell.blocks)
                )
            }
        }
        val richRows = TableMergeResolver.resolve(rawRichRows)

        val metadata = TableMetadata(
            styleId = node.style.styleId,
            caption = node.style.caption,
            description = node.style.description,
            shadingColor = node.style.shading?.fill,
            borders = node.style.borders,
            cellMarginsPt = node.style.cellMargins,
            alignment = node.style.alignment,
            rows = node.rows.map { row ->
                row.cells.map { cell ->
                    TableCellMetadata(
                        gridSpan = cell.style.gridSpan,
                        verticalMerge = cell.style.verticalMerge.name.lowercase(),
                        shadingColor = cell.style.shading?.fill
                    )
                }
            }
        )
        val gridColumnWidthsPt = node.gridColumns.mapNotNull { it?.toFloat() }
        // `w:tblHeader` marks a contiguous run of leading rows (WF-T5).
        val headerRowCount = node.rows.takeWhile { it.isHeader }.size
        return DocumentElement.Table(
            id = stableId ?: java.util.UUID.randomUUID().toString(),
            rows = rows,
            hasHeader = headerRowCount > 0,
            metadata = metadata,
            richRows = richRows,
            gridColumnWidthsPt = gridColumnWidthsPt,
            rowHeightsPt = node.rows.map { it.heightPoints?.toFloat() ?: 0f },
            rowHeightRules = node.rows.map { it.heightRule ?: "atLeast" },
            rowCantSplit = node.rows.map { it.cantSplit },
            repeatHeaderRows = headerRowCount,
            presentation = TablePresentationResolver.resolve(node) { cell -> cellSpans(cell.blocks) },
            caption = text.inlineText(node.caption).ifBlank { null },
            anchorName = node.anchorName
        )
    }

    /**
     * Flattens a cell's blocks into styled spans, keeping paragraph boundaries as
     * line breaks (instead of collapsing everything into an unstyled blob).
     */
    fun cellSpans(blocks: List<BlockNode>): List<TextSpan> {
        val output = mutableListOf<TextSpan>()

        fun append(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> {
                    if (output.isNotEmpty()) output += TextSpan(text = "\n")
                    block.listMarker?.text?.let { output += TextSpan(text = "$it ") }
                    output += spans.spans(block.inlines).spans
                }

                is BlockNode.Heading -> {
                    if (output.isNotEmpty()) output += TextSpan(text = "\n")
                    output += spans.spans(block.inlines).spans
                }

                is BlockNode.ListBlock -> block.items.forEach { item ->
                    item.blocks.forEach(::append)
                }

                is BlockNode.ListItem -> block.blocks.forEach(::append)
                is BlockNode.TextBox -> block.blocks.forEach(::append)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::append)
                is BlockNode.NoteBody -> block.blocks.forEach(::append)

                is BlockNode.Table -> {
                    if (output.isNotEmpty()) output += TextSpan(text = "\n")
                    output += TextSpan(text = text.plainText(listOf(block)))
                }

                is BlockNode.Figure -> {
                    val caption = block.altText ?: text.inlineText(block.caption)
                    if (caption.isNotEmpty()) output += TextSpan(text = caption)
                }

                else -> Unit
            }
        }

        blocks.forEach(::append)
        if (output.isEmpty()) {
            val plain = text.plainText(blocks)
            if (plain.isNotEmpty()) output += TextSpan(text = plain)
        }
        return output
    }

    /**
     * Drawing elements inside a cell's blocks (WF-T7). [LegacySpanProjector]
     * diverts `InlineNode.Drawing`/shapes/charts into `LegacySpanResult.drawings`
     * rather than spans, so they are collected here instead of being dropped.
     */
    fun cellDrawings(blocks: List<BlockNode>): List<DocumentElement> {
        val output = mutableListOf<DocumentElement>()

        fun walk(node: BlockNode) {
            when (node) {
                is BlockNode.Paragraph -> output += spans.spans(node.inlines).drawings.map { it.element }
                is BlockNode.Heading -> output += spans.spans(node.inlines).drawings.map { it.element }
                is BlockNode.ListBlock -> node.items.forEach { item -> item.blocks.forEach(::walk) }
                is BlockNode.ListItem -> node.blocks.forEach(::walk)
                is BlockNode.TextBox -> node.blocks.forEach(::walk)
                is BlockNode.RevisionBlock -> node.blocks.forEach(::walk)
                is BlockNode.NoteBody -> node.blocks.forEach(::walk)
                is BlockNode.Table -> node.rows.forEach { row ->
                    row.cells.forEach { cell -> cell.blocks.forEach(::walk) }
                }

                else -> Unit
            }
        }

        blocks.forEach(::walk)
        return output
    }

    private fun cellHorizontalAlignment(blocks: List<BlockNode>): TextAlignment =
        blocks.firstNotNullOfOrNull { block ->
            when (block) {
                is BlockNode.Paragraph -> block.style.alignment
                is BlockNode.Heading -> block.style.alignment
                else -> null
            }
        } ?: TextAlignment.START
}
