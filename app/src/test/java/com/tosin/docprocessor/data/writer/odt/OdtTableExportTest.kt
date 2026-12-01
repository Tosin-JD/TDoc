package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableRegion
import com.tosin.docprocessor.domain.document.model.style.TableRegionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.VerticalCellAlign
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/** WF-H10: rich table export to ODT. */
class OdtTableExportTest {

    private val tableNs = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"

    private fun textCell(text: String, style: CellStyle = CellStyle()): BlockNode.TableCell =
        BlockNode.TableCell(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(text)))),
            style = style
        )

    private fun table(
        rows: List<List<BlockNode.TableCell>>,
        style: TableStyle = TableStyle(),
        gridColumns: List<Double?> = emptyList(),
        headerRows: Int = 0
    ): BlockNode.Table = BlockNode.Table(
        style = style,
        gridColumns = gridColumns,
        rows = rows.mapIndexed { index, cells ->
            BlockNode.TableRow(cells = cells, isHeader = index < headerRows)
        }
    )

    private fun documentWith(block: BlockNode) = ParsedDocument(blocks = listOf(block))

    private fun write(document: ParsedDocument): Map<String, ByteArray> {
        val output = ByteArrayOutputStream()
        runBlocking { OdtDocumentWriter().write(document, output) }
        return unzip(output.toByteArray())
    }

    private fun contentXml(entries: Map<String, ByteArray>) =
        entries.getValue("content.xml").toString(Charsets.UTF_8)

    private fun parseBack(entries: Map<String, ByteArray>): ParsedDocument =
        OdtDocumentParser(entries).parseEntries(entries).document

    private fun textsOf(blocks: List<BlockNode>): List<String> = blocks.flatMap { block ->
        when (block) {
            is BlockNode.Paragraph -> block.inlines.flatMap(::inlineTexts)
            is BlockNode.Heading -> block.inlines.flatMap(::inlineTexts)
            is BlockNode.Table -> block.rows.flatMap { row -> row.cells.flatMap { textsOf(it.blocks) } }
            is BlockNode.ListBlock -> block.items.flatMap { textsOf(it.blocks) }
            is BlockNode.ListItem -> textsOf(block.blocks)
            is BlockNode.TextBox -> textsOf(block.blocks)
            is BlockNode.NoteBody -> textsOf(block.blocks)
            is BlockNode.RevisionBlock -> textsOf(block.blocks)
            else -> emptyList()
        }
    }

    private fun inlineTexts(node: InlineNode): List<String> = when (node) {
        is InlineNode.Text -> listOf(node.text)
        is InlineNode.Span -> node.children.flatMap(::inlineTexts)
        is InlineNode.Hyperlink -> node.children.flatMap(::inlineTexts)
        is InlineNode.Revision -> node.children.flatMap(::inlineTexts)
        is InlineNode.ContentControl -> node.children.flatMap(::inlineTexts)
        is InlineNode.Field -> node.result.flatMap(::inlineTexts)
        is InlineNode.Ruby -> (node.base + node.rubyText).flatMap(::inlineTexts)
        is InlineNode.TextBox -> textsOf(node.blocks)
        else -> emptyList()
    }

    @Test
    fun `exportsBasicTable`() = runBlocking {
        val document = documentWith(
            table(
                rows = listOf(
                    listOf(textCell("a1"), textCell("b1")),
                    listOf(textCell("a2"), textCell("b2"))
                )
            )
        )
        val entries = write(document)
        val parsed = parseBack(entries)
        val parsedTable = parsed.blocks.filterIsInstance<BlockNode.Table>().single()
        assertEquals(2, parsedTable.rows.size)
        assertEquals(2, parsedTable.rows[0].cells.size)
        val cellTexts = parsedTable.rows.flatMap { row ->
            row.cells.map { cell -> textsOf(cell.blocks).joinToString("") }
        }
        assertEquals(listOf("a1", "b1", "a2", "b2"), cellTexts)
    }

    @Test
    fun `exportsTableWithColumnWidths`() {
        val document = documentWith(
            table(
                rows = listOf(listOf(textCell("x"), textCell("y"))),
                gridColumns = listOf(72.0, 144.0)
            )
        )
        val entries = write(document)
        val xml = contentXml(entries)
        assertTrue(xml.contains("""style:column-width="72pt""""))
        assertTrue(xml.contains("""style:column-width="144pt""""))

        val parsedTable = parseBack(entries).blocks.filterIsInstance<BlockNode.Table>().single()
        assertEquals(2, parsedTable.gridColumns.size)
        assertEquals(72.0, parsedTable.gridColumns[0]!!, 0.01)
        assertEquals(144.0, parsedTable.gridColumns[1]!!, 0.01)
    }

    @Test
    fun `exportsTableWithMergedCells`() {
        val document = documentWith(
            table(
                rows = listOf(
                    listOf(
                        textCell("wide", CellStyle(gridSpan = 2)),
                        textCell("tail")
                    ),
                    listOf(
                        BlockNode.TableCell(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("top")))),
                            style = CellStyle(verticalMerge = VerticalMerge.RESTART)
                        ),
                        textCell("other")
                    ),
                    listOf(
                        textCell("covered", CellStyle(verticalMerge = VerticalMerge.CONTINUE)),
                        textCell("done")
                    )
                )
            )
        )
        val entries = write(document)
        val xml = contentXml(entries)
        assertTrue(xml.contains("""table:number-columns-spanned="2""""))
        assertTrue(xml.contains("""table:number-rows-spanned="2""""))
        assertTrue(xml.contains("<table:covered-table-cell"))
    }

    @Test
    fun `exportsTableWithCellShadingAndBorders`() {
        val style = CellStyle(
            shading = Shading(fill = "D9E2F3"),
            borders = CellBorders(top = Border(style = "single", widthPoints = 1.5, color = "FF0000"))
        )
        val document = documentWith(
            table(rows = listOf(listOf(textCell("shaded", style))))
        )
        val xml = contentXml(write(document))
        assertTrue(xml.contains("""fo:background-color="#D9E2F3""""))
        assertTrue(xml.contains("""fo:border-top="1.5pt solid #FF0000""""))
    }

    @Test
    fun `exportsTableWithCellMargins`() {
        val style = CellStyle(
            margins = CellBorders(
                left = Border(widthPoints = 4.0),
                right = Border(widthPoints = 4.0),
                top = Border(widthPoints = 2.0),
                bottom = Border(widthPoints = 2.0)
            )
        )
        val document = documentWith(
            table(rows = listOf(listOf(textCell("padded", style))))
        )
        val xml = contentXml(write(document))
        assertTrue(xml.contains("""fo:padding-left="4pt""""))
        assertTrue(xml.contains("""fo:padding-right="4pt""""))
        assertTrue(xml.contains("""fo:padding-top="2pt""""))
        assertTrue(xml.contains("""fo:padding-bottom="2pt""""))
    }

    @Test
    fun `exportsTableWithHeaderRow`() {
        val document = documentWith(
            table(
                rows = listOf(
                    listOf(textCell("h1"), textCell("h2")),
                    listOf(textCell("d1"), textCell("d2"))
                ),
                headerRows = 1
            )
        )
        val entries = write(document)
        val xml = contentXml(entries)
        assertTrue(xml.contains("<table:table-header-rows>"))
        val parsedTable = parseBack(entries).blocks.filterIsInstance<BlockNode.Table>().single()
        assertTrue(parsedTable.rows[0].isHeader)
        assertTrue(!parsedTable.rows[1].isHeader)
    }

    @Test
    fun `exportsTableWithAlignment`() {
        val cellStyle = CellStyle(horizontalAlign = TextAlignment.CENTER, verticalAlign = VerticalCellAlign.CENTER)
        val document = documentWith(
            table(
                rows = listOf(listOf(textCell("c", cellStyle))),
                style = TableStyle(alignment = TextAlignment.CENTER)
            )
        )
        val xml = contentXml(write(document))
        assertTrue(xml.contains("""table:align="center""""))
        assertTrue(xml.contains("""fo:text-align="center""""))
        assertTrue(xml.contains("""style:vertical-align="middle""""))
    }

    @Test
    fun `emitsWarningsForUnsupportedTableProperties`() {
        val document = documentWith(
            table(
                rows = listOf(listOf(textCell("x"))),
                style = TableStyle(
                    regions = mapOf(TableRegion.FIRST_ROW to TableRegionStyle())
                )
            )
        )
        val result = OdtPackageBuilder().build(document)
        assertTrue(
            result.diagnostics.any {
                it.severity == PackageIssue.Severity.WARNING && it.code == "TABLE_REGIONS_UNSUPPORTED"
            }
        )
    }

    @Test
    fun `producesValidZipPackage`() {
        val document = documentWith(
            table(
                rows = listOf(
                    listOf(textCell("a"), textCell("b")),
                    listOf(textCell("c"), textCell("d"))
                ),
                gridColumns = listOf(100.0, 100.0),
                headerRows = 1
            )
        )
        val output = ByteArrayOutputStream()
        runBlocking { OdtDocumentWriter().write(document, output) }
        val issues = OdtPackageValidator.validate(output.toByteArray())
        assertTrue(
            issues.filter { it.severity == PackageIssue.Severity.ERROR }.isEmpty()
        )
    }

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
}
