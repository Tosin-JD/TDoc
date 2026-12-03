package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout

/**
 * P4-T06: materialises a [RichTablePaginationPolicy.TableFragment] onto flat
 * projection table fragments.
 *
 * The rich policy decides *where* rows break (repeated headers, `cantSplit`
 * rows, sliced oversized rows). This adapter applies that decision to the flat
 * [DocumentElement.Table] the renderers already understand, so the live
 * paginator can adopt rich fragmentation without rewriting the painters.
 *
 * Row identity is preserved: a sliced row repeats on both fragments, so
 * cursor/selection remap (which keys on the owning table block id plus source
 * row index) still resolves the same model row on either page.
 */
object RichTableFragmentMaterializer {

    /**
     * Builds the flat table fragment for [fragment], or null when it holds no
     * rows.
     *
     * @param table full projected table; its row lists are parallel.
     * @param fragment the rich page fragment to materialise.
     */
    fun materialize(
        table: DocumentElement.Table,
        fragment: RichTablePaginationPolicy.TableFragment
    ): DocumentElement.Table? {
        val headerRows = fragment.repeatedHeaderRows.coerceAtLeast(0)
        val bodyRowIndices = fragment.rows.map { it.rowIndex }
        if (headerRows == 0 && bodyRowIndices.isEmpty()) return null

        val selected = LinkedHashSet<Int>()
        for (index in 0 until headerRows.coerceAtMost(table.rows.size)) selected += index
        bodyRowIndices.forEach { index ->
            if (index in table.rows.indices) selected += index
        }
        if (selected.isEmpty()) return null
        val order = selected.toList()

        fun <T> pick(values: List<T>): List<T> =
            if (values.isEmpty()) emptyList() else order.mapNotNull { values.getOrNull(it) }

        // A continued row only reserves its slice height on this fragment. Whole
        // rows keep their authored height (or the measured fallback).
        val sliceHeights = fragment.rows.associate { it.rowIndex to it.heightPt }
        val rowHeights = order.map { index ->
            val original = table.rowHeightsPt.getOrNull(index) ?: 0f
            when (val slice = sliceHeights[index]) {
                null -> original
                else -> if (original <= 0f) slice else minOf(original, slice)
            }
        }

        val selectedCantSplit = order.map { index ->
            table.rowCantSplit.getOrNull(index) ?: false
        }

        val presentation = table.presentation?.let { full ->
            if (order.size >= full.rows.size) full
            else full.copy(rows = full.rows.take(order.size))
        }

        return table.copy(
            rows = pick(table.rows),
            richRows = pick(table.richRows),
            rowHeightsPt = rowHeights,
            rowHeightRules = pick(table.rowHeightRules),
            rowCantSplit = selectedCantSplit,
            // Headers are materialised explicitly above; do not let the
            // renderer repeat them a second time on this fragment.
            repeatHeaderRows = 0,
            hasHeader = headerRows > 0,
            presentation = presentation
        )
    }

    /**
     * Counts rows of [table] that fit in [availableHeightPt] using the measured
     * layout. [TableLayoutBuilder] stays the single owner of row measurement.
     */
    fun rowsThatFit(
        table: DocumentElement.Table,
        layout: TableRenderLayout,
        availableHeightPt: Float
    ): Int {
        var consumed = 0f
        var fitted = 0
        // Sequential layout: stop at the first row that does not fit.
        for (row in layout.rowLayouts) {
            val next = consumed + row.heightPt
            if (next > availableHeightPt) break
            consumed = next
            fitted++
        }
        return fitted.coerceAtMost(maxOf(table.rows.size, table.richRows.size))
    }
}
