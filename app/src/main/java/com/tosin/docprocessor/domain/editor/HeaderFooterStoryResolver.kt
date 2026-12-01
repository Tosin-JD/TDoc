package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant

/**
 * Pure story selection/replacement for the rich [ParsedDocument] model
 * (WF-K1/K7). Writers and validators resolve which story applies to a
 * section+variant; the fallback chain walks exact section → previous sections
 * → unscoped document default.
 */
object HeaderFooterStoryResolver {

    /**
     * Selects the story for [kind]+[variant] visible from [sectionIndex].
     * `sectionIndices` empty means unscoped (applies everywhere, including as
     * the "linked to previous" inheritance target).
     */
    fun select(
        stories: List<HeaderFooterStory>,
        kind: com.tosin.docprocessor.domain.document.model.HeaderFooterKind,
        variant: HeaderFooterVariant,
        sectionIndex: Int? = null
    ): HeaderFooterStory? {
        val candidates = stories.filter { it.kind == kind && it.variant == variant }
        if (candidates.isEmpty()) return null
        if (sectionIndex == null) {
            return candidates.firstOrNull { it.sectionIndices.isEmpty() } ?: candidates.first()
        }
        // Exact section scope first.
        candidates.firstOrNull { sectionIndex in it.sectionIndices }?.let { return it }
        // Walk previous sections (link-to-previous).
        for (s in sectionIndex - 1 downTo 0) {
            candidates.firstOrNull { s in it.sectionIndices }?.let { return it }
        }
        // Unscoped document default.
        return candidates.firstOrNull { it.sectionIndices.isEmpty() }
            ?: candidates.firstOrNull { it.sectionIndices.isEmpty() }
            ?: candidates.firstOrNull()
    }

    /**
     * Returns [source] with [edits] applied: stories are matched by
     * kind+variant+section and replaced; untouched stories are preserved.
     * `edits` with `sectionIndices` empty replace the unscoped default.
     */
    fun replaceStories(
        source: ParsedDocument,
        edits: List<HeaderFooterStory>
    ): ParsedDocument {
        if (edits.isEmpty()) return source
        val remaining = source.headerFooters.toMutableList()
        edits.forEach { edit ->
            val index = remaining.indexOfFirst {
                it.kind == edit.kind && it.variant == edit.variant &&
                        it.sectionIndices == edit.sectionIndices
            }
            if (index >= 0) remaining[index] = edit else remaining += edit
        }
        return source.copy(headerFooters = remaining)
    }
}
