package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CrossReferenceKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.displayText

/**
 * Pure cross-reference generation and target lookup (WF-L12). Given a target
 * kind + anchor/name, produces an [InlineNode.CrossReference] with auto-filled
 * display text from the target block.
 */
object CrossReferencePolicy {

    /** One selectable cross-reference target discovered in the document. */
    data class Target(
        val kind: CrossReferenceKind,
        val anchorName: String,
        val label: String,
        val preview: String
    )

    /** Collects all referenceable targets (headings, figures, tables, equations, bookmarks). */
    fun targetsOf(blocks: List<BlockNode>): List<Target> {
        val out = mutableListOf<Target>()
        var index = 0
        fun visit(node: BlockNode) {
            index++
            when (node) {
                is BlockNode.Heading -> {
                    val anchor = node.anchorName ?: "h-${slug(node)}-$index"
                    out += Target(
                        CrossReferenceKind.HEADING, anchor,
                        "Heading ${node.level}",
                        plainText(node.inlines)
                    )
                }

                is BlockNode.Figure -> {
                    val anchor = node.anchorName ?: "fig-$index"
                    out += Target(
                        CrossReferenceKind.FIGURE, anchor, "Figure",
                        captionText(node.caption).ifEmpty { "Figure" }
                    )
                }

                is BlockNode.Table -> {
                    val anchor = node.anchorName ?: "tbl-$index"
                    out += Target(
                        CrossReferenceKind.TABLE, anchor, "Table",
                        captionText(node.caption).ifEmpty { "Table" }
                    )
                }

                is BlockNode.Equation -> {
                    val anchor = node.anchorName ?: "eq-$index"
                    out += Target(
                        CrossReferenceKind.EQUATION, anchor, "Equation",
                        node.displayText()
                    )
                }

                is BlockNode.ListBlock -> node.items.forEach { it.blocks.forEach(::visit) }
                is BlockNode.ListItem -> node.blocks.forEach(::visit)
                is BlockNode.TextBox -> node.blocks.forEach(::visit)
                is BlockNode.RevisionBlock -> node.blocks.forEach(::visit)
                is BlockNode.NoteBody -> node.blocks.forEach(::visit)
                else -> Unit
            }
        }
        blocks.forEach(::visit)
        return out
    }

    /** Generates a [InlineNode.CrossReference] for [target], auto-filling display text. */
    fun generateFor(
        referenceKind: CrossReferenceKind,
        targetAnchor: String,
        blocks: List<BlockNode>,
        displayText: String? = null,
        includesPageNumber: Boolean = true,
        includeHyperlink: Boolean = true
    ): InlineNode.CrossReference {
        val target = targetsOf(blocks).firstOrNull { it.anchorName == targetAnchor }
        val text = displayText ?: target?.preview
        return InlineNode.CrossReference(
            referenceKind = referenceKind,
            targetAnchor = targetAnchor,
            text = text,
            includesPageNumber = includesPageNumber,
            includeHyperlink = includeHyperlink,
            instruction = "${referenceKind.name} $targetAnchor"
        )
    }

    private fun slug(heading: BlockNode.Heading): String =
        plainText(heading.inlines).lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(30)
            .ifEmpty { "heading" }

    private fun captionText(caption: List<InlineNode>): String =
        caption.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }.trim()

    private fun plainText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is InlineNode.Text -> append(node.text)
                is InlineNode.Span -> append(plainText(node.children))
                is InlineNode.Hyperlink -> append(plainText(node.children))
                is InlineNode.Revision -> append(plainText(node.children))
                is InlineNode.ContentControl -> append(plainText(node.children))
                is InlineNode.Field -> append(plainText(node.result))
                is InlineNode.Ruby -> append(plainText(node.base))
                is InlineNode.Tab -> append('\t')
                is InlineNode.Break -> append('\n')
                else -> Unit
            }
        }
    }
}
