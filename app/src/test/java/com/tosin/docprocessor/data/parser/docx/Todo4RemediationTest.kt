package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.data.parser.docx.resolve.DocxBorderProperties
import com.tosin.docprocessor.data.parser.internal.models.CommentInfo
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.pagination.PrintContentFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class Todo4RemediationTest {

    @Test
    fun `T-08 border space is parsed in points per ECMA-376 ST_PointMeasure`() {
        val xml = """
            <w:pBdr xmlns:w="${Ns.W}">
                <w:top w:val="single" w:sz="8" w:space="4" w:color="000000"/>
            </w:pBdr>
        """.trimIndent()
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
        val borders = DocxBorderProperties.parseCellBorders(doc.documentElement)
        assertEquals(4.0, borders.top?.space ?: 0.0, 0.001)
    }

    @Test
    fun `F-03 PrintContentFilter includes comments only when includeComments is true`() {
        val commentEl = DocumentElement.Comment(
            id = "c1",
            info = CommentInfo(id = "1", author = "Alice", text = "Check this")
        )
        val paraEl = DocumentElement.Paragraph(id = "p1", spans = emptyList())
        val data = DocumentData(
            filename = "Test",
            content = listOf(paraEl, commentEl)
        )
        val filter = PrintContentFilter()

        val defaultBody = filter.bodyOf(data, 0)
        assertFalse(defaultBody.any { it is DocumentElement.Comment })

        val reviewBody = filter.bodyOf(data, 0, includeComments = true)
        assertTrue(reviewBody.any { it is DocumentElement.Comment })
    }

    @Test
    fun `E-03 OpcPackage parseLazy loads only requested parts`() {
        val loaded = mutableSetOf<String>()
        val parts = mapOf(
            "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>""".toByteArray(),
            "_rels/.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"/>""".toByteArray(),
            "word/media/huge.png" to byteArrayOf(1, 2, 3, 4)
        )
        val diagnostics = DiagnosticsCollector()
        val opc = OpcPackage.parseLazy(
            entryNames = parts.keys,
            loader = { name ->
                loaded += name
                parts[name]
            },
            diagnostics = diagnostics
        )

        assertFalse("word/media/huge.png" in loaded)
        assertNotNull(opc.part("word/media/huge.png"))
        assertTrue("word/media/huge.png" in loaded)
    }
}
