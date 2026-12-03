package com.tosin.docprocessor.domain.layout

/**
 * Revision-aware dependency and invalidation graph for document layout (P2-T03).
 *
 * Computes the minimal set of dirty block IDs and whether a suffix or full-document
 * relayout is required for a given [InvalidationReason].
 */
class LayoutDependencyGraph {

    sealed interface InvalidationReason {
        data class TextEdit(val blockId: String) : InvalidationReason
        data class StructureEdit(val affectedBlockIds: Set<String>) : InvalidationReason
        data class SectionEdit(val sectionIndex: Int) : InvalidationReason
        data class NumberingEdit(val listId: String) : InvalidationReason

        /**
         * A header/footer story changed. [affectedSections] null means the
         * story is unscoped/linked and reaches every section (full relayout);
         * otherwise only blocks in those sections are dirty.
         */
        data class HeaderFooterEdit(
            val storyId: String,
            val affectedSections: Set<Int>? = null
        ) : InvalidationReason

        data class ObjectEdit(val blockIds: Set<String>) : InvalidationReason
        data object ThemeOrStyleEdit : InvalidationReason
    }

    data class InvalidationPlan(
        val dirtyBlockIds: Set<String>,
        val suffixStartIndex: Int?,
        val fullRelayout: Boolean,
        /** Edit class that produced this plan (P4-T12 observability). */
        val reason: InvalidationReason? = null
    )

    fun computeInvalidation(
        orderedBlockIds: List<String>,
        blockSections: Map<String, Int> = emptyMap(),
        blockListIds: Map<String, String> = emptyMap(),
        reason: InvalidationReason
    ): InvalidationPlan {
        if (orderedBlockIds.isEmpty()) {
            return InvalidationPlan(emptySet(), suffixStartIndex = null, fullRelayout = false, reason = reason)
        }
        return when (reason) {
            is InvalidationReason.ThemeOrStyleEdit -> InvalidationPlan(
                dirtyBlockIds = orderedBlockIds.toSet(),
                suffixStartIndex = 0,
                fullRelayout = true,
                reason = reason
            )

            is InvalidationReason.HeaderFooterEdit -> {
                val sections = reason.affectedSections
                if (sections == null) {
                    InvalidationPlan(
                        dirtyBlockIds = orderedBlockIds.toSet(),
                        suffixStartIndex = 0,
                        fullRelayout = true,
                        reason = reason
                    )
                } else {
                    val matching = orderedBlockIds
                        .filter { blockSections[it] in sections }
                        .toSet()
                    val startIdx = orderedBlockIds.indexOfFirst { it in matching }
                        .takeIf { it >= 0 }
                    InvalidationPlan(
                        dirtyBlockIds = matching,
                        suffixStartIndex = startIdx,
                        fullRelayout = startIdx == 0,
                        reason = reason
                    )
                }
            }

            is InvalidationReason.TextEdit -> {
                val idx = orderedBlockIds.indexOf(reason.blockId)
                if (idx < 0) {
                    InvalidationPlan(emptySet(), suffixStartIndex = null, fullRelayout = false, reason = reason)
                } else {
                    InvalidationPlan(
                        dirtyBlockIds = setOf(reason.blockId),
                        suffixStartIndex = idx,
                        fullRelayout = false,
                        reason = reason
                    )
                }
            }

            is InvalidationReason.StructureEdit -> {
                val indices = reason.affectedBlockIds.mapNotNull { id ->
                    orderedBlockIds.indexOf(id).takeIf { it >= 0 }
                }
                val startIdx = indices.minOrNull()
                InvalidationPlan(
                    dirtyBlockIds = reason.affectedBlockIds,
                    suffixStartIndex = startIdx,
                    fullRelayout = startIdx == 0,
                    reason = reason
                )
            }

            is InvalidationReason.SectionEdit -> {
                val matching = orderedBlockIds.filter { blockSections[it] == reason.sectionIndex }.toSet()
                val startIdx = orderedBlockIds.indexOfFirst { it in matching }.takeIf { it >= 0 }
                InvalidationPlan(
                    dirtyBlockIds = matching,
                    suffixStartIndex = startIdx,
                    fullRelayout = startIdx == 0,
                    reason = reason
                )
            }

            is InvalidationReason.NumberingEdit -> {
                val matching = orderedBlockIds.filter { blockListIds[it] == reason.listId }.toSet()
                val startIdx = orderedBlockIds.indexOfFirst { it in matching }.takeIf { it >= 0 }
                InvalidationPlan(
                    dirtyBlockIds = matching,
                    suffixStartIndex = startIdx,
                    fullRelayout = startIdx == 0,
                    reason = reason
                )
            }

            is InvalidationReason.ObjectEdit -> {
                val indices = reason.blockIds.mapNotNull { id ->
                    orderedBlockIds.indexOf(id).takeIf { it >= 0 }
                }
                val startIdx = indices.minOrNull()
                InvalidationPlan(
                    dirtyBlockIds = reason.blockIds,
                    suffixStartIndex = startIdx,
                    fullRelayout = startIdx == 0,
                    reason = reason
                )
            }
        }
    }
}
