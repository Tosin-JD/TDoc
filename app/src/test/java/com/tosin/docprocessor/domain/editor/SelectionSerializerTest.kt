package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionSerializerTest {

    private fun para(id: String, vararg spans: TextSpan) =
        DocumentElement.Paragraph(id = id, spans = spans.toList())

    private fun heading(id: String, text: String, level: Int = 1) =
        DocumentElement.SectionHeader(id = id, text = text, level = level)

    @Test
    fun `empty and collapsed selections produce null`() {
        val elements = listOf(para("p", TextSpan("hi")))
        assertNull(SelectionSerializer.serialize(elements, null))
        assertNull(SelectionSerializer.serialize(elements, DocumentSelection.Range("p", 1, 1)))
    }

    @Test
    fun `single block plain text and html`() {
        val elements = listOf(para("p", TextSpan("Hello world")))
        val payload = SelectionSerializer.serialize(
            elements, DocumentSelection.Range("p", 0, 5)
        )!!
        assertEquals("Hello", payload.plainText)
        assertTrue(payload.html.contains("<p>Hello</p>"))
        assertEquals(1, payload.blocks.size)
    }

    @Test
    fun `styled spans emit inline html`() {
        val elements = listOf(
            para(
                "p",
                TextSpan("bold", isBold = true),
                TextSpan(" and "),
                TextSpan("red", color = "#FF0000")
            )
        )
        val payload = SelectionSerializer.serialize(
            elements, DocumentSelection.Range("p", 0, 13)
        )!!
        assertTrue(payload.html.contains("<b>bold</b>"))
        assertTrue(payload.html.contains("color:#FF0000"))
        assertTrue(payload.plainText.contains("bold and red"))
    }

    @Test
    fun `hyperlink emits anchor tag`() {
        val elements = listOf(
            para(
                "p",
                TextSpan(
                    "site",
                    hyperlink = HyperlinkInfo(address = "https://example.com", tooltip = "Example")
                )
            )
        )
        val payload = SelectionSerializer.serialize(
            elements, DocumentSelection.Range("p", 0, 4)
        )!!
        assertTrue(payload.html.contains("<a href=\"https://example.com\""))
        assertTrue(payload.html.contains("title=\"Example\""))
    }

    @Test
    fun `multi block selection joins with newline and emits p tags`() {
        val elements = listOf(
            para("a", TextSpan("first")),
            heading("h", "Head", level = 2),
            para("b", TextSpan("last"))
        )
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 0, 5),
                DocumentSelection.Range("h", 0, 4),
                DocumentSelection.Range("b", 0, 4)
            )
        )
        val payload = SelectionSerializer.serialize(elements, sel)!!
        assertEquals("first\nHead\nlast", payload.plainText)
        assertTrue(payload.html.contains("<p>first</p>"))
        assertTrue(payload.html.contains("<h2>Head</h2>"))
        assertTrue(payload.html.contains("<p>last</p>"))
    }

    @Test
    fun `html escapes special characters`() {
        val elements = listOf(para("p", TextSpan("a<b>&\"c'")))
        val payload = SelectionSerializer.serialize(
            elements, DocumentSelection.Range("p", 0, 8)
        )!!
        assertTrue(payload.html.contains("a&lt;b&gt;&amp;&quot;c&#39;"))
        assertEquals("a<b>&\"c'", payload.plainText)
    }

    @Test
    fun `image inside multi-block selection contributes alt placeholder`() {
        val elements = listOf(
            para("a", TextSpan("before")),
            DocumentElement.Image(id = "img", sourceUri = "x", altText = "diagram"),
            para("b", TextSpan("after"))
        )
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 0, 6),
                DocumentSelection.Range("b", 0, 5)
            )
        )
        val payload = SelectionSerializer.serialize(elements, sel)!!
        assertEquals("before\ndiagram\nafter", payload.plainText)
    }

    @Test
    fun `superscript subscript and strike emit tags`() {
        val html = HtmlSpanSerializer.spansToHtml(
            listOf(
                TextSpan("x", isSuperscript = true),
                TextSpan("y", isSubscript = true),
                TextSpan("z", isStrikethrough = true)
            )
        )
        assertTrue(html.contains("<sup>x</sup>"))
        assertTrue(html.contains("<sub>y</sub>"))
        assertTrue(html.contains("<s>z</s>"))
    }

    @Test
    fun `partial span slice keeps formatting`() {
        val elements = listOf(
            para("p", TextSpan("hello", isBold = true), TextSpan(" world"))
        )
        // Select "lo wo" — crosses the bold/plain boundary.
        val payload = SelectionSerializer.serialize(
            elements, DocumentSelection.Range("p", 3, 8)
        )!!
        assertTrue(payload.html.contains("<b>lo</b>"))
        assertTrue(payload.html.contains(" wo"))
        assertEquals("lo wo", payload.plainText)
    }
}
