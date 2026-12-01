package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.domain.document.model.style.SectionBreakType

/** Pure decisions for section-boundary flow (WF-J8/WF-J18). */
internal object SectionFlowPolicy {

    data class Transition(
        val breakType: SectionBreakType,
        val sectionIndex: Int,
        val pageNumberStart: Int?,
        val variantFlags: Pair<Boolean, Boolean>
    )

    fun transition(props: SectionProperties): Transition = Transition(
        breakType = SectionBreakType.fromString(props.type),
        sectionIndex = props.sectionIndex,
        pageNumberStart = props.pageNumberStart,
        variantFlags = props.hasDifferentFirstPage to props.hasDifferentEvenOdd
    )

    /** All section breaks flush only when the current page already has body elements. */
    fun shouldFlush(breakType: SectionBreakType, hasBodyElements: Boolean): Boolean = hasBodyElements

    /**
     * Number of forced blank pages needed before an even/odd page section
     * starts. Parity is computed against the *displayed* page number
     * ([nextDisplayNumber], which already accounts for `pgNumType@start`
     * restarts), not the 0-based page index.
     */
    fun pagesToSkip(breakType: SectionBreakType, nextDisplayNumber: Int): Int {
        if (breakType != SectionBreakType.EVEN_PAGE && breakType != SectionBreakType.ODD_PAGE) return 0
        val wantEven = breakType == SectionBreakType.EVEN_PAGE
        var number = nextDisplayNumber
        var skips = 0
        while ((((number % 2) + 2) % 2 == 0) != wantEven) {
            number++
            skips++
        }
        return skips
    }
}
