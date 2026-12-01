package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.DiagnosticsCollector
import com.tosin.docprocessor.data.parser.common.ResourceCollector
import com.tosin.docprocessor.data.parser.docx.opc.OpcPackage
import com.tosin.docprocessor.data.parser.docx.resolve.DocxNumberingResolver
import com.tosin.docprocessor.data.parser.docx.resolve.DocxStyleResolver
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.DocumentSettings
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.NoteKind
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import org.w3c.dom.Document
import org.w3c.dom.Element

/** Maps `w:sectPr`, `w:settings`, headers/footers, comments and notes. */
class DocxSectionMapper(
    private val opc: OpcPackage,
    private val mainPart: String,
    private val styleResolver: DocxStyleResolver,
    private val numbering: DocxNumberingResolver,
    private val resources: ResourceCollector,
    private val diagnostics: DiagnosticsCollector
) {

    private val settingsMapper = DocxSettingsMapper(opc)
    private val headerFooterMapper = DocxHeaderFooterMapper(
        opc = opc,
        mainPart = mainPart,
        styleResolver = styleResolver,
        numbering = numbering,
        resources = resources,
        diagnostics = diagnostics
    )
    private val commentMapper = DocxCommentMapper(
        opc = opc,
        mainPart = mainPart,
        styleResolver = styleResolver,
        numbering = numbering,
        resources = resources
    )

    /** Resolves the settings document, honoring relationships and fallback path. */
    fun settingsDocument(): Document? = settingsMapper.settingsDocument(mainPart, diagnostics)

    /** Resolves the comments part path for the main document part. */
    fun commentsPart(): String =
        settingsMapper.partByTypeOrDefault(mainPart, "comments", "word/comments.xml", diagnostics)

    /** Resolves the footnotes part path for the main document part. */
    fun footnotesPart(): String =
        settingsMapper.partByTypeOrDefault(mainPart, "footnotes", "word/footnotes.xml", diagnostics)

    /** Resolves the endnotes part path for the main document part. */
    fun endnotesPart(): String =
        settingsMapper.partByTypeOrDefault(mainPart, "endnotes", "word/endnotes.xml", diagnostics)

    /** Parses document settings from `word/settings.xml`. */
    fun parseSettings(document: Document?): DocumentSettings = settingsMapper.parseSettings(document)

    /** Collects section styles from paragraph/body `w:sectPr` nodes. */
    fun collectSections(body: Element, settings: DocumentSettings): List<SectionStyle> =
        headerFooterMapper.collectSections(body, settings)

    /** Parses header/footer stories referenced from section properties. */
    fun parseHeaderFooters(body: Element, settings: DocumentSettings): List<HeaderFooterStory> =
        headerFooterMapper.parseHeaderFooters(body, settings)

    /** Parses comment definitions and enriches them from extended comment parts. */
    fun parseComments(document: Document?, part: String): Map<String, CommentDefinition> =
        commentMapper.parseComments(document, part)

    /** Parses footnote/endnote bodies keyed by note id. */
    fun parseNotes(document: Document?, kind: NoteKind, part: String): Map<String, BlockNode> =
        commentMapper.parseNotes(document, kind, part)
}
