package com.tosin.docprocessor.domain.pagination

import android.graphics.RectF
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.layout.LayoutRevision
import com.tosin.docprocessor.domain.document.model.DocumentRevision
import com.tosin.docprocessor.domain.document.model.StableNodeId
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P4-T12: [PageModel.layoutPageId] stable rich page identity — revision,
 * section, and model-position endpoints independent of page ordinals.
 */
class LayoutPageIdTest {

    /** One element per page so each page has a single-fragment identity. */
    private class OnePerPagePaginator : Paginator {
        override fun paginate(
            data: DocumentData,
            dimensions: PageDimensions,
            startIndex: Int,
            isDarkMode: Boolean
        ): List<PageModel> = data.content
            .filterIsInstance<DocumentElement>()
            .drop(startIndex)
            .mapIndexed { index, element ->
                val text = (element as? DocumentElement.Paragraph)
                    ?.spans?.sumOf { it.text.length } ?: 0
                PageModel(
                    index = index,
                    dimensions = dimensions,
                    elements = listOf(
                        PositionedElement(
                            elementId = element.id,
                            element = element,
                            pageIndex = index,
                            bounds = RectF(0f, 0f, 100f, 20f),
                            logicalElementId = element.id,
                            charStart = 0,
                            charEnd = text
                        )
                    )
                )
            }

        override fun estimatePageCount(data: DocumentData, dimensions: PageDimensions): Int =
            data.content.size

        override fun clearCache() = Unit
    }

    private fun paragraph(id: String, text: String = "text") = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text))
    )

    private val revision = LayoutRevision(DocumentRevision(7), widthKey = 1, fontScaleKey = 1)

    @Test
    fun `layout page id carries revision section and fragment positions`() {
        val engine = DefaultLayoutEngine(OnePerPagePaginator())
        val data = DocumentData(
            content = listOf(
                DocumentElement.Section(id = "sec1", properties = mockSectionProperties()),
                paragraph("a", "alpha"),
                paragraph("b", "beta")
            )
        )
        val pages = engine.paginate(data, PageDimensions.Default, revision = revision).pages

        assertEquals(3, pages.size)
        pages.forEach { page ->
            val id = page.layoutPageId
            assertNotNull(id)
            assertEquals(DocumentRevision(7), id!!.documentRevision)
            assertEquals("body", id.variantKey)
        }
        // The Section element itself produces an empty positioned page in this
        // fake; paragraph pages carry block positions.
        val pageA = pages.first { it.layoutPageId?.startPosition?.blockId == StableNodeId("a") }
        assertEquals(StableNodeId("sec1"), pageA.layoutPageId!!.sectionId)
        assertEquals(0, pageA.layoutPageId!!.startPosition!!.utf16Offset)
        assertEquals(5, pageA.layoutPageId!!.endPosition!!.utf16Offset)
        assertEquals(StableNodeId("a"), pageA.layoutPageId!!.endPosition!!.blockId)
    }

    @Test
    fun `layout page id is null without a rich revision`() {
        val engine = DefaultLayoutEngine(OnePerPagePaginator())
        val pages = engine.paginate(
            DocumentData(content = listOf(paragraph("a"))),
            PageDimensions.Default
        ).pages
        assertTrue(pages.all { it.layoutPageId == null })
    }

    @Test
    fun `page identity follows content across repagination`() {
        val engine = DefaultLayoutEngine(OnePerPagePaginator())
        val before = DocumentData(content = listOf(paragraph("a"), paragraph("b"), paragraph("c")))
        val after = DocumentData(
            content = listOf(paragraph("x"), paragraph("a"), paragraph("b"), paragraph("c"))
        )
        val first = engine.paginate(before, PageDimensions.Default, revision = revision).pages
        val second = engine.paginate(after, PageDimensions.Default, revision = revision).pages

        val pageB = first.first { it.layoutPageId?.startPosition?.blockId == StableNodeId("b") }
        val repaginatedB = second.first {
            it.layoutPageId?.startPosition?.blockId == StableNodeId("b")
        }
        // Same revision + same page content => identical page identity even
        // though the page ordinal moved.
        assertEquals(pageB.layoutPageId, repaginatedB.layoutPageId)
        assertTrue(second.indexOf(repaginatedB) > first.indexOf(pageB))
    }

    @Test
    fun `page identity changes with the document revision`() {
        val engine = DefaultLayoutEngine(OnePerPagePaginator())
        val data = DocumentData(content = listOf(paragraph("a")))
        val first = engine.paginate(data, PageDimensions.Default, revision = revision).pages.single()
        val second = engine.paginate(
            data, PageDimensions.Default,
            revision = LayoutRevision(DocumentRevision(8), 1, 1)
        ).pages.single()
        assertTrue(first.layoutPageId != second.layoutPageId)
    }

    private fun mockSectionProperties() =
        com.tosin.docprocessor.data.parser.internal.models.SectionProperties(
            sectionIndex = 0,
            source = "test"
        )
}
