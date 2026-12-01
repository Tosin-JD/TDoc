package com.tosin.docprocessor.data.writer.txt

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainTextExporterTest {

    @Test
    fun `exports paragraph and heading elements with list labels`() {
        val elements = listOf(
            DocumentElement.Paragraph(
                spans = listOf(TextSpan(text = "First paragraph"))
            ),
            DocumentElement.Paragraph(
                spans = listOf(TextSpan(text = "Item text")),
                listLabel = "1."
            ),
            DocumentElement.SectionHeader(text = "Heading")
        )

        val result = PlainTextExporter.export(ParsedDocument(), elements)

        assertEquals("First paragraph\n1. Item text\nHeading\n", result)
    }

    @Test
    fun `exports tables as tab separated rows and degrades images`() {
        val elements = listOf(
            DocumentElement.Table(
                rows = listOf(
                    listOf("A", "B"),
                    listOf("C", "D")
                )
            ),
            DocumentElement.Image(sourceUri = "img:1", altText = "Alt", caption = null),
            DocumentElement.Image(sourceUri = "img:2", altText = null, caption = "Caption")
        )

        val result = PlainTextExporter.export(ParsedDocument(), elements)

        assertTrue(result.contains("A\tB\nC\tD"))
        assertTrue(result.contains("[Image]") || result.contains("Alt"))
        assertTrue(result.contains("Caption"))
    }

    @Test
    fun `exports block nodes including lists tables and equation fallback`() {
        val blocks = listOf(
            BlockNode.Heading(
                inlines = listOf(InlineNode.Text("Title")),
                level = 1
            ),
            BlockNode.Paragraph(
                inlines = listOf(InlineNode.Text("Body"), InlineNode.Break(com.tosin.docprocessor.domain.document.model.BreakKind.LINE), InlineNode.Text("Line"))
            ),
            BlockNode.Table(
                rows = listOf(
                    BlockNode.TableRow(
                        cells = listOf(
                            BlockNode.TableCell(blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("X"))))),
                            BlockNode.TableCell(blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Y")))))
                        )
                    )
                )
            ),
            BlockNode.Equation(linear = "E=mc^2", latex = null, omml = null)
        )

        val result = PlainTextExporter.export(ParsedDocument(blocks = blocks))

        assertTrue(result.contains("Title"))
        assertTrue(result.contains("Body"))
        assertTrue(result.contains("Line"))
        assertTrue(result.contains("X\tY"))
        assertTrue(result.contains("E=mc^2"))
        assertTrue(result.endsWith("\n"))
    }
}
