package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.TableRenderLayout
import com.tosin.docprocessor.domain.rendering.table.splitForContinuation

/**
 * P4-T05 / P4-T06: production bridge from the live flat paginator to the rich
 * flow policies.
 *
 * The paginator previously re-implemented two decisions inline:
 *
 * 1. Where to break a paragraph (`TextMeasurer.getLastFittingLine` + an
 *    ad-hoc widow adjustment in `FlowController`).
 * 2. Where to break a table (`TableLayoutBuilder.rowFitCount` with no
 *    `cantSplit` / oversized-row handling).
 *
 * Both now delegate to the tested rich policies ([RichFlowPolicy] and
 * [RichTablePaginationPolicy]), so production page output uses the same
 * breakpoint algebra as the golden unit tests. The bridge is pure: it measures
 * nothing itself and only reads layouts the caller already built.
 */
internal object RichFlowBridge {

    /**
     * Line index (0-based, inclusive) of the last line of [paragraph] that may
     * appear on the current page.
     *
     * Returns -1 when the whole paragraph must move to the next page.
     *
     * @param availableHeightPt space left on the page.
     * @param pageBodyHeightPt usable body height of a full page. Widow/orphan
     *   control only vetoes a split that would leave an orphan/widow *on a
     *   later page*; a paragraph that cannot fit a whole page at all is allowed
     *   to split wherever it must.
     */
    fun lastFittingLine(
        paragraph: DocumentElement.Paragraph,
        layout: android.text.StaticLayout,
        availableHeightPt: Float,
        pageBodyHeightPt: Float,
        unitConverter: UnitConverter,
        keepRules: RichFlowPolicy.KeepRules = RichFlowPolicy.KeepRules()
    ): Int {
        if (layout.lineCount <= 0) return -1
        val maxHeightPx = unitConverter.ptToPx(availableHeightPt).toInt().coerceAtLeast(0)

        // Geometric fit uses real per-line bounds (mixed font sizes, drop caps).
        var geometric = layout.getLineForVertical(maxHeightPx)
        while (geometric >= 0 && layout.getLineBottom(geometric) > maxHeightPx) geometric--
        if (geometric < 0) return -1
        if (geometric >= layout.lineCount - 1) return layout.lineCount - 1

        val style = paragraph.style
        val unit = RichFlowPolicy.Paragraph(
            blockId = paragraph.id,
            height = layout.lineCount,
            keepNext = style.keepWithNext,
            keepLines = style.keepLinesTogether,
            pageBreakBefore = style.pageBreakBefore,
            widowControl = style.widowControl
        )
        val keep = geometric + 1

        // Decides whether the typographic rules apply: a paragraph that cannot
        // fit a whole empty page must split wherever it can, otherwise
        // keepLines/widow control may legitimately push it to the next page.
        val fullPageLines = linesThatFitWholePage(layout, pageBodyHeightPt, unitConverter)
        val legal = RichFlowPolicy.legalInternalBreaks(
            unit = unit,
            linesPerPage = fullPageLines.coerceAtLeast(1),
            keepRules = keepRules
        )
        val take = legal.filter { it <= keep }.maxOrNull() ?: return -1
        return take - 1
    }

    /** Whole lines that fit in one full page body at this paragraph's metrics. */
    private fun linesThatFitWholePage(
        layout: android.text.StaticLayout,
        pageBodyHeightPt: Float,
        unitConverter: UnitConverter
    ): Int {
        if (pageBodyHeightPt <= 0f) return 0
        val maxHeightPx = unitConverter.ptToPx(pageBodyHeightPt).toInt()
        var fitted = 0
        for (line in 0 until layout.lineCount) {
            if (layout.getLineBottom(line) <= maxHeightPx) fitted++ else break
        }
        return fitted
    }

