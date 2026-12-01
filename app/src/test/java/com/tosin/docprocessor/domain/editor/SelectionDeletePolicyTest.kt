package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionDeletePolicyTest {

    private fun para(id: String, text: String, bold: Boolean = false) =
        DocumentElement.Paragraph(
            id = id,
            spans = listOf(TextSpan(text, isBold = bold))
        )

    private fun spansOf(element: DocumentElement): String =
        (element as DocumentElement.Paragraph).spans.joinToString("") { it.text }

    @Test
    fun `null and collapsed selections are empty`() {
        val elements = listOf(para("p", "hi"))
        assertEquals(
            SelectionDeletePolicy.DeleteResult.EmptySelection,
            SelectionDeletePolicy.delete(elements, null)
        )
        assertEquals(
            SelectionDeletePolicy.DeleteResult.EmptySelection,
            SelectionDeletePolicy.delete(elements, DocumentSelection.Range("p", 1, 1))
        )
    }

    @Test
    fun `single block deletion trims range and keeps block`() {
        val elements = listOf(para("p", "hello world"))
        val result = SelectionDeletePolicy.delete(
            elements, DocumentSelection.Range("p", 0, 6)
        ) as SelectionDeletePolicy.DeleteResult.Success
        assertEquals(1, result.elements.size)
        assertEquals("world", spansOf(result.elements[0]))
        assertEquals("p" to 0, result.caretElementId to result.caretOffset)
    }

    @Test
    fun `single block full deletion leaves empty paragraph`() {
        val elements = listOf(para("p", "bye"))
        val result = SelectionDeletePolicy.delete(
            elements, DocumentSelection.Range("p", 0, 3)
        ) as SelectionDeletePolicy.DeleteResult.Success
        assertEquals(1, result.elements.size)
        assertEquals("", spansOf(result.elements[0]))
    }

    @Test
    fun `deletion preserves style boundaries`() {
        val elements = listOf(
            DocumentElement.Paragraph(
                id = "p",
                spans = listOf(
                    TextSpan("bold", isBold = true),
                    TextSpan("plain")
                )
            )
        )
        // Delete "ldpl" → leaves "bo" (bold) + "ain" (plain)
        val result = SelectionDeletePolicy.delete(
            elements, DocumentSelection.Range("p", 2, 6)
        ) as SelectionDeletePolicy.DeleteResult.Success
        val spans = (result.elements[0] as DocumentElement.Paragraph).spans
        assertEquals("boain", spans.joinToString("") { it.text })
        assertTrue(spans.first().isBold)
        assertTrue(!spans.last().isBold)
    }

    @Test
    fun `multi block deletion merges edges and drops covered blocks`() {
        val p1 = para("p1", "abc")
        val p2 = para("p2", "def")
        val p3 = para("p3", "ghi")
        val elements = listOf(p1, p2, p3)
        // Select "bc" + all of p2 + "g" → survivors "a" + "hi" merge.
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 1, 3),
                DocumentSelection.Range("p2", 0, 3),
                DocumentSelection.Range("p3", 0, 1)
            )
        )
        val result = SelectionDeletePolicy.delete(elements, sel)
                as SelectionDeletePolicy.DeleteResult.Success
        assertEquals(1, result.elements.size)
        val merged = result.elements[0] as DocumentElement.Paragraph
        assertEquals("ahi", spansOf(merged))
        assertEquals(merged.id, result.caretElementId)
        assertEquals(1, result.caretOffset)
    }

    @Test
    fun `multi block deletion removes covered image`() {
        val elements = listOf(
            para("p1", "aa"),
            DocumentElement.Image(id = "img", sourceUri = "x", altText = "pic"),
            para("p2", "bb")
        )
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 0, 2),
                DocumentSelection.Range("p2", 0, 2)
            )
        )
        val result = SelectionDeletePolicy.delete(elements, sel)
                as SelectionDeletePolicy.DeleteResult.Success
        // Both paragraphs fully covered → removed with the image; the guard
        // leaves a single empty editable paragraph.
        assertEquals(1, result.elements.size)
        assertTrue(result.elements[0] is DocumentElement.Paragraph)
        assertTrue(result.elements.none { it.id == "img" })
    }

    @Test
    fun `select all deletes everything but leaves editable paragraph`() {
        val elements = listOf(
            para("p1", "one"),
            para("p2", "two")
        )
        val sel = SelectionGranularityPolicy.all(elements)!!
        val result = SelectionDeletePolicy.delete(elements, sel)
                as SelectionDeletePolicy.DeleteResult.Success
        assertEquals(1, result.elements.size)
        assertTrue(result.elements[0] is DocumentElement.Paragraph)
        assertEquals("", spansOf(result.elements[0]))
    }

    @Test
    fun `unselected blocks outside span are preserved`() {
        val before = para("before", "keep me")
        val p1 = para("p1", "abc")
        val middle = para("mid", "untouched")
        val p2 = para("p2", "def")
        val after = para("after", "keep too")
        // Selection only covers p1 and p2 — "mid" sits between them in the
        // element list but is NOT part of the selection, so it survives.
        val elements = listOf(before, p1, middle, p2, after)
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("p1", 1, 3),
                DocumentSelection.Range("p2", 0, 1)
            )
        )
        val result = SelectionDeletePolicy.delete(elements, sel)
                as SelectionDeletePolicy.DeleteResult.Success
        assertTrue(result.elements.any { it.id == "before" })
        assertTrue(result.elements.any { it.id == "after" })
        assertTrue(result.elements.any { it.id == "mid" })
        assertEquals("a", spansOf(result.elements.first { it.id == "p1" }))
        assertEquals("ef", spansOf(result.elements.first { it.id == "p2" }))
    }

    @Test
    fun `heading participates in multi block merge`() {
        val h = DocumentElement.SectionHeader(id = "h", text = "Title", level = 1)
        val p = para("p", "body text")
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("h", 2, 5, DocumentSelection.Kind.HEADING_TEXT),
                DocumentSelection.Range("p", 0, 4)
            )
        )
        val result = SelectionDeletePolicy.delete(listOf(h, p), sel)
                as SelectionDeletePolicy.DeleteResult.Success
        assertEquals(1, result.elements.size)
        // Heading survivor "Ti" merges with paragraph survivor " text".
        val merged = result.elements[0]
        val text = when (merged) {
            is DocumentElement.SectionHeader -> merged.text
            is DocumentElement.Paragraph -> spansOf(merged)
            else -> ""
        }
        assertEquals("Ti text", text)
    }
}
