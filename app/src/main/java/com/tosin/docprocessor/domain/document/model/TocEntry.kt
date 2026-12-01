package com.tosin.docprocessor.domain.document.model

/**
 * One entry inside a [BlockNode.IndexBlock] (WF-L6–L10): a TOC line, a
 * figure/table/equation caption index entry, or an index entry. [pageNumber]
 * is a cached display value from the last pagination pass; exporters emit the
 * field code so consumers recompute it.
 */
data class TocEntry(
    val text: String,
    val level: Int = 1,
    val pageNumber: Int? = null,
    /** Bookmark/outline anchor the entry links to (WF-L8). */
    val anchorName: String? = null,
    /** Sub-entries for multi-level indexes (WF-L10). */
    val subEntries: List<TocEntry> = emptyList()
)

/**
 * A marked index entry collected by [com.tosin.docprocessor.domain.document.IndexGenerator]
 * (WF-L10). [id] is stable across regeneration so marks survive edits.
 */
data class IndexEntry(
    val id: String,
    val text: String,
    val subEntries: List<IndexEntry> = emptyList(),
    val pageNumber: Int? = null,
    val anchorName: String? = null
)
