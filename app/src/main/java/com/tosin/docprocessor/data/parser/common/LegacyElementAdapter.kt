package com.tosin.docprocessor.data.parser.common

import com.tosin.docprocessor.data.parser.common.legacy.LegacyBlockProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyDrawingProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyIndexFigureProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyNoteNumbering
import com.tosin.docprocessor.data.parser.common.legacy.LegacyParagraphProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyProjectionContext
import com.tosin.docprocessor.data.parser.common.legacy.LegacySectionProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacySpanProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyStyleMapper
import com.tosin.docprocessor.data.parser.common.legacy.LegacyTableProjector
import com.tosin.docprocessor.data.parser.common.legacy.LegacyTextExtractor
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.FieldNodePolicy
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Temporary bridge from the rich model to the legacy flat [DocumentElement]
 * list so the existing renderer keeps working during migration.
 */
class LegacyElementAdapter {

    private val context = LegacyProjectionContext()
    private val styles = LegacyStyleMapper
    private val text = LegacyTextExtractor
    private val drawings = LegacyDrawingProjector()
    private val spans = LegacySpanProjector(drawings, text, context)
    private val paragraphs = LegacyParagraphProjector(spans, styles)
    private val sections = LegacySectionProjector()
    private val tables = LegacyTableProjector(spans, text)
    private val figures = LegacyIndexFigureProjector(text)
    private val blocks = LegacyBlockProjector(
        paragraphs, sections, tables, figures, text, drawings, styles, spans
    )

    fun adapt(document: ParsedDocument, showFieldCodes: Boolean = false): List<DocumentElement> {
        // Only this entry point writes the session-scoped field-code flag.
        context.showFieldCodes = showFieldCodes
        // WF-L12/L16/L17: project MERGEFIELD/REF/CITATION fields as their
        // specialised nodes so the flat model round-trips them losslessly.
        val normalized = document.copy(
            blocks = FieldNodePolicy.normalizeDynamicFields(document.blocks),
            notes = document.notes.mapValues { (_, body) ->
                if (body is BlockNode.NoteBody) {
                    body.copy(
                        blocks = FieldNodePolicy.normalizeDynamicFields(body.blocks)
                    )
                } else body
            }
        )
        context.noteDisplayNumbers = LegacyNoteNumbering.assign(normalized.blocks)
        return buildList {
            // Non-content elements (metadata/comments/notes/bookmarks/fields)
            // are excluded from main print flow to avoid polluting page 1.
            addAll(blocks.project(normalized.blocks))
            normalized.headerFooters.forEach { add(blocks.headerFooter(it)) }
        }
    }

    /**
     * Adapts arbitrary [BlockNode]s (e.g. a header/footer story) into flat
     * [DocumentElement]s for layout. Used by the header/footer block layout
     * policy (WF-K12).
     */
    fun adaptBlocks(nodes: List<BlockNode>): List<DocumentElement> {
        val normalized = FieldNodePolicy.normalizeDynamicFields(nodes)
        context.noteDisplayNumbers = LegacyNoteNumbering.assign(normalized)
        // Story-scoped id root keeps path-fallback stable ids distinct from
        // body blocks when callers project header/footer stories separately.
        return blocks.project(normalized, idRoot = "story")
    }

    /**
     * Styled flat spans for arbitrary [BlockNode]s (e.g. an evaluated
     * header/footer story). Fields already replaced by evaluation results
     * contribute their text; residual fields fall back to cached values.
     */
    fun storySpans(nodes: List<BlockNode>): List<TextSpan> {
        val normalized = FieldNodePolicy.normalizeDynamicFields(nodes)
        context.noteDisplayNumbers = LegacyNoteNumbering.assign(normalized)
        return tables.cellSpans(HeaderFooterFieldsPolicy.withCachedFields(normalized))
    }
}
