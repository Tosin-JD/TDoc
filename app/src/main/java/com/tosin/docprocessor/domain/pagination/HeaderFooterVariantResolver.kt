package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Authored header/footer variant resolution (WF-K2/K5/K6/K7).
 *
 * Rules (authored flags win over heuristics):
 *  - `isFirstPageOfSection && hasDifferentFirstPage` → `FIRST`
 *  - `hasDifferentEvenOdd && logicalPageNumber % 2 == 0` → `EVEN`
 *  - otherwise → `DEFAULT`
 *
 * Fallback chain: requested variant → `default` → the only candidate → null.
 * Unknown variant strings map to `DEFAULT` (tolerant parser behaviour).
 * Section scoping: candidates whose `sectionIndices` contain the page's
 * section win; stories with empty `sectionIndices` are unscoped and apply to
 * every section; `linkedToPrevious` stories are skipped as overrides so
 * resolution continues to earlier sections.
 *
 * Pure Kotlin; no Android/XML types.
 */
object HeaderFooterVariantResolver {

    enum class Variant { DEFAULT, FIRST, EVEN }

    /** Everything needed to resolve one band on one page. */
    data class PageResolutionContext(
        val sectionIndex: Int,
        val isFirstPageOfSection: Boolean,
        /** Logical (authored) page number; parity decides even/odd. */
        val logicalPageNumber: Int,
        val hasDifferentFirstPage: Boolean = false,
        val hasDifferentEvenOdd: Boolean = false,
        /** Whether the document is right-to-left (affects INSIDE/OUTSIDE, WF-K9). */
        val isRtl: Boolean = false
    )

    /** Normalises parser variant strings; unknown values → [Variant.DEFAULT]. */
    fun variantOf(raw: String?): Variant = when (raw?.trim()?.lowercase()) {
        "first" -> Variant.FIRST
        "even" -> Variant.EVEN
        else -> Variant.DEFAULT
    }

    /** Picks the winning [Variant] for [kind] on the described page. */
    fun resolveVariant(
        candidates: List<HeaderFooterContent>,
        kind: HeaderFooterKind,
        context: PageResolutionContext
    ): Variant? {
        val pool = scopedPool(candidates.filter { it.kind == kind }, context.sectionIndex)
        if (pool.isEmpty()) return null
        val wanted = when {
            context.isFirstPageOfSection && context.hasDifferentFirstPage -> Variant.FIRST
            context.hasDifferentEvenOdd && context.logicalPageNumber % 2 == 0 -> Variant.EVEN
            else -> Variant.DEFAULT
        }
        if (pool.any { variantOf(it.variant) == wanted }) return wanted
        if (pool.any { variantOf(it.variant) == Variant.DEFAULT }) return Variant.DEFAULT
        return pool.firstOrNull()?.let { variantOf(it.variant) }
    }

    /**
     * Section-scoped candidate pool: stories explicitly linked to
     * [sectionIndex] win; when none exist, stories inherit from the nearest
     * preceding section (linked-to-previous), then unscoped stories apply.
     * `linkedToPrevious` stories never win as overrides.
     */
    fun scopedPool(
        candidates: List<HeaderFooterContent>,
        sectionIndex: Int
    ): List<HeaderFooterContent> {
        val unlinked = candidates.filter { !it.linkedToPrevious }
        val scoped = unlinked.filter {
            it.sectionIndices.isNotEmpty() && sectionIndex in it.sectionIndices
        }
        if (scoped.isNotEmpty()) return scoped
        val inherited = unlinked.filter {
            it.sectionIndices.isNotEmpty() && it.sectionIndices.max() < sectionIndex
        }
        if (inherited.isNotEmpty()) {
            val nearest = inherited.maxOf { it.sectionIndices.max() }
            return inherited.filter { it.sectionIndices.max() == nearest }
        }
        val unscoped = unlinked.filter { it.sectionIndices.isEmpty() }
        return unscoped.ifEmpty { unlinked }
    }

    /** Resolves the winning [DocumentElement.HeaderFooter] for one band. */
    fun select(
        elements: List<DocumentElement>,
        kind: HeaderFooterKind,
        context: PageResolutionContext
    ): DocumentElement.HeaderFooter? {
        val candidates = elements.filterIsInstance<DocumentElement.HeaderFooter>()
        val contents = candidates.map { it.content }
        val variant = resolveVariant(contents, kind, context) ?: return null
        val pool = scopedPool(contents.filter { it.kind == kind }, context.sectionIndex)
        return candidates.firstOrNull { hf ->
            hf.content.kind == kind &&
                    variantOf(hf.content.variant) == variant &&
                    hf.content in pool
        }
    }
}
