package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import org.jsoup.nodes.Comment
import org.jsoup.nodes.DataNode
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode

/**
 * Maps HTML inline content to [InlineNode] trees.
 *
 * Character formatting accumulates down the tree (cascade-lite): `b`, `i`,
 * `u`, `s`, `sub`/`sup`, `code`, `mark`, `font[color/size]`, and inline
 * `style` attributes (`color`, `background-color`, `font-size`, `font-weight`,
 * `font-style`, `text-decoration`, `font-family`) all merge into [TextStyle].
 * External stylesheets are ignored entirely; `class`/`id` hooks are noted once
 * via [HtmlParseContext.noteCssClassOrId].
 *
 * Whitespace follows HTML rules: runs collapse to a single space, leading and
 * trailing spaces at block edges are dropped, and `pre`-style content is left
 * untouched (callers pass `preserveWhitespace = true`).
 */
internal class HtmlInlineMapper(private val ctx: HtmlParseContext) {

    private val cssParser = HtmlCssStyleParser()
    private val whitespace = HtmlWhitespaceNormalizer()
    private val images = HtmlImageMapper(ctx)

    /** Maps a list of DOM nodes to inlines with HTML whitespace collapsing. */
    fun mapNodes(
        nodes: List<Node>,
        style: TextStyle = TextStyle(),
        sizePt: Double? = null,
        preserveWhitespace: Boolean = false
    ): List<InlineNode> {
        val out = mutableListOf<InlineNode>()
        buildNodes(nodes, style, sizePt, preserveWhitespace, out)
        return if (preserveWhitespace) out else whitespace.normalize(out)
    }

    /** Maps all children of [element] (used for `p`, `h1`–`h6`, `a`, …). */
    fun mapElement(element: Element): List<InlineNode> =
        mapNodes(element.childNodes(), preserveWhitespace = preservesWhitespace(element))

    private fun preservesWhitespace(element: Element): Boolean =
        element.tagName() == "pre" || hasAncestorTag(element, "pre")

    private fun hasAncestorTag(element: Element, tag: String): Boolean {
        var p = element.parent()
        while (p is Element) {
            if (p.tagName() == tag) return true
            p = p.parent()
        }
        return false
    }

    // -----------------------------------------------------------------------------------------
    // Recursive build
    // -----------------------------------------------------------------------------------------

    private fun buildNodes(
        nodes: List<Node>,
        style: TextStyle,
        sizePt: Double?,
        preserveWhitespace: Boolean,
        out: MutableList<InlineNode>
    ) {
        for (node in nodes) {
            buildNode(node, style, sizePt, preserveWhitespace, out)
        }
    }

    private fun buildNode(
        node: Node,
        style: TextStyle,
        sizePt: Double?,
        preserveWhitespace: Boolean,
        out: MutableList<InlineNode>
    ) {
        when (node) {
            is TextNode -> {
                // wholeText() skips jsoup's own whitespace normalisation so the
                // mapper controls collapsing itself (and keeps &nbsp; intact).
                val raw = node.wholeText
                val text = if (preserveWhitespace) raw else collapseWhitespace(raw)
                if (text.isNotEmpty()) {
                    out += InlineNode.Text(text, style = style)
                }
            }
            is Element -> buildElement(node, style, sizePt, preserveWhitespace, out)
            // Comments, doctype, XML declarations: not document content.
            is Comment, is org.jsoup.nodes.XmlDeclaration, is org.jsoup.nodes.DocumentType -> Unit
            is DataNode -> Unit
            else -> Unit
        }
    }

    private fun buildElement(
        element: Element,
        style: TextStyle,
        sizePt: Double?,
        preserveWhitespace: Boolean,
        out: MutableList<InlineNode>
    ) {
        val tag = element.tagName()
        if (element.hasAttr("class") || element.hasAttr("id")) ctx.noteCssClassOrId()

        when (tag) {
            "br" -> {
                out += InlineNode.Break(BreakKind.LINE)
                return
            }
            "wbr" -> {
                out += InlineNode.SoftHyphen()
                return
            }
            "img" -> {
                out += images.mapImage(element, style)
                return
            }
            "a" -> {
                val (childStyle, childSize) = contributions(element, style, sizePt)
                val href = element.attr("href").trim()
                // Build without edge-normalising: the enclosing run's shared
                // whitespace state decides boundary spaces so `x<a> y</a>`
                // keeps its space.
                val children = mutableListOf<InlineNode>()
                buildNodes(element.childNodes(), childStyle, childSize, preserveWhitespace, children)
                if (href.isNotEmpty() && isSafeHref(href)) {
                    out += InlineNode.Hyperlink(
                        children = children,
                        target = href,
                        tooltip = element.attr("title").takeIf { it.isNotEmpty() }
                    )
                } else {
                    if (href.isNotEmpty()) {
                        ctx.warnOnce(
                            "unsafe-link",
                            "A link with an unsafe scheme (e.g. javascript:) was rendered as plain text."
                        )
                    }
                    out += children
                }
                return
            }

            in IGNORED_INLINE_TAGS -> {
                ctx.noteIgnoredElement()
                return
            }
            in SKIPPED_HEAD_TAGS -> return
            else -> Unit
        }

        val (childStyle, childSize) = contributions(element, style, sizePt)
        buildNodes(element.childNodes(), childStyle, childSize, preserveWhitespace, out)
    }

