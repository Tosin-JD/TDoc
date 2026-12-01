package com.tosin.docprocessor.domain.browser

/**
 * Pure ordering/filtering rules for SAF browser entries (WF-A20). Directories
 * always sort first and are never hidden by the file-type filter.
 */
object BrowserEntryPolicy {

    fun applyFilter(
        entries: List<BrowserEntry>,
        filter: DocumentBrowserFilter
    ): List<BrowserEntry> {
        if (filter == DocumentBrowserFilter.ALL) return entries
        return entries.filter { entry ->
            entry.isDirectory ||
                DocumentBrowserFilter.categoryOf(entry.mimeType, entry.name) == filter
        }
    }

    /** Directories first, then files by last-modified descending (undated last). */
    fun sort(entries: List<BrowserEntry>): List<BrowserEntry> =
        entries.sortedWith(
            compareByDescending<BrowserEntry> { it.isDirectory }
                .thenByDescending { it.lastModified ?: Long.MIN_VALUE }
        )
}
