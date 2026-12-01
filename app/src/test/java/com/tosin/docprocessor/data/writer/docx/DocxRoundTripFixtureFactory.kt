package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.testing.RoundTripProjection
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.CommentDefinition
import com.tosin.docprocessor.domain.document.model.HeaderFooterKind
import com.tosin.docprocessor.domain.document.model.HeaderFooterStory
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
import com.tosin.docprocessor.domain.document.model.RevisionKind
import com.tosin.docprocessor.domain.document.model.StyleCatalogue
import com.tosin.docprocessor.domain.document.model.style.Border
import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.CellStyle
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.HeaderFooterVariant
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import com.tosin.docprocessor.domain.document.model.style.PageMargins
import com.tosin.docprocessor.domain.document.model.style.PageOrientation
import com.tosin.docprocessor.domain.document.model.style.PageStyle
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.SectionStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TableStyle
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalMerge

/** Feature groups exercised by the DOCX round-trip fidelity matrix (WF-U9). */
enum class DocxFeature(val description: String) {
    RUNS("bold/italic/underline/strike, colour, size, hyperlink, field"),
    PARAGRAPHS("alignment, indents, spacing, keep-next, outline level"),
    LISTS("multilevel, restart, checkbox"),
    TABLES("spans, borders/shading, header row, nested table"),
    IMAGES("resource part, alt text, wrap/geometry, caption"),
    SECTIONS("page geometry, columns, first/even headers and footers"),
    REVIEW("comments, insertion/deletion, format change"),
    OPAQUE("unknown part preserved with a diagnostic"),
    STYLES("named paragraph/character styles")
}

data class DocxFixture(
    val feature: DocxFeature,
    val document: ParsedDocument,
    val entries: Map<String, ByteArray>,
    val expected: RoundTripProjection
)

/** Builds compact, in-memory DOCX packages from a feature spec (no POI/docx4j). */
object DocxRoundTripFixtureFactory {

    private val tinyPng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    fun build(feature: DocxFeature): DocxFixture {
        val document = documentFor(feature)
        val entries = writeEntries(document)
        return DocxFixture(
            feature = feature,
            document = document,
            entries = entries,
            expected = RoundTripProjection.of(document, entries.keys)
        )
    }

    /** Entries as the production package builder emits them (ZIP assembly is separate). */
    fun writeEntries(document: ParsedDocument): Map<String, ByteArray> =
        DocxPackageBuilder().build(document).entries.associate { it.name to it.bytes }