    /** Element → [TextStyle] contribution plus the effective font size. */
    private fun contributions(
        element: Element,
        style: TextStyle,
        sizePt: Double?
    ): Pair<TextStyle, Double?> {
        var s = style
        var sz = sizePt
        when (element.tagName()) {
            "b", "strong" -> s = s.copy(bold = true)
            "i", "em" -> s = s.copy(italic = true)
            "u", "ins" -> s = s.copy(underline = UnderlineKind.SINGLE)
            "s", "del", "strike" -> s = s.copy(strike = true)
            "sub" -> s = s.copy(verticalAlign = VerticalAlign.SUBSCRIPT)
            "sup" -> s = s.copy(verticalAlign = VerticalAlign.SUPERSCRIPT)
            "code", "kbd", "samp", "tt", "var" ->
                s = s.copy(fontAscii = MONOSPACE_FONT, fontHAnsi = MONOSPACE_FONT)
            "mark" -> s = s.copy(highlight = "yellow")
            "small" -> {
                sz = (sz ?: DEFAULT_FONT_SIZE_PT) * 5.0 / 6.0
                s = s.copy(fontSizePoints = sz)
            }
            "big" -> {
                sz = (sz ?: DEFAULT_FONT_SIZE_PT) * 6.0 / 5.0
                s = s.copy(fontSizePoints = sz)
            }
            "font" -> {
                element.attr("color").takeIf { it.isNotBlank() }
                    ?.let { normalizeColor(it) }
                    ?.let { s = s.copy(color = it) }
                element.attr("size").trim().toIntOrNull()
                    ?.let { FONT_SIZE_POINTS[it] }
                    ?.let {
                        sz = it
                        s = s.copy(fontSizePoints = it)
                    }
            }
            else -> Unit
        }
        val css = element.attr("style")
        if (css.isNotBlank()) {
            val parsed = cssParser.parseInlineStyle(css, s, sz)
            s = parsed.first
            sz = parsed.second
        }
        return s to sz
    }

    private fun collapseWhitespace(text: String): String =
        text.replace(WHITESPACE_RUN, " ")

    // -----------------------------------------------------------------------------------------
    // Colour helpers
    // -----------------------------------------------------------------------------------------

    /** Normalizes `#rgb`, `#rrggbb`, or a small set of CSS colour names to `#RRGGBB`. */
    internal fun normalizeColor(raw: String): String? = Companion.normalizeColor(raw)

    // -----------------------------------------------------------------------------------------
    // Link safety
    // -----------------------------------------------------------------------------------------

    private fun isSafeHref(href: String): Boolean {
        val u = href.trim()
        if (u.isEmpty()) return false
        if (u.startsWith("#") || u.startsWith("/") || u.startsWith("./") ||
            u.startsWith("../") || u.startsWith("?")
        ) return true
        val schemeEnd = u.indexOf(':')
        if (schemeEnd < 0) return true // relative reference
        val scheme = u.substring(0, schemeEnd).lowercase()
        return scheme in SAFE_LINK_SCHEMES
    }

    companion object {
        internal const val DEFAULT_FONT_SIZE_PT = 12.0
        internal const val MONOSPACE_FONT = "monospace"
        internal const val MAX_SRC_LOG = 80

        internal val WHITESPACE_RUN = Regex("[ \\t\\n\\u000B\\f\\r]+")

        internal val FONT_SIZE_POINTS = mapOf(
            1 to 8.0, 2 to 10.0, 3 to 12.0, 4 to 14.0, 5 to 18.0, 6 to 24.0, 7 to 36.0
        )

        internal val SAFE_LINK_SCHEMES = setOf("http", "https", "mailto", "ftp", "tel")

        internal val IGNORED_INLINE_TAGS = setOf(
            "script", "style", "noscript", "template", "iframe", "object", "embed",
            "applet", "canvas", "svg", "math", "video", "audio", "source", "track"
        )

        internal val SKIPPED_HEAD_TAGS = setOf("head", "title", "meta", "link", "base")

        private val NAMED_COLORS = mapOf(
            "black" to "#000000", "white" to "#FFFFFF", "red" to "#FF0000",
            "green" to "#008000", "blue" to "#0000FF", "yellow" to "#FFFF00",
            "gray" to "#808080", "grey" to "#808080", "orange" to "#FFA500",
            "purple" to "#800080", "pink" to "#FFC0CB", "brown" to "#A52A2A",
            "cyan" to "#00FFFF", "aqua" to "#00FFFF", "magenta" to "#FF00FF",
            "fuchsia" to "#FF00FF", "lime" to "#00FF00", "navy" to "#000080",
            "teal" to "#008080", "silver" to "#C0C0C0", "maroon" to "#800000",
            "olive" to "#808000"
        )

        /** Shared implementation used by the inline facade and the CSS parser. */
        internal fun normalizeColor(raw: String): String? {
            val v = raw.trim().lowercase()
            NAMED_COLORS[v]?.let { return it }
            if (!v.startsWith('#')) return null
            val hex = v.removePrefix("#")
            val normalized = when (hex.length) {
                3 -> "#" + hex.map { "$it$it" }.joinToString("").uppercase()
                6 -> "#" + hex.uppercase()
                else -> return null
            }
            return normalized.takeIf { it.length == 7 }
        }
    }
}
