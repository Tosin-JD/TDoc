package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SelectionCatalog is the pure-Kotlin surface list consumed by gestures. */
class SelectionCatalogTest {

    private val elements = listOf(
        DocumentElement.Paragraph("p1", listOf(TextSpan("Hello world"))),
        DocumentElement.Table("t1", rows = listOf(listOf("a", "b"))),
        DocumentElement.SectionHeader("h1", "Heading", level = 2),
        DocumentElement.Paragraph("p2", listOf(TextSpan("Second")))
    )

    private val catalog = SelectionCatalog.fromElements(elements)

    @Test
    fun `catalog preserves document order and content`() {
        assertEquals(listOf("p1", "t1", "h1", "p2"), catalog.entries.map { it.elementId })
        assertEquals(3, catalog.textBlocks().size) // p1,h1,p2 are text; t1 is not
        val blocks = catalog.textBlocks()
        assertEquals(listOf("p1", "h1", "p2"), blocks.map { it.elementId })
        assertEquals(11, blocks[0].length)
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, blocks[1].kind)
    }

    @Test
    fun `word selection uses catalog text and kind`() {
        val word = catalog.word("p1", 1)
        assertEquals(DocumentSelection.Range("p1", 0, 5, DocumentSelection.Kind.PARAGRAPH_TEXT), word)
        val heading = catalog.word("h1", 2)
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, heading?.kind)
    }

    @Test
    fun `non-text and unknown elements have no word`() {
        assertNull(catalog.word("t1", 0))
        assertNull(catalog.word("missing", 0))
        assertEquals(-1, catalog.indexOf("missing"))
    }

    @Test
    fun `order map covers every projected element`() {
        val order = catalog.orderMap()
        assertEquals(0, order["p1"])
        assertEquals(2, order["h1"])
        assertEquals(3, order["p2"])
    }

    @Test
    fun `empty elements produce an empty catalog`() {
        val empty = SelectionCatalog.fromElements(emptyList())
        assertTrue(empty.textBlocks().isEmpty())
        assertEquals(-1, empty.indexOf("x"))
        assertFalse(empty.orderMap().containsKey("x"))
    }
}
