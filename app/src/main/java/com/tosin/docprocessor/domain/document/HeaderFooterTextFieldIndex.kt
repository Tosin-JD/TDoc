package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldOccurrence
import com.tosin.docprocessor.domain.document.model.InlineNode

/**
 * Pure text projection and field indexing for a header/footer story.
 *
 * Stories are flattened to plain text with cached field values inlined, so
 * legacy renderers show something sensible; [occurrencesOf] records where each
 * [InlineNode.Field] sits so live evaluation can substitute per-page values
 * without losing run styling.
 */
internal object HeaderFooterTextFieldIndex {

    /** Text of one flattened inline node list (cached field values inlined). */
    fun inlineText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { append(inlineNodeText(it)) }
    }

    private fun inlineNodeText(node: InlineNode): String = when (node) {
        is InlineNode.Text -> node.text
        is InlineNode.Span -> inlineText(node.children)
        is InlineNode.Hyperlink -> inlineText(node.children)
        is InlineNode.Revision -> inlineText(node.children)
        is InlineNode.ContentControl -> inlineText(node.children)
        is InlineNode.Field -> inlineText(node.result).ifEmpty { node.fieldCode }
        is InlineNode.CrossReference -> node.text ?: ""
        is InlineNode.Citation -> node.text ?: node.sourceKey
        is InlineNode.MailMergeField -> node.displayText ?: "«${node.fieldName}»"
        is InlineNode.Ruby -> inlineText(node.base)
        is InlineNode.TextBox -> node.blocks.joinToString("\n") { blockText(it) }
        is InlineNode.Tab -> "\t"
        is InlineNode.Break -> if (node.kind == BreakKind.LINE || node.kind == BreakKind.CARRIAGE) "\n" else ""
        is InlineNode.Symbol -> node.characterCode ?: ""
        is InlineNode.Formula -> node.result
        is InlineNode.NoBreakHyphen, is InlineNode.SoftHyphen -> "-"
        is InlineNode.Shape -> node.text.orEmpty()
        is InlineNode.Chart -> node.title.orEmpty()
        is InlineNode.SmartArt -> ""
        is InlineNode.Drawing -> ""
        is InlineNode.Opaque -> ""
        is InlineNode.BookmarkBoundary, is InlineNode.NoteReference,
        is InlineNode.CommentBoundary, is InlineNode.CommentReference -> ""
    }

    /** Flattened plain text of a whole story (paragraphs joined by `\n`). */
    fun storyText(blocks: List<BlockNode>): String =
        blocks.joinToString("\n") { blockText(it) }

    private fun blockText(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> inlineText(block.inlines)
        is BlockNode.Heading -> inlineText(block.inlines)
        is BlockNode.ListItem -> block.blocks.joinToString("\n") { blockText(it) }
        is BlockNode.ListBlock -> block.items.joinToString("\n") { blockText(it) }
        is BlockNode.Table -> block.rows.joinToString("\n") { row ->
            row.cells.joinToString("\t") { cell ->
                cell.blocks.joinToString("\n") { blockText(it) }
            }
        }

        is BlockNode.TextBox -> block.blocks.joinToString("\n") { blockText(it) }
        is BlockNode.NoteBody -> block.blocks.joinToString("\n") { blockText(it) }
        is BlockNode.RevisionBlock -> block.blocks.joinToString("\n") { blockText(it) }
        is BlockNode.Figure -> inlineText(block.caption)
        is BlockNode.IndexBlock -> (block.entries.map { it.text } + block.textEntries)
            .joinToString("\n")

        is BlockNode.SectionBreak, is BlockNode.PageBreak,
        is BlockNode.HorizontalRule,
        is BlockNode.NoteSeparator, is BlockNode.NoteContinuationHeader,
        is BlockNode.Shape, is BlockNode.WordArt, is BlockNode.Chart,
        is BlockNode.SmartArt, is BlockNode.Icon, is BlockNode.OleObject,
        is BlockNode.Equation, is BlockNode.Media, is BlockNode.TableRow,
        is BlockNode.TableCell, is BlockNode.Opaque -> ""
    }

    /**
     * Field occurrences with UTF-16 offsets into [storyText] of [blocks].
     * Walks paragraphs/headings/lists/tables in document order; nested inline
     * containers are traversed depth-first.
     */
    fun occurrencesOf(blocks: List<BlockNode>): List<HeaderFooterFieldOccurrence> {
        val occurrences = mutableListOf<HeaderFooterFieldOccurrence>()
        var offset = 0
        blocks.forEachIndexed { index, block ->
            if (index > 0) offset++ // '\n' separator
            offset = walkBlock(block, offset, occurrences)
        }
        return occurrences
    }

    private fun walkBlock(
        block: BlockNode,
        startOffset: Int,
        out: MutableList<HeaderFooterFieldOccurrence>
    ): Int {
        var offset = startOffset
        fun walkInlines(nodes: List<InlineNode>) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Field -> {
                        val cached = inlineText(node.result).ifEmpty { node.fieldCode }
                        out += HeaderFooterFieldOccurrence(
                            kind = HeaderFooterFieldKind.fromString(node.kind),
                            instruction = node.instruction.ifEmpty { node.fieldCode },
                            startOffset = offset,
                            endOffset = offset + cached.length,
                            cachedText = cached,
                            isSimple = node.isSimple
                        )
                        offset += cached.length
                    }

                    is InlineNode.Text -> offset += node.text.length
                    is InlineNode.Span -> walkInlines(node.children)
                    is InlineNode.Hyperlink -> walkInlines(node.children)
                    is InlineNode.Revision -> walkInlines(node.children)
                    is InlineNode.ContentControl -> walkInlines(node.children)
                    is InlineNode.Ruby -> walkInlines(node.base)
                    is InlineNode.TextBox -> node.blocks.forEach {
                        offset = walkBlock(it, offset, out)
                    }

                    is InlineNode.CrossReference -> offset += (node.text ?: "").length
                    is InlineNode.Citation -> offset += (node.text ?: node.sourceKey).length
                    is InlineNode.MailMergeField ->
                        offset += (node.displayText ?: "«${node.fieldName}»").length

                    is InlineNode.Tab -> offset++
                    is InlineNode.Break -> if (node.kind == BreakKind.LINE ||
                        node.kind == BreakKind.CARRIAGE
                    ) offset++ else Unit

                    is InlineNode.Symbol -> offset += (node.characterCode ?: "").length
                    is InlineNode.Formula -> offset += node.result.length
                    is InlineNode.NoBreakHyphen, is InlineNode.SoftHyphen -> offset++
                    is InlineNode.Shape -> offset += (node.text ?: "").length
                    is InlineNode.Chart -> offset += (node.title ?: "").length
                    else -> Unit
                }
            }
        }

        when (block) {
            is BlockNode.Paragraph -> walkInlines(block.inlines)
            is BlockNode.Heading -> walkInlines(block.inlines)
            is BlockNode.ListItem -> block.blocks.forEach {
                offset = walkBlock(it, offset, out)
            }

            is BlockNode.ListBlock -> block.items.forEachIndexed { i, item ->
                if (i > 0) offset++
                offset = walkBlock(item, offset, out)
            }

            is BlockNode.Table -> block.rows.forEach { row ->
                row.cells.forEach { cell ->
                    cell.blocks.forEach { offset = walkBlock(it, offset, out) }
                }
            }

            is BlockNode.TextBox -> block.blocks.forEach { offset = walkBlock(it, offset, out) }
            is BlockNode.NoteBody -> block.blocks.forEach { offset = walkBlock(it, offset, out) }
            is BlockNode.RevisionBlock -> block.blocks.forEach { offset = walkBlock(it, offset, out) }
            else -> Unit
        }
        return offset
    }

    /**
     * Flattens [blocks] to `(plainText, spans)` where every [InlineNode.Field]
     * contributes its cached value as a single [TextSpan]. Used by legacy
     * renderers until live evaluation lands (WF-K8).
     */
    fun flattenWithCachedValues(blocks: List<BlockNode>): Pair<String, List<TextSpan>> {
        val text = storyText(blocks)
        val spans = mutableListOf<TextSpan>()
        var cursor = 0
        occurrencesOf(blocks).forEach { occurrence ->
            if (occurrence.startOffset > cursor) {
                spans += TextSpan(text.substring(cursor, occurrence.startOffset))
            }
            spans += TextSpan(occurrence.cachedText)
            cursor = occurrence.endOffset
        }
        if (cursor < text.length) spans += TextSpan(text.substring(cursor))
        return text to spans.ifEmpty { listOf(TextSpan(text)) }
    }
}
