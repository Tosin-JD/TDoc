package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.layout.PageModel
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Builds [FieldEvaluator.FieldContext] for a render pass (WF-L2). Pure and
 * JVM-testable; callers supply page/section data, the builder only assembles
 * the context and defaults [FieldContext.date] to the current ISO date.
 */
object FieldContextBuilder {

    /** Context for one print page. */
    fun printContext(
        page: PageModel,
        pageCount: Int,
        sectionNumber: Int? = null,
        sectionName: String? = null,
        styleReferences: Map<String, String> = emptyMap(),
        date: String? = null,
        sectionPageCount: Int? = null,
        pageNumberText: String? = null,
        pageCountText: String? = null,
        sectionPageCountText: String? = null
    ): FieldEvaluator.FieldContext = FieldEvaluator.FieldContext(
        pageNumber = page.displayPageNumber,
        pageCount = pageCount,
        sectionNumber = sectionNumber,
        sectionName = sectionName,
        date = date ?: defaultDate(),
        styleReferences = styleReferences,
        pageNumberText = pageNumberText,
        pageCountText = pageCountText,
        sectionPageCount = sectionPageCount,
        sectionPageCountText = sectionPageCountText
    )

    /** Context for the mobile reflow view of one page. */
    fun mobileContext(
        page: PageModel,
        pageCount: Int,
        sectionNumber: Int? = null,
        sectionName: String? = null,
        styleReferences: Map<String, String> = emptyMap(),
        date: String? = null
    ): FieldEvaluator.FieldContext = printContext(
        page = page,
        pageCount = pageCount,
        sectionNumber = sectionNumber,
        sectionName = sectionName,
        styleReferences = styleReferences,
        date = date
    )

    /** ISO date (`yyyy-MM-dd`) used when no explicit date is supplied. */
    fun defaultDate(): String = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    /** ISO date-time used by `TIME` fields. */
    fun defaultDateTime(): String =
        LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
}
