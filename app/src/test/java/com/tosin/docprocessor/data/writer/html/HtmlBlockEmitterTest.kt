package com.tosin.docprocessor.data.writer.html

import com.tosin.docprocessor.data.parser.html.HtmlDocumentParser
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Block-level emission tests: headings, lists, tables, rules, round-trip. */
class HtmlBlockEmitterTest {

    private val writer = HtmlDocumentWriter()

    private fun write(document: ParsedDocument): String {
        val out = ByteArrayOutputStream()
        runBlocking { writer.write(document, out) }
        return out.toString(Charsets.UTF_8)
    }

    @Test
    fun `headings lists and tables emit semantic tags`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Heading(listOf(InlineNode.Text("Head")), level = 2),
                BlockNode.ListBlock(
                    kind = ListKind.ORDERED,
                    items = listOf(
                        BlockNode.ListItem(listOf(BlockNode.Paragraph(listOf(InlineNode.Text("one"))))),
                        BlockNode.ListItem(listOf(BlockNode.Paragraph(listOf(InlineNode.Text("two")))))
                    )
                ),
                BlockNode.Table(
                    rows = listOf(
                        BlockNode.TableRow(
                            isHeader = true,
                            cells = listOf(
                                BlockNode.TableCell(listOf(BlockNode.Paragraph(listOf(InlineNode.Text("H")))))
                            )
                        ),
                        BlockNode.TableRow(
                            cells = listOf(
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("d")))),
                                    style = com.tosin.docprocessor.domain.document.model.style.CellStyle(gridSpan = 2)
                                )
                            )
                        )
                    )
                )
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("<h2>Head</h2>"))
        assertTrue(html.contains("<ol>"))
        assertTrue(html.contains("<p>one</p>"))
        assertTrue(html.contains("<p>two</p>"))
        assertTrue(html.contains("<th>"))
        assertTrue(html.contains("<p>H</p>"))
        assertTrue(html.contains("<td colspan=\"2\">"))
    }

    @Test
    fun `hr paragraph round trips`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(InlineNode.Text("a"))),
                BlockNode.Paragraph(
                    emptyList(),
                    style = ParagraphStyle(
                        borders = listOf(
                            com.tosin.docprocessor.domain.document.model.style.Border(
                                style = "single", widthPoints = 0.5
                            )
                        )
                    )
                ),
                BlockNode.Paragraph(listOf(InlineNode.Text("b")))
            ),
            sourceFormat = SourceFormat.HTML
        )
        val html = write(doc)
        assertTrue(html.contains("<hr>"))
    }

    @Test
    fun `horizontal rule block emits styled hr`() {
        val doc = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(InlineNode.Text("a"))),
                BlockNode.HorizontalRule(
                    com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle(
                        thicknessPoints = 2.0,
                        widthFraction = 0.5,
                        color = "#FF0000"
                    )
                )
            )
        )
        val html = write(doc)
        assertTrue(html.contains("<hr style=\"border:none;border-top:2.0pt solid #FF0000;width:50%;"))
    }

    // region round-trip

    @Test
    fun `parse write parse round trip preserves text and formatting`() {
        val parser = HtmlDocumentParser()
        val source = """
            <!DOCTYPE html><html><head><title>RT</title></head><body>
            <h1>Title</h1>
            <p>Hello <b>bold</b> and <i>italic</i> tail</p>
            <ul><li>one</li><li>two</li></ul>
            <blockquote><p>quote</p></blockquote>
            </body></html>
        """.trimIndent()

        val first = runBlocking {
            parser.parseWithReport(ByteArrayInputStream(source.toByteArray(Charsets.UTF_8)))
        }.getOrThrow()

        val html = write(first.document)
        val second = runBlocking {
            parser.parseWithReport(ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)))
        }.getOrThrow()

        fun plain(doc: ParsedDocument): String = doc.blocks.joinToString("\n") { block ->
            when (block) {
                is BlockNode.Paragraph -> text(block.inlines)
                is BlockNode.Heading -> text(block.inlines)
                is BlockNode.ListBlock -> block.items.joinToString("|") { item ->
                    item.blocks.filterIsInstance<BlockNode.Paragraph>().joinToString("") { text(it.inlines) }
                }

                else -> ""
            }
        }

        assertEquals(plain(first.document), plain(second.document))

        // Formatting survives: bold run still bold after round trip.
        val boldParagraph = second.document.blocks
            .filterIsInstance<BlockNode.Paragraph>()
            .first { p -> p.inlines.filterIsInstance<InlineNode.Text>().any { it.text == "bold" } }
        val boldRun = boldParagraph.inlines.filterIsInstance<InlineNode.Text>()
            .first { it.text == "bold" }
        assertEquals(true, boldRun.style.bold)

        // List survives as a ListBlock.
        assertTrue(second.document.blocks.any { it is BlockNode.ListBlock })
        // Quote indent survives.
        val quote = second.document.blocks.filterIsInstance<BlockNode.Paragraph>()
            .firstOrNull { it.style.indentationStartPoints != null }
        assertEquals(24.0, quote?.let { it.style.indentationStartPoints })
    }

    // endregion

    private fun text(inlines: List<InlineNode>): String = inlines.joinToString("") {
        when (it) {
            is InlineNode.Text -> it.text
            is InlineNode.Break -> "\n"
            is InlineNode.Span -> text(it.children)
            is InlineNode.Hyperlink -> text(it.children)
            else -> ""
        }
    }
}
