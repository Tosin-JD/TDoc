package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Flattens inline nodes into ordered [Out] items, preserving run styles. */
internal class RtfInlineFlattener(private val session: RtfWriteSession) {

    fun flatten(inlines: List<InlineNode>, inherited: TextStyle): List<Out> {
        val out = mutableListOf<Out>()
        fun walk(nodes: List<InlineNode>, style: TextStyle) {
            nodes.forEach { node ->
                when (node) {
                    is InlineNode.Text -> if (node.text.isNotEmpty()) {
                        out += Out.Text(node.text, style.mergedWith(node.style))
                    }

                    is InlineNode.Formula -> if (node.result.isNotEmpty()) {
                        out += Out.Text(node.result, style)
                    }

                    is InlineNode.Span -> walk(node.children, style.mergedWith(node.style))
                    is InlineNode.Break -> when (node.kind) {
                        BreakKind.LINE -> out += Out.LineBreak
                        BreakKind.PAGE -> out += Out.PageBreak
                        BreakKind.COLUMN -> out += Out.ColumnBreak
                        BreakKind.SOFT_PAGE, BreakKind.CARRIAGE,
                        BreakKind.CACHED_PAGE -> out += Out.LineBreak
                    }

                    is InlineNode.Tab -> out += Out.Tab
                    is InlineNode.NoBreakHyphen -> out += Out.NoBreakHyphen
                    is InlineNode.SoftHyphen -> out += Out.SoftHyphen
                    is InlineNode.Symbol -> node.characterCode?.let { out += Out.RawText(it) }
                    is InlineNode.Hyperlink -> out += Out.Hyperlink(
                        target = node.target,
                        anchor = node.anchorName,
                        children = flatten(node.children, style)
                    )

                    is InlineNode.Field -> out += Out.FieldNode(
                        instruction = node.instruction,
                        children = flatten(node.result, style)
                    )

                    is InlineNode.NoteReference -> out += Out.NoteRef(node.referenceId)
                    is InlineNode.Drawing -> {
                        val resourceId = node.resourceId
                        if (resourceId != null) out += Out.Image(resourceId, node.altText)
                        else out += Out.RawText("[Image]")
                    }

                    is InlineNode.TextBox -> {
                        session.warnOnce("inline-textbox", "Inline text boxes were flattened to text.")
                        node.blocks.forEach { block ->
                            when (block) {
                                is BlockNode.Paragraph -> walk(block.inlines, style)
                                else -> Unit
                            }
                        }
                    }

                    is InlineNode.Revision -> walk(node.children, style)
                    is InlineNode.ContentControl -> walk(node.children, style)
                    is InlineNode.Ruby -> {
                        walk(node.base, style)
                        walk(node.rubyText, style)
                    }

                    is InlineNode.CrossReference -> out += Out.RawText(node.text ?: node.targetAnchor)
                    is InlineNode.Citation -> out += Out.RawText(node.text ?: node.sourceKey)
                    is InlineNode.MailMergeField -> out += Out.RawText(node.displayText ?: node.fieldName)

                    is InlineNode.BookmarkBoundary, is InlineNode.CommentBoundary,
                    is InlineNode.CommentReference -> Unit

                    is InlineNode.Shape -> {
                        session.warnOnce("shapes", "Vector shapes were flattened to text.")
                        node.text?.takeIf { it.isNotBlank() }?.let { out += Out.RawText(it) }
                    }

                    is InlineNode.Chart -> out += Out.RawText(node.chartType.name)
                    is InlineNode.SmartArt -> out += Out.RawText(node.nodes.joinToString(" → ") { it.text })

                    is InlineNode.Opaque -> session.warnOnce(
                        "opaque-inline",
                        "Some unsupported content was simplified when saving as RTF."
                    )
                }
            }
        }
        walk(inlines, inherited)
        return out
    }
}
