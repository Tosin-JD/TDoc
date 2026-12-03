package com.tosin.docprocessor.data.parser.common.legacy

import com.tosin.docprocessor.data.parser.internal.models.EmbeddedObjectInfo
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterContent
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterParagraph
import com.tosin.docprocessor.data.parser.internal.models.MetadataInfo
import com.tosin.docprocessor.data.parser.internal.models.NoteInfo
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.FieldNodePolicy
import com.tosin.docprocessor.domain.document.HeaderFooterFieldsPolicy
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.DocumentIdentity
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind as DomainHeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.model.DocumentElement

/**
 * Block recursion plus all non-paragraph block projections. The unused
 * [metadataElement] is retained verbatim for parity with the original adapter.
 *
 * Text-bearing projections (paragraphs, headings, note pseudo-paragraphs)
 * carry the rich block's [DocumentIdentity] stable id so flat surfaces can be
 * addressed by model position during the P2 migration; continuation fragments
 * of a split paragraph keep fresh ids.
 */
internal class LegacyBlockProjector(
    private val paragraphs: LegacyParagraphProjector,
    private val sections: LegacySectionProjector,
    private val tables: LegacyTableProjector,
    private val figures: LegacyIndexFigureProjector,
    private val text: LegacyTextExtractor,
    private val drawings: LegacyDrawingProjector,
    private val styles: LegacyStyleMapper,
    private val spans: LegacySpanProjector
) {

    /**
     * Assigns the rich block's path-derived identity to projected non-text
     * elements. Paragraphs/headings already carry their own stable ids; this
     * keeps objects, rules, tables and section markers addressable across
     * projection rebuilds (P5-T11).
     */
    private fun stableElements(
        elements: List<DocumentElement>,
        stableId: String
    ): List<DocumentElement> = when (elements.size) {
        0 -> elements
        1 -> elements.map { it.withStableId(stableId) }
        else -> elements.mapIndexed { index, element ->
            element.withStableId("$stableId:$index")
        }
    }

    private fun metadataElement(document: ParsedDocument): DocumentElement {
        val meta = document.metadata
        val attributes = linkedMapOf<String, String>()
        meta.creator?.let { attributes["creator"] = it }
        meta.lastModifiedBy?.let { attributes["lastModifiedBy"] = it }
        meta.created?.let { attributes["created"] = it }
        meta.modified?.let { attributes["modified"] = it }
        meta.application?.let { attributes["Application"] = it }
        attributes.putAll(meta.userDefined)
        attributes.putAll(meta.raw)
        return DocumentElement.Metadata(
            info = MetadataInfo(
                kind = when (document.sourceFormat) {
                    SourceFormat.DOCX -> "DOCX Metadata"
                    SourceFormat.ODT -> "ODT Metadata"
                    SourceFormat.DOC -> "DOC Metadata"
                    SourceFormat.PDF -> "PDF Metadata"
                    SourceFormat.RTF -> "RTF Metadata"
                    SourceFormat.HTML -> "HTML Metadata"
                    SourceFormat.TXT -> "Text Metadata"
                    SourceFormat.UNKNOWN -> "Metadata"
                },
                title = meta.title,
                summary = meta.subject ?: meta.description ?: "Document processed via TDoc",
                attributes = attributes,
                source = "metadata"
            )
        )
    }

    fun project(nodes: List<BlockNode>, idRoot: String = "root"): List<DocumentElement> =
        projectAt(nodes, idRoot)

    private fun projectAt(
        nodes: List<BlockNode>,
        parentPath: String,
        firstIndex: Int = 0
    ): List<DocumentElement> {
        val output = mutableListOf<DocumentElement>()
        // DOCX `w:sectPr` describes the section that ENDS at the break, while the
        // flat model's Section element describes the section that STARTS after
        // it. Pre-scan the boundary styles so each break can emit the *next*
        // section's properties (and the final section is not dropped).
        val docxBreakStyles = nodes.filterIsInstance<BlockNode.SectionBreak>()
            .filter { it.anchor?.part?.contains("word/document.xml") == true }
            .map { it.style }
        var docxBreakIndex = 0
        val pendingDocxSections = ArrayDeque<SectionProperties>()
        var sectionCounter = 0
        nodes.forEachIndexed { index, node ->
            val path = "$parentPath:${firstIndex + index}"
            val stableId = DocumentIdentity.blockId(node.anchor, path).value
            fun nextSectionId(): String =
                DocumentIdentity.blockId(node.anchor, "$path:section:${sectionCounter++}").value
            val isDocxBoundary = node is BlockNode.SectionBreak &&
                    node.anchor?.part?.contains("word/document.xml") == true
            if (!isDocxBoundary) {
                while (pendingDocxSections.isNotEmpty()) {
                    output += DocumentElement.Section(
                        id = nextSectionId(),
                        properties = pendingDocxSections.removeFirst()
                    )
                }
            }
            when (node) {
                is BlockNode.Heading -> {
                    val spanResult = spans.spans(node.inlines)
                    output += DocumentElement.SectionHeader(
                        id = stableId,
                        text = text.inlineText(node.inlines),
                        level = node.level,
                        style = styles.paragraphStyle(node.style),
                        spans = spanResult.spans,
                        anchorName = node.anchorName
                    )
                    output += stableElements(spanResult.drawings.map { it.element }, "$stableId:drawing")
                }

                is BlockNode.Paragraph -> output += paragraphs.paragraphElements(node, stableId)
                is BlockNode.ListBlock -> node.items.forEachIndexed { itemIndex, item ->
                    item.blocks.forEachIndexed { blockIndex, child ->
                        val childPath = "$path:child:$itemIndex"
                        if (child is BlockNode.Paragraph) {
                            output += paragraphs.paragraphElements(
                                child.copy(
                                    listMarker = item.marker,
                                    style = child.style
                                ),
                                DocumentIdentity.blockId(child.anchor, "$childPath:$blockIndex").value
                            )
                        } else {
                            output += projectAt(
                                listOf(child),
                                childPath,
                                firstIndex = blockIndex
                            )
                        }
                    }
                }

                is BlockNode.ListItem -> output += projectAt(node.blocks, "$path:child:0")
                is BlockNode.Table -> output += tables.table(node, stableId)
                is BlockNode.TableRow, is BlockNode.TableCell -> Unit
                is BlockNode.NoteSeparator -> output += DocumentElement.Paragraph(
                    id = stableId,
                    spans = listOf(TextSpan(text = figures.noteSeparatorLabel(node.kind))),
                    richBlock = node
                )

                is BlockNode.NoteContinuationHeader -> output += DocumentElement.Paragraph(
                    id = stableId,
                    spans = listOf(
                        TextSpan(
                            text = "Continued" + (node.pageNumber?.let { " — page $it" } ?: ""),
                            isItalic = true
                        )
                    ),
                    richBlock = node
                )

                is BlockNode.Figure -> output += stableElements(figures.figure(node), stableId)
                is BlockNode.Shape -> output += DocumentElement.Shape(
                    shapeType = node.shapeType,
                    frameStyle = node.frameStyle,
                    text = node.text
                ).withStableId(stableId)

                is BlockNode.TextBox -> {
                    // Multi-paragraph boxes are flattened with `\n` soft breaks
                    // between paragraphs; export re-splits them (WF-O8).
                    val boxParagraphs = node.blocks.filterIsInstance<BlockNode.Paragraph>()
                    val boxSpans = boxParagraphs.flatMapIndexed { pIndex, paragraph ->
                        val boxParts = paragraph.inlines.filterIsInstance<InlineNode.Text>()
                            .map { drawings.toSpan(it, TextStyle(), null) }
                        if (pIndex > 0) listOf(TextSpan("\n")) + boxParts else boxParts
                    }
                    output += DocumentElement.TextBox(
                        spans = boxSpans,
                        frameStyle = node.frameStyle
                    ).withStableId(stableId)
                }

                is BlockNode.WordArt -> output += DocumentElement.WordArt(
                    text = node.text,
                    frameStyle = node.frameStyle,
                    textStyle = node.textStyle
                ).withStableId(stableId)

                is BlockNode.Chart -> output += DocumentElement.Chart(
                    chartType = node.chartType,
                    title = node.title,
                    categories = node.categories,
                    series = node.series,
                    frameStyle = node.frameStyle
                ).withStableId(stableId)

                is BlockNode.SmartArt -> output += DocumentElement.SmartArt(
                    layout = node.layout,
                    nodes = node.nodes,
                    connectors = node.connectors,
                    frameStyle = node.frameStyle
                ).withStableId(stableId)

                is BlockNode.Icon -> output += DocumentElement.Icon(
                    iconName = node.iconName,
                    sourceUri = node.sourceUri,
                    frameStyle = node.frameStyle
                ).withStableId(stableId)

                is BlockNode.OleObject -> output += DocumentElement.EmbeddedObject(
                    info = EmbeddedObjectInfo(
                        kind = node.info.kind,
                        programId = node.info.programId,
                        shapeId = node.info.shapeId,
                        description = node.info.description
                    ),
                    frameStyle = node.frameStyle
                ).withStableId(stableId)

                is BlockNode.Equation -> output += DocumentElement.Equation(
                    latex = node.latex,
                    linear = node.linear,
                    omml = node.omml,
                    sourceUri = node.sourceUri,
                    frameStyle = node.frameStyle,
                    caption = text.inlineText(node.caption).ifBlank { null },
                    anchorName = node.anchorName,
                    numbered = node.numbered,
                    number = node.number
                ).withStableId(stableId)

                is BlockNode.Media -> output += DocumentElement.Media(
                    sourceUri = node.sourceUri,
                    mimeType = node.mimeType,
                    caption = node.caption,
                    frameStyle = node.frameStyle
                ).withStableId(stableId)

                is BlockNode.SectionBreak -> {
                    if (isDocxBoundary) {
                        val breakStyle = docxBreakStyles.getOrNull(docxBreakIndex)
                        docxBreakIndex++
                        if (breakStyle != null) {
                            if (docxBreakIndex == 1) {
                                // First sectPr owns the document start.
                                output.add(
                                    0,
                                    DocumentElement.Section(
                                        id = nextSectionId(),
                                        properties = sections.sectionProperties(breakStyle)
                                    )
                                )
                            }
                            // The section starting after this break takes the
                            // NEXT sectPr's geometry; the break type comes from
                            // THIS sectPr (`w:type` describes the following break).
                            docxBreakStyles.getOrNull(docxBreakIndex)
                                ?.let { next ->
                                    pendingDocxSections += sections.sectionProperties(
                                        next,
                                        typeOverride = breakStyle.type,
                                        source = node.anchor?.part ?: "document"
                                    )
                                }
                        }
                    } else {
                        output += DocumentElement.Section(
                            id = nextSectionId(),
                            properties = sections.sectionProperties(node)
                        )
                    }
                }

                is BlockNode.PageBreak -> output += DocumentElement.PageBreak().withStableId(stableId)
                is BlockNode.HorizontalRule -> output += DocumentElement.HorizontalRule(
                    style = node.style
                ).withStableId(stableId)
                is BlockNode.IndexBlock -> output += stableElements(
                    figures.indexBlockElements(node),
                    stableId
                )

                is BlockNode.NoteBody -> output += DocumentElement.Note(
                    info = NoteInfo(
                        styles.noteKind(node.kind), node.noteId, text.plainText(node.blocks)
                    )
                ).withStableId(stableId)

                is BlockNode.RevisionBlock -> {
                    // WF-C30/R-03: keep the revision kind on the flattened
                    // paragraphs so block-level w:del/w:moveFrom render as
                    // markup instead of normal body text and round-trip.
                    val mark = spans.revisionMark(node.kind, node.author, node.date, node.details)
                    output += projectAt(node.blocks, "$path:child:0").map { stampRevision(it, mark) }
                }

                is BlockNode.Opaque -> output += drawings.unsupported(node.node).withStableId(stableId)
            }
        }
        return output
    }

    /** Re-identifies a projected element with a deterministic rich-derived id. */
    private fun DocumentElement.withStableId(id: String): DocumentElement = when (this) {
        is DocumentElement.Paragraph -> copy(id = id)
        is DocumentElement.Table -> copy(id = id)
        is DocumentElement.Image -> copy(id = id)
        is DocumentElement.SectionHeader -> copy(id = id)
        is DocumentElement.Section -> copy(id = id)
        is DocumentElement.HeaderFooter -> copy(id = id)
        is DocumentElement.Note -> copy(id = id)
        is DocumentElement.Comment -> copy(id = id)
        is DocumentElement.Bookmark -> copy(id = id)
        is DocumentElement.Field -> copy(id = id)
        is DocumentElement.Metadata -> copy(id = id)
        is DocumentElement.Drawing -> copy(id = id)
        is DocumentElement.EmbeddedObject -> copy(id = id)
        is DocumentElement.PageBreak -> copy(id = id)
        is DocumentElement.HorizontalRule -> copy(id = id)
        is DocumentElement.Shape -> copy(id = id)
        is DocumentElement.TextBox -> copy(id = id)
        is DocumentElement.WordArt -> copy(id = id)
        is DocumentElement.Chart -> copy(id = id)
        is DocumentElement.SmartArt -> copy(id = id)
        is DocumentElement.Icon -> copy(id = id)
        is DocumentElement.Equation -> copy(id = id)
        is DocumentElement.Media -> copy(id = id)
    }

    /** Applies [mark] to text-bearing elements that do not already carry one. */
    private fun stampRevision(
        element: DocumentElement,
        mark: com.tosin.docprocessor.data.parser.internal.models.TextRevision
    ): DocumentElement = when (element) {
        is DocumentElement.Paragraph -> element.copy(
            spans = element.spans.map { it.copy(revision = it.revision ?: mark) }
        )

        is DocumentElement.SectionHeader -> element.copy(
            spans = element.spans.map { it.copy(revision = it.revision ?: mark) }
        )

        else -> element
    }

    fun headerFooter(story: HeaderFooterStory): DocumentElement {
        val storyBlocks = FieldNodePolicy.normalizeDynamicFields(story.blocks)
        // Fields render as their cached values inside the flat span list so
        // mixed "Page {PAGE} of {NUMPAGES}" stories keep all text (WF-K3).
        val displayBlocks = HeaderFooterFieldsPolicy.withCachedFields(storyBlocks)
        return DocumentElement.HeaderFooter(
            content = HeaderFooterContent(
                kind = if (story.kind == DomainHeaderFooterKind.HEADER) {
                    HeaderFooterKind.HEADER
                } else HeaderFooterKind.FOOTER,
                variant = story.variant.name.lowercase(),
                sectionIndices = story.sectionIndices,
                text = text.plainText(displayBlocks),
                spans = tables.cellSpans(displayBlocks).ifEmpty { tables.cellSpans(storyBlocks) },
                blocks = storyBlocks,
                // Built from storyBlocks (not displayBlocks) so InlineNode.Field
                // survives for live per-page evaluation in PrintFieldLayoutRefresher.
                paragraphs = storyParagraphs(storyBlocks),
                fieldOccurrences = HeaderFooterFieldsPolicy.occurrencesOf(storyBlocks),
                paragraphCount = storyBlocks.size,
                tableCount = storyBlocks.count { it is BlockNode.Table }
            )
        )
    }

    /**
     * WF-H6: per-paragraph styled runs for header/footer stories so print
     * layout keeps authored paragraph styles instead of one flattened style.
     * Mirrors the recursion of [LegacyTableProjector.cellSpans].
     */
    private fun storyParagraphs(blocks: List<BlockNode>): List<HeaderFooterParagraph> {
        val output = mutableListOf<HeaderFooterParagraph>()

        fun emitParagraph(
            inlines: List<InlineNode>,
            style: com.tosin.docprocessor.domain.document.model.style.ParagraphStyle,
            marker: String? = null
        ) {
            val result = spans.spans(inlines)
            val runs = buildList {
                marker?.let { add(TextSpan(text = "$it ")) }
                addAll(result.spans)
            }
            if (runs.any { it.text.isNotBlank() }) {
                output += HeaderFooterParagraph(styles.paragraphStyle(style), runs)
            }
        }

        fun walk(nodes: List<BlockNode>) {
            nodes.forEach { block ->
                when (block) {
                    is BlockNode.Paragraph -> emitParagraph(block.inlines, block.style, block.listMarker?.text)
                    is BlockNode.Heading -> emitParagraph(block.inlines, block.style)
                    is BlockNode.ListBlock -> block.items.forEach { item -> walk(item.blocks) }
                    is BlockNode.ListItem -> walk(block.blocks)
                    is BlockNode.TextBox -> walk(block.blocks)
                    is BlockNode.RevisionBlock -> walk(block.blocks)
                    is BlockNode.NoteBody -> walk(block.blocks)
                    is BlockNode.Table -> {
                        val plain = text.plainText(listOf(block))
                        if (plain.isNotBlank()) {
                            output += HeaderFooterParagraph(
                                spans = listOf(TextSpan(text = plain))
                            )
                        }
                    }

                    else -> Unit
                }
            }
        }

        walk(blocks)
        return output
    }
}
