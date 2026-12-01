package com.tosin.docprocessor.data.parser.pdf

import com.tosin.docprocessor.data.parser.exception.EncryptedDocumentException
import com.tosin.docprocessor.data.parser.exception.ParseException
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Pure-JVM coverage of [PdfDocumentParser] using a fake [PdfPageRenderer];
 * real `PdfRenderer` behaviour is covered by the androidTest suite.
 */
class PdfDocumentParserTest {

    private val pdfBytes = "%PDF-1.7\n%fake body\n%%EOF".toByteArray()

    private class FakeRenderer(
        override val pageCount: Int,
        private val sizes: List<Pair<Double, Double>> = emptyList(),
        private val pngBytes: Int = 32,
        private val failingPages: Set<Int> = emptySet()
    ) : PdfPageRenderer {
        var closed = false

        override fun pageSizePoints(index: Int): Pair<Double, Double> =
            sizes.getOrElse(index) { 612.0 to 792.0 }

        override fun renderPagePng(index: Int, maxDimensionPx: Int): ByteArray {
            if (index in failingPages) throw PdfParseException("page $index failed")
            return ByteArray(pngBytes) { (it % 251).toByte() }
        }

        override fun close() {
            closed = true
        }
    }

    private fun parserFor(
        renderer: PdfPageRenderer,
        maxPages: Int = PdfDocumentParser.MAX_PDF_PAGES,
        maxTotalPngBytes: Long = PdfDocumentParser.MAX_TOTAL_PNG_BYTES
    ) = PdfDocumentParser(
        rendererFactory = { renderer },
        maxPages = maxPages,
        maxTotalPngBytes = maxTotalPngBytes
    )

    @Test
    fun `three page pdf produces ordered page images and metadata`() {
        val renderer = FakeRenderer(pageCount = 3)
        val result = parserFor(renderer).parsePdf(pdfBytes)

        assertTrue(result.readOnly)
        assertEquals(SourceFormat.PDF, result.document.sourceFormat)
        assertEquals(3, result.document.metadata.pages)

        val figures = result.document.blocks.filterIsInstance<BlockNode.Figure>()
        assertEquals(3, figures.size)
        assertEquals(listOf("pdf-page-1", "pdf-page-2", "pdf-page-3"), figures.map { it.resourceId })
        assertEquals(listOf("pdf-page-1", "pdf-page-2", "pdf-page-3"), result.document.resources.keys.toList())
        assertEquals("image/png", result.document.resources.getValue("pdf-page-1").mimeType)

        val images = result.content.filterIsInstance<DocumentElement.Image>()
        assertEquals(3, images.size)
        assertEquals(listOf("pdf-page-1", "pdf-page-2", "pdf-page-3"), images.map { it.sourceUri })
        assertEquals("PDF page 2 of 3", images[1].altText)

        assertTrue(renderer.closed)
        assertTrue(result.diagnostics.none { it.severity == ParseDiagnostic.Severity.ERROR })
    }

    @Test
    fun `page size points are carried into figure frame style`() {
        val renderer = FakeRenderer(
            pageCount = 1,
            sizes = listOf(841.89 to 595.28) // A4 landscape in points
        )
        val result = parserFor(renderer).parsePdf(pdfBytes)

        val figure = result.document.blocks.filterIsInstance<BlockNode.Figure>().single()
        assertEquals(841.89, figure.frameStyle.widthPoints!!, 0.001)
        assertEquals(595.28, figure.frameStyle.heightPoints!!, 0.001)
    }

    @Test
    fun `encrypted pdf surfaces typed exception`() {
        val parser = PdfDocumentParser(
            rendererFactory = {
                throw EncryptedDocumentException("This PDF is password-protected and cannot be opened")
            }
        )
        val error = assertThrows(EncryptedDocumentException::class.java) {
            parser.parsePdf(pdfBytes)
        }
        assertTrue(error.message!!.contains("password-protected"))
    }

    @Test
    fun `non pdf bytes are rejected before rendering`() {
        val parser = parserFor(FakeRenderer(pageCount = 1))
        assertThrows(ParseException::class.java) {
            parser.parsePdf("definitely not a pdf".toByteArray())
        }
    }

    @Test
    fun `page count beyond cap is truncated with warning`() {
        val renderer = FakeRenderer(pageCount = 5)
        val result = parserFor(renderer, maxPages = 2).parsePdf(pdfBytes)

        assertEquals(2, result.document.blocks.filterIsInstance<BlockNode.Figure>().size)
        assertEquals(5, result.document.metadata.pages)
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("only the first 2")
            }
        )
    }

    @Test
    fun `rendered byte cap stops pagination with warning`() {
        val renderer = FakeRenderer(pageCount = 10, pngBytes = 100)
        val result = parserFor(renderer, maxTotalPngBytes = 250).parsePdf(pdfBytes)

        // 100-byte pages: pages 1-2 fit (200), page 3 would exceed 250.
        assertEquals(2, result.document.blocks.filterIsInstance<BlockNode.Figure>().size)
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("size limit")
            }
        )
    }

    @Test
    fun `single failing page is skipped with warning`() {
        val renderer = FakeRenderer(pageCount = 3, failingPages = setOf(1))
        val result = parserFor(renderer).parsePdf(pdfBytes)

        val figures = result.document.blocks.filterIsInstance<BlockNode.Figure>()
        assertEquals(listOf("pdf-page-1", "pdf-page-3"), figures.map { it.resourceId })
        assertTrue(
            result.diagnostics.any {
                it.severity == ParseDiagnostic.Severity.WARNING && it.message.contains("Page 2")
            }
        )
    }

    @Test
    fun `all pages failing is a parse error`() {
        val renderer = FakeRenderer(pageCount = 2, failingPages = setOf(0, 1))
        val parser = parserFor(renderer)
        assertThrows(ParseException::class.java) { parser.parsePdf(pdfBytes) }
        assertTrue(renderer.closed)
    }

    @Test
    fun `empty pdf is rejected`() {
        val renderer = FakeRenderer(pageCount = 0)
        assertThrows(ParseException::class.java) { parserFor(renderer).parsePdf(pdfBytes) }
    }
}