    private fun documentFor(feature: DocxFeature): ParsedDocument = when (feature) {
        DocxFeature.RUNS -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Text("Bold", TextStyle(bold = true, fontSizePoints = 12.0, color = "C00000")),
                        InlineNode.Span(
                            listOf(InlineNode.Text("Italic", TextStyle(italic = true))),
                            TextStyle(underline = UnderlineKind.SINGLE, highlight = "FFFF00", fontAscii = "Arial")
                        ),
                        InlineNode.Text("Struck", TextStyle(strike = true)),
                        InlineNode.Hyperlink(listOf(InlineNode.Text("Link")), target = "https://example.org"),
                        InlineNode.Field("PAGE", " PAGE ", listOf(InlineNode.Text("7")))
                    )
                )
            )
        )

        DocxFeature.PARAGRAPHS -> ParsedDocument(
            blocks = listOf(
                BlockNode.Heading(
                    listOf(InlineNode.Text("Title")), level = 1,
                    style = ParagraphStyle(styleId = "Heading1", outlineLevel = 1, keepNext = true)
                ),
                BlockNode.Paragraph(
                    listOf(InlineNode.Text("Indented body")),
                    style = ParagraphStyle(
                        styleId = "BodyText", alignment = TextAlignment.CENTER,
                        indentationStartPoints = 36.0, firstLineIndentPoints = 18.0,
                        spaceBeforePoints = 12.0, spaceAfterPoints = 6.0, lineSpacing = 1.5
                    )
                )
            )
        )

        DocxFeature.LISTS -> ParsedDocument(
            blocks = listOf(
                BlockNode.ListBlock(
                    kind = ListKind.ORDERED,
                    style = ListStyle(kind = ListKind.ORDERED),
                    items = listOf(
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("chapter")))),
                            marker = ListMarker(
                                text = "3.", level = 0, ordered = true, numId = "conformance-legal",
                                format = "decimal", levelText = "%1.", startOverride = 3,
                                isLegal = true, restart = true
                            )
                        ),
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("done")))),
                            marker = ListMarker(
                                text = "☑", level = 0, ordered = false, numId = "conformance-check",
                                format = "bullet", levelText = "☑", isCheckbox = true, isChecked = true
                            )
                        )
                    )
                )
            )
        )

        DocxFeature.TABLES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Table(
                    style = TableStyle(borders = CellBorders(top = Border(widthPoints = 1.0, color = "000000"))),
                    rows = listOf(
                        BlockNode.TableRow(
                            isHeader = true,
                            cells = listOf(
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("header")))),
                                    style = CellStyle(shading = Shading(fill = "D9E2F3"))
                                ),
                                BlockNode.TableCell(blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("h2")))))
                            )
                        ),
                        BlockNode.TableRow(
                            cells = listOf(
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("wide")))),
                                    style = CellStyle(gridSpan = 2)
                                ),
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("nested")))),
                                    style = CellStyle(verticalMerge = VerticalMerge.RESTART)
                                )
                            )
                        )
                    )
                )
            )
        )

        DocxFeature.IMAGES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Figure(
                    resourceId = "conformance-image",
                    altText = "Tiny PNG",
                    frameStyle = FrameStyle(
                        anchor = FrameAnchor.ANCHORED,
                        widthPoints = 72.0, heightPoints = 48.0,
                        wrapStyle = "square"
                    ),
                    caption = listOf(InlineNode.Text("Figure caption"))
                )
            ),
            resources = mapOf(
                "conformance-image" to Resource(
                    id = "conformance-image",
                    logicalUri = "word/media/conformance.png",
                    mimeType = "image/png",
                    contentHash = "conformance-png",
                    bytes = tinyPng
                )
            )
        )

        DocxFeature.SECTIONS -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(InlineNode.Text("Section body"))),
                BlockNode.SectionBreak(
                    SectionStyle(
                        index = 0,
                        page = PageStyle(
                            widthPoints = 595.28, heightPoints = 841.89,
                            orientation = PageOrientation.PORTRAIT,
                            margins = PageMargins(72.0, 72.0, 72.0, 72.0),
                            columns = 2
                        ),
                        hasDifferentFirstPage = true,
                        hasDifferentEvenOdd = true
                    )
                )
            ),
            headerFooters = listOf(
                HeaderFooterStory(
                    kind = HeaderFooterKind.HEADER,
                    variant = HeaderFooterVariant.DEFAULT,
                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Header"))))
                ),
                HeaderFooterStory(
                    kind = HeaderFooterKind.FOOTER,
                    variant = HeaderFooterVariant.FIRST,
                    blocks = listOf(
                        BlockNode.Paragraph(
                            listOf(InlineNode.Field("PAGE", " PAGE ", listOf(InlineNode.Text("1"))))
                        )
                    )
                )
            )
        )

        DocxFeature.REVIEW -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.CommentBoundary("c1"),
                        InlineNode.Text("Reviewed"),
                        InlineNode.CommentBoundary("c1", isStart = false),
                        InlineNode.Revision(
                            RevisionKind.INSERTION, author = "QA", date = "2026-01-01T00:00:00Z",
                            children = listOf(InlineNode.Text("inserted"))
                        ),
                        InlineNode.Revision(
                            RevisionKind.DELETION, author = "QA", date = "2026-01-01T00:00:00Z",
                            children = listOf(InlineNode.Text("deleted"))
                        )
                    )
                )
            ),
            comments = mapOf("c1" to CommentDefinition(id = "c1", author = "QA", text = "Please check"))
        )

        DocxFeature.OPAQUE -> ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Opaque body")))),
            opaqueParts = listOf(
                OpaquePackagePart(
                    path = "custom/conformance.xml",
                    mimeType = "application/xml",
                    bytes = "<conformance>keep me</conformance>".toByteArray()
                )
            )
        )

        DocxFeature.STYLES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Heading(
                    listOf(InlineNode.Text("Styled heading")), level = 2,
                    style = ParagraphStyle(styleId = "ConformanceHeading", styleName = "Conformance Heading")
                ),
                BlockNode.Paragraph(
                    listOf(InlineNode.Text("Styled body", TextStyle(characterStyleId = "ConformanceEmphasis"))),
                    style = ParagraphStyle(styleId = "ConformanceBody")
                )
            ),
            styles = StyleCatalogue(
                paragraphStyles = mapOf(
                    "ConformanceHeading" to ParagraphStyle(
                        styleId = "ConformanceHeading", styleName = "Conformance Heading",
                        basedOn = "Heading2", outlineLevel = 2
                    ),
                    "ConformanceBody" to ParagraphStyle(
                        styleId = "ConformanceBody", styleName = "Conformance Body", basedOn = "Normal"
                    )
                ),
                textStyles = mapOf(
                    "ConformanceEmphasis" to TextStyle(
                        characterStyleId = "ConformanceEmphasis",
                        characterStyleName = "Conformance Emphasis",
                        italic = true
                    )
                )
            )
        )
    }
}
