package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentBlock
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.testing.PageSnapshotSerializer
import com.tosin.docprocessor.testing.PaginationFixtures
import org.junit.Assert.assertEquals
import org.junit.Test

class IncrementalPaginatorGoldenTest {

    private class TwoPerPagePaginator : Paginator {
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            val count = (data.content.size - startIndex).coerceAtLeast(1)
            return (0 until (count + 1) / 2).mapIndexed { index, _ ->
                PageModel(index, dimensions, emptyList())
            }
        }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            (data.content.size + 1) / 2

        override fun clearCache() = Unit
    }

    private class DelegatingIncremental(
        private val paginator: Paginator
    ) : IncrementalLayoutOps {
        override fun incrementalUpdate(
            previousPages: List<PageModel>,
            previousData: DocumentData,
            newData: DocumentData,
            dimensions: PageDimensions,
            changedElementIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> = paginator.paginate(newData, dimensions, isDarkMode = isDarkMode)

        override fun clearCache() = Unit
    }

    @Test
    fun `tail edit snapshot equals full pagination snapshot`() {
        val paginator = TwoPerPagePaginator()
        val engine = DefaultLayoutEngine(paginator, DelegatingIncremental(paginator))
        val before = PaginationFixtures.paragraphs(6)
        val after = PaginationFixtures.editedTail(before, 5, "Edited")
        val full = DefaultLayoutEngine(paginator).paginate(after, PageDimensions.Default)

        val incremental = engine.paginate(before, PageDimensions.Default).let { snapshot ->
            engine.update(snapshot, before, after, PageDimensions.Default)
        }

        assertEquals(
            PageSnapshotSerializer.serialize(full.pages),
            PageSnapshotSerializer.serialize(incremental.pages)
        )
        assertEquals(1, engine.stats().incrementalRuns)
    }

    @Test
    fun `incremental fixtures operate on immutable DocumentBlock snapshots`() {
        val before = PaginationFixtures.paragraphs(6)
        val after = PaginationFixtures.editedTail(before, 5, "Edited")
        val beforeBlocks: List<DocumentBlock> = before.content
        val afterBlocks: List<DocumentBlock> = after.content

        assertEquals(beforeBlocks.size, afterBlocks.size)
        assertEquals(beforeBlocks.take(5), afterBlocks.take(5))
    }
}
