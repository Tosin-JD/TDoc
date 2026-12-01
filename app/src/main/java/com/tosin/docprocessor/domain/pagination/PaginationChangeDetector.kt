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
        changedElementIndex: Int? = null
    ): PaginationChange {
        if (previous == null || isDarkModeChanged || dimensionsChanged) {
            return PaginationChange.FULL_INVALIDATE
        }

        val before = previous.content
        val after = current.content

        if (before == after) return PaginationChange.NO_CHANGE

        // Insert/delete shifts page/section context; incremental splicing is
        // only sound when each index still refers to the same authored element.
        if (before.size != after.size) return PaginationChange.FULL_INVALIDATE

        // Section markers change page geometry, parity and header/footer flow.
        if (sectionFingerprint(before) != sectionFingerprint(after)) {
            return PaginationChange.FULL_INVALIDATE
        }

        val detected = firstDifferingIndex(before, after)
        if (detected < 0) return PaginationChange.NO_CHANGE

        // TODO2 Phase 4: the editor publishes the exact edited block index. Use
        // it as the incremental hint only when it agrees with the content diff,
        // so a stale hint can never reuse a stale prefix page.
        val firstChanged = changedElementIndex?.takeIf { it == detected } ?: detected
        return PaginationChange(PaginationChangeKind.TAIL_CHANGE, firstChanged)
    }

    private fun firstDifferingIndex(
        previous: List<DocumentBlock>,
        current: List<DocumentBlock>
    ): Int {
        for (index in previous.indices) {
            val before = previous[index]
            val after = current[index]
            if (before.id != after.id || before != after) return index
        }
        return -1
    }

    private fun sectionFingerprint(content: List<DocumentBlock>): List<Pair<String, Any?>> =
        content.filterIsInstance<DocumentElement.Section>()
            .map { it.id to it.properties }
}