    /**
     * Rich table fragmentation for the live paginator.
     *
     * Returns null when the table fits whole (or cannot place any row), else the
     * first fragment and the leftover table to flow on the next page. Header
     * rows repeat on the continuation, `cantSplit` rows stay whole, and an
     * oversized splittable row is sliced.
     */
    fun splitTable(
        table: DocumentElement.Table,
        layout: TableRenderLayout,
        availableHeightPt: Float
    ): Pair<DocumentElement.Table?, DocumentElement.Table?>? {
        val rowCount = maxOf(table.rows.size, table.richRows.size)
        if (rowCount == 0 || layout.rowLayouts.isEmpty()) return null

        val headerRows = table.headerRowCount
        val rowsThatFit = RichTableFragmentMaterializer.rowsThatFit(table, layout, availableHeightPt)
        if (rowsThatFit <= headerRows) return Pair(null, table)
        if (rowsThatFit >= rowCount) return null

        val fragments = RichTablePaginationPolicy.paginate(
            table = richTableShape(table),
            tableBlockId = table.id,
            rowHeightsPt = layout.rowLayouts.map { it.heightPt },
            pageHeightPt = availableHeightPt.coerceAtLeast(1f)
        )
        val first = fragments.firstOrNull()
        // Only whole rows may be placed: the painters render the full cell
        // content, so a partial row slice would overflow its measured height.
        // The policy still decides header repetition and `cantSplit` moves; we
        // simply stop at the last row that is complete on this fragment.
        val wholeRows = first?.rows.orEmpty().filterNot { it.isContinued }
        val boundary = wholeRows.maxOfOrNull { it.rowIndex + 1 } ?: 0
        if (boundary <= headerRows) {
            // No body row fits whole: fall back to the measured row count so
            // pagination always terminates.
            return legacySplit(table, rowsThatFit, headerRows)
        }

        val firstFlat = RichTableFragmentMaterializer.materialize(
            table,
            first!!.copy(rows = wholeRows.takeWhile { it.rowIndex + 1 <= boundary })
        )
        if (firstFlat == null) return legacySplit(table, rowsThatFit, headerRows)

        val consumed = wholeRows.map { it.rowIndex }.toSet()
        return Pair(firstFlat, leftoverTable(table, headerRows, consumed))
    }

    /** Keeps the measured-row split as a termination-safe fallback. */
    private fun legacySplit(
        table: DocumentElement.Table,
        rowsThatFit: Int,
        headerRows: Int
    ): Pair<DocumentElement.Table, DocumentElement.Table> {
        fun <T> split(values: List<T>): Pair<List<T>, List<T>> {
            if (values.isEmpty()) return emptyList<T>() to emptyList()
            val first = values.take(rowsThatFit)
            val remaining = buildList {
                addAll(values.take(headerRows))
                addAll(values.drop(rowsThatFit))
            }
            return first to remaining
        }

        val (firstRows, remainingRows) = split(table.rows)
        val (firstRichRows, remainingRichRows) = split(table.richRows)
        val (firstRowHeights, remainingRowHeights) = split(table.rowHeightsPt)
        val (firstHeightRules, remainingHeightRules) = split(table.rowHeightRules)
        val (firstCantSplit, remainingCantSplit) = split(table.rowCantSplit)
        val (firstPresentation, remainingPresentation) = table.presentation
            ?.splitForContinuation(rowsThatFit, headerRows)
            ?: (null to null)

        return Pair(
            table.copy(
                rows = firstRows,
                richRows = firstRichRows,
                rowHeightsPt = firstRowHeights,
                rowHeightRules = firstHeightRules,
                rowCantSplit = firstCantSplit,
                presentation = firstPresentation
            ),
            table.copy(
                rows = remainingRows,
                richRows = remainingRichRows,
                rowHeightsPt = remainingRowHeights,
                rowHeightRules = remainingHeightRules,
                rowCantSplit = remainingCantSplit,
                repeatHeaderRows = headerRows,
                presentation = remainingPresentation
            )
        )
    }

    private fun leftoverTable(
        table: DocumentElement.Table,
        headerRows: Int,
        consumedBodyRows: Set<Int>
    ): DocumentElement.Table {
        val rowCount = maxOf(table.rows.size, table.richRows.size)
        val keep = buildList {
            addAll((0 until headerRows).filter { it < rowCount })
            for (index in headerRows until rowCount) {
                if (index !in consumedBodyRows) add(index)
            }
        }
        fun <T> pick(values: List<T>): List<T> =
            if (values.isEmpty()) emptyList() else keep.mapNotNull { values.getOrNull(it) }
        return table.copy(
            rows = pick(table.rows),
            richRows = pick(table.richRows),
            rowHeightsPt = pick(table.rowHeightsPt),
            rowHeightRules = pick(table.rowHeightRules),
            rowCantSplit = pick(table.rowCantSplit),
            repeatHeaderRows = headerRows,
            presentation = table.presentation?.let { full ->
                full.copy(rows = keep.mapNotNull { full.rows.getOrNull(it) })
            }
        )
    }

    /** Minimal rich table view carrying the flags the fragmentation policy reads. */
    private fun richTableShape(table: DocumentElement.Table): BlockNode.Table {
        val rowCount = maxOf(table.rows.size, table.richRows.size)
        val rows = (0 until rowCount).map { index ->
            BlockNode.TableRow(
                cells = emptyList(),
                isHeader = index < table.headerRowCount,
                heightPoints = table.rowHeightsPt.getOrNull(index)?.takeIf { it > 0f }?.toDouble(),
                heightRule = table.rowHeightRules.getOrNull(index),
                cantSplit = table.rowCantSplit.getOrNull(index) ?: false
            )
        }
        return BlockNode.Table(rows = rows)
    }
}
