package com.tosin.docprocessor.data.parser.text

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.writer.common.DocumentTemplateFactory
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.charset.Charset

class PlainTextDocumentParserTest {

    private val parser = PlainTextDocumentParser()

    private suspend fun parse(text: String) = parser.parseWithReport(
        ByteArrayInputStream(text.toByteArray(Charsets.UTF_8))
    ).getOrThrow()

    private fun paragraphTexts(result: com.tosin.docprocessor.domain.document.ParseResult): List<String> =
        result.document.blocks.filterIsInstance<BlockNode.Paragraph>().map { block ->
            block.inlines.filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        }

    // region line splitting

    @Test
    fun `lines become one paragraph each`() = runTest {
        val result = parser.parseWithReport(
            ByteArrayInputStream("a\nb\nc".toByteArray())
        ).getOrThrow()

        assertEquals(listOf("a", "b", "c"), paragraphTexts(result))
        val paragraphs = result.content.filterIsInstance<DocumentElement.Paragraph>()
        assertEquals(3, paragraphs.size)
        assertEquals("a", paragraphs[0].spans.joinToString("") { it.text })
    }

    @Test
    fun `trailing newline is a paragraph mark not an extra paragraph`() = runTest {
        assertEquals(listOf("a"), paragraphTexts(parse("a\n")))
        assertEquals(listOf("a", ""), paragraphTexts(parse("a\n\n")))
        assertEquals(listOf("a", "", "b"), paragraphTexts(parse("a\n\nb")))
    }

    @Test
    fun `empty file produces one empty paragraph`() = runTest {
        val result = parse("")
        assertEquals(listOf(""), paragraphTexts(result))
        assertEquals(1, result.content.filterIsInstance<DocumentElement.Paragraph>().size)
    }

    @Test
    fun `crlf lf and lone cr all split`() = runTest {
        val result = parser.parseWithReport(
            ByteArrayInputStream("a\r\nb\rc\nd".toByteArray())
        ).getOrThrow()
        assertEquals(listOf("a", "b", "c", "d"), paragraphTexts(result))
    }

    // endregion

    // region encodings

    @Test
    fun `utf-16 file decodes into correct paragraph text`() = runTest {
        val bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            "héllo\nwörld".toByteArray(Charset.forName("UTF-16LE"))
        val result = parser.parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
        assertEquals(listOf("héllo", "wörld"), paragraphTexts(result))
    }

    @Test
    fun `windows-1252 fallback emits info diagnostic`() = runTest {
        val bytes = byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        val result = parser.parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
        assertEquals(listOf("café"), paragraphTexts(result))
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.INFO && it.message.contains("Windows-1252")
            }
        )
    }

    // endregion

    // region binary rejection

    @Test
    fun `binary renamed txt returns error diagnostic and empty content`() = runTest {
        val bytes = ByteArray(300) { (it * 29 % 256).toByte() }
        val result = parser.parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.ERROR &&
                    it.message.contains("doesn't look like a text file")
            }
        )
        assertTrue(result.content.isEmpty())
        assertEquals(
            com.tosin.docprocessor.domain.document.CompatibilityLevel.UNSUPPORTED_WITH_WARNING,
            result.compatibility
        )
    }

    // endregion

    // region document shape

    @Test
    fun `parsed document has source format styles and section`() = runTest {
        val result = parse("hello")
        assertEquals(SourceFormat.TXT, result.document.sourceFormat)
        assertEquals(MimeTypes.PLAIN_TEXT, result.sourceMimeType)
        assertEquals(1, result.document.sections.size)
        assertTrue(result.document.sections[0].page.widthPoints != null)
        assertEquals("Normal", result.document.styles.defaultParagraphStyle.styleId)
        assertEquals(11.0, result.document.styles.defaultTextStyle.fontSizePoints!!, 0.001)
    }

    @Test
    fun `content projection matches document blocks`() = runTest {
        val result = parse("one\ntwo")
        val adapted = LegacyElementAdapter().adapt(result.document)
        assertEquals(result.content.size, adapted.size)
        assertEquals(2, result.content.size)
        // Adapter assigns random paragraph ids, so compare text not identity.
        val texts = { elements: List<DocumentElement> ->
            elements.filterIsInstance<DocumentElement.Paragraph>()
                .map { it.spans.joinToString("") { span -> span.text } }
        }
        assertEquals(texts(result.content), texts(adapted))
    }

    // endregion

    // region caps

    @Test
    fun `oversized lines are truncated with warning`() = runTest {
        val longLine = "x".repeat(PlainTextDocumentParser.MAX_LINE_CHARS + 10)
        val result = parse(longLine)
        assertEquals(PlainTextDocumentParser.MAX_LINE_CHARS, paragraphTexts(result)[0].length)
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("truncated")
            }
        )
    }

    // endregion

    // region round trip

    @Test
    fun `edited content round-trips through the text write path`() = runTest {
        val result = parse("first\nsecond\nthird")
        val edited = result.document.copy(
            blocks = result.document.blocks.mapIndexed { index, block ->
                if (index == 1 && block is BlockNode.Paragraph) {
                    block.copy(inlines = listOf(InlineNode.Text("SECOND")))
                } else block
            }
        )
        val out = java.io.ByteArrayOutputStream()
        // Mirrors DocumentRepositoryImpl's text/* write branch.
        out.writer(Charsets.UTF_8).apply {
            write(edited.blocks.joinToString("\n") { block ->
                when (block) {
                    is BlockNode.Paragraph ->
                        block.inlines.joinToString("") { inline ->
                            when (inline) {
                                is InlineNode.Text -> inline.text
                                is InlineNode.Span -> inline.children.joinToString("") { (it as? InlineNode.Text)?.text.orEmpty() }
                                else -> ""
                            }
                        }
                    else -> ""
                }
            })
            flush()
        }
        assertEquals("first\nSECOND\nthird", out.toString(Charsets.UTF_8))
    }

    // endregion
}
