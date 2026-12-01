package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.model.layout.PageModel

/**
 * Decides which output formats support page-range selection and applies a
 * parsed [PageRangeParser.PageSelection] to a paginated page list (WF-S14).
 *
 * Page ranges are meaningful only for fixed-layout outputs: PDF export and
 * printing. Reflowable package formats (DOCX/ODT/RTF/HTML) and plain text do
 * not store content as fixed pages, so slicing them by print pagination would
 * produce surprising results — callers must reject ranges for those targets
 * with [UNSUPPORTED_RANGE_MESSAGE].
 */
object PageSelectionPolicy {

    const val UNSUPPORTED_RANGE_MESSAGE =
        "Page ranges apply only to PDF export and printing. " +
                "Document formats reflow content and always export the whole document."

    /** Output kinds that paginate to fixed pages and therefore support ranges. */
    enum class PaginatedOutput { PDF, PRINT }

    /** True when [output] renders fixed pages and can honor a page range. */
    fun supportsRange(output: PaginatedOutput): Boolean = true

    /** True when a [DocumentOutputTarget] (package/plain-text export) can honor ranges. */
    fun supportsRange(target: DocumentOutputTarget): Boolean = false

    /**
     * Returns the selected [PageModel]s in document order. Page identity is
     * preserved — `index`/`displayPageNumber` keep their original values so
     * headers, footers and page numbers still show the true document position.
     */
    fun selectPages(
        pages: List<PageModel>,
        selection: PageRangeParser.PageSelection
    ): List<PageModel> = pages.filterIndexed { index, _ -> selection.contains(index) }

    /** Convenience: parse [input] then select; returns an error message on failure. */
    fun selectBySpec(
        pages: List<PageModel>,
        input: String,
        currentPageIndex: Int? = null
    ): Result<List<PageModel>> {
        if (input.isBlank() || input.trim().equals("all", ignoreCase = true)) {
            return Result.success(pages)
        }
        return when (val parsed = PageRangeParser.parse(input, pages.size, currentPageIndex)) {
            is PageRangeParser.Result.Success -> Result.success(selectPages(pages, parsed.selection))
            is PageRangeParser.Result.Error -> Result.failure(IllegalArgumentException(parsed.message))
        }
    }
}
