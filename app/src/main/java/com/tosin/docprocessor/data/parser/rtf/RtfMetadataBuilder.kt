package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.InlineNode

/** Builds RTF metadata and plain-text projections from parsed content. */
internal object RtfMetadataBuilder {

    fun build(infoFields: Map<String, String>): DocumentMetadata {
        if (infoFields.isEmpty()) return DocumentMetadata()
        return DocumentMetadata(
            title = infoFields["title"],
            subject = infoFields["subject"],
            creator = infoFields["author"],
            lastModifiedBy = infoFields["operator"],
            description = infoFields["comment"],
            keywords = infoFields["keywords"]?.split(';')?.map { it.trim() }
                ?.filter { it.isNotEmpty() } ?: emptyList(),
            created = infoFields["creatim"],
            modified = infoFields["revtim"],
            raw = infoFields
        )
    }

    fun plainText(blocks: List<BlockNode>): String =
        blocks.joinToString("\n") { block ->
            when (block) {
                is BlockNode.Paragraph -> block.inlines.joinToString("") { inlineText(it) }
                is BlockNode.Heading -> block.inlines.joinToString("") { inlineText(it) }
                is BlockNode.Table -> block.rows.joinToString("\n") { row ->
                    row.cells.joinToString("\t") { cell ->
                        cell.blocks.filterIsInstance<BlockNode.Paragraph>()
                            .joinToString(" ") { p ->
                                p.inlines.joinToString("") { inlineText(it) }
                            }
                    }
                }

                else -> ""
            }
        }

    private fun inlineText(inline: InlineNode): String = when (inline) {
        is InlineNode.Text -> inline.text
        is InlineNode.Span -> inline.children.joinToString("") { inlineText(it) }
        is InlineNode.Hyperlink -> inline.children.joinToString("") { inlineText(it) }
        is InlineNode.Break -> "\n"
        is InlineNode.Tab -> "\t"
        else -> ""
    }
}
