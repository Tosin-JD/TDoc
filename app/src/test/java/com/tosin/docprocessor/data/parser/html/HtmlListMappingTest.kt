package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ListKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream

/** List mapping coverage: ul/ol/nested lists and stray list items. */
class HtmlListMappingTest {

    private val parser = HtmlDocumentParser()

    private fun parseHtml(html: String) = runBlocking {
        parser.parseWithReport(ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
    }

    private fun textOf(block: BlockNode): String = when (block) {
        is BlockNode.Paragraph -> block.inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }

        is BlockNode.Heading -> block.inlines.filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }

        else -> ""
    }

    @Test
    fun `unordered list maps to list block`() {
        val result = parseHtml("<ul><li>one</li><li>two</li></ul>").getOrThrow()
        val list = result.document.blocks.filterIsInstance<BlockNode.ListBlock>().first()
        assertEquals(ListKind.UNORDERED, list.kind)
        assertEquals(2, list.items.size)
        val firstText = list.items[0].blocks.filterIsInstance<BlockNode.Paragraph>()
            .joinToString("") { textOf(it) }
        assertEquals("one", firstText)
    }

    @Test
    fun `ordered list with start maps markers`() {
        val result = parseHtml("<ol start=\"3\"><li>a</li><li>b</li></ol>").getOrThrow()
        val list = result.document.blocks.filterIsInstance<BlockNode.ListBlock>().first()
        assertEquals(ListKind.ORDERED, list.kind)
        assertEquals("3.", list.items[0].marker?.text)
        assertEquals("4.", list.items[1].marker?.text)
    }

    @Test
    fun `nested lists are preserved`() {
        val result = parseHtml(
            "<ul><li>outer<ul><li>inner</li></ul></li></ul>"
        ).getOrThrow()
        val outer = result.document.blocks.filterIsInstance<BlockNode.ListBlock>().first()
        val item = outer.items.first()
        val nested = item.blocks.filterIsInstance<BlockNode.ListBlock>().first()
        assertEquals(1, nested.items.size)
        val innerText = nested.items[0].blocks.filterIsInstance<BlockNode.Paragraph>()
            .joinToString("") { textOf(it) }
        assertEquals("inner", innerText)
    }

    @Test
    fun `stray li becomes bulleted paragraph`() {
        val result = parseHtml("<li>orphan</li>").getOrThrow()
        val paragraph = result.document.blocks.filterIsInstance<BlockNode.Paragraph>().first()
        assertEquals("•", paragraph.listMarker?.text)
        assertEquals("orphan", textOf(paragraph))
    }
}
