package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.TextStyle

/**
 * Export fidelity contract (WF-S13): documentation-as-code describing, per
 * output target, which document features are preserved, which are approximated
 * (with the degradation noted), and which are unsupported. Used by diagnostics,
 * export warnings and tests — writers must not silently drop constructs listed
 * here as approximated/unsupported.
 */
object FidelityContract {

    /** Document features tracked across export targets. */
    enum class Feature(val label: String) {
        TEXT_STYLES("Font, size, colour and emphasis"),
        PARAGRAPH_FORMAT("Alignment, indents, spacing"),
        LISTS("Bullets and numbering"),
        TABLES("Tables, borders and spans"),
        IMAGES("Images and media"),
        HEADERS_FOOTERS("Headers and footers"),
        PAGE_SETUP("Page size, margins and sections"),
        FIELDS("Fields (page numbers, dates, TOC)"),
        HYPERLINKS("Hyperlinks and bookmarks"),
        NOTES_COMMENTS("Footnotes, endnotes and comments"),
        REVISION_MARKS("Tracked changes"),
        DRAW_OBJECTS("Shapes, text boxes, charts and SmartArt"),
        EQUATIONS("Equations"),
        METADATA("Document metadata")
    }

    /** Fidelity expectation for one output target. */
    data class TargetFidelity(
        val target: DocumentOutputTarget,
        /** Features expected to round-trip faithfully. */
        val preserved: Set<Feature>,
        /** Features exported with documented approximations (feature → note). */
        val approximations: Map<Feature, String>,
        /** Features that cannot be represented and are dropped with a warning. */
        val unsupported: Map<Feature, String>
    ) {
        fun isPreserved(feature: Feature) = feature in preserved
        fun approximation(feature: Feature) = approximations[feature]
        fun isUnsupported(feature: Feature) = feature in unsupported
    }

    private val DOCX = TargetFidelity(
        target = DocumentOutputTarget.DOCX,
        preserved = setOf(
            Feature.TEXT_STYLES, Feature.PARAGRAPH_FORMAT, Feature.LISTS,
            Feature.TABLES, Feature.IMAGES, Feature.HEADERS_FOOTERS,
            Feature.PAGE_SETUP, Feature.FIELDS, Feature.HYPERLINKS,
            Feature.METADATA
        ),
        approximations = mapOf(
            Feature.NOTES_COMMENTS to "Notes/comments exported where modeled; complex comment threads may flatten.",
            Feature.REVISION_MARKS to "Tracked changes exported as markers where representable.",
            Feature.DRAW_OBJECTS to "Simple drawings exported; charts/SmartArt/OLE degrade to placeholders.",
            Feature.EQUATIONS to "Equations export as OMML where convertible; complex math may approximate."
        ),
        unsupported = emptyMap()
    )

    private val ODT = TargetFidelity(
        target = DocumentOutputTarget.ODT,
        preserved = setOf(
            Feature.TEXT_STYLES, Feature.PARAGRAPH_FORMAT, Feature.LISTS,
            Feature.TABLES, Feature.IMAGES, Feature.HEADERS_FOOTERS,
            Feature.PAGE_SETUP, Feature.HYPERLINKS, Feature.METADATA
        ),
        approximations = mapOf(
            Feature.FIELDS to "Fields exported as static text or text:placeholder where modeled.",
            Feature.NOTES_COMMENTS to "Notes/comments exported where modeled.",
            Feature.REVISION_MARKS to "Tracked changes approximate to plain content.",
            Feature.DRAW_OBJECTS to "Frames/images exported; charts/SmartArt degrade to placeholders.",
            Feature.EQUATIONS to "Equations approximate to text/objects."
        ),
        unsupported = emptyMap()
    )

