package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.model.DocumentBlock

/**
 * Translates a rich-document [LayoutDependencyGraph.InvalidationPlan] into the
 * flat projection index the incremental paginator consumes (P4-T12 / P5-T11).
 *
 * Rich block ids are authoritative. The flat projection is only a compatibility
 * view, so a plan that cannot be resolved against it must fall back to full
 * pagination rather than reusing a possibly stale prefix page.
 */
object RichLayoutPlanMapper {

    data class FlatPlan(
        val fullRelayout: Boolean,
        val changedElementIndex: Int?,
        /** Every flat element index covered by the rich dirty set (P4-T12). */
        val dirtyElementIndices: Set<Int> = emptySet(),
        /** Rich edit class that produced the plan, when resolvable. */
        val reason: LayoutDependencyGraph.InvalidationReason? = null
    ) {
        companion object {
            val None = FlatPlan(fullRelayout = false, changedElementIndex = null)
        }
    }

    fun map(
        plan: LayoutDependencyGraph.InvalidationPlan?,
        elements: List<DocumentBlock>
    ): FlatPlan {
        if (plan == null) return FlatPlan.None
        if (plan.fullRelayout) {
            return FlatPlan(fullRelayout = true, changedElementIndex = null, reason = plan.reason)
        }
        if (plan.dirtyBlockIds.isEmpty()) {
            return FlatPlan(fullRelayout = false, changedElementIndex = null, reason = plan.reason)
        }

        val indexById = HashMap<String, Int>(elements.size)
        elements.forEachIndexed { index, element ->
            indexById.putIfAbsent(element.id, index)
        }

        val indices = LinkedHashSet<Int>()
        plan.dirtyBlockIds.forEach { blockId ->
            val index = indexById[blockId] ?: return FlatPlan(
                fullRelayout = true,
                changedElementIndex = null,
                reason = plan.reason
            )
            indices += index
        }

        return FlatPlan(
            fullRelayout = false,
            changedElementIndex = indices.minOrNull(),
            dirtyElementIndices = indices,
            reason = plan.reason
        )
    }
}
