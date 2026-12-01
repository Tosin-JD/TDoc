package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParagraphSplitNextStyleTest {

    @Test
    fun `paragraph split applies provided next style for non list blocks`() {
        val nextStyle = ParagraphStyle(styleId = "Normal", styleName = "Normal")
        val source = DocumentElement.Paragraph(
            id = "p1",
            spans = listOf(TextSpan("Hello world")),
            style = ParagraphStyle(styleId = "Title", styleName = "Title")
        )

        val result = ParagraphSplitPolicy.splitBlockAtCaret(
            elements = listOf(source),
            index = 0,
            caretOffset = 5,
            nextParagraphStyle = nextStyle
        )!!

        val second = result.elements[1] as DocumentElement.Paragraph
        assertEquals("Normal", second.style.styleId)
        assertEquals(" world", second.spans.joinToString("") { it.text })
    }

    @Test
    fun `heading split converts to paragraph when next style is body`() {
        val body = ParagraphStyle(styleId = "Normal", styleName = "Normal", isHeading = false)
        val source = DocumentElement.SectionHeader(
            id = "h1",
            text = "Heading",
            level = 1,
            style = ParagraphStyle(styleId = "Heading1", styleName = "Heading 1", isHeading = true, headingLevel = 1)
        )

        val result = ParagraphSplitPolicy.splitBlockAtCaret(
            elements = listOf(source),
            index = 0,
            caretOffset = 4,
            nextParagraphStyle = body
        )!!

        assertTrue(result.elements[1] is DocumentElement.Paragraph)
        val second = result.elements[1] as DocumentElement.Paragraph
        assertEquals("Normal", second.style.styleId)
        assertEquals("ing", second.spans.joinToString("") { it.text })
    }
}
