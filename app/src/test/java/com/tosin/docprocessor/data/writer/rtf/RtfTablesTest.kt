package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the font/colour prepass ordering used by \fonttbl and \colortbl. */
class RtfTablesTest {

    private fun paragraph(vararg inlines: InlineNode) =
        BlockNode.Paragraph(inlines.toList())

    @Test
    fun `font color and prepass contracts are preserved`() {
        val empty = RtfTables().collect(ParsedDocument())
        assertEquals(listOf("Arial"), empty.fonts.keys.toList())
        assertEquals(0, empty.fonts["Arial"])
        assertTrue(empty.colors.isEmpty())

        val document = ParsedDocument(
            blocks = listOf(
                paragraph(
                    InlineNode.Text(
                        "a",
                        TextStyle(
                            fontAscii = "Courier",
                            color = "#ff0000",
                            underlineColor = "00ff00",
                            shading = Shading(fill = "#0000ff")
                        )
                    )
                ),
                paragraph(InlineNode.Text("b", TextStyle(fontAscii = "Times", color = "#FF0000")))
            )
        )
        val tables = RtfTables().collect(document)
        assertEquals(listOf("Courier", "Times"), tables.fonts.keys.toList())
        assertEquals(0, tables.fonts["Courier"])
        assertEquals(1, tables.fonts["Times"])
        assertEquals(listOf("#FF0000", "#00FF00", "#0000FF"), tables.colors)
        assertEquals(1, tables.colorId("#ff0000"))
        assertEquals(2, tables.colorId("#00ff00"))
        assertEquals(3, tables.colorId("#0000ff"))

        val blank = RtfTables().collect(ParsedDocument())
        assertEquals(0, blank.fontId(null))
        assertEquals(0, blank.fontId("   "))
        assertNull(blank.colorId(null))
        assertNull(blank.colorId(""))
        assertNull(blank.colorId("   "))
        assertNull(blank.colorId("auto"))
        assertNull(blank.colorId("#auto"))
        assertEquals(1, blank.colorId("#123456"))
    }
}
