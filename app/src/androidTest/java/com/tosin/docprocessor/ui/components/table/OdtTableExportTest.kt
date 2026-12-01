package com.tosin.docprocessor.ui.components.table

import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.data.writer.odt.OdtDocumentWriter
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import java.io.ByteArrayInputStream

/** WF-H10: table export → ODT package → parse round trip on device. */
class OdtTableExportTest {

    private fun cell(text: String) = BlockNode.TableCell(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(text))))
    )

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }

    private fun cellText(cell: BlockNode.TableCell): String =
        cell.blocks.filterIsInstance<BlockNode.Paragraph>()
            .flatMap { it.inlines }
            .filterIsInstance<InlineNode.Text>()
            .joinToString("") { it.text }

    @Test
    fun exportToOdtThenParseBackPreservesTable() = runBlocking {
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Table(
                    rows = listOf(
                        BlockNode.TableRow(cells = listOf(cell("Name"), cell("Qty")), isHeader = true),
                        BlockNode.TableRow(cells = listOf(cell("Apples"), cell("3"))),
                        BlockNode.TableRow(
                            cells = listOf(
                                cell("Total").copy(style = CellStyle(gridSpan = 2)),
                            )
                        )
                    )
                )
            )
        )
        val output = ByteArrayOutputStream()
        OdtDocumentWriter().write(document, output)
        val entries = unzip(output.toByteArray())

        val parsed = OdtDocumentParser(entries).parseEntries(entries).document
        val table = parsed.blocks.filterIsInstance<BlockNode.Table>().single()

        assertEquals(3, table.rows.size)
        assertEquals(2, table.rows[0].cells.size)
        assertEquals("Name", cellText(table.rows[0].cells[0]))
        assertEquals("Qty", cellText(table.rows[0].cells[1]))
        assertEquals("Apples", cellText(table.rows[1].cells[0]))
        assertEquals("3", cellText(table.rows[1].cells[1]))
        assertEquals("Total", cellText(table.rows[2].cells[0]))
        assertEquals(2, table.rows[2].cells[0].style.gridSpan)
        assertEquals(true, table.rows[0].isHeader)
    }
}
