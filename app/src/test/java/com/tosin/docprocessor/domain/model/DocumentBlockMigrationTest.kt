package com.tosin.docprocessor.domain.model

import com.tosin.docprocessor.data.parser.internal.models.ParagraphAlignment
import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** TODO2 Phase 1 bridge: immutable blocks, adapters and projection views. */
class DocumentBlockMigrationTest {

    @Test
    fun `document data exposes both block and legacy element views`() {
        val paragraph = DocumentElement.Paragraph(spans = listOf(TextSpan("Hello")))
        val data = DocumentData(content = listOf(paragraph))

        val blocks: List<DocumentBlock> = data.content
        assertEquals(listOf<DocumentBlock>(paragraph), blocks)
        assertSame(paragraph, data.elements.single())
        with(DocumentBlockMapper) {
            assertSame(paragraph, paragraph.toBlock())
            assertSame(paragraph, data.elements.toBlocks().single().asElement())
        }
    }

    @Test
    fun `text style adapter exposes the presentation-facing style`() {
        val style = ParagraphStyle(
            alignment = ParagraphAlignment.CENTER,
            indentation = ParagraphIndentation(left = 720)
        )
        val paragraph = DocumentElement.Paragraph(
            spans = listOf(TextSpan("Styled", fontSize = 14f, isBold = true)),
            style = style
        )

        val model = DocumentBlockMapper.textStyleOf(paragraph)!!
        assertEquals(ParagraphAlignment.CENTER, model.alignment)
        assertEquals(720, model.indentation.left)
        assertEquals(14f, model.fontSizePt)
        assertTrue(model.bold)
    }

    @Test
    fun `table row adapter keeps spans spans and header semantics`() {
        val table = DocumentElement.Table(
            rows = listOf(listOf("A", "B"), listOf("C", "D")),
            hasHeader = true,
            richRows = listOf(
                listOf(
                    RichTableCell(spans = listOf(TextSpan("A", isBold = true)), colSpan = 2),
                    RichTableCell(spans = listOf(TextSpan("B")))
                ),
                emptyList()
            ),
            rowHeightsPt = listOf(24f, 0f)
        )

        val rows = DocumentBlockMapper.tableRowsOf(table)
        assertEquals(2, rows.size)
        assertTrue(rows.first().isHeader)
        assertFalse(rows.last().isHeader)
        assertEquals(2, rows.first().cells.first().colSpan)
        assertEquals("A", rows.first().cells.first().spans.single().text)
        assertEquals(24f, rows.first().heightPt)
        assertEquals(null, rows.last().heightPt)
    }
}
