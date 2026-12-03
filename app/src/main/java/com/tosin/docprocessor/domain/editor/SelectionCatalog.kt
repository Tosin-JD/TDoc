package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Ordered catalog of selectable text surfaces for cross-element gestures.
 *
 * The catalog is a pure-Kotlin projection of the compatibility element list:
 * it carries the surface ids, kinds, content lengths and text needed by
 * [CrossSelectionPolicy] without exposing [DocumentElement] to gesture code.
 * During the rich-model migration the flat projection remains the addressing
 * scheme for live fields; the catalog keeps that dependency at the factory
 * boundary so layout/selection consumers never touch element types.
 */
class SelectionCatalog internal constructor(
    internal val entries: List<Entry>
) {

    /** One projected element in document order. */
    data class Entry(
        val elementId: String,
        val kind: DocumentSelection.Kind,
        val contentLength: Int,
        val contentText: String,
        val orderIndex: Int
    ) {
        val isTextBlock: Boolean get() = contentLength > 0
    }

    fun entry(elementId: String): Entry? = entries.firstOrNull { it.elementId == elementId }

    /** Document-order index of [elementId], or -1 when unknown. */
    fun indexOf(elementId: String): Int = entries.indexOfFirst { it.elementId == elementId }

    fun kindOf(elementId: String): DocumentSelection.Kind =
        entry(elementId)?.kind ?: DocumentSelection.Kind.PARAGRAPH_TEXT

    fun textOf(elementId: String): String? = entry(elementId)?.contentText

    /** Selectable text blocks in document order (empty blocks excluded). */
    fun textBlocks(): List<CrossSelectionPolicy.TextBlock> = entries.mapNotNull { entry ->
        if (!entry.isTextBlock) return@mapNotNull null
        CrossSelectionPolicy.TextBlock(
            elementId = entry.elementId,
            kind = entry.kind,
            length = entry.contentLength,
            elementIndex = entry.orderIndex
        )
    }

    /** elementId → document-order index used by [CrossSelectionPolicy.normalize]. */
    fun orderMap(): Map<String, Int> = entries.associate { it.elementId to it.orderIndex }

    /** Word at [offset] inside [elementId], matching [SelectionGranularityPolicy.word]. */
    fun word(elementId: String, offset: Int): DocumentSelection.Range? {
        val entry = entry(elementId) ?: return null
        val text = entry.contentText
        if (text.isEmpty()) return null
        val range = WordBoundaryPolicy.wordRangeAt(text, offset) ?: return null
        return DocumentSelection.Range(entry.elementId, range.first, range.last + 1, entry.kind)
    }

    companion object {
        /** Builds a catalog from the compatibility flat projection. */
        fun fromElements(elements: List<DocumentElement>): SelectionCatalog =
            SelectionCatalogFactory.fromElements(elements)
    }
}

/** Factory boundary between the flat projection and [SelectionCatalog]. */
object SelectionCatalogFactory {

    fun fromElements(elements: List<DocumentElement>): SelectionCatalog {
        val entries = elements.mapIndexed { index, element ->
            SelectionCatalog.Entry(
                elementId = element.id,
                kind = SelectionGranularityPolicy.kindOf(element),
                contentLength = SelectionGranularityPolicy.contentLength(element),
                contentText = SelectionGranularityPolicy.contentText(element),
                orderIndex = index
            )
        }
        return SelectionCatalog(entries)
    }
}
