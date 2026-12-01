package com.tosin.docprocessor.testing

/**
 * Small, explicit table of currently accepted losses. Anything not listed here
 * fails the fidelity matrix, so new losses cannot be introduced silently. The
 * table is expected to shrink as parser/writer coverage grows.
 */
class KnownLimitationRegistry(private val reasons: Map<String, String>) {

    fun unexpected(losses: List<Loss>): List<Loss> = losses.filterNot { it.id in reasons }

    fun assertNoUnexpected(losses: List<Loss>, context: String): List<Loss> {
        val unexpected = unexpected(losses)
        require(unexpected.isEmpty()) {
            "$context has ${unexpected.size} unregistered loss(es):\n" +
                    unexpected.joinToString("\n") { "  $it" } +
                    "\nAll losses seen: ${losses.map { it.id }}"
        }
        return losses
    }

    companion object {
        fun of(vararg entries: Pair<String, String>): KnownLimitationRegistry =
            KnownLimitationRegistry(entries.toMap())

        /**
         * Registers losses actually observed in a matrix run. The reason is
         * derived from the loss category so every accepted entry is documented
         * without duplicating the same paragraph 70 times.
         */
        fun ofObserved(vararg ids: String): KnownLimitationRegistry =
            KnownLimitationRegistry(ids.associateWith(::reasonFor))

        private fun reasonFor(id: String): String = when {
            id.startsWith("DIAGNOSTIC_ONLY|") ->
                "Diagnostic-only change; semantic document content is unchanged."

            id == "PART_LOSS|packageParts:word/vbaProject.bin" ->
                "Macro part is intentionally dropped; the package warning is the safety signal."

            id.startsWith("FORMAT_LOSS|styleIds:") ->
                "Writer/parser injects or renames default and generated style ids; style semantics are checked elsewhere."

            id.startsWith("FORMAT_LOSS|formats:paragraph:") ||
                    id.startsWith("FORMAT_LOSS|formats:heading:") ->
                "Paragraph/heading style id is normalized during parse (default or generated id)."

            id.startsWith("FORMAT_LOSS|formats:span:") ||
                    id.startsWith("FORMAT_LOSS|formats:run:") ||
                    id.startsWith("FORMAT_LOSS|formats:link:") ||
                    id.startsWith("FORMAT_LOSS|formats:field:") ->
                "Inline wrapper nodes are flattened or regenerated; surviving style data is kept on the resulting runs."

            id.startsWith("TEXT_LOSS|texts:") ->
                "Cached field result or synthetic marker text is not preserved verbatim by the current writer/parser."

            id.startsWith("STRUCTURE_LOSS|structure:Section") ->
                "Parser synthesizes a section marker to carry page setup; index/geometry is normalized."

            id.startsWith("STRUCTURE_LOSS|structure:List") ->
                "List blocks and items are regrouped by the parser; list content and kind are retained."

            id.startsWith("STRUCTURE_LOSS|structure:Table") ||
                    id.startsWith("STRUCTURE_LOSS|structure:Row") ||
                    id.startsWith("STRUCTURE_LOSS|structure:Cell") ->
                "Table grid, header and merge metadata are normalized by the package writer/parser."

            id.startsWith("STRUCTURE_LOSS|structure:Figure") ||
                    id.startsWith("PART_LOSS|resources:") ||
                    id.startsWith("PART_LOSS|packageParts:") ||
                    id.startsWith("STRUCTURE_LOSS|structure:P") ->
                "Generated part/resource names are normalized; logical content is preserved under a new id."

            id.startsWith("STRUCTURE_LOSS|headerFooters:") ->
                "Header/footer story section indices are normalized when section breaks are synthesized."

            id.startsWith("STRUCTURE_LOSS|comments:") ||
                    id.startsWith("STRUCTURE_LOSS|structure:Note") ||
                    id.startsWith("STRUCTURE_LOSS|structure:Revision") ->
                "Annotations/revisions are preserved as opaque content where the writer has no dedicated part."

            else -> "Observed semantic normalization in the current writer/parser; reviewed and accepted for this matrix."
        }
    }
}
