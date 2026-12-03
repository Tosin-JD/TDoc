package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentBlock
import com.tosin.docprocessor.domain.model.DocumentData
import com.tosin.docprocessor.domain.model.DocumentElement

enum class PaginationChangeKind {
    NO_CHANGE,
    TAIL_CHANGE,
    FULL_INVALIDATE
}

data class PaginationChange(
    val kind: PaginationChangeKind,
    val changedIndex: Int = -1
) {
    companion object {
        val NO_CHANGE = PaginationChange(PaginationChangeKind.NO_CHANGE)
        val FULL_INVALIDATE = PaginationChange(PaginationChangeKind.FULL_INVALIDATE)
    }
}

/**
 * Pure, cheap classification of a document edit for pagination.
 *
 * Stable element ids keep prefix comparison O(n) without deep copies. Any
 * insert/delete, section change, or theme/geometry change forces full
 * pagination; an in-place change of an existing element reuses the prefix and
 * only repaginates from the first differing element.
 */
object PaginationChangeDetector {

    fun detect(
        previous: DocumentData?,
        current: DocumentData,
        isDarkModeChanged: Boolean = false,
        dimensionsChanged: Boolean = false,
        changedElementIndex: Int? = null,
        dirtyElementIndices: Set<Int> = emptySet()
    ): PaginationChange {
        if (previous == null || isDarkModeChanged || dimensionsChanged) {
            return PaginationChange.FULL_INVALIDATE
        }

        val before = previous.content
        val after = current.content

        if (before == after) return PaginationChange.NO_CHANGE

        // Section markers change page geometry, parity and header/footer flow.
        if (sectionFingerprint(before) != sectionFingerprint(after)) {
            return PaginationChange.FULL_INVALIDATE
        }

        // Insert/delete/move reindexes the flat projection but the incremental
        // paginator anchors on stable element ids, so a tail change is still
        // sound for section-free geometry (guarded by isIncrementalSafe).
        val detected = firstDivergenceIndex(before, after)
        if (detected < 0) return PaginationChange.NO_CHANGE

        // TODO2 Phase 4: the editor publishes the exact edited block index. Use
        // it as the incremental hint only when it agrees with the content diff,
        // so a stale hint can never reuse a stale prefix page.
        val firstChanged = changedElementIndex?.takeIf { it == detected } ?: detected

        // P4-T12: the rich invalidation scope can reach *earlier* than the flat
        // text diff (a table edit dirties its whole block, a section edit its
        // blocks, a rename its dependent fields). Any dirty index before the
        // flat divergence must move the suffix start back, otherwise the reused
        // prefix would contain a block the rich model already invalidated.
        val richStart = dirtyElementIndices.minOrNull()
        val start = if (richStart != null) minOf(richStart, firstChanged) else firstChanged
        return PaginationChange(PaginationChangeKind.TAIL_CHANGE, start)
    }

    private fun sectionFingerprint(content: List<DocumentBlock>): List<Pair<String, Any?>> =
        content.filterIsInstance<DocumentElement.Section>()
            .map { it.id to it.properties }
}

/**
 * First index where two flat projections diverge by id or content. When one
 * list is a strict prefix of the other the result is the shared length —
 * the index of the first appended element in the longer list. -1 means the
 * projections are identical.
 */
internal fun firstDivergenceIndex(
    before: List<DocumentBlock>,
    after: List<DocumentBlock>
): Int {
    val shared = minOf(before.size, after.size)
    for (index in 0 until shared) {
        val previous = before[index]
        val current = after[index]
        if (previous.id != current.id || previous != current) return index
    }
    return if (before.size != after.size) shared else -1
}
