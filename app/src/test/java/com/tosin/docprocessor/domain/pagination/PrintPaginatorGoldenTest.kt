package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.testing.PageSnapshotSerializer
import com.tosin.docprocessor.testing.PaginationFixtures
import org.junit.Assert.assertEquals
import org.junit.Test

class PrintPaginatorGoldenTest {

    /** Deterministic stand-in for PrintPaginator in the JVM golden tier. */
    private class TwoPerPagePaginator : Paginator {
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            val body = data.content.drop(startIndex).chunked(2)
            if (body.isEmpty()) return listOf(PageModel(0, dimensions, emptyList()))
            return body.mapIndexed { index, _ -> PageModel(index, dimensions, emptyList()) }
        }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            (data.content.size + 1) / 2

        override fun clearCache() = Unit
    }

    private fun assertGolden(name: String, actual: String, expected: String) {
        if (System.getProperty("tdoc.updateGolden") == "true") {
            println("GOLDEN[$name]\n$actual")
            return
        }
        assertEquals(expected.trimIndent(), actual.trim())
    }

    @Test
    fun `blank document is one page`() {
        val snapshot = DefaultLayoutEngine(TwoPerPagePaginator())
            .paginate(PaginationFixtures.paragraphs(0), PageDimensions.Default)

        assertGolden(
            "blank",
            PageSnapshotSerializer.serialize(snapshot.pages),
            """
            pages=1
            page=0 display=1 section=0 size=595x841 elements=0 headers=0 footers=0 key=page:0
            """
        )
    }

    @Test
    fun `paragraphs split into deterministic pages`() {
        val snapshot = DefaultLayoutEngine(TwoPerPagePaginator())
            .paginate(PaginationFixtures.paragraphs(5), PageDimensions.Default)

        assertGolden(
            "five-paragraphs",
            PageSnapshotSerializer.serialize(snapshot.pages),
            """
            pages=3
            page=0 display=1 section=0 size=595x841 elements=0 headers=0 footers=0 key=page:0
            page=1 display=2 section=0 size=595x841 elements=0 headers=0 footers=0 key=page:1
            page=2 display=3 section=0 size=595x841 elements=0 headers=0 footers=0 key=page:2
            """
        )
    }
}
