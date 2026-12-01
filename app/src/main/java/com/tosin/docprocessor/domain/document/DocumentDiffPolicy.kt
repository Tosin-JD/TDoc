package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.layouts.MobileContentPolicy

/**
 * Paragraph-level document comparison for side-by-side diff (WF-B23).
 * Produces a flat list of [DiffRow]s aligned by LCS over visible body text;
 * unchanged context is included so the UI can show surrounding paragraphs.
 */
object DocumentDiffPolicy {

    enum class DiffKind { SAME, ADDED, REMOVED, CHANGED }

    data class DiffRow(
        val kind: DiffKind,
        val leftText: String?,
        val rightText: String?,
        val leftIndex: Int?,
        val rightIndex: Int?
    )

    data class ComparisonResult(
        val rows: List<DiffRow>,
        val addedCount: Int,
        val removedCount: Int,
        val changedCount: Int
    ) {
        val hasDifferences: Boolean get() = addedCount + removedCount + changedCount > 0
    }

    fun compare(left: List<DocumentElement>, right: List<DocumentElement>): ComparisonResult {
        val leftTexts = left.mapIndexedNotNull { i, e ->
            MobileContentPolicy.visibleText(e)?.let { i to it }
        }
        val rightTexts = right.mapIndexedNotNull { i, e ->
            MobileContentPolicy.visibleText(e)?.let { i to it }
        }
        val lcs = lcsLengths(leftTexts.map { it.second }, rightTexts.map { it.second })

        val rows = mutableListOf<DiffRow>()
        var i = 0
        var j = 0
        var added = 0
        var removed = 0
        var changed = 0
        while (i < leftTexts.size || j < rightTexts.size) {
            when {
                i < leftTexts.size && j < rightTexts.size &&
                    leftTexts[i].second == rightTexts[j].second -> {
                    rows += DiffRow(DiffKind.SAME, leftTexts[i].second, rightTexts[j].second,
                        leftTexts[i].first, rightTexts[j].first)
                    i++; j++
                }
                i < leftTexts.size && j < rightTexts.size &&
                    lcs[i][j] == lcs[i + 1][j + 1] + 1 -> {
                    // Prefer pairing a same-position change over delete+insert.
                    rows += DiffRow(DiffKind.CHANGED, leftTexts[i].second, rightTexts[j].second,
                        leftTexts[i].first, rightTexts[j].first)
                    changed++
                    i++; j++
                }
                j < rightTexts.size && (i >= leftTexts.size || lcs[i][j + 1] >= lcs[i + 1][j]) -> {
                    rows += DiffRow(DiffKind.ADDED, null, rightTexts[j].second, null, rightTexts[j].first)
                    added++
                    j++
                }
                i < leftTexts.size -> {
                    rows += DiffRow(DiffKind.REMOVED, leftTexts[i].second, null, leftTexts[i].first, null)
                    removed++
                    i++
                }
                else -> { i++; j++ }
            }
        }
        return ComparisonResult(rows, added, removed, changed)
    }

    private fun lcsLengths(a: List<String>, b: List<String>): Array<IntArray> {
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (x in n - 1 downTo 0) {
            for (y in m - 1 downTo 0) {
                dp[x][y] = if (a[x] == b[y]) dp[x + 1][y + 1] + 1
                else maxOf(dp[x + 1][y], dp[x][y + 1])
            }
        }
        return dp
    }
}
