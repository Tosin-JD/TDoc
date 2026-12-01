package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.TextStyle

internal class DocxXmlSerializer(
    private val state: DocxSerializationState = DocxSerializationState(),
    private val planBuilder: DocxNumberingPlanBuilder = DocxNumberingPlanBuilder(),
    private val numbering: DocxNumberingSerializer = DocxNumberingSerializer(),
    private val notes: DocxNoteSerializer = DocxNoteSerializer(),
    private val sections: DocxSectionSerializer = DocxSectionSerializer()
) {
    private lateinit var inline: DocxInlineSerializer
    private lateinit var paragraphProperties: DocxParagraphProperties
    private lateinit var body: DocxBodySerializer
    private val graphics = DocxGraphicSerializer(state, ::runText)

    init {
        inline = DocxInlineSerializer(state, graphics, ::emitBlock)
        paragraphProperties = DocxParagraphProperties(inline)
        body = DocxBodySerializer(state, paragraphProperties, inline, graphics, sections)
    }

    private fun runText(text: String, style: TextStyle): String = inline.run(text, style)

    private fun emitBlock(
        node: BlockNode,
        imageIds: Map<String, String>,
        plan: DocxNumberingPlan
    ): String = body.block(node, imageIds, plan)

    fun document(
        document: ParsedDocument,
        imageRelationshipIds: Map<String, String>,
        headerFooterRefs: Map<Int, List<DocxHeaderFooterRef>> = emptyMap(),
        noteReferenceIds: Map<Pair<NoteKind, String>, Int> = emptyMap()
    ): String {
        state.sectionRefs = headerFooterRefs
        state.noteIds = noteReferenceIds
        val plan = planBuilder.build(document)
        val content = document.blocks.joinToString("") { body.block(it, imageRelationshipIds, plan) }
        val section = document.sections.lastOrNull()?.let { style ->
            "<w:sectPr>${sections.sectPrBody(style, isLast = true, refs = state.sectionRefs[style.index])}</w:sectPr>"
        } ?: "<w:sectPr/>"
        val xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">
              <w:body>$content$section</w:body>
            </w:document>""".trimIndent()
        return xml
    }

    fun styles(document: ParsedDocument): String {
        return DocxStyleSerializer.serializeStyles(document.styles)
    }

    /** `word/settings.xml` — emitted only when a setting needs persisting. */
    fun settings(document: ParsedDocument): String? {
        val s = document.settings
        if (!s.evenAndOddHeaders && !s.trackChanges && s.defaultTabStopPoints == null &&
            !s.readOnlyRecommended && !s.isProtected
        ) return null
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
            if (s.evenAndOddHeaders) append("<w:evenAndOddHeaders/>")
            if (s.trackChanges) append("<w:trackChanges/>")
            s.defaultTabStopPoints?.let { append("<w:defaultTabStop w:val=\"${DocxXmlSupport.twips(it)}\"/>") }
            // WF-R4: read-only recommendation round-trips via w:writeProtection.
            if (s.readOnlyRecommended) append("""<w:writeProtection w:recommended="1"/>""")
            // WF-R3 subset: emit documentProtection edit mode when protected.
            if (s.isProtected) {
                val edit = s.protectionMode ?: "readOnly"
                append("""<w:documentProtection w:edit="$edit" w:enforcement="1"/>""")
            }
            append("</w:settings>")
        }
    }

    /** `word/headerN.xml` / `word/footerN.xml` part for one story. */
    fun headerFooter(
        story: HeaderFooterStory,
        imageRelationshipIds: Map<String, String>
    ): String {
        val plan = planBuilder.build(ParsedDocument(blocks = story.blocks))
        val root = when (story.kind) {
            HeaderFooterKind.HEADER -> "w:hdr"
            else -> "w:ftr"
        }
        val content = story.blocks.joinToString("") { body.block(it, imageRelationshipIds, plan) }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <$root xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
                xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
                xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"
                xmlns:wps="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">$content</$root>""".trimIndent()
    }

    fun numbering(document: ParsedDocument): String = numbering.emit(document)

    fun noteReferenceIds(document: ParsedDocument): Map<Pair<NoteKind, String>, Int> =
        notes.noteReferenceIds(document)

    /** `word/footnotes.xml` or `word/endnotes.xml` part, or null when empty (WF-L13–L15). */
    fun notesPart(
        document: ParsedDocument,
        kind: NoteKind,
        imageRelationshipIds: Map<String, String>,
        noteReferenceIds: Map<Pair<NoteKind, String>, Int>
    ): String? {
        // notesPart may run before document(); populate the id map so nested
        // note references inside note bodies resolve too.
        state.noteIds = noteReferenceIds
        return notes.part(document, kind, imageRelationshipIds, noteReferenceIds) { blocks ->
            val plan = planBuilder.build(ParsedDocument(blocks = blocks))
            blocks.joinToString("") { block -> body.block(block, imageRelationshipIds, plan) }
        }
    }
}
