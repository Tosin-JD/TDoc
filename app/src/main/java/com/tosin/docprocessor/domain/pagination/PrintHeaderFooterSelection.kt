package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent

/**
 * Current print variant selection (WF-K5/K6/K7).
 *
 * Deliberately kept separate from [HeaderFooterVariantResolver]: print honours
 * `linkedToPrevious` stories from earlier sections and uses the authored display
 * page number for parity. Changing those rules is a fidelity decision, not a
 * refactor, so the behaviour is frozen here.
 *
 * WF-H4: a section that omits a `headerReference`/`footerReference` for a
 * variant inherits it from the nearest preceding section that defines one
 * (OOXML linked-to-previous semantics), resolved per (kind, variant) pair.
 */
internal object PrintHeaderFooterSelection {

    data class Request(
        val sectionIndex: Int,
        val displayPageNumber: Int,
        val isFirstPageOfSection: Boolean,
        val allowFirst: Boolean,
        val allowEvenOdd: Boolean,
        val candidates: List<HeaderFooterContent>
    )

    fun select(request: Request): HeaderFooterContent? {
        val candidates = request.candidates
        if (candidates.isEmpty()) return null
        val wanted = when {
            request.isFirstPageOfSection && request.allowFirst -> "first"
            request.allowEvenOdd && request.displayPageNumber % 2 == 0 -> "even"
            else -> "default"
        }
        // Wanted variant first, then `default` as the authored fallback;
        // anything else only when neither is defined anywhere.
        val order = buildList {
            add(wanted)
            if (wanted != "default") add("default")
        }
        for (variant in order) {
            resolveVariant(candidates, variant, request.sectionIndex)?.let { return it }
        }
        return candidates.firstOrNull()
    }

    /**
     * Resolves one variant for [sectionIndex]: explicit section reference →
     * nearest preceding section's story (inheritance) → unscoped story.
     */
    private fun resolveVariant(
        candidates: List<HeaderFooterContent>,
        variant: String,
        sectionIndex: Int
    ): HeaderFooterContent? {
        candidates.firstOrNull {
            it.variant == variant && !it.linkedToPrevious && sectionIndex in it.sectionIndices
        }?.let { return it }

        // Inherited: prefer the nearest earlier section that defines this
        // variant (`linkedToPrevious` markers carry earlier-section scope).
        val inherited = candidates.filter {
            it.variant == variant &&
                    it.sectionIndices.isNotEmpty() &&
                    it.sectionIndices.max() < sectionIndex
        }
        inherited.maxByOrNull { it.sectionIndices.max() }?.let { return it }

        return candidates.firstOrNull {
            it.variant == variant && it.sectionIndices.isEmpty() && !it.linkedToPrevious
        }
    }
}
