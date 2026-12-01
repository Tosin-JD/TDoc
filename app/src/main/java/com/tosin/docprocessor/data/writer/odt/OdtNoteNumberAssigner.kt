package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind

/** "1".."n" note display numbers per kind in first-appearance order (WF-L13/L14). */
internal object OdtNoteNumberAssigner {

    fun assign(blocks: List<BlockNode>): Map<Pair<NoteKind, String>, String> {
        val order = linkedMapOf<NoteKind, MutableList<String>>()
        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit
        visitInline = { node ->
            when (node) {
                is InlineNode.NoteReference -> {
                    val list = order.getOrPut(node.kind) { mutableListOf() }
                    if (node.referenceId !in list) list += node.referenceId
                }

                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.Revision -> node.children.forEach(visitInline)
                is InlineNode.ContentControl -> node.children.forEach(visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(visitInline)
                    node.rubyText.forEach(visitInline)
                }

                is InlineNode.Field -> node.result.forEach(visitInline)
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }

        visitBlock = { block ->
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(visitInline)
                is BlockNode.Heading -> block.inlines.forEach(visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(visitInline)
                    block.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(visitBlock) } }
                }

                is BlockNode.Figure -> block.caption.forEach(visitInline)
                is BlockNode.Equation -> block.caption.forEach(visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        blocks.forEach(visitBlock)
        return order.flatMap { (kind, ids) ->
            ids.mapIndexed { index, id -> (kind to id) to (index + 1).toString() }
        }.toMap()
    }
}
