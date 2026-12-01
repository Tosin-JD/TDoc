package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/** Prepass collecting font families and colours so table indices stay stable. */
internal class RtfTables {

    class Tables {
        val fonts = linkedMapOf<String, Int>()
        val colors = mutableListOf<String>()
        val colorIndex = mutableMapOf<String, Int>()

        fun fontId(name: String?): Int {
            val key = name?.takeIf { it.isNotBlank() } ?: return 0
            return fonts.getOrPut(key) { fonts.size }
        }

        /** `\cfN` index for a "#RRGGBB" colour; null when unparseable. */
        fun colorId(hex: String?): Int? {
            val normalized = normalizeColor(hex) ?: return null
            return colorIndex.getOrPut(normalized) {
                colors += normalized
                colors.size // 1-based: colortbl entry 0 is the auto slot
            }
        }

        private fun normalizeColor(hex: String?): String? {
            val h = hex?.trim()?.removePrefix("#") ?: return null
            if (h.length != 6) return null
            return "#" + h.uppercase()
        }
    }

    fun collect(document: ParsedDocument): Tables {
        val tables = Tables()
        document.blocks.forEach { collectBlockStyles(it, tables) }
        document.headerFooters.forEach { story -> story.blocks.forEach { collectBlockStyles(it, tables) } }
        // Ensure f0 exists for \deff0.
        if (tables.fonts.isEmpty()) tables.fonts["Arial"] = 0
        return tables
    }

    private fun collectBlockStyles(block: BlockNode, tables: Tables) {
        when (block) {
            is BlockNode.Paragraph ->
                collectInlineStyles(block.inlines, block.style.defaultRunStyle ?: TextStyle(), tables)

            is BlockNode.Heading ->
                collectInlineStyles(block.inlines, block.style.defaultRunStyle ?: TextStyle(), tables)

            is BlockNode.ListBlock -> block.items.forEach { item ->
                item.blocks.forEach { collectBlockStyles(it, tables) }
            }

            is BlockNode.ListItem -> block.blocks.forEach { collectBlockStyles(it, tables) }
            is BlockNode.Table -> block.rows.forEach { row ->
                row.cells.forEach { cell -> cell.blocks.forEach { collectBlockStyles(it, tables) } }
            }

            is BlockNode.TextBox -> block.blocks.forEach { collectBlockStyles(it, tables) }
            is BlockNode.RevisionBlock -> block.blocks.forEach { collectBlockStyles(it, tables) }
            is BlockNode.NoteBody -> block.blocks.forEach { collectBlockStyles(it, tables) }
            else -> Unit
        }
    }

    private fun collectInlineStyles(
        inlines: List<InlineNode>,
        inherited: TextStyle,
        tables: Tables
    ) {
        inlines.forEach { inline ->
            when (inline) {
                is InlineNode.Text -> collectRunStyle(inherited.mergedWith(inline.style), tables)
                is InlineNode.Span ->
                    collectInlineStyles(inline.children, inherited.mergedWith(inline.style), tables)

                is InlineNode.Hyperlink -> collectInlineStyles(inline.children, inherited, tables)
                is InlineNode.Revision -> collectInlineStyles(inline.children, inherited, tables)
                is InlineNode.ContentControl ->
                    collectInlineStyles(inline.children, inherited, tables)

                is InlineNode.Ruby -> {
                    collectInlineStyles(inline.base, inherited, tables)
                    collectInlineStyles(inline.rubyText, inherited, tables)
                }

                is InlineNode.TextBox -> inline.blocks.forEach { collectBlockStyles(it, tables) }
                else -> Unit
            }
        }
    }

    private fun collectRunStyle(style: TextStyle, tables: Tables) {
        tables.fontId(style.fontAscii ?: style.fontHAnsi)
        tables.colorId(style.color)
        tables.colorId(style.underlineColor)
        tables.colorId(style.shading?.fill)
    }
}
