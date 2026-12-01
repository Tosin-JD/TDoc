package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode

/**
 * Assigns stable [BlockNode] anchor names so TOC entries, tables of figures,
 * and cross-references can link to targets (WF-L8/L9/L12). Anchors are only
 * filled where missing; existing names are preserved.
 */
object ReferenceAnchorPolicy {

    fun ensureAnchors(blocks: List<BlockNode>): List<BlockNode> {
        var headingIndex = 0
        var figureIndex = 0
        var tableIndex = 0
        var equationIndex = 0

        fun slug(text: String): String = text.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifEmpty { "heading" }

        fun visitBlock(block: BlockNode): BlockNode = when (block) {
            is BlockNode.Heading -> {
                val index = headingIndex++
                val anchor = block.anchorName
                    ?: "h-${slug(BlockTreeMapper.inlineText(block.inlines))}-$index"
                block.copy(anchorName = anchor)
            }

            is BlockNode.Figure -> {
                val index = figureIndex++
                block.copy(anchorName = block.anchorName ?: "fig-$index")
            }

            is BlockNode.Table -> {
                val index = tableIndex++
                block.copy(
                    anchorName = block.anchorName ?: "tbl-$index",
                    rows = block.rows.map { row ->
                        row.copy(
                            cells = row.cells.map { cell ->
                                cell.copy(blocks = cell.blocks.map(::visitBlock))
                            }
                        )
                    }
                )
            }

            is BlockNode.Equation -> {
                val index = equationIndex++
                block.copy(anchorName = block.anchorName ?: "eq-$index")
            }

            is BlockNode.ListBlock -> block.copy(
                items = block.items.map { it.copy(blocks = it.blocks.map(::visitBlock)) }
            )

            is BlockNode.ListItem -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.TextBox -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map(::visitBlock))
            else -> block
        }

        return blocks.map(::visitBlock)
    }
}
