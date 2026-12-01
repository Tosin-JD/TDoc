package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.NoteKind

/**
 * Assigns "1".."n" display numbers per note kind in first-appearance order.
 * Pure: the result is keyed by the DOMAIN [NoteKind]; conversion to the legacy
 * internal enum happens only at the projection boundary.
 */
internal object LegacyNoteNumbering {

    fun assign(nodes: List<BlockNode>): Map<Pair<NoteKind, String>, String> {
        val order = linkedMapOf<NoteKind, MutableList<String>>()

        fun visitInline(node: InlineNode) {
            when (node) {
                is InlineNode.NoteReference -> {
                    val list = order.getOrPut(node.kind) { mutableListOf() }
                    if (node.referenceId !in list) list += node.referenceId
                }

                is InlineNode.Span -> node.children.forEach(::visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(::visitInline)
                is InlineNode.Revision -> node.children.forEach(::visitInline)
                is InlineNode.ContentControl -> node.children.forEach(::visitInline)
                is InlineNode.Ruby -> {
                    node.base.forEach(::visitInline)
                    node.rubyText.forEach(::visitInline)
                }

                is InlineNode.Field -> node.result.forEach(::visitInline)
                else -> Unit
            }
        }

        fun visitBlock(block: BlockNode) {
            when (block) {
                is BlockNode.Paragraph -> block.inlines.forEach(::visitInline)
                is BlockNode.Heading -> block.inlines.forEach(::visitInline)
                is BlockNode.ListBlock -> block.items.forEach { it.blocks.forEach(::visitBlock) }
                is BlockNode.ListItem -> block.blocks.forEach(::visitBlock)
                is BlockNode.Table -> {
                    block.caption.forEach(::visitInline)
                    block.rows.forEach { row -> row.cells.forEach { it.blocks.forEach(::visitBlock) } }
                }

                is BlockNode.Figure -> block.caption.forEach(::visitInline)
                is BlockNode.Equation -> block.caption.forEach(::visitInline)
                is BlockNode.TextBox -> block.blocks.forEach(::visitBlock)
                is BlockNode.NoteBody -> block.blocks.forEach(::visitBlock)
                is BlockNode.RevisionBlock -> block.blocks.forEach(::visitBlock)
                else -> Unit
            }
        }

        nodes.forEach(::visitBlock)
        return order.flatMap { (kind, ids) ->
            ids.mapIndexed { index, id -> (kind to id) to (index + 1).toString() }
        }.toMap()
    }
}
