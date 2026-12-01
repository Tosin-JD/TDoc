package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.PageNumberFormat
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties

/**
 * Assigns logical (authored) page numbers to physical pages across sections
 * (WF-K10). A section with `pageNumberStart` restarts numbering; otherwise it
 * continues from the previous section's last number + 1.
 *
 * Pure Kotlin; no Android/XML types.
 */
object PageNumberingPolicy {

    data class PageNumberAssignment(
        val sectionIndex: Int,
        val pageIndex: Int,
        /** Logical page number shown to the user (`w:pgNumType`/continuous). */
        val logicalNumber: Int,
        val format: PageNumberFormat
    )

    /**
     * @param sections section properties in document order
     * @param pageIndicesBySection physical page indices belonging to each
     *        section, in order; sections without pages are skipped
     * @param continuationDefault starting number for the first section when it
     *        does not author `pageNumberStart`
     */
    fun assign(
        sections: List<SectionProperties>,
        pageIndicesBySection: List<List<Int>>,
        continuationDefault: Int = 1
    ): List<PageNumberAssignment> {
        val result = mutableListOf<PageNumberAssignment>()
        var nextNumber = continuationDefault
        sections.forEachIndexed { sectionPos, section ->
            val pages = pageIndicesBySection.getOrNull(sectionPos).orEmpty()
            if (pages.isEmpty()) return@forEachIndexed
            val start = section.pageNumberStart
            if (start != null) nextNumber = start
            val format = section.pageNumberFormat
            pages.forEach { pageIndex ->
                result += PageNumberAssignment(
                    sectionIndex = section.sectionIndex,
                    pageIndex = pageIndex,
                    logicalNumber = nextNumber,
                    format = format
                )
                nextNumber++
            }
        }
        return result
    }
}
