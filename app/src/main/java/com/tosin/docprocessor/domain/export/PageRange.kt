package com.tosin.docprocessor.domain.export

/**
 * User-facing page selection for paginated outputs (WF-S14): PDF export and
 * printing. Package formats (DOCX/ODT/RTF/HTML/TXT) are reflowable and do not
 * support page ranges — see [PageSelectionPolicy].
 *
 * Accepted input syntax:
 * - `"all"` or blank → every page
 * - `"current"` → the page shown in the preview (requires [currentPageIndex])
 * - comma-separated items, each `n` or `n-m` (1-based, inclusive), e.g. `1,3-5,8`
 *
 * Numbers are clamped to `[1, totalPages]`, duplicates are removed and the
 * result is always sorted ascending.
 */
object PageRangeParser {

    sealed interface Result {
        data class Success(val selection: PageSelection) : Result
        data class Error(val message: String) : Result
    }

    /** A normalized set of 0-based page indices, sorted ascending. */
    data class PageSelection(val indices: List<Int>) {
        fun contains(index: Int): Boolean = index in indices
    }

    fun parse(
        input: String,
        totalPages: Int,
        currentPageIndex: Int? = null
    ): Result {
        if (totalPages <= 0) return Result.Error("The document has no pages yet.")
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.equals("all", ignoreCase = true)) {
            return Result.Success(PageSelection((0 until totalPages).toList()))
        }
        if (trimmed.equals("current", ignoreCase = true)) {
            val index = currentPageIndex
                ?: return Result.Error("\"current\" requires an active page.")
            if (index !in 0 until totalPages) {
                return Result.Error("The current page is outside the document.")
            }
            return Result.Success(PageSelection(listOf(index)))
        }

        val selected = sortedSetOf<Int>()
        for (token in trimmed.split(',')) {
            val item = token.trim()
            if (item.isEmpty()) return Result.Error("Empty item in page range \"$input\".")
            val bounds = item.split('-', '–', '—')
            when {
                bounds.size == 1 -> {
                    val page = bounds[0].toIntOrNull()
                        ?: return Result.Error("\"$item\" is not a page number.")
                    if (page < 1) return Result.Error("Page numbers start at 1.")
                    selected += page.coerceAtMost(totalPages) - 1
                }

                bounds.size == 2 -> {
                    val start = bounds[0].toIntOrNull()
                    val end = bounds[1].toIntOrNull()
                    if (start == null || end == null) {
                        return Result.Error("\"$item\" is not a valid page range.")
                    }
                    if (start < 1 || end < start) {
                        return Result.Error("Invalid range \"$item\" (expected start-end, 1-based).")
                    }
                    val clampedStart = start - 1
                    val clampedEnd = (end.coerceAtMost(totalPages)) - 1
                    if (clampedStart <= clampedEnd) selected += clampedStart..clampedEnd
                }

                else -> return Result.Error("\"$item\" is not a valid page range.")
            }
        }
        if (selected.isEmpty()) {
            return Result.Error("The page range \"$input\" selects no pages.")
        }
        return Result.Success(PageSelection(selected.toList()))
    }
}
