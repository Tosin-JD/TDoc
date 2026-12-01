package com.tosin.docprocessor.domain.style

import com.tosin.docprocessor.domain.document.model.StyleCatalogue

/**
 * Cycle-safe helpers for paragraph-style inheritance relationships (WF-G12).
 *
 * All operations are pure and work against the immutable [StyleCatalogue].
 */
object StyleInheritancePolicy {

    /**
     * Returns true when assigning [proposedBasedOn] as the parent of [styleId]
     * would create a cycle (direct or indirect) in the `basedOn` chain.
     */
    fun wouldCreateCycle(
        catalogue: StyleCatalogue,
        styleId: String,
        proposedBasedOn: String?
    ): Boolean {
        if (proposedBasedOn.isNullOrBlank()) return false
        if (proposedBasedOn == styleId) return true

        val visited = mutableSetOf(styleId)
        var current: String? = proposedBasedOn
        while (current != null) {
            if (!visited.add(current)) return true
            current = catalogue.paragraphStyles[current]?.basedOn
        }
        return false
    }

    /** Style ids that can be selected as `basedOn` for [editingStyleId] without creating a cycle. */
    fun validBasedOnCandidates(
        catalogue: StyleCatalogue,
        editingStyleId: String
    ): List<String> = catalogue.paragraphStyles.keys
        .filterNot { candidateId -> wouldCreateCycle(catalogue, editingStyleId, candidateId) }
        .sorted()

    /** Resolves the full `basedOn` chain for [styleId] from base to derived, cycle-safe. */
    fun inheritanceChain(
        styleId: String?,
        catalogue: StyleCatalogue
    ): List<com.tosin.docprocessor.domain.document.model.style.ParagraphStyle> {
        if (styleId.isNullOrBlank()) return emptyList()
        val chain = mutableListOf<com.tosin.docprocessor.domain.document.model.style.ParagraphStyle>()
        val visited = mutableSetOf<String>()
        var currentId: String? = styleId
        while (currentId != null && visited.add(currentId)) {
            val style = catalogue.paragraphStyles[currentId] ?: break
            chain += style
            currentId = style.basedOn
        }
        return chain.asReversed()
    }
}
