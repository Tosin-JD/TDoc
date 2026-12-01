package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.TocEntry

/**
 * Generates Table of Figures / Tables / Equations index blocks from captioned
 * content (WF-L9). Pure and JVM-testable.
 */
object TofGenerator {

    private fun captionText(caption: List<com.tosin.docprocessor.domain.document.model.InlineNode>): String =
        caption.filterIsInstance<com.tosin.docprocessor.domain.document.model.InlineNode.Text>()
            .joinToString("") { it.text }.trim()

    /**
     * @param pageNumberByAnchor resolves the displayed page number for a block
     *        anchor name; return null when unknown
     */
    fun generate(
        figures: List<BlockNode.Figure>,
        tables: List<BlockNode.Table>,
        equations: List<BlockNode.Equation>,
        pageNumberByAnchor: (String) -> Int? = { null }
    ): List<BlockNode.IndexBlock> {
        fun entries(
            items: List<Triple<String, Int, String?>>
        ): List<TocEntry> = items.mapIndexed { index, (text, level, anchor) ->
            TocEntry(
                text = text,
                level = level,
                pageNumber = anchor?.let(pageNumberByAnchor),
                anchorName = anchor ?: "tof-$index"
            )
        }

        val figureEntries = entries(
            figures.mapIndexedNotNull { i, fig ->
                captionText(fig.caption).takeIf { it.isNotEmpty() }
                    ?.let { Triple(it, 1, fig.anchorName ?: "fig-$i") }
            }
        )
        val tableEntries = entries(
            tables.mapIndexedNotNull { i, table ->
                captionText(table.caption).takeIf { it.isNotEmpty() }
                    ?.let { Triple(it, 1, table.anchorName ?: "tbl-$i") }
            }
        )
        val equationEntries = entries(
            equations.mapIndexedNotNull { i, eq ->
                captionText(eq.caption).takeIf { it.isNotEmpty() }
                    ?.let { Triple(it, 1, eq.anchorName ?: "eq-$i") }
            }
        )

        return buildList {
            if (figureEntries.isNotEmpty()) {
                add(
                    BlockNode.IndexBlock(
                        kind = IndexKind.TABLE_OF_FIGURES,
                        title = "Table of Figures",
                        entries = figureEntries,
                        fieldInstruction = "TOC \\c \"Figure\" \\h"
                    )
                )
            }
            if (tableEntries.isNotEmpty()) {
                add(
                    BlockNode.IndexBlock(
                        kind = IndexKind.TABLE_OF_TABLES,
                        title = "Table of Tables",
                        entries = tableEntries,
                        fieldInstruction = "TOC \\c \"Table\" \\h"
                    )
                )
            }
            if (equationEntries.isNotEmpty()) {
                add(
                    BlockNode.IndexBlock(
                        kind = IndexKind.TABLE_OF_EQUATIONS,
                        title = "Table of Equations",
                        entries = equationEntries,
                        fieldInstruction = "TOC \\c \"Equation\" \\h"
                    )
                )
            }
        }
    }

    /** Collects captioned figures/tables/equations from a block list. */
    fun collect(blocks: List<BlockNode>): Triple<List<BlockNode.Figure>, List<BlockNode.Table>, List<BlockNode.Equation>> {
        val figures = mutableListOf<BlockNode.Figure>()
        val tables = mutableListOf<BlockNode.Table>()
        val equations = mutableListOf<BlockNode.Equation>()
        fun visit(node: BlockNode) {
            when (node) {
                is BlockNode.Figure -> if (node.caption.isNotEmpty()) figures += node
                is BlockNode.Table -> {
                    if (node.caption.isNotEmpty()) tables += node
                    node.rows.forEach { row -> row.cells.forEach { cell -> cell.blocks.forEach(::visit) } }
                }

                is BlockNode.Equation -> if (node.caption.isNotEmpty()) equations += node
                is BlockNode.ListBlock -> node.items.forEach { it.blocks.forEach(::visit) }
                is BlockNode.ListItem -> node.blocks.forEach(::visit)
                is BlockNode.TextBox -> node.blocks.forEach(::visit)
                is BlockNode.RevisionBlock -> node.blocks.forEach(::visit)
                is BlockNode.NoteBody -> node.blocks.forEach(::visit)
                else -> Unit
            }
        }
        blocks.forEach(::visit)
        return Triple(figures, tables, equations)
    }
}
