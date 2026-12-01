package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.IndexEntry
import com.tosin.docprocessor.domain.document.model.IndexKind
import com.tosin.docprocessor.domain.document.model.TocEntry

/**
 * Generates an alphabetical document index from marked [IndexEntry] marks
 * (WF-L10). Pure and JVM-testable; entries are sorted A→Z with sub-entries
 * nested, page numbers attached from a caller-supplied mapping.
 */
object IndexGenerator {

    /**
     * @param markedEntries author-marked entries (see
     *        `EditorViewModel.markIndexEntry`)
     * @param autoEntries keyword-driven entries discovered from document text
     * @param pageNumberByAnchor resolves page numbers for entry anchors
     */
    fun generate(
        markedEntries: List<IndexEntry>,
        autoEntries: List<IndexEntry> = emptyList(),
        pageNumberByAnchor: (String?) -> Int? = { null }
    ): BlockNode.IndexBlock {
        val merged = (markedEntries + autoEntries)
            .filter { it.text.isNotBlank() }
            .map { withPageNumbers(it, pageNumberByAnchor) }
        val sorted = merged.sortedBy { it.text.lowercase() }
        return BlockNode.IndexBlock(
            kind = IndexKind.ALPHABETICAL,
            title = "Index",
            entries = sorted.map { it.toTocEntry() },
            fieldInstruction = "INDEX \\c \"2\" \\e \"\" \\h \"A\""
        )
    }

    private fun withPageNumbers(
        entry: IndexEntry,
        resolve: (String?) -> Int?
    ): IndexEntry = entry.copy(
        pageNumber = entry.pageNumber ?: resolve(entry.anchorName),
        subEntries = entry.subEntries.map { withPageNumbers(it, resolve) }
    )

    private fun IndexEntry.toTocEntry(): TocEntry = TocEntry(
        text = text,
        level = 1,
        pageNumber = pageNumber,
        anchorName = anchorName,
        subEntries = subEntries.map { it.toTocEntry() }
    )

    /** Convenience: produces the [BlockNode] list containing just the index. */
    fun blocks(
        markedEntries: List<IndexEntry>,
        autoEntries: List<IndexEntry> = emptyList(),
        pageNumberByAnchor: (String?) -> Int? = { null }
    ): List<BlockNode> = listOf(generate(markedEntries, autoEntries, pageNumberByAnchor))
}
