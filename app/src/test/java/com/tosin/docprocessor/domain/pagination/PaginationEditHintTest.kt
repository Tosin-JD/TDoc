package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Test

/** TODO2 Phase 4: editIndex is used as an incremental pagination hint. */
class PaginationEditHintTest {

    private fun data(vararg elements: DocumentElement) = DocumentData(content = elements.toList())

    private fun paragraphs(vararg texts: String) = texts.map {
        DocumentElement.Paragraph(spans = listOf(TextSpan(it)))
    }.toTypedArray()

    @Test
    fun `valid edit hint is preserved as the tail change index`() {
        val original = paragraphs("a", "b", "c")
        val before = data(*original)
        val after = data(
            original[0], original[1],
            original[2].copy(spans = listOf(TextSpan("edited")))
        )

        val change = PaginationChangeDetector.detect(before, after, changedElementIndex = 2)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(2, change.changedIndex)
    }

    @Test
    fun `stale edit hint falls back to the content diff`() {
        val original = paragraphs("a", "b", "c")
        val before = data(*original)
        val after = data(
            original[0].copy(spans = listOf(TextSpan("edited"))),
            original[1], original[2]
        )

        val change = PaginationChangeDetector.detect(before, after, changedElementIndex = 2)

        assertEquals(PaginationChangeKind.TAIL_CHANGE, change.kind)
        assertEquals(0, change.changedIndex)
    }

    @Test
    fun `unchanged content is still a no-op with a hint`() {
        val document = data(*paragraphs("a", "b"))

        val change = PaginationChangeDetector.detect(document, document, changedElementIndex = 1)

        assertEquals(PaginationChangeKind.NO_CHANGE, change.kind)
    }
}
