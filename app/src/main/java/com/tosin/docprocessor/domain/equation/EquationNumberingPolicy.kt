package com.tosin.docprocessor.domain.equation

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Equation numbering policy (WF-P6). Pure and deterministic: numbers are
 * assigned in document order to equations flagged [DocumentElement.Equation.numbered]
 * (or [BlockNode.Equation.numbered] on the rich model). Unnumbered equations
 * are skipped; removing/reordering renumbers automatically on the next pass.
 */
object EquationNumberingPolicy {

    /** Display format for the nth equation, e.g. `(1)`. */
    fun formatNumber(index: Int): String = "($index)"

    /**
     * Assigns display numbers to numbered equations in [elements] (the flat
     * editor element list). Returns element id → number text.
     */
    fun assign(elements: List<DocumentElement>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var n = 0
        for (e in elements) {
            if (e is DocumentElement.Equation && e.numbered) {
                n++
                out[e.id] = formatNumber(n)
            }
        }
        return out
    }

    /** Same as [assign] for the rich block model (writers/parsers). */
    fun assignBlocks(blocks: List<BlockNode>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        var n = 0
        for (b in blocks) {
            if (b is BlockNode.Equation && b.numbered) {
                n++
                out[b.anchorName ?: "eq$n"] = formatNumber(n)
            }
        }
        return out
    }

    /** Anchor/bookmark name for a numbered equation, generating one if absent. */
    fun anchorFor(elementId: String, existing: String?): String =
        existing?.takeIf { it.isNotBlank() } ?: "TDocEq_$elementId"
}
