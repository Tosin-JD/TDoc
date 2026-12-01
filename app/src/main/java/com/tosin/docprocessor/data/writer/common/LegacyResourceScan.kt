package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/** Finds image resources referenced by a rich document tree. */
internal class LegacyResourceScan {

    /**
     * Collects figure and drawing resource ids in document order so legacy
     * images can reuse them instead of being read from disk a second time.
     */
    fun sourceImageIds(blocks: List<BlockNode>): List<String> = buildList {
        lateinit var visitInline: (InlineNode) -> Unit
        lateinit var visitBlock: (BlockNode) -> Unit
        visitInline = { node ->
            when (node) {
                is InlineNode.Drawing -> node.resourceId?.let(::add)
                is InlineNode.Span -> node.children.forEach(visitInline)
                is InlineNode.Hyperlink -> node.children.forEach(visitInline)
                is InlineNode.TextBox -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        visitBlock = { node ->
            when (node) {
                is BlockNode.Figure -> node.resourceId?.let(::add)
                is BlockNode.Paragraph -> node.inlines.forEach(visitInline)
                is BlockNode.Heading -> node.inlines.forEach(visitInline)
                is BlockNode.ListBlock -> node.items.forEach { it.blocks.forEach(visitBlock) }
                is BlockNode.ListItem -> node.blocks.forEach(visitBlock)
                is BlockNode.Table -> node.rows.forEach { row ->
                    row.cells.forEach { it.blocks.forEach(visitBlock) }
                }

                is BlockNode.TextBox -> node.blocks.forEach(visitBlock)
                else -> Unit
            }
        }
        blocks.forEach(visitBlock)
    }

    /** MIME type inferred from a local image file extension, or null. */
    fun mimeType(extension: String): String? = when (extension.lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "svg" -> "image/svg+xml"
        "webp" -> "image/webp"
        else -> null
    }
}
