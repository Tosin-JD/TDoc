package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.TocEntry

/**
 * Generates a Table of Contents [BlockNode.IndexBlock] from document headings
 * (WF-L6). Pure and JVM-testable; page numbers come from a caller-supplied
 * mapping so pagination stays outside the domain.
 */
object TocGenerator {

    /**
     * @param parsed document whose headings seed the TOC
     * @param pageNumberByHeading resolves the displayed page number for a
     *        heading block; return null when unknown
     * @param minLevel / maxLevel `\o "min-max"` style level filter (inclusive)
     * @param includeFields when true, existing TOC `FIELD` results are not
     *        re-scanned — generation is always heading-driven
     */
    fun generate(
        parsed: ParsedDocument,
        pageNumberByHeading: (BlockNode.Heading) -> Int? = { null },
        minLevel: Int = 1,
        maxLevel: Int = 9,
        fieldInstruction: String? = null
    ): BlockNode.IndexBlock {
        val headings = mutableListOf<BlockNode.Heading>()
        collectHeadings(parsed.blocks, headings)
        val entries = headings
            .filter { it.level in minLevel..maxLevel }
            .mapIndexed { index, heading ->
                TocEntry(
                    text = inlinePlainText(heading.inlines).trim(),
                    level = heading.level,
                    pageNumber = pageNumberByHeading(heading),
                    anchorName = heading.anchorName ?: generatedAnchor("h", index, heading)
                )
            }
            .filter { it.text.isNotEmpty() }
        return BlockNode.IndexBlock(
            kind = IndexKind.TABLE_OF_CONTENTS,
            title = "Table of Contents",
            entries = entries,
            fieldInstruction = fieldInstruction ?: "TOC \\o \"$minLevel-$maxLevel\" \\h \\z \\u"
        )
    }

    private fun collectHeadings(blocks: List<BlockNode>, out: MutableList<BlockNode.Heading>) {
        blocks.forEach { block ->
            when (block) {
                is BlockNode.Heading -> out += block
                is BlockNode.ListBlock -> block.items.forEach { collectHeadings(it.blocks, out) }
                is BlockNode.ListItem -> collectHeadings(block.blocks, out)
                is BlockNode.Table -> block.rows.forEach { row ->
                    row.cells.forEach { collectHeadings(it.blocks, out) }
                }

                is BlockNode.TextBox -> collectHeadings(block.blocks, out)
                is BlockNode.NoteBody -> collectHeadings(block.blocks, out)
                is BlockNode.RevisionBlock -> collectHeadings(block.blocks, out)
                else -> Unit
            }
        }
    }

    private fun generatedAnchor(prefix: String, index: Int, heading: BlockNode.Heading): String {
        val slug = inlinePlainText(heading.inlines)
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
            .ifEmpty { "heading" }
        return "$prefix-$slug-$index"
    }

    private fun inlinePlainText(nodes: List<InlineNode>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is InlineNode.Text -> append(node.text)
                is InlineNode.Span -> append(inlinePlainText(node.children))
                is InlineNode.Hyperlink -> append(inlinePlainText(node.children))
                is InlineNode.Revision -> append(inlinePlainText(node.children))
                is InlineNode.ContentControl -> append(inlinePlainText(node.children))
                is InlineNode.Ruby -> append(inlinePlainText(node.base))
                is InlineNode.Field -> append(inlinePlainText(node.result))
                is InlineNode.Tab -> append('\t')
                is InlineNode.Break -> append('\n')
                else -> Unit
            }
        }
    }
}
