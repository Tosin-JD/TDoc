package com.tosin.docprocessor.testing

/** Diffs projections into classified losses instead of opaque equality errors. */
object RoundTripDiff {

    fun diff(
        before: RoundTripProjection,
        after: RoundTripProjection,
        ignoreDiagnostics: Boolean = false
    ): List<Loss> {
        val losses = mutableListOf<Loss>()
        compareValues(losses, "texts", LossKind.TEXT_LOSS, before.texts, after.texts)
        compareValues(losses, "formats", LossKind.FORMAT_LOSS, before.formats, after.formats)
        compareValues(losses, "structure", LossKind.STRUCTURE_LOSS, before.structure, after.structure)
        compareSet(losses, "styleIds", LossKind.FORMAT_LOSS, before.styleIds, after.styleIds)
        compareSet(losses, "resources", LossKind.PART_LOSS, before.resources, after.resources)
        compareSet(losses, "headerFooters", LossKind.STRUCTURE_LOSS, before.headerFooters, after.headerFooters)
        compareSet(losses, "comments", LossKind.STRUCTURE_LOSS, before.comments, after.comments)
        compareSet(losses, "notes", LossKind.STRUCTURE_LOSS, before.notes, after.notes)
        compareSet(losses, "opaqueParts", LossKind.PART_LOSS, before.opaqueParts, after.opaqueParts)
        compareSet(losses, "packageParts", LossKind.PART_LOSS, before.packageParts, after.packageParts)
        if (!ignoreDiagnostics) {
            compareSet(losses, "diagnostics", LossKind.DIAGNOSTIC_ONLY, before.diagnostics, after.diagnostics)
        }
        return losses
    }

    /**
     * Compares normalized value counts rather than positions. Parsers routinely
     * flatten spans or synthesize section markers, which would otherwise make a
     * single real loss cascade into unstable index-keyed differences.
     */
    private fun compareValues(
        target: MutableList<Loss>,
        field: String,
        kind: LossKind,
        before: List<String>,
        after: List<String>
    ) {
        val left = before.groupingBy { it }.eachCount()
        val right = after.groupingBy { it }.eachCount()
        (left.keys + right.keys).distinct().sorted().forEach { value ->
            val leftCount = left[value] ?: 0
            val rightCount = right[value] ?: 0
            if (leftCount != rightCount) {
                target += Loss(kind, "$field:$value", "count $leftCount -> $rightCount")
            }
        }
    }

    private fun compareSet(
        target: MutableList<Loss>,
        field: String,
        kind: LossKind,
        before: Collection<String>,
        after: Collection<String>
    ) {
        val left = before.toSet()
        val right = after.toSet()
        (left - right).forEach { target += Loss(kind, "$field:$it", "missing: $it") }
        (right - left).forEach { target += Loss(kind, "$field:$it", "unexpected: $it") }
    }
}
