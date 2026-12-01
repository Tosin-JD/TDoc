package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.model.DocumentElement

/** Projects block-level legacy data: section stamping, list markers and tables. */
internal class LegacyBlockProjection(
    private val inlines: LegacyInlineProjection,
    private val styles: LegacyStyleProjection
) {

    /** Walks [blocks] stamping [ParagraphStyle.masterPageName] per section. */
    fun stampMasterPages(
        blocks: List<BlockNode>,
        initialMasterPage: String?
    ): List<BlockNode> {
        var currentMaster = initialMasterPage
        fun stampBlock(block: BlockNode): BlockNode = when (block) {
            is BlockNode.SectionBreak -> {
                currentMaster = block.style.masterPageName ?: currentMaster
                block
            }

            is BlockNode.Paragraph -> if (currentMaster != null && block.style.masterPageName == null) {
                block.copy(style = block.style.copy(masterPageName = currentMaster))
            } else block

            is BlockNode.Heading -> if (currentMaster != null && block.style.masterPageName == null) {
                block.copy(style = block.style.copy(masterPageName = currentMaster))
            } else block

            is BlockNode.TextBox -> block.copy(
                blocks = block.blocks.map(::stampBlock)
            )

            is BlockNode.Table -> block.copy(
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(blocks = cell.blocks.map(::stampBlock))
                        }
                    )
                }
            )

            else -> block
        }
        return blocks.map(::stampBlock)
    }

    /**
     * Maps every persisted [ListInfo] field onto the export [ListMarker]. The
     * visible label lives only in `listLabel`; it is never prepended to spans.
     */
    fun listMarker(label: String?, info: ListInfo): ListMarker {
        val format = ListNumberFormat.fromName(info.format)
        return ListMarker(
            text = label ?: info.levelText,
            level = info.level,
            // Bullets, "none" and checkbox lists are unordered; legal lists are ordered.
            ordered = format.isOrdered && !info.isCheckbox,
            numId = info.listId,
            format = info.format,
            levelText = info.levelText,
            startOverride = info.startOverride,
            bulletFont = info.bulletFont,
            bulletSizePoints = info.bulletSizePoints,
            templateId = info.templateId,
            isLegal = info.isLegal,
            isCheckbox = info.isCheckbox,
            isChecked = info.isChecked,
            restart = info.restart,
            continueFromListId = info.continueFromListId,
            suffix = info.suffix
        )
    }

    /**
     * Converts a [DocumentElement.Table] back to [BlockNode.Table], preserving
     * rich styling from [DocumentElement.Table.richRows] when available.
     *
     * When rich rows are present they take precedence over the flat
     * [DocumentElement.Table.rows] because they carry cell-level borders,
     * shading, merge metadata, and styled spans. The flat rows are used as a
     * plain-text fallback when no rich data is available.
     */
    fun exportTable(element: DocumentElement.Table): BlockNode.Table {
        val hasRich = element.richRows.isNotEmpty() &&
                element.richRows.size == element.rows.size

        val blockRows = if (hasRich) {
            element.richRows.mapIndexed { rowIndex, richCells ->
                val isHeader = rowIndex < element.headerRowCount
                val rowHeightPt = element.rowHeightsPt.getOrElse(rowIndex) { 0f }
                    .takeIf { it > 0f }?.toDouble()
                BlockNode.TableRow(
                    cells = richCells.map { richCell ->
                        val inlines: List<InlineNode> = if (richCell.spans.isNotEmpty()) {
                            richCell.spans.flatMap { span -> inlines.inline(span) }
                        } else {
                            listOf(InlineNode.Text(""))
                        }
                        val shading = richCell.backgroundColor?.let { hex ->
                            Shading(fill = hex)
                        }
                        val cellAlignment = when (richCell.horizontalAlignment) {
                            TextAlignment.END -> TextAlignment.END
                            TextAlignment.CENTER -> TextAlignment.CENTER
                            else -> TextAlignment.START
                        }
                        val paragraph = BlockNode.Paragraph(
                            inlines = inlines,
                            style = ParagraphStyle(alignment = cellAlignment)
                        )
                        // WF-T7: preserved rich blocks carry nested tables and
                        // drawings that the span flattening would lose.
                        val cellBlocks = if (richCell.blocks.isNotEmpty()) {
                            richCell.blocks
                        } else {
                            listOf(paragraph)
                        }
                        BlockNode.TableCell(
                            blocks = cellBlocks,
                            style = CellStyle(
                                widthPoints = richCell.widthPoints?.toDouble(),
                                widthType = richCell.widthType,
                                widthPercent = richCell.widthPercent?.toDouble(),
                                gridSpan = richCell.colSpan.coerceAtLeast(1),
                                verticalMerge = when {
                                    richCell.isCovered -> VerticalMerge.CONTINUE
                                    richCell.rowSpan > 1 -> VerticalMerge.RESTART
                                    else -> VerticalMerge.NONE
                                },
                                borders = richCell.borders ?: CellBorders(),
                                shading = shading,
                                verticalAlign = richCell.verticalAlignment,
                                margins = richCell.margins
                            )
                        )
                    },
                    isHeader = isHeader,
                    heightPoints = rowHeightPt,
                    heightRule = element.rowHeightRules.getOrNull(rowIndex),
                    cantSplit = element.rowCantSplit.getOrNull(rowIndex) ?: false
                )
            }
        } else {
            // Fallback to flat text rows when richRows is unavailable.
            element.rows.mapIndexed { rowIndex, cells ->
                val isHeader = rowIndex < element.headerRowCount
                BlockNode.TableRow(
                    cells = cells.map { value ->
                        BlockNode.TableCell(
                            blocks = listOf(
                                BlockNode.Paragraph(listOf(InlineNode.Text(value)))
                            )
                        )
                    },
                    isHeader = isHeader,
                    heightPoints = element.rowHeightsPt.getOrElse(rowIndex) { 0f }
                        .takeIf { it > 0f }?.toDouble(),
                    heightRule = element.rowHeightRules.getOrNull(rowIndex),
                    cantSplit = element.rowCantSplit.getOrNull(rowIndex) ?: false
                )
            }
        }

        // Build table-level style from metadata.
        val tableBorders = element.metadata.borders
        val tableShading = element.metadata.shadingColor?.let { hex -> Shading(fill = hex) }
        val tableStyle = TableStyle(
            styleId = element.metadata.styleId,
            widthPoints = element.presentation?.widthPoints,
            widthType = element.presentation?.widthType,
            widthPercent = element.presentation?.widthPercent,
            layout = element.presentation?.layout,
            borders = tableBorders,
            shading = tableShading,
            caption = element.metadata.caption,
            description = element.metadata.description
        )
        val gridColumns = element.gridColumnWidthsPt.map { it.toDouble() }

        return BlockNode.Table(
            style = tableStyle,
            gridColumns = gridColumns,
            rows = blockRows,
            caption = element.caption?.let { inlines.textInlines(it) }.orEmpty(),
            anchorName = element.anchorName
        )
    }
}
