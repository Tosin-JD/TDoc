package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import kotlin.math.ceil

/** Height inputs kept separate so the legacy estimate can be JVM-tested. */
internal interface EstimateMetrics {
    fun paragraphPt(element: DocumentElement.Paragraph, dimensions: PageDimensions): Float
    fun sectionHeaderPt(element: DocumentElement.SectionHeader, dimensions: PageDimensions): Float
    fun tablePt(element: DocumentElement.Table, dimensions: PageDimensions): Float
    fun imagePt(element: DocumentElement.Image, dimensions: PageDimensions): Float
    fun drawingPt(element: DocumentElement.Drawing, dimensions: PageDimensions): Float
}

/** Cheap page-count approximation; intentionally keeps legacy estimate rules. */
internal class PageCountEstimator(private val metrics: EstimateMetrics) {

    fun estimate(data: DocumentData, dimensions: PageDimensions): Int {
        if (data.content.isEmpty()) return 1
        val bodyHeight = dimensions.bodyHeight.takeIf { it > 0f } ?: dimensions.printableHeight
        var totalHeightPt = 0f
        for (element in data.content) {
            totalHeightPt += when (element) {
                is DocumentElement.Paragraph -> metrics.paragraphPt(element, dimensions)
                is DocumentElement.SectionHeader -> metrics.sectionHeaderPt(element, dimensions)
                is DocumentElement.Table -> metrics.tablePt(element, dimensions)
                is DocumentElement.Image -> metrics.imagePt(element, dimensions)
                is DocumentElement.Drawing -> metrics.drawingPt(element, dimensions)
                else -> 10f
            }
        }
        return ceil(totalHeightPt / bodyHeight).toInt().coerceAtLeast(1)
    }
}
