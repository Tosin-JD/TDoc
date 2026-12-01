package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.jsoup.nodes.Element

/** Maps `pre`, `blockquote`, `hr` and block-level `img` elements. */
internal class HtmlSpecialBlockMapper(
    private val ctx: HtmlParseContext,
    private val mapBlocks: (Element) -> List<BlockNode>
) {

    /** Preserves preformatted line structure as a monospace paragraph. */
    fun preBlocks(element: Element): List<BlockNode> {
        var text = element.wholeText()
        // HTML ignores a single newline immediately after <pre>.
        if (text.startsWith("\n")) text = text.substring(1)
        // Drop trailing blank lines; interior structure is preserved.
        text = text.trimEnd('\n')
        val mono = TextStyle(
            fontAscii = HtmlDomMapper.MONOSPACE_FONT,
            fontHAnsi = HtmlDomMapper.MONOSPACE_FONT
        )
        val inlines = mutableListOf<InlineNode>()
        text.split('\n').forEachIndexed { index, line ->
            if (index > 0) inlines += InlineNode.Break(BreakKind.LINE)
            if (line.isNotEmpty()) inlines += InlineNode.Text(line, style = mono)
        }
        if (inlines.isEmpty()) return emptyList()
        return listOf(
            BlockNode.Paragraph(
                inlines,
                style = ParagraphStyle(defaultRunStyle = mono)
            )
        )
    }

    /** Applies the shared quote indentation to paragraph and heading blocks. */
    fun quoteBlocks(element: Element): List<BlockNode> =
        mapBlocks(element).map { block ->
            when (block) {
                is BlockNode.Paragraph ->
                    block.copy(style = block.style.mergedWith(HtmlDomMapper.QUOTE_INDENT))
                is BlockNode.Heading ->
                    block.copy(style = block.style.mergedWith(HtmlDomMapper.QUOTE_INDENT))
                else -> block
            }
        }

    /** An empty paragraph carrying a bottom border visualises `hr`. */
    fun horizontalRule(): BlockNode = BlockNode.Paragraph(
        inlines = emptyList(),
        style = ParagraphStyle(
            borders = listOf(Border(style = "single", widthPoints = 0.5, color = "#000000"))
        )
    )

    /** Inlines decodable `data:` images and emits placeholders for others. */
    fun mapImageBlock(element: Element): BlockNode {
        val src = element.attr("src").trim()
        val alt = element.attr("alt").trim().ifEmpty { null }
        val title = element.attr("title").trim().ifEmpty { null }
        if (src.isNotEmpty() && src.startsWith("data:", ignoreCase = true)) {
            val id = ctx.registerDataImage(src, alt)
            if (id != null) {
                return BlockNode.Figure(
                    frameStyle = FrameStyle(anchor = FrameAnchor.INLINE),
                    resourceId = id,
                    altText = alt,
                    title = title
                )
            }
            ctx.diagnostics.info(
                "Img",
                "An embedded data: image could not be decoded; a placeholder was inserted."
            )
        } else if (src.isNotEmpty()) {
            val reason = if (src.startsWith("http://", true) || src.startsWith("https://", true)) {
                "remote"
            } else {
                "relative"
            }
            ctx.diagnostics.info(
                "Img",
                "A $reason image ('${src.take(HtmlDomMapper.MAX_SRC_LOG)}') was not fetched; " +
                    "a placeholder was inserted."
            )
        }
        return BlockNode.Paragraph(
            inlines = listOf(
                InlineNode.Text(
                    ctx.imagePlaceholder(alt, src.ifEmpty { null }),
                    style = TextStyle(italic = true)
                )
            )
        )
    }
}
