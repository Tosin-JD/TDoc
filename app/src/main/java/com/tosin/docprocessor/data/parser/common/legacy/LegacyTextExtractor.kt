package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.RevisionKind

/** Plain-text views of rich blocks/inlines used by flat captions and cells. */
internal object LegacyTextExtractor {

    fun plainText(nodes: List<BlockNode>): String = nodes.joinToString("\n") { node ->
        when (node) {
            is BlockNode.Paragraph -> inlineText(node.inlines)
            is BlockNode.Heading -> inlineText(node.inlines)
            is BlockNode.ListBlock -> node.items.joinToString("\n") { item -> plainText(item.blocks) }
            is BlockNode.ListItem -> plainText(node.blocks)
            is BlockNode.Table -> node.rows.joinToString("\n") { row ->
                row.cells.joinToString("\t") { cell -> plainText(cell.blocks) }
            }

            is BlockNode.TextBox -> plainText(node.blocks)
            is BlockNode.RevisionBlock -> plainText(node.blocks)
            is BlockNode.NoteBody -> plainText(node.blocks)
            is BlockNode.Figure -> node.altText ?: inlineText(node.caption)
            else -> ""
        }
    }

    fun inlineText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { inline ->
            when (inline) {
                is InlineNode.Text -> append(inline.text)
                is InlineNode.Span -> append(inlineText(inline.children))
                is InlineNode.Hyperlink -> append(inlineText(inline.children))
                is InlineNode.Break -> append('\n')
                is InlineNode.Tab -> append('\t')
                is InlineNode.NoBreakHyphen -> append('\u2011')
                is InlineNode.SoftHyphen -> append('\u00AD')
                is InlineNode.Symbol -> append(inline.characterCode.orEmpty())
                is InlineNode.Field -> append(inlineText(inline.result))
                is InlineNode.CrossReference -> append(inline.text.orEmpty())
                is InlineNode.Citation -> append(inline.text ?: inline.sourceKey)
                is InlineNode.MailMergeField -> append(inline.displayText ?: inline.fieldName)
                // Plain-text projections cannot show markup: deleted/moved-from
                // revision content is omitted rather than read as live text.
                is InlineNode.Revision ->
                    if (inline.kind == RevisionKind.DELETION || inline.kind == RevisionKind.MOVE_FROM) {
                        Unit
                    } else {
                        append(inlineText(inline.children))
                    }

                is InlineNode.ContentControl -> append(inlineText(inline.children))
                is InlineNode.Ruby -> append(inlineText(inline.base))
                else -> Unit
            }
        }
    }
}
