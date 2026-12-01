package com.tosin.docprocessor.ui.components.table

data class TableLayoutResult(
    val columnWidthsDp: List<Float>,
    val totalWidthDp: Float,
    val requiresScroll: Boolean
)

/**
 * Pure, Compose-free column width solver.
 *
 * Behaviour:
 * - When [preferredWidthsDp] is supplied (source grid widths converted to
 *   dp), columns keep those proportions, scaled to the available width.
 * - Otherwise columns are distributed proportionally to their content
 *   [columnWeights].
 * - When the viewport is too narrow, every column bottoms out at
 *   [TableLayoutConfig.minColumnWidthDp]; the total then exceeds the viewport
 *   and [TableLayoutResult.requiresScroll] becomes true so the UI can scroll.
 */
object TableColumnSizer {
    private const val EPSILON = 0.5f

    fun compute(
        columnWeights: List<Float>,
        availableWidthDp: Float,
        config: TableLayoutConfig = TableLayoutConfig.Default,
        preferredWidthsDp: List<Float>? = null
    ): TableLayoutResult {
        val count = columnWeights.size
        if (count == 0) return TableLayoutResult(emptyList(), 0f, false)

        val safeAvailable = availableWidthDp.coerceAtLeast(0f)
        val min = config.minColumnWidthDp
        val max = config.maxColumnWidthDp

        val widths = MutableList(count) { index ->
            val base = when {
                preferredWidthsDp != null && preferredWidthsDp.size == count &&
                    preferredWidthsDp.sum() > 0f -> {
                    val scale = safeAvailable / preferredWidthsDp.sum()
                    preferredWidthsDp[index] * scale
                }
                else -> {
                    val weightSum = columnWeights.sum().takeIf { it > 0f } ?: count.toFloat()
                    safeAvailable * (columnWeights[index] / weightSum)
                }
            }
            base.coerceIn(min, max)
        }
        distributeSlack(widths, safeAvailable, max)
        if (count * min <= safeAvailable + EPSILON) {
            shrinkOverflow(widths, safeAvailable, min)
        }

        val total = widths.sum()
        return TableLayoutResult(
            columnWidthsDp = widths,
            totalWidthDp = maxOf(total, safeAvailable),
            requiresScroll = total > safeAvailable + EPSILON
        )
    }

    /**
     * When clamping narrow columns up to [min] pushes the total past [available]
     * even though `count * min <= available`, proportionally trim columns above [min].
     */
    private fun shrinkOverflow(widths: MutableList<Float>, available: Float, min: Float) {
        var overflow = widths.sum() - available
        if (overflow <= EPSILON) return

        var iterations = 0
        while (overflow > EPSILON && iterations < widths.size) {
            val reducible = widths.indices.filter { widths[it] > min + EPSILON }
            if (reducible.isEmpty()) return

            val totalExcess = reducible.sumOf { (widths[it] - min).toDouble() }.toFloat()
            if (totalExcess <= EPSILON) return

            var trimmed = 0f
            reducible.forEach { index ->
                val room = (widths[index] - min).coerceAtLeast(0f)
                val cut = minOf(room, overflow * (room / totalExcess))
                widths[index] -= cut
                trimmed += cut
            }
            if (trimmed <= EPSILON) return
            overflow -= trimmed
            iterations++
        }
    }

    /**
     * Water-filling: hand leftover horizontal space to columns that are still
     * below [max], so wide screens stretch to the full available width.
     */
    private fun distributeSlack(widths: MutableList<Float>, available: Float, max: Float) {
        var slack = available - widths.sum()
        if (slack <= EPSILON) return

        var iterations = 0
        while (slack > EPSILON && iterations < widths.size) {
            val expandable = widths.indices.filter { widths[it] < max - EPSILON }
            if (expandable.isEmpty()) return

            val share = slack / expandable.size
            var consumed = 0f
            expandable.forEach { index ->
                val room = (max - widths[index]).coerceAtLeast(0f)
                val add = minOf(share, room)
                widths[index] += add
                consumed += add
            }
            if (consumed <= EPSILON) return
            slack -= consumed
            iterations++
        }
    }
}
