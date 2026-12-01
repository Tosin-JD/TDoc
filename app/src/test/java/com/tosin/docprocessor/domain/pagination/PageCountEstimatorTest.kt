package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import org.junit.Assert.assertEquals
import org.junit.Test

/** JVM tests for the legacy page-count estimate behind a fakeable metrics interface. */
class PageCountEstimatorTest {

    private val dimensions = PageDimensions.Default

    private val metrics = object : EstimateMetrics {
        override fun paragraphPt(
            element: DocumentElement.Paragraph,
            dimensions: PageDimensions
        ) = 100f

        override fun sectionHeaderPt(
            element: DocumentElement.SectionHeader,
            dimensions: PageDimensions
        ) = 50f

        override fun tablePt(element: DocumentElement.Table, dimensions: PageDimensions) = 200f

        override fun imagePt(element: DocumentElement.Image, dimensions: PageDimensions) = 150f

        override fun drawingPt(element: DocumentElement.Drawing, dimensions: PageDimensions) = 120f
    }

    private fun paragraph(id: String) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan("text"))
    )

    @Test
    fun `empty document is one page`() {
        assertEquals(1, PageCountEstimator(metrics).estimate(DocumentData(), dimensions))
    }

    @Test
    fun `content taller than the body is rounded up to another page`() {
        val fake = object : EstimateMetrics by metrics {
            override fun paragraphPt(
                element: DocumentElement.Paragraph,
                dimensions: PageDimensions
            ) = dimensions.bodyHeight * 0.75f
        }
        val data = DocumentData(content = listOf(paragraph("p1"), paragraph("p2")))
        assertEquals(2, PageCountEstimator(fake).estimate(data, dimensions))
    }

    @Test
    fun `content that fits exactly is one page`() {
        val fake = object : EstimateMetrics by metrics {
            override fun paragraphPt(
                element: DocumentElement.Paragraph,
                dimensions: PageDimensions
            ) = dimensions.bodyHeight
        }
        val data = DocumentData(content = listOf(paragraph("p")))
        assertEquals(1, PageCountEstimator(fake).estimate(data, dimensions))
    }

    @Test
    fun `unknown elements use a ten point fallback`() {
        val data = DocumentData(content = listOf(DocumentElement.PageBreak(id = "b")))
        assertEquals(1, PageCountEstimator(metrics).estimate(data, dimensions))
    }
}
