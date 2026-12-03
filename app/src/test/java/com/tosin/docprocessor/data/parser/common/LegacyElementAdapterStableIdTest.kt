package com.tosin.docprocessor.data.parser.common

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * P2-T07: projected text elements carry the rich block's stable
 * [DocumentIdentity] id so flat surfaces are addressable by model position.
 */
class LegacyElementAdapterStableIdTest {

    private fun text(value: String) = InlineNode.Text(value)

    @Test
    fun `paragraph and heading elements carry stable block ids`() {
        val paragraph = BlockNode.Paragraph(listOf(text("body")))
        val heading = BlockNode.Heading(listOf(text("Title")), level = 1)
        val anchored = BlockNode.Paragraph(
            listOf(text("anchored")),
            anchor = SourceAnchor(part = "word/document.xml", nativeId = "p-native-1")
        )
        val document = ParsedDocument(blocks = listOf(paragraph, heading, anchored))

        val elements = LegacyElementAdapter().adapt(document)
        val paragraphs = elements.filterIsInstance<DocumentElement.Paragraph>()
        val header = elements.filterIsInstance<DocumentElement.SectionHeader>().single()

        assertEquals(
            DocumentIdentity.blockId(paragraph.anchor, "root:0").value,
            paragraphs[0].id
        )
        assertEquals(
            DocumentIdentity.blockId(heading.anchor, "root:1").value,
            header.id
        )
        // Source anchors keep their native id, matching the previous behaviour.
        assertEquals("p-native-1", paragraphs[1].id)
    }

    @Test
    fun `stable ids resolve back to rich blocks through traversal`() {
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(text("one"))),
                BlockNode.Heading(listOf(text("two")), level = 2),
                BlockNode.Paragraph(listOf(text("three")))
            )
        )
        val elements = LegacyElementAdapter().adapt(document)
        elements.filterIsInstance<DocumentElement.Paragraph>().forEach { element ->
            val location = RichDocumentTraversal.find(document, StableNodeId(element.id))
            assertNotNull("element ${element.id} must resolve to a rich block", location)
        }
        val header = elements.filterIsInstance<DocumentElement.SectionHeader>().single()
        assertNotNull(RichDocumentTraversal.find(document, StableNodeId(header.id)))
    }

    @Test
    fun `list item paragraphs carry nested stable ids`() {
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(text("intro"))),
                BlockNode.ListBlock(
                    kind = ListKind.UNORDERED,
                    items = listOf(
                        BlockNode.ListItem(blocks = listOf(BlockNode.Paragraph(listOf(text("item")))))
                    )
                )
            )
        )
        val elements = LegacyElementAdapter().adapt(document)
        val listParagraph = elements.filterIsInstance<DocumentElement.Paragraph>()
            .first { TextSpanPolicyText(it) == "item" }
        assertEquals("block:root:1:child:0:0", listParagraph.id)
        assertNotNull(
            RichDocumentTraversal.find(document, StableNodeId(listParagraph.id))
        )
    }

    @Test
    fun `split paragraph fragments get unique element ids`() {
        // Regression: continuation fragments used to fall back to the shared
        // anchor nativeId, producing duplicate DocumentElement ids that crash
        // keyed lazy lists (MobileLayout items key).
        val anchored = BlockNode.Paragraph(
            listOf(
                InlineNode.Text("before "),
                InlineNode.Break(BreakKind.PAGE),
                InlineNode.Text("middle "),
                InlineNode.Break(BreakKind.COLUMN),
                InlineNode.Text("after")
            ),
            anchor = SourceAnchor(part = "word/document.xml", nativeId = "p-split-1")
        )
        val document = ParsedDocument(blocks = listOf(anchored))

        val elements = LegacyElementAdapter().adapt(document)
        val ids = elements.map { it.id }

        assertEquals("duplicate projected element ids: $ids", ids.size, ids.toSet().size)
        val paragraphs = elements.filterIsInstance<DocumentElement.Paragraph>()
        assertEquals(3, paragraphs.size)
        // The first fragment keeps the canonical block id so it still resolves.
        assertEquals("p-split-1", paragraphs[0].id)
        assertEquals("p-split-1::frag1", paragraphs[1].id)
        assertEquals("p-split-1::frag2", paragraphs[2].id)
    }

    private fun TextSpanPolicyText(element: DocumentElement.Paragraph): String =
        element.spans.joinToString("") { it.text }
}
