package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat

/** Wraps an [RtfModel] into the root [ParsedDocument] aggregate. */
object RtfModelMapper {

    fun toParsedDocument(
        model: RtfModel,
        diagnostics: List<com.tosin.docprocessor.domain.document.ParseDiagnostic>
    ): ParsedDocument = ParsedDocument(
        blocks = model.blocks,
        metadata = model.metadata,
        resources = model.resources,
        sections = model.sections,
        headerFooters = model.headerFooters,
        comments = model.comments,
        notes = model.notes,
        styles = model.styles,
        sourceFormat = SourceFormat.RTF,
        diagnostics = diagnostics,
        outline = ParsedDocument.outlineOf(model.blocks)
    )
}
