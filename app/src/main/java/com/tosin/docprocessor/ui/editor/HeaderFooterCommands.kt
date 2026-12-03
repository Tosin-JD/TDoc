package com.tosin.docprocessor.ui.editor

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.domain.editor.HeaderFooterEditPolicy
import com.tosin.docprocessor.domain.editor.HeaderFooterFieldInsertionPolicy
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.ui.editor.renderer.AnnotatedStringMappers

/**
 * Edits document header and footer stories and fields.
 */
class HeaderFooterCommands(
    private val session: EditorSession
) {
    /** Lists editable header/footer stories for the sheet (WF-C24). */
    fun headerFooterStories(): List<HeaderFooterEditPolicy.StorySummary> =
        HeaderFooterEditPolicy.storiesOf(session.documentElements)

    /** Replaces a header/footer story's spans by story key (WF-C24/K4). */
    fun updateHeaderFooterSpans(key: HeaderFooterEditPolicy.StoryKey, newContent: AnnotatedString) {
        if (!session.canEditBlocks()) return
        val story = HeaderFooterEditPolicy.storiesOf(session.documentElements)
            .firstOrNull { it.key == key } ?: return
        val newSpans = AnnotatedStringMappers.toTextSpans(
            annotatedString = newContent,
            originalSpans = story.spans
        )
        val updated = HeaderFooterEditPolicy.updateStory(session.documentElements, key, newSpans)
        session.commitProjectedTransform("edit header/footer", updated)
    }

    /** Compatibility overload for callers that only know kind + variant. */
    fun updateHeaderFooterSpans(kind: HeaderFooterKind, variant: String, newContent: AnnotatedString) {
        updateHeaderFooterSpans(HeaderFooterEditPolicy.StoryKey(kind, variant), newContent)
    }

    /** Creates a header/footer variant story, cloning the default (WF-K5/K6). */
    fun addHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) {
        if (!session.canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.addStory(session.documentElements, key)
        if (updated != session.documentElements) {
            session.commitProjectedTransform("add header/footer", updated)
        }
    }

    /** Removes a header/footer story (WF-K4). */
    fun removeHeaderFooterStory(key: HeaderFooterEditPolicy.StoryKey) {
        if (!session.canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.removeStory(session.documentElements, key)
        if (updated != session.documentElements) {
            session.commitProjectedTransform("remove header/footer", updated)
        }
    }

    /** Links a section story to the previous section's story (WF-K7). */
    fun linkHeaderFooterToPrevious(key: HeaderFooterEditPolicy.StoryKey) {
        if (!session.canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.link(session.documentElements, key)
        if (updated != session.documentElements) {
            session.commitProjectedTransform("link header/footer", updated)
        }
    }

    /** Unlinks a section story, cloning inherited content (WF-K7). */
    fun unlinkHeaderFooter(key: HeaderFooterEditPolicy.StoryKey) {
        if (!session.canEditBlocks()) return
        val updated = HeaderFooterEditPolicy.unlink(session.documentElements, key)
        if (updated != session.documentElements) {
            session.commitProjectedTransform("unlink header/footer", updated)
        }
    }

    /**
     * Inserts a real page field (PAGE/NUMPAGES/SECTION/SECTIONPAGES) into a
     * header/footer story at [offset] (caret position, WF-K8).
     */
    fun insertHeaderFooterField(
        key: HeaderFooterEditPolicy.StoryKey,
        kind: HeaderFooterFieldInsertionPolicy.PageFieldKind,
        offset: Int
    ) {
        if (!session.canEditBlocks()) return
        val hf = session.documentElements.filterIsInstance<DocumentElement.HeaderFooter>()
            .firstOrNull { element ->
                val c = element.content
                c.kind == key.kind && c.variant == key.variant &&
                        (key.sectionIndex == null || c.sectionIndices.isEmpty() ||
                                key.sectionIndex in c.sectionIndices)
            } ?: return
        val content = hf.content
        val blocks = content.blocks.ifEmpty {
            HeaderFooterFieldInsertionPolicy.spansToBlocks(content.spans)
        }
        val (newBlocks, _) = HeaderFooterFieldInsertionPolicy.insertFieldIntoBlocks(blocks, offset, kind)
        val newSpans = LegacyElementAdapter().storySpans(newBlocks)
        val updated = HeaderFooterEditPolicy.updateStory(session.documentElements, key, newSpans, newBlocks)
        if (updated != session.documentElements) {
            session.commitProjectedTransform("insert header/footer field", updated)
        }
    }
}
