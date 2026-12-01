package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentMetadata
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Byte-level characterization captured from the pre-split writer; the header,
 * destination order and escaping here are the frozen contract.
 */
class RtfWriterByteContractTest {

    private val prefix = "{\\rtf1\\ansi\\ansicpg65001\\uc1\\deff0 " +
        "{\\fonttbl{\\f0\\froman\\fcharset0 Arial;}}{\\colortbl;}"

    private fun write(document: ParsedDocument): ByteArray = runBlocking {
        val out = ByteArrayOutputStream()
        RtfDocumentWriter().write(document, out)
        out.toByteArray()
    }

    @Test
    fun `writer bytes destination order and escaping follow source contract`() {
        val minimal = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Hello"))))
        )
        val bytes = write(minimal)
        val text = bytes.toString(Charsets.UTF_8)
        val expected = "$prefix\\pard {Hello}\\par}"
        assertTrue(text.startsWith("{\\rtf1\\ansi\\ansicpg65001\\uc1\\deff0 "))
        assertTrue(text.endsWith("}"))
        assertEquals(expected, text)
        assertArrayEquals(expected.toByteArray(Charsets.UTF_8), bytes)

        val escaped = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("a{\\\n\u0001é😀"))))
        )
        assertEquals(
            "$prefix\\pard {a\\{\\\\\\par \\u0?\\u233?\\u-10179?\\u-8704?}\\par}",
            write(escaped).toString(Charsets.UTF_8)
        )

        val styled = ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Body")))),
            metadata = DocumentMetadata(title = "T"),
            styles = StyleCatalogue(
                paragraphStyles = mapOf("p" to ParagraphStyle(styleName = "Para")),
                textStyles = mapOf("c" to TextStyle(characterStyleName = "Char"))
            ),
            headerFooters = listOf(
                HeaderFooterStory(
                    kind = HeaderFooterKind.HEADER,
                    variant = HeaderFooterVariant.FIRST,
                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("H"))))
                )
            )
        )
        assertEquals(
            prefix +
                "{\\stylesheet{\\s1 Para;}{\\*\\cs2 Char;}}" +
                "{\\info{\\title T}}" +
                "\\pard {Body}\\par" +
                "{\\headerf \\pard {H}\\par\\par}}",
            write(styled).toString(Charsets.UTF_8)
        )
    }
}
