package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Cached-field materialisation for header/footer stories (WF-K3/K8).
 *
 * Flattens cached values into plain spans and replaces [InlineNode.Field]
 * nodes with styled text nodes so legacy adapters can render field text while
 * keeping the surrounding run styling intact.
 */
internal object HeaderFooterCachedFieldPolicy {

    /**
     * Returns [blocks] with every [InlineNode.Field] replaced by a plain
     * [InlineNode.Text] carrying its cached display value (WF-K3). Used by the
     * legacy adapter so styled story spans keep field text inline; live
     * evaluation later substitutes real values via [HeaderFooterFieldEvaluationPolicy].
     */
    fun withCachedFields(blocks: List<BlockNode>): List<BlockNode> =
        blocks.map { withCachedFieldsBlock(it) }

    private fun withCachedFieldsBlock(block: BlockNode): BlockNode = when (block) {
        is BlockNode.Paragraph -> block.copy(inlines = withCachedFieldsInlines(block.inlines))
        is BlockNode.Heading -> block.copy(inlines = withCachedFieldsInlines(block.inlines))
        is BlockNode.ListItem -> block.copy(blocks = block.blocks.map { withCachedFieldsBlock(it) })
        is BlockNode.ListBlock -> block.copy(
            items = block.items.map { withCachedFieldsBlock(it) as BlockNode.ListItem }
        )

        is BlockNode.Table -> block.copy(
            rows = block.rows.map { row ->
                row.copy(
                    cells = row.cells.map { cell ->
                        cell.copy(blocks = cell.blocks.map { withCachedFieldsBlock(it) })
                    }
                )
            }
        )

        is BlockNode.TextBox -> block.copy(blocks = block.blocks.map { withCachedFieldsBlock(it) })
        is BlockNode.NoteBody -> block.copy(blocks = block.blocks.map { withCachedFieldsBlock(it) })
        is BlockNode.RevisionBlock -> block.copy(blocks = block.blocks.map { withCachedFieldsBlock(it) })
        is BlockNode.Figure -> block.copy(caption = withCachedFieldsInlines(block.caption))
        is BlockNode.Equation -> block.copy(caption = withCachedFieldsInlines(block.caption))
        else -> block
    }

    private fun withCachedFieldsInlines(nodes: List<InlineNode>): List<InlineNode> =
        nodes.flatMap { node ->
            when (node) {
                is InlineNode.Field -> {
                    val cached = HeaderFooterTextFieldIndex.inlineText(node.result)
                        .ifEmpty { node.fieldCode }
                    val style = (node.result.firstOrNull() as? InlineNode.Text)?.style
                        ?: com.tosin.docprocessor.domain.document.model.style.TextStyle()
                    listOf(InlineNode.Text(cached, style, node.anchor))
                }

                is InlineNode.Span -> listOf(node.copy(children = withCachedFieldsInlines(node.children)))
                is InlineNode.Hyperlink -> listOf(node.copy(children = withCachedFieldsInlines(node.children)))
                is InlineNode.Revision -> listOf(node.copy(children = withCachedFieldsInlines(node.children)))
                is InlineNode.ContentControl -> listOf(node.copy(children = withCachedFieldsInlines(node.children)))
                is InlineNode.Ruby -> listOf(node.copy(base = withCachedFieldsInlines(node.base)))
                else -> listOf(node)
            }
        }
}
