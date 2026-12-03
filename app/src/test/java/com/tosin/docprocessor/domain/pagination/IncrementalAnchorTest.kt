package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * P4-T12 / P5-T11: suffix repagination must anchor on the page that actually
 * gains or loses content so unaffected prefix pages stay reusable across
 * insertions and deletions.
 */
class IncrementalAnchorTest {

    private fun paragraph(id: String, text: String = "t") = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text))
    )

    private fun page(index: Int, vararg elementIds: String) = PageModel(
        index = index,
        dimensions = PageDimensions.Default,
        elements = elementIds.map { id ->
            PositionedElement(
                elementId = id,
                element = paragraph(id),
                pageIndex = index,
                bounds = RectF(0f, 0f, 100f, 20f),
                logicalElementId = id,
                charStart = 0,
                charEnd = 1
            )
        }
    )

    private fun data(vararg elements: DocumentElement) = DocumentData(content = elements.toList())

    @Test
    fun `insertion anchors on the page containing the shifted old element`() {
        val before = data(paragraph("a"), paragraph("b"), paragraph("c"), paragraph("d"))
        val after = data(paragraph("a"), paragraph("x"), paragraph("b"), paragraph("c"), paragraph("d"))
        val pages = listOf(page(0, "a", "b"), page(1, "c", "d"))

        // Divergence is index 1; old element "b" lives on page 0.
        assertEquals(0, affectedPageIndexForEdit(pages, before, after))
    }

    @Test
    fun `deletion anchors on the page that loses the element`() {
        val before = data(paragraph("a"), paragraph("b"), paragraph("c"), paragraph("d"))
        val after = data(paragraph("a"), paragraph("c"), paragraph("d"))
        val pages = listOf(page(0, "a", "b"), page(1, "c", "d"))

        // "b" was deleted from page 0 even though "c" now sits at the
        // divergence index — anchoring on "c"'s page would reuse a stale page.
        assertEquals(0, affectedPageIndexForEdit(pages, before, after))
    }

    @Test
    fun `tail append anchors on the last page`() {
        val before = data(paragraph("a"), paragraph("b"))
        val after = data(paragraph("a"), paragraph("b"), paragraph("c"))
        val pages = listOf(page(0, "a"), page(1, "b"))

        assertEquals(1, affectedPageIndexForEdit(pages, before, after))
    }

    @Test
    fun `prepend anchors on the first page and start index covers the new block`() {
        val before = data(paragraph("a"), paragraph("b"))
        val after = data(paragraph("x"), paragraph("a"), paragraph("b"))
        val pages = listOf(page(0, "a"), page(1, "b"))

        assertEquals(0, affectedPageIndexForEdit(pages, before, after))
        val start = suffixStartIndex(pages[0], after, changedElementIndex = 0)
        assertEquals(0, start)
    }

    @Test
    fun `suffix start uses the page's first surviving element when it precedes the edit`() {
        val after = data(paragraph("a"), paragraph("x"), paragraph("b"), paragraph("c"))
        val affected = page(0, "a", "b")

        // Page start ("a" at 0) precedes the inserted block index (1).
        assertEquals(0, suffixStartIndex(affected, after, changedElementIndex = 1))
    }

    @Test
    fun `suffix start pulls back to changed index when inserted blocks precede page survivors`() {
        val after = data(paragraph("x"), paragraph("a"), paragraph("b"))
        val affected = page(0, "a", "b")

        // "x" at index 0 must be repaginated even though "a" sits at index 1.
        assertEquals(0, suffixStartIndex(affected, after, changedElementIndex = 0))
    }

    @Test
    fun `no divergence or empty pages yield no anchor`() {
        val same = data(paragraph("a"))
        assertNull(affectedPageIndexForEdit(emptyList(), same, same))
        assertNull(
            affectedPageIndexForEdit(
                listOf(page(0, "a")),
                same,
                same
            )
        )
    }
}
