package com.tosin.docprocessor.data.parser.html

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

/** Table mapping coverage: header semantics, spans and flattening warnings. */
class HtmlTableMappingTest {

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
    fun `table maps rows cells and header semantics`() {
        val result = parseHtml(
            "<table><thead><tr><th>H1</th><th>H2</th></tr></thead>" +
                    "<tbody><tr><td>a</td><td>b</td></tr></tbody></table>"
        ).getOrThrow()
        val table = result.document.blocks.filterIsInstance<BlockNode.Table>().first()
        assertEquals(2, table.rows.size)
        assertTrue(table.rows[0].isHeader)
        assertEquals(2, table.rows[0].cells.size)
        // th runs are bold
        val headerCell = table.rows[0].cells[0]
        val boldRun = headerCell.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }.filterIsInstance<InlineNode.Text>().first()
        assertEquals(true, boldRun.style.bold)
        assertEquals("H1", boldRun.text)
        val bodyText = table.rows[1].cells[0].blocks
            .filterIsInstance<BlockNode.Paragraph>().joinToString("") { textOf(it) }
        assertEquals("a", bodyText)
    }

    @Test
    fun `colspan maps to grid span`() {
        val result = parseHtml(
            "<table><tr><td colspan=\"2\">wide</td><td>x</td></tr></table>"
        ).getOrThrow()
        val table = result.document.blocks.filterIsInstance<BlockNode.Table>().first()
        assertEquals(2, table.rows[0].cells[0].style.gridSpan)
    }

    @Test
    fun `rowspan flattens with warning`() {
        val result = parseHtml(
            "<table><tr><td rowspan=\"2\">tall</td><td>x</td></tr>" +
                    "<tr><td>y</td></tr></table>"
        ).getOrThrow()
        assertTrue(result.diagnostics.any {
            it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("rowspan")
        })
    }
}
