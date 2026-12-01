package com.tosin.docprocessor.data.writer.txt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Deterministic plain-text export/serialization for WF-S5.
 *
 * Intentionally lossy: formatting, layout, and embedded media are not
 * representable in .txt output.
 */
object PlainTextExporter {

    fun export(document: ParsedDocument, elements: List<DocumentElement>? = null): String {
        val raw: String = if (elements != null && elements.isNotEmpty()) {
            exportElements(elements)
        } else if (document.blocks.isNotEmpty()) {
            exportBlocks(document.blocks)
        } else {
            ""
        }
        return normalize(raw)
    }

    fun exportElements(elements: List<DocumentElement>): String =
        elements.joinToString(separator = "\n") { element -> elementText(element) }

    fun exportBlocks(blocks: List<BlockNode>): String =
        blocks.joinToString(separator = "\n\n") { block -> blockText(block).trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n")

    private fun normalize(text: String): String {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trimEnd()
        return if (normalized.isEmpty()) "" else "$normalized\n"
    }

    private fun elementText(element: DocumentElement): String {
        return when (element) {
            is DocumentElement.Paragraph -> paragraphElementText(element)
            is DocumentElement.SectionHeader -> element.text
            is DocumentElement.Section -> ""
            is DocumentElement.HeaderFooter -> element.content.text
            is DocumentElement.Note -> element.info.text
            is DocumentElement.Comment -> element.info.text
            is DocumentElement.Bookmark -> element.info.name
            is DocumentElement.Field -> element.info.instruction
            is DocumentElement.Metadata -> metadataElementText(element)
            is DocumentElement.Drawing -> if (element.info.kind.isBlank()) "[Drawing]" else element.info.kind
            is DocumentElement.EmbeddedObject -> element.info.description
                ?: if (element.info.kind.isBlank()) "[Object]" else element.info.kind

            is DocumentElement.Table -> tableElementText(element)
            is DocumentElement.Image -> imageElementText(element)
            is DocumentElement.Shape -> element.text?.takeIf { it.isNotBlank() } ?: "[Shape]"
            is DocumentElement.TextBox -> element.spans.joinToString(separator = "") { it.text }
            is DocumentElement.WordArt -> if (element.text.isBlank()) "[WordArt]" else element.text
            is DocumentElement.Chart -> element.title?.takeIf { it.isNotBlank() } ?: "[Chart]"
            is DocumentElement.SmartArt -> smartArtElementText(element)
            is DocumentElement.Icon -> if (element.iconName.isBlank()) "[Icon]" else element.iconName
            is DocumentElement.Equation -> element.linear ?: element.latex ?: "[Equation]"
            is DocumentElement.Media -> element.caption
                ?: if (element.sourceUri.isBlank()) "[Media]" else element.sourceUri

            is DocumentElement.PageBreak -> ""
            is DocumentElement.HorizontalRule -> "─".repeat(40)
        }
    }

    private fun paragraphElementText(element: DocumentElement.Paragraph): String {
        val label = element.listLabel
        val prefix = if (label == null || label.isEmpty()) {
            ""
        } else if (label.endsWith(" ")) {
            label
        } else {
            "$label "
        }
        return prefix + element.spans.joinToString(separator = "") { it.text }
    }

    private fun metadataElementText(element: DocumentElement.Metadata): String {
        val parts = listOfNotNull(element.info.title ?: element.info.kind, element.info.summary)
            .filter { it.isNotBlank() }
        return parts.joinToString(separator = ": ")
    }

    private fun tableElementText(element: DocumentElement.Table): String =
        element.rows.joinToString(separator = "\n") { row -> row.joinToString(separator = "\t") }

    private fun imageElementText(element: DocumentElement.Image): String =
        element.caption ?: element.altText?.takeIf { it.isNotBlank() } ?: "[Image]"

    private fun smartArtElementText(element: DocumentElement.SmartArt): String {
        val joined = element.nodes.joinToString(separator = " ") { it.text }
        return if (joined.isBlank()) "[SmartArt]" else joined
    }

    private fun blockText(block: BlockNode): String {
        return when (block) {
            is BlockNode.Paragraph -> inlinesText(block.inlines)
            is BlockNode.Heading -> inlinesText(block.inlines)
            is BlockNode.ListBlock -> listBlockText(block)
            is BlockNode.ListItem -> listItemText(block)
            is BlockNode.Table -> tableBlockText(block)
            is BlockNode.TableRow -> tableRowText(block)
            is BlockNode.TableCell -> tableCellText(block)
            is BlockNode.Figure -> figureBlockText(block)
            is BlockNode.Shape -> block.text?.takeIf { it.isNotBlank() } ?: "[Shape]"
            is BlockNode.TextBox -> block.blocks.joinToString(separator = "\n") { blockText(it) }
            is BlockNode.WordArt -> if (block.text.isBlank()) "[WordArt]" else block.text
            is BlockNode.Chart -> block.title?.takeIf { it.isNotBlank() } ?: "[Chart]"
            is BlockNode.SmartArt -> {
                val joined = block.nodes.joinToString(separator = " ") { it.text }
                if (joined.isBlank()) "[SmartArt]" else joined
            }

            is BlockNode.Icon -> if (block.iconName.isBlank()) "[Icon]" else block.iconName
            is BlockNode.OleObject -> block.info.description
                ?: if (block.info.kind.isBlank()) "[Object]" else block.info.kind

            is BlockNode.Equation -> equationBlockText(block)
            is BlockNode.Media -> block.caption?.takeIf { it.isNotBlank() } ?: "[Media]"
            is BlockNode.SectionBreak -> ""
            is BlockNode.PageBreak -> ""
            is BlockNode.HorizontalRule -> "─".repeat(40)
            is BlockNode.IndexBlock -> indexBlockText(block)
            is BlockNode.NoteBody -> block.blocks.joinToString(separator = "\n") { blockText(it) }
            is BlockNode.RevisionBlock -> block.blocks.joinToString(separator = "\n") { blockText(it) }
            is BlockNode.NoteSeparator -> ""
            is BlockNode.NoteContinuationHeader -> "Continued"
            is BlockNode.Opaque -> block.node.reason?.takeIf { it.isNotBlank() }
                ?: block.node.localName.takeIf { it.isNotBlank() }
                ?: "[Unsupported content]"
        }
    }

    private fun listBlockText(block: BlockNode.ListBlock): String =
        block.items.joinToString(separator = "\n") { item ->
            val markerText = item.marker?.text
            val marker = if (markerText.isNullOrBlank()) "- " else "$markerText "
            val content = item.blocks.joinToString(separator = "\n") { blockText(it) }.trim()
            marker + content
        }

    private fun listItemText(block: BlockNode.ListItem): String =
        block.blocks.joinToString(separator = "\n") { blockText(it) }

    private fun tableBlockText(block: BlockNode.Table): String =
        block.rows.joinToString(separator = "\n") { row ->
            row.cells.joinToString(separator = "\t") { cell ->
                cell.blocks.joinToString(separator = " ") { blockText(it).trim() }.trim()
            }
        }

    private fun tableRowText(block: BlockNode.TableRow): String =
        block.cells.joinToString(separator = "\t") { cell ->
            cell.blocks.joinToString(separator = " ") { blockText(it).trim() }.trim()
        }

    private fun tableCellText(block: BlockNode.TableCell): String =
        block.blocks.joinToString(separator = " ") { blockText(it).trim() }

    private fun figureBlockText(block: BlockNode.Figure): String {
        val caption = if (block.caption.isEmpty()) "" else inlinesText(block.caption)
        return caption.takeIf { it.isNotBlank() }
            ?: block.altText?.takeIf { it.isNotBlank() }
            ?: "[Figure]"
    }

    private fun equationBlockText(block: BlockNode.Equation): String {
        val linear = block.linear?.trim()?.takeIf { it.isNotEmpty() }
        if (linear != null) return linear
        val latex = block.latex?.trim()?.takeIf { it.isNotEmpty() }
        if (latex != null) return latex
        val omml = block.omml?.replace(Regex("<[^>]+>"), "")?.replace(Regex("\\s+"), " ")?.trim()
        return omml?.takeIf { it.isNotEmpty() } ?: "[Equation]"
    }

    private fun indexBlockText(block: BlockNode.IndexBlock): String {
        val parts = mutableListOf<String>()
        block.title?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
        if (block.entries.isNotEmpty()) {
            parts.add(block.entries.joinToString(separator = "\n") { it.text })
        }
        return parts.joinToString(separator = "\n")
    }

    private fun inlinesText(inlines: List<InlineNode>): String =
        inlines.joinToString(separator = "") { inline -> inlineText(inline) }

    private fun inlineText(inline: InlineNode): String {
        return when (inline) {
            is InlineNode.Text -> inline.text
            is InlineNode.Span -> inlinesText(inline.children)
            is InlineNode.Break -> "\n"
            is InlineNode.Tab -> "\t"
            is InlineNode.Formula -> if (inline.result.isBlank()) inline.expression else inline.result
            is InlineNode.NoBreakHyphen -> "-"
            is InlineNode.SoftHyphen -> ""
            is InlineNode.Symbol -> inline.characterCode ?: ""
            is InlineNode.Hyperlink -> inlinesText(inline.children).ifBlank { inline.target.orEmpty() }
            is InlineNode.BookmarkBoundary -> ""
            is InlineNode.NoteReference -> ""
            is InlineNode.CommentBoundary -> ""
            is InlineNode.CommentReference -> ""
            is InlineNode.Field -> inlinesText(inline.result).ifBlank { inline.instruction }
            is InlineNode.Revision -> inlinesText(inline.children)
            is InlineNode.ContentControl -> inlinesText(inline.children)
            is InlineNode.Ruby -> inlinesText(inline.base)
            is InlineNode.TextBox -> inline.blocks.joinToString(separator = "\n") { blockText(it) }
            is InlineNode.Shape -> inline.text ?: "[Shape]"
            is InlineNode.Chart -> inline.title ?: "[Chart]"
            is InlineNode.SmartArt -> {
                val joined = inline.nodes.joinToString(separator = " ") { it.text }
                if (joined.isBlank()) "[SmartArt]" else joined
            }

            is InlineNode.Drawing -> inline.altText ?: "[Drawing]"
            is InlineNode.CrossReference -> inline.text ?: inline.targetAnchor
            is InlineNode.Citation -> inline.text ?: inline.sourceKey
            is InlineNode.MailMergeField -> inline.displayText ?: inline.fieldName
            is InlineNode.Opaque -> inline.node.reason?.takeIf { it.isNotBlank() }
                ?: inline.node.localName.takeIf { it.isNotBlank() }
                ?: ""
        }
    }
}
