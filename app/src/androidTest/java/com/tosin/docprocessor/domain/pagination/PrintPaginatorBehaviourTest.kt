package com.tosin.docprocessor.domain.pagination

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * End-to-end characterization tests for the refactored print paginator.
 *
 * These assert stable facts (page count, fragment metadata, band attachment)
 * rather than pixel output, so they can run against the device text measurer.
 */
@RunWith(AndroidJUnit4::class)
class PrintPaginatorBehaviourTest {

    private val context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun paginator(): PrintPaginator =
        PaginationEngineFactory(context).createPaginator(useIncrementalUpdates = false) as PrintPaginator

    @Test
    fun emptyDocumentYieldsExactlyOnePage() {
        val pages = paginator().paginate(DocumentData(), PageDimensions.Default)
        assertEquals(1, pages.size)
        assertEquals(0, pages[0].index)
        assertEquals(1, pages[0].displayPageNumber)
    }

    @Test
    fun splitParagraphKeepsLogicalIdAndCharOffsetsAcrossPages() {
        val text = List(400) { "word$it" }.joinToString(" ")
        val data = DocumentData(
            content = listOf(DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan(text))))
        )
        val pages = paginator().paginate(data, PageDimensions.Default)

        assertTrue("expected a split across pages, got ${pages.size} page(s)", pages.size > 1)
        val first = pages[0].elements.single()
        val second = pages[1].elements.single()

        assertEquals("p1", first.logicalElementId)
        assertEquals("p1", second.logicalElementId)
        assertTrue(second.isFragment)
        assertEquals(0, first.charStart)
        assertEquals(first.charEnd, second.charStart)
        assertTrue(second.charEnd > second.charStart)
    }

    @Test
    fun estimatePageCountIsAtLeastOne() {
        val data = DocumentData(
            content = listOf(
                DocumentElement.Paragraph(id = "p1", spans = listOf(TextSpan("hello")))
            )
        )
        assertTrue(paginator().estimatePageCount(data, PageDimensions.Default) >= 1)
    }

    @Test
    fun clearCacheIsSafeToCallRepeatedly() {
        val paginator = paginator()
        paginator.clearCache()
        paginator.clearCache()
        assertTrue(paginator.paginate(DocumentData(), PageDimensions.Default).isNotEmpty())
    }

    private fun para(id: String, keepNext: Boolean = false) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan("line $id")),
        style = ParagraphStyle(keepWithNext = keepNext)
    )

    private fun section(
        index: Int,
        type: String? = null,
        columnCount: Int? = null,
        pageNumberStart: Int? = null
    ) = DocumentElement.Section(
        properties = SectionProperties(
            sectionIndex = index,
            source = "test",
            type = type,
            columnCount = columnCount,
            columnSpacing = 720,
            pageNumberStart = pageNumberStart
        )
    )

    private fun pageOf(pages: List<com.tosin.docprocessor.domain.model.layout.PageModel>, id: String) =
        pages.first { page -> page.elements.any { it.logicalElementId == id } }

    @Test
    fun keepNextHeadingIsNeverStrandedAsLastElementOnAPage() {
        // Sweep filler lengths so the heading lands at every possible page
        // position; keepNext must hold in all of them.
        for (filler in 0..30) {
            val content = buildList {
                add(section(0))
                repeat(filler) { add(para("f$it")) }
                add(para("head", keepNext = true))
                add(para("body"))
            }
            val pages = paginator().paginate(
                DocumentData(content = content), PageDimensions.Default
            )
            val headingPage = pageOf(pages, "head")
            assertTrue(
                "keepNext stranded heading alone at page bottom (filler=$filler)",
                headingPage.elements.any { it.logicalElementId == "body" }
            )
        }
    }

    @Test
    fun nextColumnBreakStartsFollowingContentInTheNextColumn() {
        val content = listOf(
            section(0, type = "continuous", columnCount = 2),
            para("before"),
            section(1, type = "nextColumn", columnCount = 2),
            para("after")
        )
        val pages = paginator().paginate(
            DocumentData(content = content), PageDimensions.Default
        )
        assertEquals(1, pages.size)
        val before = pages[0].elements.first { it.logicalElementId == "before" }
        val after = pages[0].elements.first { it.logicalElementId == "after" }
        assertTrue(
            "expected 'after' in the second column, got x=${after.bounds.left} vs ${before.bounds.left}",
            after.bounds.left > before.bounds.left + 50f
        )
    }

    @Test
    fun continuousSectionBreakDoesNotForceANewPage() {
        val filler = (0 until 120).map { para("f$it") }
        val withoutBreak = paginator().paginate(
            DocumentData(content = listOf(section(0)) + filler + para("tail")),
            PageDimensions.Default
        )
        val withBreak = paginator().paginate(
            DocumentData(
                content = listOf(section(0)) + filler.take(60) +
                        listOf(section(1, type = "continuous")) + filler.drop(60) + para("tail")
            ),
            PageDimensions.Default
        )
        assertEquals(withoutBreak.size, withBreak.size)
    }

    @Test
    fun evenPageSectionBreakStartsOnAnEvenDisplayPage() {
        val content = buildList {
            add(section(0))
            repeat(120) { add(para("f$it")) }
            add(section(1, type = "evenPage"))
            add(para("marker"))
        }
        val pages = paginator().paginate(
            DocumentData(content = content), PageDimensions.Default
        )
        assertTrue(pages.size > 1)
        assertEquals(0, pageOf(pages, "marker").displayPageNumber % 2)
    }

    @Test
    fun oddPageSectionBreakStartsOnAnOddDisplayPage() {
        val content = buildList {
            add(section(0))
            repeat(120) { add(para("f$it")) }
            add(section(1, type = "oddPage"))
            add(para("marker"))
        }
        val pages = paginator().paginate(
            DocumentData(content = content), PageDimensions.Default
        )
        assertTrue(pages.size > 1)
        assertEquals(1, pageOf(pages, "marker").displayPageNumber % 2)
    }

    @Test
    fun pageNumberStartRenumbersTheFollowingSection() {
        val content = listOf(
            section(0),
            para("a"),
            section(1, type = "nextPage", pageNumberStart = 10),
            para("marker")
        )
        val pages = paginator().paginate(
            DocumentData(content = content), PageDimensions.Default
        )
        assertEquals(10, pageOf(pages, "marker").displayPageNumber)
    }
}
