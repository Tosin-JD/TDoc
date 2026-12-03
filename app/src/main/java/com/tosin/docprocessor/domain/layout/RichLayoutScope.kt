package com.tosin.docprocessor.domain.layout

/**
 * P4-T12: the rich invalidation plan translated into a layout-addressable
 * scope.
 *
 * [RichLayoutPlanMapper] already resolves rich dirty block ids onto flat
 * projection indices. Carrying the *whole* scope (not a single starting index)
 * lets the paginator distinguish:
 *
 * - a pure suffix edit (one contiguous region from [suffixStartIndex]) — the
 *   only case where prefix page reuse is sound;
 * - a scattered edit (dirty indices that are not contiguous from the suffix
 *   start) — repagination must restart at the earliest dirty index and may not
 *   reuse pages that contain a later dirty block;
 * - a full relayout.
 *
 * The edit class ([reason]) is preserved so diagnostics and tests can assert
 * that a table edit, header edit, object edit, etc. produced the expected
 * invalidation rather than silently collapsing to a text edit.
 */
data class RichLayoutScope(
    /** Flat projection indices covered by the rich dirty set. */
    val dirtyElementIndices: Set<Int>,
    /** Earliest index that must be laid out again. */
    val suffixStartIndex: Int?,
    val fullRelayout: Boolean,
    val reason: LayoutDependencyGraph.InvalidationReason?
) {
    /** True when every dirty index starts at [suffixStartIndex] and is contiguous. */
    val isPureSuffix: Boolean
        get() {
            if (fullRelayout) return false
            val start = suffixStartIndex ?: return false
            if (dirtyElementIndices.isEmpty()) return true
            return dirtyElementIndices.minOrNull() == start &&
                dirtyElementIndices.size == (dirtyElementIndices.maxOrNull()!! - start + 1)
        }

    /** Highest dirty index, or null when the scope is suffix-only/empty. */
    val lastDirtyIndex: Int? get() = dirtyElementIndices.maxOrNull()

    companion object {
        val Full = RichLayoutScope(
            dirtyElementIndices = emptySet(),
            suffixStartIndex = 0,
            fullRelayout = true,
            reason = null
        )

        /** Builds a scope from the mapper's flat plan. */
        fun from(plan: RichLayoutPlanMapper.FlatPlan): RichLayoutScope = RichLayoutScope(
            dirtyElementIndices = plan.dirtyElementIndices,
            suffixStartIndex = plan.changedElementIndex,
            fullRelayout = plan.fullRelayout,
            reason = plan.reason
        )
    }
}
