package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import java.util.Base64

/** Emits inline nodes as HTML text, semantic tags and styled spans. */
internal class HtmlInlineEmitter(private val support: HtmlStyleEscapeSupport) {

    /** Emits every inline in order. */
    fun emitInlines(
        inlines: List<InlineNode>,
        inherited: TextStyle,
        document: ParsedDocument,
        out: StringBuilder
    ) {
        inlines.forEach { emitInline(it, inherited, document, out) }
    }

    /** Emits one inline; unsupported payloads are flattened and warned once. */
    internal fun emitInline(
        inline: InlineNode,
        inherited: TextStyle,
        document: ParsedDocument,
        out: StringBuilder
    ) {
        when (inline) {
            is InlineNode.Text -> support.emitStyledText(inline.text, inherited.mergedWith(inline.style), out)
            is InlineNode.Span -> emitInlines(
                inline.children, inherited.mergedWith(inline.style), document, out
            )

            is InlineNode.Hyperlink -> {
                val target = inline.target
                if (target != null && support.isSafeHref(target)) {
                    out.append("<a href=\"").append(support.escapeAttr(target)).append("\">")
                    emitInlines(inline.children, inherited, document, out)
                    out.append("</a>")
                } else {
                    if (target != null) {
                        support.warnOnce("unsafe-link", "A link with an unsafe scheme was written as plain text.")
                    }
                    emitInlines(inline.children, inherited, document, out)
                }
            }

            is InlineNode.Break -> when (inline.kind) {
                BreakKind.LINE -> out.append("<br>")
                BreakKind.PAGE, BreakKind.COLUMN, BreakKind.SOFT_PAGE ->
                    out.append("<div style=\"page-break-after:always\"></div>")

                else -> out.append("<br>")
            }

            is InlineNode.Tab -> out.append("&#9;")
            is InlineNode.NoBreakHyphen -> out.append("&#8209;")
            is InlineNode.SoftHyphen -> out.append("&shy;")
            is InlineNode.Symbol -> inline.characterCode?.let { out.append(support.escapeText(it)) }
            is InlineNode.Drawing -> emitInlineImage(inline, document, out)
            is InlineNode.Field -> emitInlines(inline.result, inherited, document, out)
            is InlineNode.Revision -> emitInlines(inline.children, inherited, document, out)
            is InlineNode.ContentControl -> emitInlines(inline.children, inherited, document, out)
            is InlineNode.Ruby -> {
                out.append("<ruby>")
                emitInlines(inline.base, inherited, document, out)
                out.append("<rt>")
                emitInlines(inline.rubyText, inherited, document, out)
                out.append("</rt></ruby>")
            }

            is InlineNode.TextBox -> {
                support.warnOnce("textbox", "Inline text boxes were flattened to plain text.")
                out.append(support.escapeText(support.plainText(inline.blocks)))
            }

            is InlineNode.Chart -> out.append("<p>").append(support.escapeText("Chart: ${inline.chartType.name}"))
                .append("</p>\n")

            is InlineNode.SmartArt -> out.append("<p>")
                .append(support.escapeText(inline.nodes.joinToString(" → ") { it.text }))
                .append("</p>\n")

            is InlineNode.Opaque -> {
                support.warnOnce("opaque", "Some unsupported inline content was simplified.")
                inline.node.reason?.let { out.append(support.escapeText(it)) }
            }
            // Bookmark/note/comment boundaries carry no visible content.
            else -> Unit
        }
    }

    /** Emits an inline drawing as a data URI, or its alt text when bytes are missing. */
    private fun emitInlineImage(
        inline: InlineNode.Drawing,
        document: ParsedDocument,
        out: StringBuilder
    ) {
        val resource = inline.resourceId?.let { document.resources[it] }
        val bytes = resource?.bytes
        if (resource != null && bytes != null && bytes.isNotEmpty()) {
            out.append("<img src=\"data:")
                .append(resource.mimeType ?: "application/octet-stream")
                .append(";base64,")
                .append(Base64.getEncoder().encodeToString(bytes))
                .append("\" alt=\"").append(support.escapeAttr(inline.altText.orEmpty())).append("\">")
        } else {
            out.append(support.escapeText("[Image: ${inline.altText ?: "image"}]"))
        }
    }
}