    private val RTF = TargetFidelity(
        target = DocumentOutputTarget.RTF,
        preserved = setOf(
            Feature.TEXT_STYLES, Feature.PARAGRAPH_FORMAT, Feature.TABLES,
            Feature.IMAGES, Feature.HEADERS_FOOTERS, Feature.HYPERLINKS
        ),
        approximations = mapOf(
            Feature.LISTS to "List numbering approximated with plain bullets/text.",
            Feature.PAGE_SETUP to "Section/page setup partially represented.",
            Feature.FIELDS to "Fields flatten to their cached text.",
            Feature.DRAW_OBJECTS to "Shapes and objects flatten to text placeholders.",
            Feature.EQUATIONS to "Equations flatten to text.",
            Feature.METADATA to "Only a subset of metadata is written."
        ),
        unsupported = mapOf(
            Feature.NOTES_COMMENTS to "Notes and comments are not representable in RTF output.",
            Feature.REVISION_MARKS to "Tracked changes cannot be represented in RTF output."
        )
    )

    private val HTML = TargetFidelity(
        target = DocumentOutputTarget.HTML,
        preserved = setOf(
            Feature.TEXT_STYLES, Feature.PARAGRAPH_FORMAT, Feature.LISTS,
            Feature.TABLES, Feature.IMAGES, Feature.HYPERLINKS, Feature.METADATA
        ),
        approximations = mapOf(
            Feature.HEADERS_FOOTERS to "Headers/footers emit as styled blocks, not page chrome.",
            Feature.PAGE_SETUP to "Page geometry is not representable in HTML.",
            Feature.FIELDS to "Fields render as cached text.",
            Feature.NOTES_COMMENTS to "Notes/comments render inline as text where modeled.",
            Feature.REVISION_MARKS to "Tracked changes render as plain content.",
            Feature.DRAW_OBJECTS to "Shapes/objects approximate to text or images.",
            Feature.EQUATIONS to "Equations approximate to text."
        ),
        unsupported = emptyMap()
    )

    private val TXT = TargetFidelity(
        target = DocumentOutputTarget.TXT,
        preserved = emptySet(),
        approximations = mapOf(
            Feature.TEXT_STYLES to "All formatting is intentionally removed; text content is preserved.",
            Feature.PARAGRAPH_FORMAT to "Paragraph structure approximated by blank lines.",
            Feature.TABLES to "Tables flatten to tab/line-separated text.",
            Feature.LISTS to "List markers are preserved as plain text where present."
        ),
        unsupported = mapOf(
            Feature.IMAGES to "Images cannot be represented in plain text.",
            Feature.HEADERS_FOOTERS to "Headers/footers merge into body text.",
            Feature.PAGE_SETUP to "Page setup is not representable.",
            Feature.FIELDS to "Fields flatten to cached text.",
            Feature.HYPERLINKS to "Link targets are lost; anchor text is kept.",
            Feature.NOTES_COMMENTS to "Notes/comments flatten into body text.",
            Feature.REVISION_MARKS to "Tracked changes flatten to plain text.",
            Feature.DRAW_OBJECTS to "Objects reduce to placeholder text.",
            Feature.EQUATIONS to "Equations flatten to text.",
            Feature.METADATA to "Metadata is not written to plain text."
        )
    )

    private val contracts: Map<DocumentOutputTarget, TargetFidelity> = mapOf(
        DocumentOutputTarget.DOCX to DOCX,
        DocumentOutputTarget.ODT to ODT,
        DocumentOutputTarget.RTF to RTF,
        DocumentOutputTarget.HTML to HTML,
        DocumentOutputTarget.TXT to TXT
    )

    fun contractFor(target: DocumentOutputTarget): TargetFidelity =
        contracts.getValue(target)

    /** Every feature the contract expects to lose information for [target]. */
    fun lossyFeatures(target: DocumentOutputTarget): Set<Feature> {
        val c = contractFor(target)
        return c.approximations.keys + c.unsupported.keys
    }

    /**
     * Scans [document] for constructs that [target]'s contract marks as
     * approximated or unsupported, returning human-readable loss descriptions.
     * Empty means the export is expected to be faithful for this document.
     */
    fun detectLosses(document: ParsedDocument, target: DocumentOutputTarget): List<String> {
        val contract = contractFor(target)
        val found = mutableSetOf<Feature>()
        scanBlocks(document.blocks, found)
        if (document.headerFooters.isNotEmpty()) found += Feature.HEADERS_FOOTERS
        if (document.sections.size > 1) found += Feature.PAGE_SETUP
        if (document.comments.isNotEmpty()) found += Feature.NOTES_COMMENTS
        if (document.notes.isNotEmpty()) found += Feature.NOTES_COMMENTS
        if (document.bookmarks.isNotEmpty()) found += Feature.HYPERLINKS

        return found
            .filter { contract.isUnsupported(it) || contract.approximation(it) != null }
            .sortedBy { it.ordinal }
            .map { feature ->
                contract.unsupported[feature]
                    ?: contract.approximations.getValue(feature)
            }
            .distinct()
    }

