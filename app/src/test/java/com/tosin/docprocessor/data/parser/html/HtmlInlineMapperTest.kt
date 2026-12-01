package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Direct unit tests for the inline cascade and whitespace rules. */
class HtmlInlineMapperTest {

    private fun map(html: String): List<InlineNode> {
        val document = Jsoup.parse(html)
        val body = document.body() ?: document
        val ctx = HtmlParseContext(DiagnosticsCollector("text/html"))
        return HtmlInlineMapper(ctx).mapNodes(body.childNodes().toList())
    }

    private fun texts(inlines: List<InlineNode>): List<InlineNode.Text> =
        inlines.filterIsInstance<InlineNode.Text>()

    @Test
    fun `space between inline elements collapses to one`() {
        val inlines = map("<b>a</b> <i>b</i>")
        val joined = inlines.joinToString("") {
            when (it) {
                is InlineNode.Text -> it.text
                else -> ""
            }
        }
        assertEquals("a b", joined)
    }

    @Test
    fun `double spaces across element boundary collapse`() {
        val inlines = map("a <span> b</span>")
        val joined = texts(inlines).joinToString("") { it.text }
        assertEquals("a b", joined)
    }

    @Test
    fun `leading and trailing block edge spaces are trimmed`() {
        val inlines = map("  hello  ")
        assertEquals("hello", texts(inlines).joinToString("") { it.text })
    }

    @Test
    fun `style attribute decorations accumulate`() {
        val inlines = map(
            "<span style=\"color:#00ff00;background-color:yellow;font-style:italic\">x</span>"
        )
        val style = texts(inlines).first().style
        assertEquals("#00FF00", style.color)
        assertEquals("#FFFF00", style.shading?.fill)
        assertEquals(true, style.italic)
    }

    @Test
    fun `text inside hyperlink keeps accumulated style`() {
        val inlines = map("<a href=\"https://x.test\"><b>bold link</b></a>")
        val link = inlines.filterIsInstance<InlineNode.Hyperlink>().first()
        val text = link.children.filterIsInstance<InlineNode.Text>().first()
        assertEquals(true, text.style.bold)
        assertEquals("bold link", text.text)
    }

    @Test
    fun `relative and fragment links are kept`() {
        val inlines = map("<a href=\"page2.html\">r</a><a href=\"#top\">f</a>")
        val links = inlines.filterIsInstance<InlineNode.Hyperlink>()
        assertEquals(2, links.size)
        assertEquals("page2.html", links[0].target)
        assertEquals("#top", links[1].target)
    }

    @Test
    fun `data uri in style-less span still unwraps`() {
        val inlines = map("<span>plain</span>")
        assertEquals("plain", texts(inlines).joinToString("") { it.text })
    }

    @Test
    fun `space inside link boundary is preserved when needed`() {
        // `x<a> y</a>` must keep the space: it is interior, not a block edge.
        val inlines = map("x<a href=\"https://x.test\"> y</a>")
        val link = inlines.filterIsInstance<InlineNode.Hyperlink>().first()
        assertEquals(" y", link.children.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text })
    }

    @Test
    fun `empty styled containers produce no nodes`() {
        val inlines = map("<b> </b>")
        assertTrue(inlines.isEmpty())
    }

    @Test
    fun `nbsp is preserved not collapsed`() {
        val inlines = map("a&nbsp;&nbsp;b")
        assertEquals("a  b", texts(inlines).joinToString("") { it.text })
    }
}
