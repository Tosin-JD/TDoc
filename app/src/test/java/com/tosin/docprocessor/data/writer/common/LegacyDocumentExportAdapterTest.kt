package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyDocumentExportAdapterTest {
    @Test
    fun convertsEditorBlocksAndRetainsRichDocumentMetadata() {
        val source =
            ParsedDocument(metadata = DocumentMetadata(title = "Retained"), blocks = listOf(BlockNode.PageBreak()))
        val exported = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("edited", isBold = true))),
                DocumentElement.SectionHeader(text = "Title", level = 2),
                DocumentElement.Table(rows = listOf(listOf("cell"))),
                DocumentElement.PageBreak()
            ),
            source
        )

        assertEquals("Retained", exported.metadata.title)
        assertEquals(4, exported.blocks.size)
        assertTrue(exported.blocks[0] is BlockNode.Paragraph)
        assertTrue(exported.blocks[1] is BlockNode.Heading)
        assertTrue(exported.blocks[2] is BlockNode.Table)
        assertTrue(exported.blocks[3] is BlockNode.PageBreak)
        val paragraph = exported.blocks.first() as BlockNode.Paragraph
        assertEquals(
            true,
            (paragraph.inlines.first() as com.tosin.docprocessor.domain.document.model.InlineNode.Text).style.bold
        )
    }

    @Test
    fun `horizontal rule round trips through flat and rich models`() {
        val style = com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle(
            thicknessPoints = 2.0,
            widthFraction = 0.5,
            color = "#FF0000"
        )
        val exported = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.Paragraph(spans = listOf(TextSpan("one"))),
                DocumentElement.HorizontalRule(style = style)
            )
        )
        val rule = exported.blocks.filterIsInstance<BlockNode.HorizontalRule>().single()
        assertEquals(style, rule.style)
    }

    @Test
    fun `text box multi-paragraph text splits on soft breaks`() {
        val exported = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.TextBox(
                    spans = listOf(
                        TextSpan("first"),
                        TextSpan("\n"),
                        TextSpan("second")
                    )
                )
            )
        )
        val box = exported.blocks.filterIsInstance<BlockNode.TextBox>().single()
        assertEquals(2, box.blocks.size)
        fun textOf(block: BlockNode) = (block as BlockNode.Paragraph).inlines
            .filterIsInstance<com.tosin.docprocessor.domain.document.model.InlineNode.Text>()
            .joinToString("") { it.text }
        assertEquals("first", textOf(box.blocks[0]))
        assertEquals("second", textOf(box.blocks[1]))
    }

    @Test
    fun `converts every editor list field without embedding the marker in spans`() {
        val info = ListInfo(
            level = 1,
            format = "lowerRoman",
            levelText = "%1.%2.",
            startOverride = 3,
            bulletFont = "Arial",
            bulletSizePoints = 12f,
            listId = "list-1",
            templateId = "builtin:legal",
            isLegal = true,
            restart = true,
            continueFromListId = "list-0",
            suffix = "."
        )
        val exported = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.Paragraph(
                    id = "p1",
                    spans = listOf(TextSpan("section")),
                    listLabel = "iii.1.",
                    listInfo = info
                )
            )
        )
        val paragraph = exported.blocks.single() as BlockNode.Paragraph
        val marker = paragraph.listMarker!!
        assertEquals("iii.1.", marker.text)
        assertEquals(1, marker.level)
        assertTrue(marker.ordered)
        assertEquals("list-1", marker.numId)
        assertEquals("lowerRoman", marker.format)
        assertEquals("%1.%2.", marker.levelText)
        assertEquals(3, marker.startOverride)
        assertEquals("Arial", marker.bulletFont)
        assertEquals(12f, marker.bulletSizePoints)
        assertEquals("builtin:legal", marker.templateId)
        assertTrue(marker.isLegal)
        assertTrue(marker.restart)
        assertEquals("list-0", marker.continueFromListId)
        assertEquals(".", marker.suffix)
        assertEquals(
            "section",
            (paragraph.inlines.single() as com.tosin.docprocessor.domain.document.model.InlineNode.Text).text
        )
    }
}
