package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.BlockNode

/**
 * P4-T06/P4-T11: rich table fragmentation policy.
 *
 * Splits a rich [BlockNode.Table] into page fragments using measured row
 * heights. Fragments carry stable model identities — the owning table block
 * id plus source row indices — so cursors and selections remap across pages
 * without depending on `LazyColumn` item lifecycles.
 *
 * Rules:
 * - Leading `isHeader` rows repeat on every fragment (Word `w:tblHeader`).
 * - `cantSplit` rows are atomic: they move to the next fragment whole, or
 *   occupy their own fragment when taller than a page.
 * - Splittable rows taller than the remaining space continue on the next
 *   fragment as [RowSlice] parts; a row taller than a whole page is sliced
 *   across as many fragments as needed.
 * - A fragment never contains only repeated headers; when no body row fits
 *   even on an empty page the row is sliced anyway (or placed whole when
 *   `cantSplit`) so pagination always terminates.
 */
object RichTablePaginationPolicy {

    /** A (possibly partial) row placement inside a fragment. */
    data class RowSlice(
        val rowIndex: Int,
        /** Height of this slice in points; sums to the row's full height. */
        val heightPt: Float,
        /** True when this slice continues the row from the previous fragment. */
        val isContinuation: Boolean = false,
        /** True when the row continues on a later fragment. */
        val isContinued: Boolean = false
    ) {
        /** Stable model identity of this slice: table row + part ordinal. */
        fun key(tableBlockId: String, partIndex: Int): String =
            "$tableBlockId:row:$rowIndex:part:$partIndex"
    }

    data class TableFragment(
        /** Index of this fragment within the table (0-based, stable). */
        val fragmentIndex: Int,
        /** Body rows placed on this fragment, in order, with slices. */
        val rows: List<RowSlice>,
        /** Number of leading header rows repeated on this fragment. */
        val repeatedHeaderRows: Int,
        /** Sum of slice heights on this fragment (excluding repeated headers). */
        val bodyHeightPt: Float
    ) {
        val isEmpty: Boolean get() = rows.isEmpty()
    }

    /**
     * Fragments [table] for pages of [pageHeightPt].
     *
     * @param tableBlockId stable id of the owning table block (nullable for
     *   callers without one); used only for slice keys.
     * @param rowHeightsPt measured height per row index; rows missing a
     *   measurement fall back to [minRowHeightPt] or their authored
     *   `heightPoints`.
     * @param pageHeightPt usable vertical space per page.
     */
    fun paginate(
        table: BlockNode.Table,
        tableBlockId: String? = null,
        rowHeightsPt: List<Float> = emptyList(),
        pageHeightPt: Float,
        minRowHeightPt: Float = 1f
    ): List<TableFragment> {
        if (pageHeightPt <= 0f || table.rows.isEmpty()) return emptyList()

        val firstBody = table.rows.indexOfFirst { !it.isHeader }
        val headerCount = if (firstBody < 0) table.rows.size else firstBody
        val bodyRows = table.rows.drop(headerCount)
        if (bodyRows.isEmpty()) return emptyList()

        fun rowHeight(index: Int): Float {
            val measured = rowHeightsPt.getOrNull(index)?.takeIf { it > 0f }
            val authored = table.rows.getOrNull(index)?.heightPoints?.toFloat()
                ?.takeIf { it > 0f }
            return measured ?: authored ?: minRowHeightPt
        }

        val headerHeight = (0 until headerCount).sumOf { rowHeight(it).toDouble() }.toFloat()
        val usableHeight = (pageHeightPt - headerHeight).coerceAtLeast(minRowHeightPt)

        val fragments = mutableListOf<TableFragment>()
        var fragmentRows = mutableListOf<RowSlice>()
        var usedHeight = 0f
        var rowIndex = headerCount

        fun flush() {
            if (fragmentRows.isNotEmpty()) {
                fragments += TableFragment(
                    fragmentIndex = fragments.size,
                    rows = fragmentRows.toList(),
                    repeatedHeaderRows = headerCount,
                    bodyHeightPt = usedHeight
                )
                fragmentRows = mutableListOf()
                usedHeight = 0f
            }
        }

        while (rowIndex < table.rows.size) {
            val row = table.rows[rowIndex]
            val height = rowHeight(rowIndex)
            var remaining = usableHeight - usedHeight
            if (remaining <= 0f && fragmentRows.isNotEmpty()) {
                flush()
                remaining = usableHeight
            }

            when {
                // Row fits whole in the remaining space.
                height <= remaining -> {
                    fragmentRows += RowSlice(rowIndex, height)
                    usedHeight += height
                    rowIndex++
                }

                // Atomic row that does not fit: move it to the next fragment,
                // or place it alone when it exceeds a whole page.
                row.cantSplit -> {
                    if (fragmentRows.isEmpty()) {
                        fragmentRows += RowSlice(rowIndex, height)
                        usedHeight += height
                        rowIndex++
                    } else {
                        flush()
                    }
                }

                // Splittable row: slice it across fragments. The first slice
                // starts the row; continuation slices carry isContinuation.
                else -> {
                    var left = height
                    var first = true
                    while (left > 0f) {
                        val space = usableHeight - usedHeight
                        if (space <= 0f) {
                            flush()
                            continue
                        }
                        val take = minOf(space, left)
                        fragmentRows += RowSlice(
                            rowIndex = rowIndex,
                            heightPt = take,
                            isContinuation = !first,
                            isContinued = take < left
                        )
                        usedHeight += take
                        left -= take
                        first = false
                        if (left > 0f) flush()
                    }
                    rowIndex++
                }
            }
        }
        flush()

        // Slice part ordinals are positional; annotate via key() callers.
        return fragments
    }

    /**
     * Maps a laid-out row index back to the fragment that contains (the start
     * of) it — used by cursor/selection remapping across pages.
     */
    fun fragmentForRow(fragments: List<TableFragment>, rowIndex: Int): TableFragment? =
        fragments.firstOrNull { fragment -> fragment.rows.any { it.rowIndex == rowIndex } }

    /** First fragment index containing any slice of [rowIndex]. */
    fun fragmentIndexForRow(fragments: List<TableFragment>, rowIndex: Int): Int? =
        fragmentForRow(fragments, rowIndex)?.fragmentIndex
}
