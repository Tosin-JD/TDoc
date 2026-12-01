package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.DrawingInfo
import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.NoteKind as DomainNoteKind
import com.tosin.docprocessor.domain.document.model.TocEntry
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.model.DocumentElement

/** Index blocks, figures and note-separator labels. */
internal class LegacyIndexFigureProjector(
    private val text: LegacyTextExtractor
) {

    /**
     * WF-L6–L10/L16: renders an [BlockNode.IndexBlock] as a bold title
     * paragraph plus one paragraph per entry (indented by level, page number
     * right-aligned via tab, anchor hyperlink when present). The whole block
     * rides on [DocumentElement.Paragraph.richBlock] so export stays lossless.
     */
    fun indexBlockElements(node: BlockNode.IndexBlock): List<DocumentElement> {
        val output = mutableListOf<DocumentElement>()
        output += DocumentElement.Paragraph(
            spans = listOf(TextSpan(text = node.title ?: node.kind.name, isBold = true)),
            richBlock = node
        )
        fun entryParagraphs(entries: List<TocEntry>, depth: Int) {
            entries.forEach { entry ->
                val indent = "    ".repeat(depth)
                output += DocumentElement.Paragraph(
                    spans = listOf(
                        TextSpan(
                            text = "$indent${entry.text}",
                            hyperlink = entry.anchorName?.let { HyperlinkInfo(anchor = it) }
                        ),
                        TextSpan(text = "\t${entry.pageNumber ?: ""}")
                    ),
                    exportSuppressed = true
                )
                entryParagraphs(entry.subEntries, depth + 1)
            }
        }
        entryParagraphs(node.entries, 0)
        node.textEntries.forEach { entry ->
            output += DocumentElement.Paragraph(
                spans = listOf(TextSpan(text = entry)),
                exportSuppressed = true
            )
        }
        return output
    }

    fun figure(node: BlockNode.Figure): List<DocumentElement> {
        val caption = text.inlineText(node.caption)
        return if (!node.resourceId.isNullOrBlank()) {
            listOf(
                DocumentElement.Image(
                    sourceUri = node.resourceId,
                    altText = node.altText,
                    caption = caption.ifBlank { null },
                    frameStyle = node.frameStyle,
                    wrapKind = node.frameStyle.wrapKind,
                    anchorName = node.anchorName
                )
            )
        } else {
            listOf(
                DocumentElement.Drawing(
                    info = DrawingInfo(
                        kind = "drawing",
                        isInline = node.frameStyle.anchor == FrameAnchor.INLINE,
                        altText = node.altText,
                        title = node.title,
                        fillColor = node.frameStyle.fillColor,
                        strokeColor = node.frameStyle.strokeColor,
                        frameStyle = node.frameStyle
                    )
                )
            )
        }
    }

    fun noteSeparatorLabel(kind: DomainNoteKind): String =
        if (kind == DomainNoteKind.ENDNOTE) {
            "―――――――――――――――――――――――――――― endnotes ――――――――――――――――――――――――――――"
        } else {
            "――――――――――――――――――――――――――――"
        }
}
