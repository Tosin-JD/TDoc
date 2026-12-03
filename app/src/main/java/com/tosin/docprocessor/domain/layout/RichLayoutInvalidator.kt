package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal

/**
 * P4-T12: rich pagination-context invalidation.
 *
 * Diffs two rich [ParsedDocument] revisions and produces a
 * [LayoutDependencyGraph.InvalidationPlan]: which blocks are dirty, where
 * suffix repagination can start, and when a full relayout is required.
 * Small text edits degrade to a single-block dirty region; structural,
 * object, section, story, numbering and style changes invalidate the correct
 * context; unresolved cases fall back to full pagination.
 */
class RichLayoutInvalidator(
    private val graph: LayoutDependencyGraph = LayoutDependencyGraph()
) {

    /** Result of comparing two rich document revisions. */
    data class RichDocumentDiff(
        /** Top-level body block ids whose content changed in place. */
        val changedBlockIds: Set<String>,
        val addedBlockIds: Set<String>,
        val removedBlockIds: Set<String>,
        /** Story keys (`kind:variant:indices`) whose blocks changed. */
        val changedStoryKeys: Set<String>,
        /** Section indices whose [SectionStyle] changed. */
        val changedSectionIndices: Set<Int>,
        val stylesChanged: Boolean,
        val settingsChanged: Boolean
    ) {
        val hasChanges: Boolean
            get() = changedBlockIds.isNotEmpty() || addedBlockIds.isNotEmpty() ||
                    removedBlockIds.isNotEmpty() || changedStoryKeys.isNotEmpty() ||
                    changedSectionIndices.isNotEmpty() || stylesChanged || settingsChanged
    }

    /** Diffs [before] against [after]; null [before] means everything is new. */
    fun diff(before: ParsedDocument?, after: ParsedDocument): RichDocumentDiff {
        if (before == null) {
            return RichDocumentDiff(
                changedBlockIds = emptySet(),
                addedBlockIds = RichLayoutDependencies.build(after).orderedBlockIds.toSet(),
                removedBlockIds = emptySet(),
                changedStoryKeys = emptySet(),
                changedSectionIndices = emptySet(),
                stylesChanged = true,
                settingsChanged = true
            )
        }

        val beforeLocations = RichDocumentTraversal.allBlocks(before, includeStories = false)
            .filter { it.depth == 0 }
            .associateBy { it.id.value }
        val afterLocations = RichDocumentTraversal.allBlocks(after, includeStories = false)
            .filter { it.depth == 0 }
            .associateBy { it.id.value }

        val changed = mutableSetOf<String>()
        val added = mutableSetOf<String>()
        val removed = mutableSetOf<String>()
        afterLocations.forEach { (id, location) ->
            val previous = beforeLocations[id]
            when {
                previous == null -> added += id
                previous.block != location.block -> changed += id
            }
        }
        beforeLocations.keys.forEach { id ->
            if (id !in afterLocations) removed += id
        }

        val changedStories = mutableSetOf<String>()
        val beforeStories = before.headerFooters.associateBy {
            RichLayoutDependencies.storyKey(it)
        }
        after.headerFooters.forEach { story ->
            val key = RichLayoutDependencies.storyKey(story)
            val previous = beforeStories[key]
            if (previous == null || previous.blocks != story.blocks ||
                previous.sectionIndices != story.sectionIndices
            ) {
                changedStories += key
            }
        }
        beforeStories.keys.forEach { key ->
            if (after.headerFooters.none { RichLayoutDependencies.storyKey(it) == key }) {
                changedStories += key
            }
        }

        val changedSections = mutableSetOf<Int>()
        val maxSections = maxOf(before.sections.size, after.sections.size)
        for (i in 0 until maxSections) {
            val b = before.sections.getOrNull(i)
            val a = after.sections.getOrNull(i)
            if (b != a) changedSections += i
        }

        return RichDocumentDiff(
            changedBlockIds = changed,
            addedBlockIds = added,
            removedBlockIds = removed,
            changedStoryKeys = changedStories,
            changedSectionIndices = changedSections,
            stylesChanged = before.styles != after.styles,
            settingsChanged = before.settings != after.settings
        )
    }

    /**
     * Computes the invalidation plan for [diff] against the dependency index
     * built from [document] (preferably the *new* revision).
     */
    fun plan(
        index: RichLayoutDependencies,
        diff: RichDocumentDiff
    ): LayoutDependencyGraph.InvalidationPlan {
        if (diff.stylesChanged || diff.settingsChanged) {
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.ThemeOrStyleEdit
            )
        }

        // Section style changes invalidate their whole section flow.
        diff.changedSectionIndices.minOrNull()?.let { first ->
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.SectionEdit(first)
            )
        }

        // Story changes invalidate only the sections the story reaches;
        // unscoped (linked) stories reach every section → full relayout.
        if (diff.changedStoryKeys.isNotEmpty()) {
            val sections = mutableSetOf<Int>()
            var unscoped = false
            diff.changedStoryKeys.forEach { key ->
                if (!index.storySections.containsKey(key)) {
                    // Story removed or unknown to the new index: conservatively
                    // treat as reaching every section.
                    unscoped = true
                } else {
                    val affected = index.storySections[key]
                    if (affected == null) unscoped = true else sections += affected
                }
            }
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.HeaderFooterEdit(
                    storyId = diff.changedStoryKeys.sorted().joinToString(","),
                    affectedSections = if (unscoped) null else sections
                )
            )
        }

        // Structural edits (insert/delete/move) invalidate from the first
        // affected top-level block. Path-derived ids cannot distinguish an
        // insert from a same-position change, so in-place changes are
        // folded into the same dirty region.
        val structural = diff.addedBlockIds + diff.removedBlockIds
        if (structural.isNotEmpty()) {
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.StructureEdit(
                    structural + diff.changedBlockIds
                )
            )
        }

        // Object blocks (figures, shapes, charts, media…) invalidate like
        // structure edits but keep their identity.
        val objectIds = diff.changedBlockIds.filter { id ->
            index.blockKinds[id] in OBJECT_KINDS
        }.toSet()
        val textIds = diff.changedBlockIds - objectIds

        if (objectIds.isNotEmpty()) {
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.ObjectEdit(objectIds)
            )
        }

        // Single text edit → minimal dirty region; multiple text edits →
        // suffix from the earliest one.
        if (textIds.size == 1) {
            val id = textIds.single()
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.TextEdit(id)
            )
        }
        if (textIds.isNotEmpty()) {
            return graph.computeInvalidation(
                index.orderedBlockIds, index.blockSections, emptyMap(),
                LayoutDependencyGraph.InvalidationReason.StructureEdit(textIds)
            )
        }

        return LayoutDependencyGraph.InvalidationPlan(
            dirtyBlockIds = emptySet(),
            suffixStartIndex = null,
            fullRelayout = false
        )
    }

    /** Convenience: diff + plan in one call. */
    fun invalidationPlan(
        before: ParsedDocument?,
        after: ParsedDocument
    ): Pair<RichDocumentDiff, LayoutDependencyGraph.InvalidationPlan> {
        val diff = diff(before, after)
        val index = RichLayoutDependencies.build(after)
        return diff to plan(index, diff)
    }

    private companion object {
        val OBJECT_KINDS = setOf(
            "Figure", "Shape", "TextBox", "WordArt", "Chart", "SmartArt",
            "Icon", "OleObject", "Equation", "Media"
        )
    }
}
