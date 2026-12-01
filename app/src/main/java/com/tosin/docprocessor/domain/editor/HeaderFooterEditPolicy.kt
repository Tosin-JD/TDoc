package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.model.DocumentElement
import java.util.UUID

/**
 * Pure header/footer story editing helpers (WF-C24, WF-K4–K7).
 *
 * Edits target flat [DocumentElement.HeaderFooter] entries keyed by
 * [HeaderFooterContent.kind] + [HeaderFooterContent.variant] +
 * [StoryKey.sectionIndex] (`null` = document default/first section).
 * `linkedToPrevious` stories inherit from earlier sections and are skipped by
 * the resolver (WF-K7). The whole story is one span list; `\n` soft breaks
 * follow WF-C8.
 */
object HeaderFooterEditPolicy {

    data class StoryKey(
        val kind: HeaderFooterKind,
        val variant: String,
        /** Owning section index; `null` = document default/first section. */
        val sectionIndex: Int? = null
    )

    data class StorySummary(
        val key: StoryKey,
        val elementId: String,
        val text: String,
        val spans: List<TextSpan>,
        val linkedToPrevious: Boolean = false,
        /** Field kinds present in the story (WF-K3). */
        val fields: List<String> = emptyList(),
        /** Rich story blocks preserved for export (WF-K1/K12). */
        val hasRichContent: Boolean = false
    )

    fun storiesOf(elements: List<DocumentElement>): List<StorySummary> =
        elements.mapNotNull { element ->
            val headerFooter = element as? DocumentElement.HeaderFooter ?: return@mapNotNull null
            val content = headerFooter.content
            StorySummary(
                key = StoryKey(
                    kind = content.kind,
                    variant = content.variant,
                    sectionIndex = content.sectionIndices.singleOrNull()
                        ?: content.sectionIndices.minOrNull()
                ),
                elementId = headerFooter.id,
                text = content.text,
                spans = content.spans.ifEmpty {
                    if (content.text.isEmpty()) emptyList() else listOf(TextSpan(content.text))
                },
                linkedToPrevious = content.linkedToPrevious,
                fields = content.fieldOccurrences.map { it.kind.name },
                hasRichContent = content.blocks.isNotEmpty()
            )
        }

    /**
     * Replaces spans for the story matching [kind] + [variant] (+ optional
     * [sectionIndex]) and syncs [HeaderFooterContent.text]. When [newBlocks]
     * is supplied the rich story payload is updated too (WF-K12); otherwise
     * the previous blocks are kept so rich content is not deleted by a text
     * edit.
     */
    fun updateStory(
        elements: List<DocumentElement>,
        kind: HeaderFooterKind,
        variant: String,
        newSpans: List<TextSpan>,
        newBlocks: List<BlockNode>? = null,
        sectionIndex: Int? = null
    ): List<DocumentElement> {
        val plain = TextSpanPolicy.text(newSpans)
        var changed = false
        val updated = elements.map { element ->
            val headerFooter = element as? DocumentElement.HeaderFooter ?: return@map element
            val content = headerFooter.content
            if (content.kind != kind || content.variant != variant) return@map element
            if (sectionIndex != null &&
                !(content.sectionIndices.isEmpty() || sectionIndex in content.sectionIndices)
            ) {
                return@map element
            }
            changed = true
            headerFooter.copy(
                content = content.copy(
                    spans = newSpans,
                    text = plain,
                    blocks = newBlocks ?: content.blocks,
                    fieldOccurrences = newBlocks?.let {
                        HeaderFooterFieldsPolicy.occurrencesOf(it)
                    } ?: content.fieldOccurrences
                )
            )
        }
        return if (changed) updated else elements
    }

    fun updateStory(
        elements: List<DocumentElement>,
        key: StoryKey,
        newSpans: List<TextSpan>,
        newBlocks: List<BlockNode>? = null
    ): List<DocumentElement> = updateStory(
        elements, key.kind, key.variant, newSpans, newBlocks, key.sectionIndex
    )

    /** Compatibility overload targeting the document-default story (WF-K7). */
    fun updateStory(
        elements: List<DocumentElement>,
        kind: HeaderFooterKind,
        variant: String,
        newSpans: List<TextSpan>
    ): List<DocumentElement> = updateStory(elements, kind, variant, newSpans, null, null)

    /**
     * Creates a new story for [key] seeded with [initialSpans] (or clones the
     * resolved inherited/default story when [cloneFrom] is true — Word-like
     * "start from default" behaviour, WF-K5/K6).
     */
    fun addStory(
        elements: List<DocumentElement>,
        key: StoryKey,
        initialSpans: List<TextSpan> = emptyList(),
        cloneFrom: Boolean = true
    ): List<DocumentElement> {
        if (storiesOf(elements).any {
                it.key.kind == key.kind && it.key.variant == key.variant &&
                        it.key.sectionIndex == key.sectionIndex
            }
        ) {
            return elements
        }
        val seed = if (cloneFrom) {
            val source = storiesOf(elements).firstOrNull {
                it.key.kind == key.kind && it.key.variant == "default" &&
                        it.key.sectionIndex == key.sectionIndex
            } ?: storiesOf(elements).firstOrNull {
                it.key.kind == key.kind && it.key.variant == "default"
            }
            source?.spans ?: initialSpans
        } else initialSpans
        val sourceElement = elements.filterIsInstance<DocumentElement.HeaderFooter>()
            .firstOrNull { hf ->
                hf.content.kind == key.kind &&
                        (hf.content.sectionIndices.isEmpty() ||
                                (key.sectionIndex != null &&
                                        key.sectionIndex in hf.content.sectionIndices))
            }
        val plain = TextSpanPolicy.text(seed)
        val content = HeaderFooterContent(
            kind = key.kind,
            variant = key.variant,
            sectionIndices = key.sectionIndex?.let { setOf(it) } ?: emptySet(),
            text = plain,
            spans = seed,
            blocks = sourceElement?.content?.blocks.orEmpty(),
            fieldOccurrences = sourceElement?.content?.fieldOccurrences.orEmpty(),
            linkedToPrevious = false,
            paragraphCount = 1,
            tableCount = 0
        )
        return elements + DocumentElement.HeaderFooter(content = content)
    }

