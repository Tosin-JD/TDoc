package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.jsoup.nodes.Element

/** Maps inline `img` elements, inlining `data:` URIs and keeping placeholders otherwise. */
internal class HtmlImageMapper(private val ctx: HtmlParseContext) {

    /** Returns a drawing for a decodable embedded image, or a text placeholder. */
    fun mapImage(element: Element, style: TextStyle): InlineNode {
        val src = element.attr("src").trim()
        val alt = element.attr("alt").trim().ifEmpty { null }
        if (src.isEmpty()) {
            return InlineNode.Text(ctx.imagePlaceholder(alt, null), style = style)
        }
        if (src.startsWith("data:", ignoreCase = true)) {
            val id = ctx.registerDataImage(src, alt)
            if (id != null) {
                return InlineNode.Drawing(
                    frameStyle = FrameStyle(anchor = FrameAnchor.INLINE),
                    resourceId = id,
                    altText = alt
                )
            }
            ctx.diagnostics.info(
                "Img",
                "An embedded data: image could not be decoded; a placeholder was inserted."
            )
        } else {
            val reason = if (src.startsWith("http://", true) || src.startsWith("https://", true)) {
                "remote"
            } else {
                "relative"
            }
            ctx.diagnostics.info(
                "Img",
                "A $reason image ('${src.take(HtmlInlineMapper.MAX_SRC_LOG)}') was not fetched; " +
                    "a placeholder was inserted."
            )
        }
        return InlineNode.Text(ctx.imagePlaceholder(alt, src), style = style)
    }
}
