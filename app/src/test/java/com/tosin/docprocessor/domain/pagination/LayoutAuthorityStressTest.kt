package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM layout gates for P4-T12/P5-T11: stable rich-derived page identity and
 * 10/100/1000-page stress. Device scroll/keystroke gates remain in the
 * `:benchmark` module.
 */
class LayoutAuthorityStressTest {

    private class StableIdentityPaginator(private val chunkSize: Int) : Paginator {
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> = data.content
            .filterIsInstance<DocumentElement>()
            .drop(startIndex)
            .chunked(chunkSize)
            .mapIndexed { index, chunk ->
                PageModel(
                    index = index,
                    dimensions = dimensions,
                    elements = chunk.map { element ->
                        PositionedElement(
                            elementId = element.id,
                            element = element,
                            pageIndex = index,
                            bounds = RectF(0f, 0f, 100f, 20f),
                            logicalElementId = element.id,
                            charStart = 0,
                            charEnd = (element as? DocumentElement.Paragraph)
                                ?.spans?.sumOf { it.text.length } ?: 0
                        )
                    }
                )
            }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            (data.content.size + chunkSize - 1) / chunkSize

        override fun clearCache() = Unit
    }

    private fun paragraph(id: String) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan("text"))
    )

    @Test
    fun `page identity follows content instead of page ordinal`() {
        val engine = DefaultLayoutEngine(StableIdentityPaginator(chunkSize = 1))
        val before = DocumentData(
            content = listOf(paragraph("a"), paragraph("b"), paragraph("c"), paragraph("d"))
        )
        val after = DocumentData(
            content = listOf(paragraph("x"), paragraph("a"), paragraph("b"), paragraph("c"), paragraph("d"))
        )

        val first = engine.paginate(before, PageDimensions.Default)
        val second = engine.paginate(after, PageDimensions.Default)

        val pageStartingWithB = first.pages.first { page ->
            page.elements.firstOrNull()?.elementId == "b"
        }
        val repaginatedB = second.pages.first { page ->
            page.elements.firstOrNull()?.elementId == "b"
        }
        assertEquals(pageStartingWithB.stableKey, repaginatedB.stableKey)
        assertTrue(second.pages.size > first.pages.size)
    }

    @Test
    fun `ten hundred and thousand page layouts stay within gate`() {
        val gates = listOf(
            Triple(10, 400, 2_000L),
            Triple(100, 4_000, 5_000L),
            Triple(1_000, 40_000, 25_000L)
        )
        gates.forEach { (expectedPages, elements, ceilingMs) ->
            val data = DocumentData(
                content = (0 until elements).map { paragraph("p$it") }
            )
            val engine = DefaultLayoutEngine(StableIdentityPaginator(chunkSize = 40))
            // Warm the JVM path so class loading/JIT variance is not charged to the gate.
            repeat(2) { engine.paginate(data, PageDimensions.Default) }

            val start = System.nanoTime()
            val snapshot = engine.paginate(data, PageDimensions.Default)
            val elapsed = (System.nanoTime() - start) / 1_000_000
            println(
                "GATE layout pages=$expectedPages elements=$elements elapsedMs=$elapsed ceilingMs=$ceilingMs"
            )
            assertEquals(expectedPages, snapshot.pages.size)
            assertTrue(
                "layout of $expectedPages pages took ${elapsed}ms (gate ${ceilingMs}ms)",
                elapsed < ceilingMs
            )
        }
    }
}
