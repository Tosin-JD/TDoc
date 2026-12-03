package com.tosin.docprocessor.domain.layout

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.editor.RichDocumentTraversal

/**
 * P4-T12: dependency index over a rich [ParsedDocument] used to translate
 * document diffs into layout invalidation plans.
 *
 * The index records, for every traversed block id:
 * - pagination order (top-level body blocks in document order),
 * - the section index the block belongs to (counting [BlockNode.SectionBreak]s),
 * - the story key when the block lives in a header/footer story.
 *
 * Story keys are `kind:variant:sortedSectionIndices`; an unscoped story
 * (`sectionIndices` empty) maps to `null` affected sections, meaning it
 * reaches every section (linked-to-previous behaviour).
 */
class RichLayoutDependencies private constructor(
    val orderedBlockIds: List<String>,
    val blockSections: Map<String, Int>,
    val blockStories: Map<String, String>,
    val storySections: Map<String, Set<Int>?>,
    /** Every traversed block id → its top-level body/story block id. */
    val blockTopLevel: Map<String, String>,
    /** Top-level body block id → simple kind name (e.g. "Paragraph", "Table"). */
    val blockKinds: Map<String, String>
) {
    companion object {
        fun storyKey(story: HeaderFooterStory): String =
            "${story.kind}:${story.variant}:${story.sectionIndices.sorted()}"

        fun build(document: ParsedDocument): RichLayoutDependencies {
            val ordered = mutableListOf<String>()
            val sections = mutableMapOf<String, Int>()
            val kinds = mutableMapOf<String, String>()
            val stories = mutableMapOf<String, String>()
            val storySections = linkedMapOf<String, Set<Int>?>()

            // Top-level body blocks drive pagination order. The stable id is
            // the same one RichDocumentTraversal assigns to "root:<index>".
            var section = 0
            document.blocks.forEachIndexed { index, block ->
                val id = DocumentIdentity.blockId(block.anchor, "root:$index")
                ordered += id.value
                sections[id.value] = section
                kinds[id.value] = block::class.simpleName ?: "Unknown"
                if (block is BlockNode.SectionBreak) section++
            }

            document.headerFooters.forEach { story ->
                storySections[storyKey(story)] =
                    story.sectionIndices.takeIf { it.isNotEmpty() }
            }

            // Full traversal once: story block → story key, and every block →
            // its top-level ancestor (for nested-edit invalidation).
            val locations = RichDocumentTraversal.allBlocks(document, includeStories = true)
            val parentOf = locations.associate { it.id.value to it.parentId?.value }
            fun topLevel(id: String): String {
                var current = id
                val seen = mutableSetOf<String>()
                while (true) {
                    if (!seen.add(current)) return current
                    val parent = parentOf[current] ?: return current
                    current = parent
                }
            }

            val topLevels = mutableMapOf<String, String>()
            locations.forEach { location ->
                topLevels[location.id.value] = topLevel(location.id.value)
                if (location.path.startsWith("story:")) {
                    val storyIndex = location.path.split(":").getOrNull(3)?.toIntOrNull()
                    val story = storyIndex?.let { document.headerFooters.getOrNull(it) }
                    if (story != null) {
                        stories[location.id.value] = storyKey(story)
                    }
                }
            }

            return RichLayoutDependencies(
                orderedBlockIds = ordered,
                blockSections = sections,
                blockStories = stories,
                storySections = storySections,
                blockTopLevel = topLevels,
                blockKinds = kinds
            )
        }
    }
}
