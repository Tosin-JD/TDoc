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
import com.tosin.docprocessor.domain.document.model.SourceAnchor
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
        val state = AdaptState(
            imageIds = resourceScan.sourceImageIds(source.blocks).iterator(),
            resources = source.resources.toMutableMap(),
            exportSections = exportSectionStyles(elements, source)
        )

        var sectionOrdinal = 0
        val blocks = elements.mapNotNull { element ->
            val block = elementBlock(element, source, state, sectionOrdinal)
            // Section elements only advance the ordinal; they produce no block
            // for the first section and a SectionBreak for later ones.
            if (element is DocumentElement.Section) sectionOrdinal++
            block?.withElementAnchor(element.id)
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
                val storyBlocks = if (content.blocks.isNotEmpty()) {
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
                    blocks = storyBlocks,
                    sectionIndices = content.sectionIndices
                )
            }

        // ODT switches master pages via paragraph styles, not sectPr — stamp
        // the current section's master page onto each top-level paragraph.
        val stampedBlocks = if (source.sourceFormat == SourceFormat.ODT &&
            state.exportSections.any { it.masterPageName != null }
        ) {
            blockProjection.stampMasterPages(
                blocks,
                state.exportSections.firstOrNull()?.masterPageName
            )
        } else {
            blocks
        }

        return source.copy(
            blocks = stampedBlocks,
            resources = state.resources,
            sections = state.exportSections.ifEmpty { source.sections },
            headerFooters = headerFooterStories.ifEmpty { source.headerFooters }
        )
    }

    /**
     * Rebuild section styles from the editable flat model so page-setup
     * edits survive export. Source-only fields (ODF master page) are
     * matched back by section index.
     */
    private fun exportSectionStyles(
        elements: List<DocumentElement>,
        source: ParsedDocument
    ): List<com.tosin.docprocessor.domain.document.model.style.SectionStyle> =
        elements.filterIsInstance<DocumentElement.Section>().map { section ->
            val props = section.properties
            val master = source.sections.firstOrNull { it.index == props.sectionIndex }
                ?: source.sections.getOrNull(props.sectionIndex - 1)
                ?: source.sections.getOrNull(props.sectionIndex)
            styleProjection.sectionStyle(props).copy(masterPageName = master?.masterPageName)
        }

    /** Mutable per-adapt state shared by the per-element conversions. */
    private class AdaptState(
        val imageIds: Iterator<String>,
        val resources: MutableMap<String, Resource>,
        val exportSections: List<com.tosin.docprocessor.domain.document.model.style.SectionStyle>
    )

    /**
     * Converts one flat [DocumentElement] into its rich [BlockNode], or null
     * for elements that produce no top-level block. [sectionOrdinal] is the
     * count of [DocumentElement.Section] elements seen so far; the caller
     * advances it after each Section element.
     */
    private fun elementBlock(
        element: DocumentElement,
        source: ParsedDocument,
        state: AdaptState,
        sectionOrdinal: Int
    ): BlockNode? = when (element) {
        is DocumentElement.Paragraph -> when {
            element.exportSuppressed -> null
            element.richBlock != null -> element.richBlock
            else -> BlockNode.Paragraph(
                inlines = element.spans.flatMap(inlineProjection::inline),
                style = styleProjection.paragraphStyle(element.style),
                listMarker = element.listInfo?.let {
                    blockProjection.listMarker(element.listLabel, it)
                }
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
            val resourceId = state.imageIds.takeIf { it.hasNext() }?.next()
                ?: element.sourceUri
            if (resourceId == element.sourceUri && !state.resources.containsKey(resourceId)) {
                val file = File(element.sourceUri)
                if (file.isFile) {
                    val bytes = file.readBytes()
                    val mime = resourceScan.mimeType(file.extension)
                    state.resources[resourceId] = Resource(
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
            val ordinal = sectionOrdinal + 1
            if (ordinal == 1) {
                null
            } else {
                val style = when (source.sourceFormat) {
                    SourceFormat.ODT -> state.exportSections.getOrNull(ordinal - 1)
                    else -> state.exportSections.getOrNull(ordinal - 2)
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

    /**
     * Whether [element] can be converted to a rich block and committed
     * surgically by [diffBlock] (P5-T05). Elements that produce no top-level
     * block, depend on whole-list position ([DocumentElement.Section]), or
     * require story rebuilds ([DocumentElement.HeaderFooter]) are excluded —
     * commits touching them keep the whole-list adapt path.
     */
    internal fun isDiffConvertible(element: DocumentElement): Boolean = when (element) {
        is DocumentElement.Paragraph -> !element.exportSuppressed
        is DocumentElement.SectionHeader,
        is DocumentElement.Table,
        is DocumentElement.Image,
        is DocumentElement.PageBreak,
        is DocumentElement.HorizontalRule,
        is DocumentElement.Shape,
        is DocumentElement.TextBox,
        is DocumentElement.WordArt,
        is DocumentElement.Chart,
        is DocumentElement.SmartArt,
        is DocumentElement.Icon,
        is DocumentElement.Equation,
        is DocumentElement.Media,
        is DocumentElement.EmbeddedObject -> true

        else -> false
    }

    /**
     * Converts a single flat element to the rich block a surgical commit
     * should install, using the same rules as [adapt]. [imageOrdinal] is the
     * element's index among [DocumentElement.Image] elements so resource ids
     * line up with the whole-list conversion; [resourcesOut] collects any
     * file-backed resource the conversion registers. Returns the block with
     * the element id stamped as its source anchor, or null when the element
     * produces no block.
     */
    internal fun diffBlock(
        element: DocumentElement,
        source: ParsedDocument,
        imageOrdinal: Int,
        resourcesOut: MutableMap<String, Resource>
    ): BlockNode? {
        val imageIds = resourceScan.sourceImageIds(source.blocks)
        val state = AdaptState(
            imageIds = imageIds.drop(imageOrdinal).iterator(),
            resources = resourcesOut,
            exportSections = exportSectionStyles(listOf(element), source)
        )
        return elementBlock(element, source, state, sectionOrdinal = 0)
            ?.withElementAnchor(element.id)
    }

    /**
     * Stamps [elementId] as the block's source-anchor native id when the block
     * has no anchor yet, so [com.tosin.docprocessor.data.parser.common.LegacyElementAdapter]
     * re-projects the same flat element id. Blocks with a real source anchor
     * (rich passthrough, ODT master-page content) are returned unchanged.
     */
    private fun BlockNode.withElementAnchor(elementId: String): BlockNode {
        if (anchor != null || elementId.isBlank()) return this
        val stamped = SourceAnchor(part = ANCHOR_PART, nativeId = elementId)
        return when (this) {
            is BlockNode.Paragraph -> copy(anchor = stamped)
            is BlockNode.Heading -> copy(anchor = stamped)
            is BlockNode.ListBlock -> copy(anchor = stamped)
            is BlockNode.ListItem -> copy(anchor = stamped)
            is BlockNode.Table -> copy(anchor = stamped)
            is BlockNode.TableRow -> copy(anchor = stamped)
            is BlockNode.TableCell -> copy(anchor = stamped)
            is BlockNode.Figure -> copy(anchor = stamped)
            is BlockNode.Shape -> copy(anchor = stamped)
            is BlockNode.TextBox -> copy(anchor = stamped)
            is BlockNode.WordArt -> copy(anchor = stamped)
            is BlockNode.Chart -> copy(anchor = stamped)
            is BlockNode.SmartArt -> copy(anchor = stamped)
            is BlockNode.Icon -> copy(anchor = stamped)
            is BlockNode.OleObject -> copy(anchor = stamped)
            is BlockNode.Equation -> copy(anchor = stamped)
            is BlockNode.Media -> copy(anchor = stamped)
            is BlockNode.SectionBreak -> copy(anchor = stamped)
            is BlockNode.PageBreak -> copy(anchor = stamped)
            is BlockNode.HorizontalRule -> copy(anchor = stamped)
            is BlockNode.IndexBlock -> copy(anchor = stamped)
            is BlockNode.NoteSeparator -> copy(anchor = stamped)
            is BlockNode.NoteContinuationHeader -> copy(anchor = stamped)
            is BlockNode.NoteBody -> copy(anchor = stamped)
            is BlockNode.RevisionBlock -> copy(anchor = stamped)
            is BlockNode.Opaque -> this
        }
    }

    private companion object {
        /** Neutral anchor part; never matches the DOCX `word/document.xml` boundary check. */
        const val ANCHOR_PART = "editor"
    }
}
