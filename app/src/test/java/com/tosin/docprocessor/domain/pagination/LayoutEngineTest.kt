package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.RenderableElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LayoutEngineTest {

    private fun paragraph(id: String, text: String) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text))
    )

    private fun data(vararg paragraphs: DocumentElement) = DocumentData(content = paragraphs.toList())

    private fun page(index: Int): PageModel = PageModel(
        index = index,
        dimensions = PageDimensions.Default,
        elements = emptyList<RenderableElement>()
    )

    private class FakePaginator : Paginator {
        var calls = 0
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            calls++
            val count = (data.content.size - startIndex).coerceAtLeast(1)
            return (0 until count).map { index ->
                PageModel(index = index, dimensions = dimensions, elements = emptyList())
            }
        }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            data.content.size

        override fun clearCache() = Unit
    }

    private class FakeIncremental(
        private val full: Paginator
    ) : IncrementalLayoutOps {
        var calls = 0
        var lastChangedIndex = -1

        override fun incrementalUpdate(
            previousPages: List<PageModel>,
            previousData: DocumentData,
            newData: DocumentData,
            dimensions: PageDimensions,
            changedElementIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> {
            calls++
            lastChangedIndex = changedElementIndex
            return full.paginate(newData, dimensions, isDarkMode = isDarkMode)
        }

        override fun clearCache() = Unit
    }

    @Test
    fun `full pagination produces stable final snapshot`() {
        val engine = DefaultLayoutEngine(FakePaginator())
        val snapshot = engine.paginate(data(paragraph("a", "A"), paragraph("b", "B")), PageDimensions.Default)

        assertEquals(2, snapshot.pages.size)
        assertEquals(true, snapshot.isFinal)
        assertEquals("page:0", snapshot.pages.first().stableKey)
    }

    @Test
    fun `no change reuses previous snapshot`() {
        val full = FakePaginator()
        val engine = DefaultLayoutEngine(full, FakeIncremental(full))
        val doc = data(paragraph("a", "A"))
        val first = engine.paginate(doc, PageDimensions.Default)

        val second = engine.update(first, doc, doc.copy(), PageDimensions.Default)

        assertSame(first, second)
        assertEquals(1, full.calls)
    }

    @Test
    fun `tail change uses incremental engine`() {
        val full = FakePaginator()
        val incremental = FakeIncremental(full)
        val engine = DefaultLayoutEngine(full, incremental)
        val before = data(paragraph("a", "A"), paragraph("b", "B"))
        val after = data(paragraph("a", "A"), paragraph("b", "B2"))
        val snapshot = engine.paginate(before, PageDimensions.Default)

        val updated = engine.update(snapshot, before, after, PageDimensions.Default)

        assertEquals(1, incremental.calls)
        assertEquals(1, incremental.lastChangedIndex)
        assertEquals(1, engine.stats().incrementalRuns)
        assertEquals(1, engine.stats().fullRuns)
        assertEquals(updated.pages.size, updated.estimatedPageCount)
    }

    @Test
    fun `structural change uses incremental engine when geometry is safe`() {
        val full = FakePaginator()
        val incremental = FakeIncremental(full)
        val engine = DefaultLayoutEngine(full, incremental)
        val before = data(paragraph("a", "A"))
        val after = data(paragraph("a", "A"), paragraph("b", "B"))
        val snapshot = engine.paginate(before, PageDimensions.Default)

        engine.update(snapshot, before, after, PageDimensions.Default)

        assertEquals(1, incremental.calls)
        assertEquals(1, incremental.lastChangedIndex)
        assertEquals(1, engine.stats().incrementalRuns)
    }

    @Test
    fun `structural change falls back to full pagination for multi-section documents`() {
        val full = FakePaginator()
        val incremental = FakeIncremental(full)
        val engine = DefaultLayoutEngine(full, incremental)
        fun section(id: String) = DocumentElement.Section(
            id = id,
            properties = com.tosin.docprocessor.data.parser.internal.models
                .SectionProperties(sectionIndex = 0, source = "test")
        )

        val before = data(section("s1"), section("s2"), paragraph("a", "A"))
        val after = data(section("s1"), section("s2"), paragraph("a", "A"), paragraph("b", "B"))
        val snapshot = engine.paginate(before, PageDimensions.Default)

        engine.update(snapshot, before, after, PageDimensions.Default)

        assertEquals(0, incremental.calls)
        assertEquals(2, engine.stats().fullRuns)
    }

    @Test
    fun `edit hint drives incremental pagination through the typed engine API`() {
        val full = FakePaginator()
        val incremental = FakeIncremental(full)
        val engine = DefaultLayoutEngine(full, incremental)
        val before = data(paragraph("a", "A"), paragraph("b", "B"), paragraph("c", "C"))
        val after = data(paragraph("a", "A"), paragraph("b", "B"), paragraph("c", "C2"))
        val snapshot = engine.paginate(before, PageDimensions.Default)

        val updated = engine.updateAfterEdit(
            previous = snapshot,
            previousData = before,
            currentData = after,
            dimensions = PageDimensions.Default,
            changedElementIndex = 2
        )

        assertEquals(1, incremental.calls)
        assertEquals(2, incremental.lastChangedIndex)
        assertEquals(1, engine.stats().incrementalRuns)
        assertEquals(3, updated.pages.size)
    }

    @Test
    fun `stale edit hint is validated against content before splicing`() {
        val full = FakePaginator()
        val incremental = FakeIncremental(full)
        val engine = DefaultLayoutEngine(full, incremental)
        val before = data(paragraph("a", "A"), paragraph("b", "B"), paragraph("c", "C"))
        val after = data(paragraph("a", "A2"), paragraph("b", "B"), paragraph("c", "C"))
        val snapshot = engine.paginate(before, PageDimensions.Default)

        engine.updateAfterEdit(
            previous = snapshot,
            previousData = before,
            currentData = after,
            dimensions = PageDimensions.Default,
            changedElementIndex = 2
        )

        // The publisher said index 2, but the content diff says index 0; the
        // validated diff wins so no stale prefix page can be reused.
        assertEquals(0, incremental.lastChangedIndex)
    }
}
