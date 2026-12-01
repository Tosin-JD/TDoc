package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentBreakPolicyTest {

    private fun paragraph(text: String) = DocumentElement.Paragraph(
        spans = listOf(TextSpan(text))
    )

    private fun twoColumnSection() = DocumentElement.Section(
        properties = SectionProperties(
            sectionIndex = 0,
            source = "test",
            columnCount = 2,
            margins = EdgeInsets()
        )
    )

    @Test
    fun `page break inserts after target paragraph`() {
        val elements = listOf(paragraph("hello"), paragraph("world"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.PAGE
        )
        assertEquals(3, next.size)
        assertTrue(next[1] is DocumentElement.PageBreak)
        assertEquals(DocumentBreakType.PAGE, (next[1] as DocumentElement.PageBreak).kind)
        assertEquals("world", (next[2] as DocumentElement.Paragraph).spans.single().text)
    }

    @Test
    fun `caret at block start does not split`() {
        val elements = listOf(paragraph("hello"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.PAGE, caretOffset = 0
        )
        assertEquals(2, next.size)
        assertTrue(next[1] is DocumentElement.PageBreak)
        assertEquals("hello", (next[0] as DocumentElement.Paragraph).spans.single().text)
    }

    @Test
    fun `caret at block end does not split`() {
        val elements = listOf(paragraph("hello"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.PAGE, caretOffset = 5
        )
        assertEquals(2, next.size)
        assertTrue(next[1] is DocumentElement.PageBreak)
    }

    @Test
    fun `caret mid paragraph splits into two paragraphs around the break`() {
        val elements = listOf(paragraph("hello world"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.PAGE, caretOffset = 5
        )
        assertEquals(3, next.size)
        assertTrue(next[1] is DocumentElement.PageBreak)
        val first = next[0] as DocumentElement.Paragraph
        val second = next[2] as DocumentElement.Paragraph
        assertEquals("hello", first.spans.single().text)
        assertEquals(" world", second.spans.single().text)
        assertTrue(first.id != second.id)
    }

    @Test
    fun `caret offset is coerced into content bounds`() {
        val elements = listOf(paragraph("hello"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.PAGE, caretOffset = 99
        )
        assertEquals(2, next.size)
        assertTrue(next[1] is DocumentElement.PageBreak)
    }

    @Test
    fun `out of range index is a no-op`() {
        val elements = listOf(paragraph("hello"))
        assertSame(
            elements,
            DocumentBreakPolicy.insertBreak(elements, 5, DocumentBreakPolicy.BreakKind.PAGE)
        )
        assertSame(
            elements,
            DocumentBreakPolicy.insertBreak(elements, -1, DocumentBreakPolicy.BreakKind.PAGE)
        )
        assertSame(
            emptyList<DocumentElement>(),
            DocumentBreakPolicy.insertBreak(emptyList(), 0, DocumentBreakPolicy.BreakKind.PAGE)
        )
    }

    @Test
    fun `break at document end appends after last element`() {
        val elements = listOf(paragraph("a"), paragraph("b"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 1, DocumentBreakPolicy.BreakKind.PAGE
        )
        assertEquals(3, next.size)
        assertTrue(next.last() is DocumentElement.PageBreak)
    }

    @Test
    fun `section break inserts a Section element carrying requested type`() {
        val elements = listOf(paragraph("hello"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.SECTION, null,
            SectionBreakType.CONTINUOUS
        )
        val inserted = next.filterIsInstance<DocumentElement.Section>().single()
        assertEquals("continuous", inserted.properties.type)
    }

    @Test
    fun `section break inherits current section properties`() {
        val elements = listOf(
            DocumentElement.Section(
                properties = SectionProperties(
                    sectionIndex = 0,
                    source = "test",
                    columnCount = 2,
                    orientation = "landscape",
                    margins = EdgeInsets(top = 100, right = 200, bottom = 300, left = 400),
                    pageWidth = 16838,
                    pageHeight = 11906
                )
            ),
            paragraph("hello")
        )
        val next = DocumentBreakPolicy.insertBreak(
            elements, 1, DocumentBreakPolicy.BreakKind.SECTION
        )
        val inserted = next.filterIsInstance<DocumentElement.Section>().last()
        assertEquals(2, inserted.properties.columnCount)
        assertEquals("landscape", inserted.properties.orientation)
        assertEquals(100, inserted.properties.margins.top)
        assertEquals(400, inserted.properties.margins.left)
        assertEquals(16838, inserted.properties.pageWidth)
        assertEquals(1, inserted.properties.sectionIndex)
    }

    @Test
    fun `column break is rejected outside multi-column sections`() {
        val elements = listOf(paragraph("hello"))
        assertSame(
            elements,
            DocumentBreakPolicy.insertBreak(elements, 0, DocumentBreakPolicy.BreakKind.COLUMN)
        )
    }

    @Test
    fun `column break inserts inside multi-column section`() {
        val elements = listOf(twoColumnSection(), paragraph("hello"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 1, DocumentBreakPolicy.BreakKind.COLUMN
        )
        assertTrue(next[2] is DocumentElement.PageBreak)
        assertEquals(
            DocumentBreakType.COLUMN,
            (next[2] as DocumentElement.PageBreak).kind
        )
    }

    @Test
    fun `column break mid-paragraph splits first`() {
        val elements = listOf(twoColumnSection(), paragraph("hello world"))
        val next = DocumentBreakPolicy.insertBreak(
            elements, 1, DocumentBreakPolicy.BreakKind.COLUMN, caretOffset = 5
        )
        assertEquals(4, next.size)
        assertTrue(next[2] is DocumentElement.PageBreak)
        assertEquals("hello", (next[1] as DocumentElement.Paragraph).spans.single().text)
        assertEquals(" world", (next[3] as DocumentElement.Paragraph).spans.single().text)
    }

    @Test
    fun `hasColumnLayout reflects section column counts`() {
        assertTrue(DocumentBreakPolicy.hasColumnLayout(listOf(twoColumnSection())))
        assertTrue(
            !DocumentBreakPolicy.hasColumnLayout(
                listOf(
                    DocumentElement.Section(
                        properties = SectionProperties(
                            sectionIndex = 0, source = "test", columnCount = 1
                        )
                    )
                )
            )
        )
    }
}
