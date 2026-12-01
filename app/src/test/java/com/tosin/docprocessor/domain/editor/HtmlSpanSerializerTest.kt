package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HyperlinkInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlSpanSerializerTest {

    @Test
    fun `plain text is escaped`() {
        assertEquals(
            "a &amp; b &lt;c&gt; &quot;d&quot; &#39;e&#39;",
            HtmlSpanSerializer.spanToHtml(TextSpan("a & b <c> \"d\" 'e'"))
        )
    }

    @Test
    fun `bold italic underline strike wrap in tags`() {
        val html = HtmlSpanSerializer.spanToHtml(
            TextSpan("x", isBold = true, isItalic = true, isUnderline = true, isStrikethrough = true)
        )
        assertTrue(html.contains("<b>"))
        assertTrue(html.contains("<i>"))
        assertTrue(html.contains("<u>"))
        assertTrue(html.contains("<s>"))
        assertTrue(html.contains("x"))
    }

    @Test
    fun `superscript preferred over subscript`() {
        val html = HtmlSpanSerializer.spanToHtml(
            TextSpan("2", isSuperscript = true, isSubscript = true)
        )
        assertTrue(html.contains("<sup>2</sup>"))
        assertFalse(html.contains("<sub>"))
    }

    @Test
    fun `color highlight size and family become inline styles`() {
        val html = HtmlSpanSerializer.spanToHtml(
            TextSpan(
                "styled",
                color = "FF0000",
                highlightColor = "#00FF00",
                fontSize = 14f,
                fontFamily = "Georgia"
            )
        )
        assertTrue(html.contains("color:#FF0000"))
        assertTrue(html.contains("background-color:#00FF00"))
        assertTrue(html.contains("font-size:14.0pt") || html.contains("font-size:14pt"))
        assertTrue(html.contains("font-family:'Georgia'"))
    }

    @Test
    fun `hyperlink wraps content in anchor`() {
        val html = HtmlSpanSerializer.spanToHtml(
            TextSpan(
                "link",
                hyperlink = HyperlinkInfo(address = "https://example.com", tooltip = "go")
            )
        )
        assertTrue(html.contains("<a href=\"https://example.com\" title=\"go\">"))
        assertTrue(html.contains("link</a>"))
    }

    @Test
    fun `exotic color degrades without style wrapper`() {
        val html = HtmlSpanSerializer.spanToHtml(TextSpan("x", color = "not-a-color!!!"))
        assertEquals("x", html)
    }

    @Test
    fun `blockToHtml uses paragraph or heading tag`() {
        assertEquals("<p>hi</p>", HtmlSpanSerializer.blockToHtml("hi"))
        assertEquals("<h2>Title</h2>", HtmlSpanSerializer.blockToHtml("Title", headingLevel = 2))
    }

    @Test
    fun `spansToHtml concatenates spans`() {
        val html = HtmlSpanSerializer.spansToHtml(
            listOf(TextSpan("a", isBold = true), TextSpan("b"))
        )
        assertEquals("<b>a</b>b", html)
    }
}
