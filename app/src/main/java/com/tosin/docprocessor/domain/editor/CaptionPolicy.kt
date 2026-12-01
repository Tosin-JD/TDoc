package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Pure caption editing helpers (WF-L11). Captions are [InlineNode] lists held
 * on [BlockNode.Figure.caption], [BlockNode.Table.caption] and
 * [BlockNode.Equation.caption].
 */
object CaptionEditPolicy {

    /** Caption-bearing block kinds the UI can target. */
    enum class CaptionKind { FIGURE, TABLE, EQUATION }

    /** Reads the caption inlines of the block with [blockId]-agnostic index. */
    fun captionOf(block: BlockNode): List<InlineNode>? = when (block) {
        is BlockNode.Figure -> block.caption
        is BlockNode.Table -> block.caption
        is BlockNode.Equation -> block.caption
        else -> null
    }

    /** Plain caption text. */
    fun captionText(block: BlockNode): String = captionOf(block)
        ?.filterIsInstance<InlineNode.Text>()
        ?.joinToString("") { it.text }
        .orEmpty()

    /** Returns [blocks] with the caption of the block at [index] replaced. */
    fun setCaption(
        blocks: List<BlockNode>,
        index: Int,
        captionText: String
    ): List<BlockNode> {
        if (index !in blocks.indices) return blocks
        val newInlines = listOf(InlineNode.Text(captionText))
        val updated = when (val block = blocks[index]) {
            is BlockNode.Figure -> block.copy(caption = newInlines)
            is BlockNode.Table -> block.copy(caption = newInlines)
            is BlockNode.Equation -> block.copy(caption = newInlines)
            else -> return blocks
        }
        return blocks.toMutableList().also { it[index] = updated }
    }

    /** Finds the index of the first captionable block matching [predicate]. */
    fun findCaptionable(
        blocks: List<BlockNode>,
        kind: CaptionKind
    ): Int = blocks.indexOfFirst { block ->
        when (kind) {
            CaptionKind.FIGURE -> block is BlockNode.Figure
            CaptionKind.TABLE -> block is BlockNode.Table
            CaptionKind.EQUATION -> block is BlockNode.Equation
        }
    }
}
