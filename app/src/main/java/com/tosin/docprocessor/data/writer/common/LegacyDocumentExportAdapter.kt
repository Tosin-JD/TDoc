package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.NoopCrashReporter
import com.tosin.docprocessor.data.parser.internal.models.HeaderFooterKind as LegacyHeaderFooterKind
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.OleObjectInfo
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import com.tosin.docprocessor.domain.document.model.SourceFormat
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import java.io.File
import javax.inject.Inject

/**
 * Explicit bridge from the editor's temporary legacy projection to the export model.
 *
 * Keeps section, header/footer and break metadata intact for format writers.
 * Pure projections live in the [LegacyBlockProjection], [LegacyInlineProjection],
 * [LegacyStyleProjection] and [LegacyResourceScan] collaborators; this facade
 * owns orchestration and the reporting boundary.
 */
class LegacyDocumentExportAdapter @Inject constructor(
    private val crashReporter: CrashReporter
) {

    /** Test/fallback constructor; the reporting sink is intentionally a no-op. */
    constructor() : this(NoopCrashReporter)

    private val inlineProjection = LegacyInlineProjection()
    private val styleProjection = LegacyStyleProjection()
    private val blockProjection = LegacyBlockProjection(inlineProjection, styleProjection)
    private val resourceScan = LegacyResourceScan()

    /** WF-U14: export faults are reported with stable codes, never raw document text. */
    fun adapt(elements: List<DocumentElement>, source: ParsedDocument = ParsedDocument()): ParsedDocument =
        try {
            adaptUnsafe(elements, source)
        } catch (failure: Exception) {
            runCatching {
                crashReporter.recordNonFatal(
                    DiagnosticEvent(
                        kind = DiagnosticEvent.Kind.NON_FATAL,
                        code = "EXPORT_ADAPT_FAILED",
                        stage = DiagnosticEvent.Stage.EXPORT,
                        messageKey = "export.adapt.failed",
                        stackTrace = runCatching { failure.stackTraceToString() }
                            .getOrDefault(failure.toString()),
                        timestamp = System.currentTimeMillis(),
                        appVersion = "unknown"
                    )
                )
            }
            throw failure
        }

    private fun adaptUnsafe(elements: List<DocumentElement>, source: ParsedDocument): ParsedDocument {
        val imageIds = resourceScan.sourceImageIds(source.blocks).iterator()
        val resources = source.resources.toMutableMap()

        // Rebuild section styles from the editable flat model so page-setup
        // edits survive export. Source-only fields (ODF master page) are
        // matched back by section index.
        val exportSections = elements.filterIsInstance<DocumentElement.Section>().map { section ->
            val props = section.properties
            val master = source.sections.firstOrNull { it.index == props.sectionIndex }
                ?: source.sections.getOrNull(props.sectionIndex - 1)
                ?: source.sections.getOrNull(props.sectionIndex)
            styleProjection.sectionStyle(props).copy(masterPageName = master?.masterPageName)
        }

        var sectionOrdinal = 0
        val blocks = elements.mapNotNull { element ->
            when (element) {
                is DocumentElement.Paragraph -> when {
                    element.exportSuppressed -> null
                    element.richBlock != null -> element.richBlock
                    else -> BlockNode.Paragraph(
                        inlines = element.spans.flatMap(inlineProjection::inline),
                        style = styleProjection.paragraphStyle(element.style),
                        listMarker = element.listInfo?.let { blockProjection.listMarker(element.listLabel, it) }
                    )
                }

                is DocumentElement.SectionHeader -> BlockNode.Heading(
                    inlines = element.contentSpans().flatMap(inlineProjection::inline),
                    level = element.level,
                    style = styleProjection.paragraphStyle(element.style),
                    anchorName = element.anchorName
                )

                is DocumentElement.Table -> blockProjection.exportTable(element)
                is DocumentElement.Image -> {
                    val resourceId = imageIds.takeIf { it.hasNext() }?.next() ?: element.sourceUri
                    if (resourceId == element.sourceUri && !resources.containsKey(resourceId)) {
                        val file = File(element.sourceUri)
                        if (file.isFile) {
                            val bytes = file.readBytes()
                            val mime = resourceScan.mimeType(file.extension)
                            resources[resourceId] = Resource(
                                id = resourceId,
                                logicalUri = file.name,
                                mimeType = mime,
                                contentHash = resourceId,
                                bytes = bytes
                            )
                        }
                    }
                    BlockNode.Figure(
                        frameStyle = element.frameStyle,
                        resourceId = resourceId,
                        altText = element.altText,
                        caption = element.caption?.let { listOf(InlineNode.Text(it)) }.orEmpty(),
                        anchorName = element.anchorName
                    )
                }

                is DocumentElement.PageBreak -> when (element.kind) {
                    DocumentBreakType.COLUMN -> BlockNode.Paragraph(
                        inlines = listOf(InlineNode.Break(BreakKind.COLUMN))
                    )

                    DocumentBreakType.PAGE -> BlockNode.PageBreak()
                }

                is DocumentElement.HorizontalRule -> BlockNode.HorizontalRule(element.style)

                is DocumentElement.Section -> {
                    // The first flat Section element is the initial section —
                    // its geometry is carried by document.sections, not a
                    // break. Each later element marks a transition:
                    //   DOCX/RTF — the break ENDS the previous section, so the
                    //     sectPr carries the previous section's style.
                    //   ODT — the marker STARTS the next section (master-page
                    //     switch), so it carries the next section's style.
                    sectionOrdinal++
                    if (sectionOrdinal == 1) {
                        null
                    } else {
                        val style = when (source.sourceFormat) {
                            SourceFormat.ODT -> exportSections.getOrNull(sectionOrdinal - 1)
                            else -> exportSections.getOrNull(sectionOrdinal - 2)
                        } ?: styleProjection.sectionStyle(element.properties)
                        BlockNode.SectionBreak(style)
                    }
                }

                is DocumentElement.Shape -> BlockNode.Shape(
                    shapeType = element.shapeType,
                    frameStyle = element.frameStyle,
                    text = element.text,
                    points = element.points
                )

                is DocumentElement.TextBox -> BlockNode.TextBox(
                    blocks = inlineProjection.textBoxParagraphs(element.spans),
                    frameStyle = element.frameStyle
                )

                is DocumentElement.WordArt -> BlockNode.WordArt(
                    text = element.text,
                    textStyle = element.textStyle,
                    frameStyle = element.frameStyle
                )

                is DocumentElement.Chart -> BlockNode.Chart(
                    chartType = element.chartType,
                    title = element.title,
                    categories = element.categories,
                    series = element.series,
                    frameStyle = element.frameStyle
                )

                is DocumentElement.SmartArt -> BlockNode.SmartArt(
                    layout = element.layout,
                    nodes = element.nodes,
                    connectors = element.connectors,
                    frameStyle = element.frameStyle
                )

                is DocumentElement.Icon -> BlockNode.Icon(
                    iconName = element.iconName,
                    sourceUri = element.sourceUri,
                    frameStyle = element.frameStyle
                )

                is DocumentElement.Equation -> BlockNode.Equation(
                    latex = element.latex,
                    linear = element.linear,
                    omml = element.omml,
                    sourceUri = element.sourceUri,
                    frameStyle = element.frameStyle,
                    caption = element.caption?.let { inlineProjection.textInlines(it) }.orEmpty(),
                    anchorName = element.anchorName,
                    numbered = element.numbered,
                    number = element.number
                )

                is DocumentElement.Media -> BlockNode.Media(
                    sourceUri = element.sourceUri,
                    mimeType = element.mimeType,
                    caption = element.caption,
                    frameStyle = element.frameStyle
                )

                is DocumentElement.EmbeddedObject -> BlockNode.OleObject(
                    info = OleObjectInfo(
                        kind = element.info.kind,
                        programId = element.info.programId,
                        shapeId = element.info.shapeId,
                        description = element.info.description
                    ),
                    frameStyle = element.frameStyle
                )

                is DocumentElement.HeaderFooter, is DocumentElement.Note, is DocumentElement.Comment,
                is DocumentElement.Bookmark, is DocumentElement.Field, is DocumentElement.Metadata,
                is DocumentElement.Drawing -> null
            }
        }

        // Rebuild header/footer stories from the editable flat elements so
        // section scoping and variants survive export. Linked stories emit no
        // override (WF-K7); rich `blocks` are preserved verbatim so tables,
        // images and fields inside stories are not lost (WF-K1/K3/K12).
        val headerFooterStories = elements.filterIsInstance<DocumentElement.HeaderFooter>()
            .filterNot { it.content.linkedToPrevious }
            .map { hf ->
                val content = hf.content
                val kind =
                    if (content.kind == LegacyHeaderFooterKind.HEADER) {
                        HeaderFooterKind.HEADER
                    } else {
                        HeaderFooterKind.FOOTER
                    }
                val variant = runCatching {
                    HeaderFooterVariant.valueOf(content.variant.uppercase())
                }.getOrDefault(HeaderFooterVariant.DEFAULT)
                val blocks = if (content.blocks.isNotEmpty()) {
                    content.blocks
                } else {
                    val inlines = if (content.fieldOccurrences.isNotEmpty()) {
                        // Rebuild field nodes from recorded occurrences (WF-K3).
                        inlineProjection.inlinesWithFields(content)
                    } else if (content.spans.isNotEmpty()) {
                        content.spans.flatMap(inlineProjection::inline)
                    } else {
                        inlineProjection.textInlines(content.text)
                    }
                    listOf(BlockNode.Paragraph(inlines = inlines))
                }
                HeaderFooterStory(
                    kind = kind,
                    variant = variant,
                    blocks = blocks,
                    sectionIndices = content.sectionIndices
                )
            }

        // ODT switches master pages via paragraph styles, not sectPr — stamp
        // the current section's master page onto each top-level paragraph.
        val stampedBlocks = if (source.sourceFormat == SourceFormat.ODT &&
            exportSections.any { it.masterPageName != null }
        ) {
            blockProjection.stampMasterPages(blocks, exportSections.firstOrNull()?.masterPageName)
        } else {
            blocks
        }

        return source.copy(
            blocks = stampedBlocks,
            resources = resources,
            sections = exportSections.ifEmpty { source.sections },
            headerFooters = headerFooterStories.ifEmpty { source.headerFooters }
        )
    }
}
