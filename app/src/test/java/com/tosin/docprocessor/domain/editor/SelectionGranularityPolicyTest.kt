package com.tosin.docprocessor.domain.editor

import android.graphics.RectF
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionGranularityPolicyTest {

    private fun para(id: String, text: String) =
        DocumentElement.Paragraph(id = id, spans = listOf(TextSpan(text)))

    private fun heading(id: String, text: String, level: Int = 1) =
        DocumentElement.SectionHeader(id = id, text = text, level = level)

    @Test
    fun `word selects whole word around caret`() {
        val elements = listOf(para("p1", "hello brave world"))
        val sel = SelectionGranularityPolicy.word(elements, "p1", 8)
        assertEquals(DocumentSelection.Range("p1", 6, 11), sel)
    }

    @Test
    fun `word returns null for unknown element or punctuation`() {
        val elements = listOf(para("p1", "hello"))
        assertNull(SelectionGranularityPolicy.word(elements, "nope", 0))
        assertNull(SelectionGranularityPolicy.word(listOf(para("e", "")), "e", 0))
    }

    @Test
    fun `sentence selects sentence range`() {
        val elements = listOf(para("p1", "One. Two."))
        val sel = SelectionGranularityPolicy.sentence(elements, "p1", 1)
        assertEquals(DocumentSelection.Range("p1", 0, 4), sel)
    }

    @Test
    fun `paragraph selects full block including heading`() {
        val elements = listOf(
            para("p1", "body"),
            heading("h1", "Title", level = 2)
        )
        assertEquals(
            DocumentSelection.Range("p1", 0, 4),
            SelectionGranularityPolicy.paragraph(elements, "p1")
        )
        assertEquals(
            DocumentSelection.Range("h1", 0, 5, DocumentSelection.Kind.HEADING_TEXT),
            SelectionGranularityPolicy.paragraph(elements, "h1")
        )
    }

    @Test
    fun `all selects every text-bearing element in order`() {
        val elements = listOf(
            para("p1", "first"),
            DocumentElement.Table(id = "t1", rows = listOf(listOf("a"))),
            heading("h1", "Head"),
            para("p2", "second")
        )
        val sel = SelectionGranularityPolicy.all(elements)
        assertTrue(sel is DocumentSelection.Parts)
        val parts = (sel as DocumentSelection.Parts).parts
        assertEquals(listOf("p1", "h1", "p2"), parts.map { it.elementId })
        assertEquals(0, parts[0].start)
        assertEquals(5, parts[0].end)
    }

    @Test
    fun `all selects full paragraph and heading content while skipping empty and non-text blocks`() {
        val elements = listOf(
            para("p1", "First"),
            para("empty", ""),
            DocumentElement.Table(id = "table", rows = listOf(listOf("cell"))),
            heading("h1", "Heading"),
            para("p2", "Last")
        )

        val selection = SelectionGranularityPolicy.all(elements) as DocumentSelection.Parts

        assertEquals(
            listOf(
                DocumentSelection.Range("p1", 0, 5),
                DocumentSelection.Range("h1", 0, 7, DocumentSelection.Kind.HEADING_TEXT),
                DocumentSelection.Range("p2", 0, 4)
            ),
            selection.parts
        )
    }

    @Test
    fun `all collapses to Range for single block`() {
        val elements = listOf(para("p1", "only"))
        assertEquals(DocumentSelection.Range("p1", 0, 4), SelectionGranularityPolicy.all(elements))
    }

    @Test
    fun `page selects positioned body text via logical ids`() {
        val p1 = para("p1", "page one text")
        val p2 = para("p2", "page two text")
        val page = PageModel(
            index = 0,
            dimensions = PageDimensions.Default,
            elements = listOf(
                PositionedElement(
                    elementId = "frag1", element = p1, pageIndex = 0,
                    bounds = RectF(0f, 0f, 10f, 10f),
                    logicalElementId = "p1", fragmentIndex = 0,
                    charStart = 0, charEnd = 8
                ),
                PositionedElement(
                    elementId = "frag2", element = p2, pageIndex = 0,
                    bounds = RectF(0f, 10f, 10f, 20f),
                    logicalElementId = "p2", fragmentIndex = 0,
                    charStart = 0, charEnd = 13
                )
            )
        )
        val sel = SelectionGranularityPolicy.page(page, listOf(p1, p2))
        assertTrue(sel is DocumentSelection.Parts)
        val parts = (sel as DocumentSelection.Parts).parts
        assertEquals(listOf("p1", "p2"), parts.map { it.elementId })
        assertEquals(DocumentSelection.Range("p1", 0, 8), parts[0])
        assertEquals(DocumentSelection.Range("p2", 0, 13), parts[1])
    }

    @Test
    fun `page merges fragments of one logical element`() {
        val p1 = para("p1", "split across pages text")
        val page = PageModel(
            index = 1,
            dimensions = PageDimensions.Default,
            elements = listOf(
                PositionedElement(
                    elementId = "f0", element = p1, pageIndex = 1,
                    bounds = RectF(0f, 0f, 10f, 10f),
                    logicalElementId = "p1", fragmentIndex = 0,
                    isFragment = true, charStart = 6, charEnd = 12
                ),
                PositionedElement(
                    elementId = "f1", element = p1, pageIndex = 1,
                    bounds = RectF(0f, 10f, 10f, 20f),
                    logicalElementId = "p1", fragmentIndex = 1,
                    isFragment = true, charStart = 12, charEnd = 15
                )
            )
        )
        val sel = SelectionGranularityPolicy.page(page, listOf(p1))
        assertEquals(DocumentSelection.Range("p1", 6, 15), sel)
    }

    @Test
    fun `expand word uses selection anchor`() {
        val elements = listOf(para("p1", "hello world"))
        val sel = SelectionGranularityPolicy.expand(
            elements, DocumentSelection.Range("p1", 8, 8), null,
            SelectionGranularityPolicy.Granularity.WORD
        )
        assertEquals(DocumentSelection.Range("p1", 6, 11), sel)
    }

    @Test
    fun `expand all ignores selection`() {
        val elements = listOf(para("p1", "a"), para("p2", "b"))
        val sel = SelectionGranularityPolicy.expand(
            elements, null, "p1", SelectionGranularityPolicy.Granularity.ALL
        )
        assertTrue(sel is DocumentSelection.Parts)
    }

    @Test
    fun `expand page returns null without page`() {
        assertNull(
            SelectionGranularityPolicy.expand(
                listOf(para("p1", "x")), null, "p1",
                SelectionGranularityPolicy.Granularity.PAGE
            )
        )
    }
}
