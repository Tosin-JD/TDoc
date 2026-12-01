package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.testing.LargeDocumentFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LargeDocumentPaginationStressTest {

    /** Counting fake: correctness under load without Android measurement. */
    private class ChunkingPaginator(private val chunkSize: Int = 40) : Paginator {
        var calls = 0
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            calls++
            val body = data.content.drop(startIndex)
            if (body.isEmpty()) return listOf(PageModel(0, dimensions, emptyList()))
            return body.chunked(chunkSize).mapIndexed { index, _ ->
                PageModel(index, dimensions, emptyList())
            }
        }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            (data.content.size + chunkSize - 1) / chunkSize

        override fun clearCache() = Unit
    }

    private class CountingIncremental(
        private val paginator: Paginator
    ) : IncrementalLayoutOps {
        var calls = 0
        override fun incrementalUpdate(
            previousPages: List<PageModel>,
            previousData: DocumentData,
            newData: DocumentData,
            dimensions: PageDimensions,
            changedElementIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            calls++
            return paginator.paginate(newData, dimensions, isDarkMode = isDarkMode)
        }

        override fun clearCache() = Unit
    }

    @Test
    fun `ten thousand elements paginate deterministically`() {
        val paginator = ChunkingPaginator()
        val document = LargeDocumentFactory.paragraphs(10_000)

        val first = DefaultLayoutEngine(paginator).paginate(document, PageDimensions.Default)
        val second = DefaultLayoutEngine(paginator).paginate(document, PageDimensions.Default)

        assertEquals(250, first.pages.size)
        assertEquals(first.pages.map { it.stableKey }, second.pages.map { it.stableKey })
        assertTrue(first.isFinal)
    }

    @Test
    fun `tail edit on large document uses incremental path`() {
        val paginator = ChunkingPaginator()
        val incremental = CountingIncremental(paginator)
        val engine = DefaultLayoutEngine(paginator, incremental)
        val document = LargeDocumentFactory.paragraphs(1_000)
        val edited = LargeDocumentFactory.paragraphs(1_000).copy(
            content = document.content.toMutableList().also {
                it[999] = it[999].let { element ->
                    @Suppress("UNCHECKED_CAST")
                    (element as com.tosin.docprocessor.domain.model.DocumentElement.Paragraph)
                        .copy(spans = listOf(com.tosin.docprocessor.data.parser.internal.models.TextSpan("tail")))
                }
            }
        )
        val snapshot = engine.paginate(document, PageDimensions.Default)

        val updated = engine.update(snapshot, document, edited, PageDimensions.Default)

        assertEquals(1, incremental.calls)
        assertEquals(25, updated.pages.size)
        assertEquals(updated.pages.size, updated.estimatedPageCount)
    }
}
