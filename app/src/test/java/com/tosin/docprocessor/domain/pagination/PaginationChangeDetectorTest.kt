package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Test

class PaginationChangeDetectorTest {

    private fun paragraph(id: String, text: String) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text))
    )

    @Test
    fun `identical documents report no change`() {
        val data = DocumentData(content = listOf(paragraph("a", "A"), paragraph("b", "B")))

        assertEquals(
            PaginationChangeKind.NO_CHANGE,
            PaginationChangeDetector.detect(data, data.copy()).kind
        )
    }

    @Test
    fun `same size edit reports tail change at first difference`() {
        val before = DocumentData(content = listOf(paragraph("a", "A"), paragraph("b", "B")))
        val after = DocumentData(content = listOf(paragraph("a", "A"), paragraph("b", "B2")))

        val change = PaginationChangeDetector.detect(before, after)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(1, change.changedIndex)
    }

    @Test
    fun `insert reports tail change at the divergence index`() {
        val before = DocumentData(content = listOf(paragraph("a", "A")))
        val after = DocumentData(content = listOf(paragraph("a", "A"), paragraph("b", "B")))

        val change = PaginationChangeDetector.detect(before, after)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(1, change.changedIndex)
    }

    @Test
    fun `delete reports tail change at the divergence index`() {
        val before = DocumentData(content = listOf(paragraph("a", "A"), paragraph("b", "B")))
        val after = DocumentData(content = listOf(paragraph("a", "A")))

        val change = PaginationChangeDetector.detect(before, after)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(1, change.changedIndex)
    }

    @Test
    fun `prepend reports tail change at index zero`() {
        val before = DocumentData(content = listOf(paragraph("a", "A")))
        val after = DocumentData(content = listOf(paragraph("x", "X"), paragraph("a", "A")))

        val change = PaginationChangeDetector.detect(before, after)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(0, change.changedIndex)
    }

    @Test
    fun `section property change forces full invalidation`() {
        val before = DocumentData(
            content = listOf(
                DocumentElement.Section(properties = SectionProperties(sectionIndex = 0, source = "test")),
                paragraph("a", "A")
            )
        )
        val after = DocumentData(
            content = listOf(
                DocumentElement.Section(
                    properties = SectionProperties(sectionIndex = 0, source = "test", pageWidth = 7200)
                ),
                paragraph("a", "A")
            )
        )

        assertEquals(
            PaginationChangeKind.FULL_INVALIDATE,
            PaginationChangeDetector.detect(before, after).kind
        )
    }

    @Test
    fun `missing previous snapshot forces full invalidation`() {
        val current = DocumentData(content = listOf(paragraph("a", "A")))

        assertEquals(
            PaginationChangeKind.FULL_INVALIDATE,
            PaginationChangeDetector.detect(null, current).kind
        )
    }
}
