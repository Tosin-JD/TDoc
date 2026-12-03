package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.RichTableCell
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpanCodecTest {

    @Test
    fun `encode and decode round-trips rich spans and table fragments`() {
        val table = DocumentElement.Table(
            id = "tbl-1",
            rows = listOf(listOf("Bold", "Plain")),
            richRows = listOf(
                listOf(
                    RichTableCell(
                        spans = listOf(TextSpan(text = "Bold", isBold = true))
                    ),
                    RichTableCell(
                        spans = listOf(TextSpan(text = "Plain", isItalic = true))
                    )
                )
            )
        )
        val selection = DocumentSelection.Range(
            elementId = "tbl-1",
            start = 0,
            end = 1,
            kind = DocumentSelection.Kind.TABLE
        )

        val payload = SelectionSerializer.serialize(listOf(table), selection)
        assertNotNull(payload)
        payload!!

        assertEquals("Bold\tPlain", payload.plainText)
        assertTrue(payload.html.contains("<table><tbody><tr><td>"))
        assertTrue(payload.html.contains("Bold"))

        val decoded = SpanCodec.decode(SpanCodec.encode(payload))
        assertNotNull(decoded)
        decoded!!
        assertEquals("Bold\tPlain", decoded.plainText)
        assertEquals(1, decoded.blocks.size)
        val block = decoded.blocks.single()
        assertEquals(DocumentSelection.Kind.TABLE, block.kind)
        val rows = block.tableRows
        assertNotNull(rows)
        assertEquals(1, rows!!.size)
        assertEquals(2, rows[0].size)
        assertTrue(rows[0][0].paragraphs.single().single().isBold)
        assertTrue(rows[0][1].paragraphs.single().single().isItalic)
    }

    @Test
    fun `decode returns null for malformed payloads`() {
        assertNull(SpanCodec.decode(null))
        assertNull(SpanCodec.decode(""))
        assertNull(SpanCodec.decode("{not json"))
        assertNull(SpanCodec.decode("""{"v":99,"blocks":[]}"""))
        assertNull(SpanCodec.decode("""{"v":1,"blocks":[]}"""))
    }
}