    private fun scanBlocks(blocks: List<BlockNode>, found: MutableSet<Feature>) {
        blocks.forEach { block ->
            when (block) {
                is BlockNode.Paragraph -> {
                    scanInlines(block.inlines, found)
                    if (block.style != ParagraphStyle()) found += Feature.PARAGRAPH_FORMAT
                    if (block.inlines.any {
                            it is InlineNode.Text && it.style != TextStyle()
                        }
                    ) {
                        found += Feature.TEXT_STYLES
                    }
                }

                is BlockNode.Heading -> {
                    scanInlines(block.inlines, found)
                    found += Feature.PARAGRAPH_FORMAT
                }

                is BlockNode.ListBlock -> {
                    found += Feature.LISTS
                    block.items.forEach { scanBlocks(it.blocks, found) }
                }

                is BlockNode.ListItem -> scanBlocks(block.blocks, found)
                is BlockNode.Table -> {
                    found += Feature.TABLES
                    scanInlines(block.caption, found)
                    block.rows.forEach { row -> row.cells.forEach { scanBlocks(it.blocks, found) } }
                }

                is BlockNode.TableRow -> Unit
                is BlockNode.TableCell -> scanBlocks(block.blocks, found)
                is BlockNode.Figure -> {
                    found += Feature.IMAGES
                    scanInlines(block.caption, found)
                }

                is BlockNode.Media -> found += Feature.IMAGES

                is BlockNode.Shape,
                is BlockNode.TextBox,
                is BlockNode.WordArt,
                is BlockNode.Chart,
                is BlockNode.SmartArt,
                is BlockNode.Icon,
                is BlockNode.OleObject -> found += Feature.DRAW_OBJECTS

                is BlockNode.Equation -> found += Feature.EQUATIONS
                is BlockNode.RevisionBlock -> found += Feature.REVISION_MARKS
                is BlockNode.NoteBody,
                is BlockNode.NoteSeparator,
                is BlockNode.NoteContinuationHeader -> found += Feature.NOTES_COMMENTS

                is BlockNode.SectionBreak -> found += Feature.PAGE_SETUP
                is BlockNode.PageBreak,
                is BlockNode.HorizontalRule,
                is BlockNode.IndexBlock,
                is BlockNode.Opaque -> Unit
            }
        }
    }

    private fun scanInlines(inlines: List<InlineNode>, found: MutableSet<Feature>) {
        inlines.forEach { node ->
            when (node) {
                is InlineNode.Field,
                is InlineNode.CrossReference,
                is InlineNode.MailMergeField -> found += Feature.FIELDS

                is InlineNode.Hyperlink -> {
                    found += Feature.HYPERLINKS
                    scanInlines(node.children, found)
                }

                is InlineNode.BookmarkBoundary -> found += Feature.HYPERLINKS
                is InlineNode.NoteReference -> found += Feature.NOTES_COMMENTS
                is InlineNode.CommentBoundary,
                is InlineNode.CommentReference -> found += Feature.NOTES_COMMENTS

                is InlineNode.Revision -> found += Feature.REVISION_MARKS
                is InlineNode.Span -> scanInlines(node.children, found)
                is InlineNode.TextBox,
                is InlineNode.Shape,
                is InlineNode.Chart,
                is InlineNode.SmartArt,
                is InlineNode.Drawing -> found += Feature.DRAW_OBJECTS

                is InlineNode.Formula -> found += Feature.EQUATIONS
                is InlineNode.Text,
                is InlineNode.Break,
                is InlineNode.Tab,
                is InlineNode.NoBreakHyphen,
                is InlineNode.SoftHyphen,
                is InlineNode.Symbol,
                is InlineNode.Citation,
                is InlineNode.ContentControl,
                is InlineNode.Ruby,
                is InlineNode.Opaque -> Unit
            }
        }
    }
}
