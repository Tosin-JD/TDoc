package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.displayText

/**
 * Deep block/inline tree utilities shared by the WF-L commands (TODOL3–L17).
 * All functions are pure and JVM-testable; they never mutate in place.
 */
object BlockTreeMapper {

    /** Applies [transform] to every [InlineNode] in [blocks], depth-first. */
    fun mapInlines(
        blocks: List<BlockNode>,
        transform: (InlineNode) -> InlineNode
    ): List<BlockNode> = blocks.map { mapBlockInlines(it, transform) }

    private fun mapBlockInlines(block: BlockNode, transform: (InlineNode) -> InlineNode): BlockNode =
        when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = mapInlineList(block.inlines, transform))
            is BlockNode.Heading -> block.copy(inlines = mapInlineList(block.inlines, transform))
            is BlockNode.ListBlock -> block.copy(
                items = block.items.map { it.copy(blocks = mapInlines(it.blocks, transform)) }
            )

            is BlockNode.ListItem -> block.copy(blocks = mapInlines(block.blocks, transform))
            is BlockNode.Table -> block.copy(
                caption = mapInlineList(block.caption, transform),
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(blocks = mapInlines(cell.blocks, transform))
                        }
                    )
                }
            )

            is BlockNode.Figure -> block.copy(caption = mapInlineList(block.caption, transform))
            is BlockNode.Equation -> block.copy(caption = mapInlineList(block.caption, transform))
            is BlockNode.TextBox -> block.copy(blocks = mapInlines(block.blocks, transform))
            is BlockNode.NoteBody -> block.copy(blocks = mapInlines(block.blocks, transform))
            is BlockNode.RevisionBlock -> block.copy(blocks = mapInlines(block.blocks, transform))
            else -> block
        }

    private fun mapInlineList(
        inlines: List<InlineNode>,
        transform: (InlineNode) -> InlineNode
    ): List<InlineNode> = inlines.map { mapInline(it, transform) }

    private fun mapInline(node: InlineNode, transform: (InlineNode) -> InlineNode): InlineNode {
        val mapped = transform(node)
        return when (mapped) {
            is InlineNode.Span -> mapped.copy(children = mapInlineList(mapped.children, transform))
            is InlineNode.Hyperlink -> mapped.copy(children = mapInlineList(mapped.children, transform))
            is InlineNode.Revision -> mapped.copy(children = mapInlineList(mapped.children, transform))
            is InlineNode.ContentControl ->
                mapped.copy(children = mapInlineList(mapped.children, transform))

            is InlineNode.Ruby -> mapped.copy(
                base = mapInlineList(mapped.base, transform),
                rubyText = mapInlineList(mapped.rubyText, transform)
            )

            is InlineNode.Field -> mapped.copy(result = mapInlineList(mapped.result, transform))
            is InlineNode.TextBox -> mapped.copy(blocks = mapInlines(mapped.blocks, transform))
            is InlineNode.Shape -> mapped // shape text is a plain string
            is InlineNode.Chart, is InlineNode.SmartArt -> mapped
            else -> mapped
        }
    }

    /** Plain text of an inline list (fields contribute their cached result). */
    fun inlineText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is InlineNode.Text -> append(node.text)
                is InlineNode.Span -> append(inlineText(node.children))
                is InlineNode.Hyperlink -> append(inlineText(node.children))
                is InlineNode.Revision -> append(inlineText(node.children))
                is InlineNode.ContentControl -> append(inlineText(node.children))
                is InlineNode.Ruby -> append(inlineText(node.base))
                is InlineNode.Field -> append(inlineText(node.result))
                is InlineNode.CrossReference -> append(node.text ?: node.targetAnchor)
                is InlineNode.Citation -> append(node.text ?: node.sourceKey)
                is InlineNode.MailMergeField -> append(node.displayText ?: node.fieldName)
                is InlineNode.Tab -> append('\t')
                is InlineNode.Break -> append('\n')
                else -> Unit
            }
        }
    }

    /** Plain text of a list of blocks joined by newlines. */
    fun plainBlocksText(blocks: List<BlockNode>): String = blocks.joinToString("\n") { blockText(it) }

    /** Plain text of a block's own content (no recursion into child blocks). */
    fun blockText(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> inlineText(block.inlines)
        is BlockNode.Heading -> inlineText(block.inlines)
        is BlockNode.Figure -> inlineText(block.caption)
        is BlockNode.Equation -> block.displayText()
        else -> ""
    }

    /**
     * Inserts [inline] at the end of the inlines of the first block matching
     * [predicate] (depth-first). Returns the transformed blocks, or null when
     * no block matched.
     */
    fun insertInlineInto(
        blocks: List<BlockNode>,
        predicate: (BlockNode) -> Boolean,
        inline: InlineNode
    ): List<BlockNode>? {
        var done = false
        fun visitBlock(block: BlockNode): BlockNode {
            if (done) return block
            return when {
                predicate(block) -> {
                    done = true
                    when (block) {
                        is BlockNode.Paragraph -> block.copy(inlines = block.inlines + inline)
                        is BlockNode.Heading -> block.copy(inlines = block.inlines + inline)
                        else -> block
                    }
                }

                block is BlockNode.ListBlock -> block.copy(
                    items = block.items.map { it.copy(blocks = it.blocks.map(::visitBlock)) }
                )

                block is BlockNode.ListItem -> block.copy(blocks = block.blocks.map(::visitBlock))
                block is BlockNode.Table -> block.copy(
                    rows = block.rows.map { row ->
                        row.copy(
                            cells = row.cells.map { cell ->
                                cell.copy(blocks = cell.blocks.map(::visitBlock))
                            }
                        )
                    }
                )

                block is BlockNode.TextBox -> block.copy(blocks = block.blocks.map(::visitBlock))
                block is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map(::visitBlock))
                block is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map(::visitBlock))
                else -> block
            }
        }

        val result = blocks.map(::visitBlock)
        return if (done) result else null
    }

    /** Removes inlines matching [predicate] (depth-first), preserving structure. */
    fun removeInlines(
        blocks: List<BlockNode>,
        predicate: (InlineNode) -> Boolean
    ): List<BlockNode> {
        fun filterList(nodes: List<InlineNode>): List<InlineNode> = nodes.flatMap { node ->
            val kept = !predicate(node)
            val childrenMapped = when (node) {
                is InlineNode.Span -> node.copy(children = filterList(node.children))
                is InlineNode.Hyperlink -> node.copy(children = filterList(node.children))
                is InlineNode.Revision -> node.copy(children = filterList(node.children))
                is InlineNode.ContentControl -> node.copy(children = filterList(node.children))
                is InlineNode.Ruby -> node.copy(
                    base = filterList(node.base),
                    rubyText = filterList(node.rubyText)
                )

                is InlineNode.Field -> node.copy(result = filterList(node.result))
                else -> node
            }
            if (kept) listOf(childrenMapped) else emptyList()
        }

        fun visitBlock(block: BlockNode): BlockNode = when (block) {
            is BlockNode.Paragraph -> block.copy(inlines = filterList(block.inlines))
            is BlockNode.Heading -> block.copy(inlines = filterList(block.inlines))
            is BlockNode.ListBlock -> block.copy(
                items = block.items.map { it.copy(blocks = it.blocks.map(::visitBlock)) }
            )

            is BlockNode.ListItem -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.Table -> block.copy(
                caption = filterList(block.caption),
                rows = block.rows.map { row ->
                    row.copy(
                        cells = row.cells.map { cell ->
                            cell.copy(blocks = cell.blocks.map(::visitBlock))
                        }
                    )
                }
            )

            is BlockNode.Figure -> block.copy(caption = filterList(block.caption))
            is BlockNode.Equation -> block.copy(caption = filterList(block.caption))
            is BlockNode.TextBox -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map(::visitBlock))
            is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map(::visitBlock))
            else -> block
        }
        return blocks.map(::visitBlock)
    }
}