    /** Ensures a story exists for [key], cloning the default story when needed. */
    fun ensureStory(
        elements: List<DocumentElement>,
        key: StoryKey
    ): List<DocumentElement> = addStory(elements, key, cloneFrom = true)

    /** Removes the story matching [key]; other variants are untouched. */
    fun removeStory(
        elements: List<DocumentElement>,
        key: StoryKey
    ): List<DocumentElement> {
        var removed = false
        val updated = elements.filter { element ->
            val hf = element as? DocumentElement.HeaderFooter ?: return@filter true
            val content = hf.content
            val matches = content.kind == key.kind && content.variant == key.variant &&
                    (key.sectionIndex == null ||
                            content.sectionIndices.isEmpty() ||
                            key.sectionIndex in content.sectionIndices)
            if (matches) removed = true
            !matches
        }
        return if (removed) updated else elements
    }

    /**
     * Marks the section-scoped story as inheriting from the previous section
     * (WF-K7): removes the override element so resolution falls back. When
     * [keepForUndo] is true the element is kept with `linkedToPrevious = true`
     * so the UI can show inherited content read-only.
     */
    fun link(
        elements: List<DocumentElement>,
        key: StoryKey,
        keepForUndo: Boolean = false
    ): List<DocumentElement> {
        fun matches(hf: DocumentElement.HeaderFooter): Boolean {
            val content = hf.content
            return content.kind == key.kind && content.variant == key.variant &&
                    key.sectionIndex != null && content.sectionIndices.isNotEmpty() &&
                    key.sectionIndex in content.sectionIndices
        }
        if (keepForUndo) {
            var changed = false
            val updated = elements.map { element ->
                val hf = element as? DocumentElement.HeaderFooter ?: return@map element
                if (!matches(hf) || hf.content.linkedToPrevious) return@map element
                changed = true
                hf.copy(content = hf.content.copy(linkedToPrevious = true))
            }
            return if (changed) updated else elements
        }
        var removed = false
        val updated = elements.filter { element ->
            val hf = element as? DocumentElement.HeaderFooter ?: return@filter true
            if (matches(hf)) removed = true
            !matches(hf)
        }
        return if (removed) updated else elements
    }

    /**
     * Clones the resolved inherited story into a new section-scoped,
     * unlinked element (WF-K7 "Unlink"). No-op when already unlinked.
     */
    fun unlink(
        elements: List<DocumentElement>,
        key: StoryKey
    ): List<DocumentElement> {
        val existing = elements.filterIsInstance<DocumentElement.HeaderFooter>()
            .firstOrNull { hf ->
                hf.content.kind == key.kind && hf.content.variant == key.variant &&
                        key.sectionIndex != null && hf.content.sectionIndices.isNotEmpty() &&
                        key.sectionIndex in hf.content.sectionIndices
            }
        if (existing != null && !existing.content.linkedToPrevious) return elements
        // Seed from the inherited (previous-section/unscoped) story.
        val inherited = storiesOf(elements).firstOrNull {
            it.key.kind == key.kind && it.key.variant == key.variant &&
                    it.key.sectionIndex != key.sectionIndex
        } ?: storiesOf(elements).firstOrNull {
            it.key.kind == key.kind && it.key.variant == key.variant
        }
        val seedSpans = inherited?.spans ?: emptyList()
        val seedElement = elements.filterIsInstance<DocumentElement.HeaderFooter>()
            .firstOrNull { it.content.kind == key.kind }
        val content = HeaderFooterContent(
            kind = key.kind,
            variant = key.variant,
            sectionIndices = key.sectionIndex?.let { setOf(it) } ?: emptySet(),
            text = TextSpanPolicy.text(seedSpans),
            spans = seedSpans,
            blocks = seedElement?.content?.blocks.orEmpty(),
            fieldOccurrences = seedElement?.content?.fieldOccurrences.orEmpty(),
            linkedToPrevious = false,
            paragraphCount = 1,
            tableCount = 0
        )
        val stripped = elements.filter { element ->
            val hf = element as? DocumentElement.HeaderFooter ?: return@filter true
            !(hf.content.kind == key.kind && hf.content.variant == key.variant &&
                    key.sectionIndex != null && hf.content.sectionIndices.isNotEmpty() &&
                    key.sectionIndex in hf.content.sectionIndices)
        }
        return stripped + DocumentElement.HeaderFooter(
            id = existing?.id ?: UUID.randomUUID().toString(),
            content = content
        )
    }
}
