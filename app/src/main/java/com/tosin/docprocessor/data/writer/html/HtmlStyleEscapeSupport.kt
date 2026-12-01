package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/**
 * Shared CSS, escaping, plain-text and warning helpers for HTML emission.
 *
 * The warning sink lives here so block and inline emitters de-duplicate in the
 * same order the writer traverses the document.
 */
internal class HtmlStyleEscapeSupport {

    private val warningList = mutableListOf<String>()
    private val emittedKeys = mutableSetOf<String>()

    /** Non-fatal simplifications recorded during the current write, in encounter order. */
    val warnings: List<String> get() = warningList.toList()

    /** Clears warnings before a new document is written. */
    fun reset() {
        warningList.clear()
        emittedKeys.clear()
    }

    /** Records a warning once per key, matching the writer's original prefix dedupe. */
    fun warnOnce(key: String, message: String) {
        if (emittedKeys.add(key)) warningList += "$key: $message"
    }

    /** Emits escaped text wrapped in semantic tags and/or a styled span. */
    fun emitStyledText(text: String, style: TextStyle, out: StringBuilder) {
        if (text.isEmpty()) return
        val styleAttr = textStyleAttr(style)
        val hasSpan = styleAttr.isNotEmpty()
        if (hasSpan) out.append("<span style=\"").append(styleAttr).append("\">")

        val tags = mutableListOf<String>()
        if (style.bold == true) tags += "strong"
        if (style.italic == true) tags += "em"
        if (style.underline != null && style.underline != UnderlineKind.NONE) tags += "u"
        if (style.strike == true) tags += "s"
        when (style.verticalAlign) {
            VerticalAlign.SUPERSCRIPT -> tags += "sup"
            VerticalAlign.SUBSCRIPT -> tags += "sub"
            else -> Unit
        }
        tags.forEach { out.append('<').append(it).append('>') }
        out.append(escapeText(text))
        tags.asReversed().forEach { out.append("</").append(it).append('>') }

        if (hasSpan) out.append("</span>")
    }

    /** CSS declarations for the modelled subset of [TextStyle]; "" when default. */
    fun textStyleAttr(style: TextStyle): String {
        val decls = mutableListOf<String>()
        style.color?.takeIf { it.isNotBlank() }?.let { decls += "color:${cssColor(it)}" }
        style.highlight?.takeIf { it.isNotBlank() }?.let { decls += "background-color:${cssColor(it)}" }
        style.shading?.fill?.takeIf { it.isNotBlank() }?.let {
            decls += "background-color:${cssColor(it)}"
        }
        style.fontSizePoints?.let { decls += "font-size:${fmt(it)}pt" }
        val family = style.fontAscii ?: style.fontHAnsi
        family?.takeIf { it.isNotBlank() }?.let { decls += "font-family:${cssFontFamily(it)}" }
        return decls.joinToString(";")
    }

    /** Appends CSS declarations for the HTML-paragraph subset of [ParagraphStyle]. */
    fun paragraphStyleAttr(style: ParagraphStyle, out: StringBuilder) {
        val decls = mutableListOf<String>()
        when (style.alignment) {
            TextAlignment.START -> decls += "text-align:start"
            TextAlignment.END -> decls += "text-align:end"
            TextAlignment.CENTER -> decls += "text-align:center"
            TextAlignment.JUSTIFIED, TextAlignment.DISTRIBUTED -> decls += "text-align:justify"
            null -> Unit
        }
        style.indentationStartPoints?.let { decls += "margin-left:${fmt(it)}pt" }
        style.indentationEndPoints?.let { decls += "margin-right:${fmt(it)}pt" }
        style.firstLineIndentPoints?.let { decls += "text-indent:${fmt(it)}pt" }
        style.spaceBeforePoints?.let { decls += "margin-top:${fmt(it)}pt" }
        style.spaceAfterPoints?.let { decls += "margin-bottom:${fmt(it)}pt" }
        if (decls.isNotEmpty()) {
            out.append(" style=\"").append(decls.joinToString(";")).append('"')
        }
    }

    private fun cssColor(value: String): String = when {
        value.startsWith("#") -> value
        value.all { it.isLetterOrDigit() } -> value
        else -> "#000000"
    }

    private fun cssFontFamily(family: String): String =
        if (family.any { it.isWhitespace() }) "\"${family.replace("\"", "")}\"" else family

    private fun fmt(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)

    /** Only safe link schemes may become `href` values. */
    fun isSafeHref(href: String): Boolean {
        val u = href.trim()
        if (u.isEmpty()) return false
        if (u.startsWith("#") || u.startsWith("/") || u.startsWith("./") ||
            u.startsWith("../") || u.startsWith("?")
        ) return true
        val schemeEnd = u.indexOf(':')
        if (schemeEnd < 0) return true
        return u.substring(0, schemeEnd).lowercase() in SAFE_LINK_SCHEMES
    }

    /** Flattens blocks to text for fallback content such as inline text boxes. */
    fun plainText(blocks: List<BlockNode>): String = buildString {
        blocks.forEach { block ->
            when (block) {
                is BlockNode.Paragraph -> append(inlinePlainText(block.inlines))
                is BlockNode.Heading -> append(inlinePlainText(block.inlines))
                is BlockNode.ListBlock -> block.items.forEach { item ->
                    item.blocks.forEach { append(plainText(listOf(it))) }
                }

                is BlockNode.ListItem -> append(plainText(block.blocks))
                is BlockNode.Table -> block.rows.forEach { row ->
                    row.cells.forEach { cell -> append(plainText(cell.blocks)) }
                }

                is BlockNode.TextBox -> append(plainText(block.blocks))
                is BlockNode.RevisionBlock -> append(plainText(block.blocks))
                else -> Unit
            }
        }
    }

    private fun inlinePlainText(inlines: List<InlineNode>): String = buildString {
        inlines.forEach { inline ->
            when (inline) {
                is InlineNode.Text -> append(inline.text)
                is InlineNode.Span -> append(inlinePlainText(inline.children))
                is InlineNode.Hyperlink -> append(inlinePlainText(inline.children))
                is InlineNode.Break -> append('\n')
                is InlineNode.Revision -> append(inlinePlainText(inline.children))
                is InlineNode.ContentControl -> append(inlinePlainText(inline.children))
                is InlineNode.Ruby -> append(inlinePlainText(inline.base))
                is InlineNode.Field -> append(inlinePlainText(inline.result))
                is InlineNode.TextBox -> append(plainText(inline.blocks))
                else -> Unit
            }
        }
    }

    /** Escapes text for element content. */
    fun escapeText(text: String): String = buildString(text.length) {
        text.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                else -> append(c)
            }
        }
    }

    /** Escapes text for a quoted attribute value. */
    fun escapeAttr(text: String): String = buildString(text.length) {
        text.forEach { c ->
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    private companion object {
        val SAFE_LINK_SCHEMES = setOf("http", "https", "mailto", "ftp", "tel")
    }
}
