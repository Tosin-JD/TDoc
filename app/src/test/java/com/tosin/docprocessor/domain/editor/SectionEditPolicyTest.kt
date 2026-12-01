package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionEditPolicyTest {

    private fun section(index: Int, width: Int? = 11906) = DocumentElement.Section(
        properties = SectionProperties(
            sectionIndex = index, source = "test", pageWidth = width,
            pageHeight = 16838, margins = EdgeInsets(1440, 1440, 1440, 1440)
        )
    )

    @Test
    fun `updateAll inserts a section when document has none`() {
        val elements = listOf<DocumentElement.Paragraph>(
            DocumentElement.Paragraph(spans = emptyList())
        )
        val next = SectionEditPolicy.updateAll(elements) { it.copy(columnCount = 2) }
        assertEquals(2, next.size)
        assertTrue(next[0] is DocumentElement.Section)
        assertEquals(2, (next[0] as DocumentElement.Section).properties.columnCount)
    }

    @Test
    fun `updateAll applies transform to every section`() {
        val elements = listOf(section(1), section(2))
        val next = SectionEditPolicy.updateAll(elements) { it.copy(orientation = "landscape") }
        assertTrue(next.all { (it as DocumentElement.Section).properties.orientation == "landscape" })
    }

    @Test
    fun `updateSection targets only matching index`() {
        val elements = listOf(section(1), section(2))
        val next = SectionEditPolicy.updateSection(elements, 2) { it.copy(pageNumberStart = 5) }
        assertEquals(5, (next[1] as DocumentElement.Section).properties.pageNumberStart)
        assertEquals(null, (next[0] as DocumentElement.Section).properties.pageNumberStart)
    }

    @Test
    fun `no-op returns same list`() {
        val elements = listOf(section(1))
        assertSame(elements, SectionEditPolicy.updateAll(elements) { it })
    }

    @Test
    fun `paper preset applies orientation swap`() {
        val transform = SectionEditPolicy.withPaperSize(
            SectionEditPolicy.PaperPreset.LETTER, null, null, landscape = true
        )
        val result = transform(SectionEditPolicy.defaultProperties())
        assertEquals("landscape", result.orientation)
        assertTrue(result.pageWidth!! > result.pageHeight!!)
    }

    @Test
    fun `mm twips round trip`() {
        val twips = SectionEditPolicy.mmToTwips(25.4)
        assertEquals(1440, twips)
        assertEquals(25.4, SectionEditPolicy.twipsToMm(twips)!!, 0.05)
    }

    @Test
    fun `section break types parse tolerantly`() {
        assertEquals(SectionBreakType.CONTINUOUS, SectionBreakType.fromString("continuous"))
        assertEquals(SectionBreakType.EVEN_PAGE, SectionBreakType.fromString("evenPage"))
        assertEquals(SectionBreakType.ODD_PAGE, SectionBreakType.fromString("odd-page"))
        assertEquals(SectionBreakType.NEXT_PAGE, SectionBreakType.fromString("bogus"))
        assertEquals(SectionBreakType.NEXT_PAGE, SectionBreakType.fromString(null))
    }

    @Test
    fun `insertBreak carries section type`() {
        val para = DocumentElement.Paragraph(spans = emptyList())
        val elements = listOf(para)
        val next = DocumentBreakPolicy.insertBreak(
            elements, 0, DocumentBreakPolicy.BreakKind.SECTION, null,
            SectionBreakType.CONTINUOUS
        )
        val inserted = next.filterIsInstance<DocumentElement.Section>().single()
        assertEquals("continuous", inserted.properties.type)
        assertNotSame(elements, next)
    }
}
