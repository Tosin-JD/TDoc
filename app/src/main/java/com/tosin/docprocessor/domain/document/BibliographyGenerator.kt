package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.TocEntry

/**
 * Generates a bibliography index block from in-text citations (WF-L16).
 * Pure and JVM-testable; page numbers attach via a caller-supplied mapping.
 */
object BibliographyGenerator {

    /** Collects every [InlineNode.Citation] in the document's blocks. */
    fun collectCitations(blocks: List<BlockNode>): List<InlineNode.Citation> {
        val out = mutableListOf<InlineNode.Citation>()
        fun visitInlines(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Citation -> out += node
                    is InlineNode.Span -> visitInlines(node.children)
                    is InlineNode.Hyperlink -> visitInlines(node.children)
                    is InlineNode.Revision -> visitInlines(node.children)
                    is InlineNode.ContentControl -> visitInlines(node.children)
                    else -> Unit
                }
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> visitInlines(block.inlines)
                is BlockNode.Heading -> visitInlines(block.inlines)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> block.rows.forEach { row ->
                    row.cells.forEach { cell -> cell.blocks.forEach(::visitBlock) }
                }

                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }
        blocks.forEach(::visitBlock)
        return out
    }

    /**
     * Produces a `BIBLIOGRAPHY` [BlockNode.IndexBlock] with one entry per
     * distinct cited source, preserving first-citation order.
     */
    fun generate(
        citations: List<InlineNode.Citation>,
        pageNumberByAnchor: (String) -> Int? = { null }
    ): BlockNode.IndexBlock {
        val seen = linkedSetOf<String>()
        val entries = mutableListOf<TocEntry>()
        citations.forEach { citation ->
            val key = citation.sourceKey.ifEmpty { citation.sourceId }
            if (!seen.add(key)) return@forEach
            val anchor = "bib-$key"
            entries += TocEntry(
                text = citation.text ?: key,
                level = 1,
                pageNumber = pageNumberByAnchor(anchor),
                anchorName = anchor
            )
        }
        return BlockNode.IndexBlock(
            kind = IndexKind.BIBLIOGRAPHY,
            title = "Bibliography",
            entries = entries,
            fieldInstruction = "BIBLIOGRAPHY \\l 1033"
        )
    }
}
