package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the stateful contract between `content()` and `styles()` that
 * `OdtPackageBuilder` relies on, including the intentionally preserved quirks.
 */
class OdtXmlSerializerContractTest {

    @Test
    fun `styles reuses text styles registered while emitting content`() {
        val serializer = OdtXmlSerializer()
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(InlineNode.Text("bold", style = TextStyle(bold = true)))
                )
            )
        )

        serializer.content(document, emptyMap())
        val stylesXml = serializer.styles(document)

        assertTrue(stylesXml.contains("TDocText1"))
        assertTrue(stylesXml.contains("""fo:font-weight="bold""""))
    }

    @Test
    fun `section break style names survive a second content call`() {
        val serializer = OdtXmlSerializer()
        val document = ParsedDocument(
            blocks = listOf(BlockNode.SectionBreak(SectionStyle(masterPageName = "First")))
        )

        val first = serializer.content(document, emptyMap())
        val second = serializer.content(document, emptyMap())

        // The name map is not cleared, so the same name is reused; its
        // definition is cleared and never re-registered — a preserved quirk.
        assertTrue(first.contains("TDocSectionBreak1"))
        assertTrue(second.contains("TDocSectionBreak1"))
        assertTrue(
            first.contains("""<style:style style:name="TDocSectionBreak1"""")
        )
        assertTrue(
            !second.contains("""<style:style style:name="TDocSectionBreak1"""")
        )
    }

    @Test
    fun `table warnings are exposed through issues after content`() {
        val serializer = OdtXmlSerializer()
        val document = ParsedDocument(
            blocks = listOf(
                BlockNode.Table(
                    style = TableStyle(
                        insideBorders = CellBorders(top = Border(style = "solid", widthPoints = 1.0))
                    ),
                    rows = emptyList()
                )
            )
        )

        serializer.content(document, emptyMap())

        assertTrue(serializer.issues.any { it.code == "TABLE_INSIDE_BORDERS_UNSUPPORTED" })
    }

    @Test
    fun `default settings produce no settings xml`() {
        assertNull(OdtXmlSerializer().settings(ParsedDocument(blocks = emptyList())))
    }
}
