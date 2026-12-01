package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.testing.RoundTripProjection
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.Resource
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

/** Feature groups exercised by the ODT round-trip fidelity matrix (WF-U10). */
enum class OdtFeature(val description: String) {
    TEXT_NODES("spans, links, spaces/tabs/line breaks"),
    STYLES("automatic + named paragraph/character styles"),
    LISTS("ordered/unordered, multilevel, checkbox"),
    TABLES("cells, spans, header row, nested content"),
    FRAMES("frame/image, alt text, wrap/anchor, caption"),
    FIELDS("page number/count fields with cached results"),
    SECTIONS("page geometry, headers/footers, master page"),
    NOTES_REVIEW("notes/revisions preserved as opaque where unsupported"),
    OPAQUE("unknown part preserved with a diagnostic")
}

data class OdtFixture(
    val feature: OdtFeature,
    val document: ParsedDocument,
    val entries: Map<String, ByteArray>,
    val expected: RoundTripProjection
)

/** Builds compact, in-memory ODT packages from a feature spec (no ODF Toolkit). */
object OdtRoundTripFixtureFactory {

    private val tinyPng = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
    )

    fun build(feature: OdtFeature): OdtFixture {
        val document = documentFor(feature)
        val entries = writeEntries(document)
        return OdtFixture(
            feature = feature,
            document = document,
            entries = entries,
            expected = RoundTripProjection.of(document, entries.keys)
        )
    }

    fun writeEntries(document: ParsedDocument): Map<String, ByteArray> =
        OdtPackageBuilder().build(document).entries.associate { it.name to it.bytes }

    private fun documentFor(feature: OdtFeature): ParsedDocument = when (feature) {
        OdtFeature.TEXT_NODES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Text("plain "),
                        InlineNode.Span(listOf(InlineNode.Text("spanned")), TextStyle(bold = true)),
                        InlineNode.Text(" "),
                        InlineNode.Hyperlink(listOf(InlineNode.Text("link")), target = "https://example.org"),
                        InlineNode.Tab(),
                        InlineNode.Break(com.tosin.docprocessor.domain.document.model.BreakKind.LINE),
                        InlineNode.Text("after break")
                    )
                )
            )
        )

        OdtFeature.STYLES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Heading(
                    listOf(InlineNode.Text("Styled title")), level = 1,
                    style = ParagraphStyle(styleId = "OdtTitle", styleName = "ODT Title", outlineLevel = 1)
                ),
                BlockNode.Paragraph(
                    listOf(InlineNode.Text("Styled body", TextStyle(characterStyleId = "OdtEmphasis"))),
                    style = ParagraphStyle(
                        styleId = "OdtBody", styleName = "ODT Body", alignment = TextAlignment.JUSTIFIED,
                        indentationStartPoints = 24.0, spaceAfterPoints = 8.0, lineSpacing = 1.4
                    )
                )
            ),
            styles = StyleCatalogue(
                paragraphStyles = mapOf(
                    "OdtTitle" to ParagraphStyle(styleId = "OdtTitle", styleName = "ODT Title", outlineLevel = 1),
                    "OdtBody" to ParagraphStyle(styleId = "OdtBody", styleName = "ODT Body", keepNext = true)
                ),
                textStyles = mapOf(
                    "OdtEmphasis" to TextStyle(
                        characterStyleId = "OdtEmphasis", characterStyleName = "ODT Emphasis",
                        italic = true, underline = UnderlineKind.SINGLE
                    )
                )
            )
        )

        OdtFeature.LISTS -> ParsedDocument(
            blocks = listOf(
                BlockNode.ListBlock(
                    kind = ListKind.ORDERED,
                    style = ListStyle(kind = ListKind.ORDERED),
                    items = listOf(
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("first")))),
                            marker = com.tosin.docprocessor.domain.document.model.ListMarker(
                                text = "1.", level = 0, ordered = true, numId = "odt-ordered",
                                format = "decimal", startOverride = 1
                            )
                        ),
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("nested")))),
                            marker = com.tosin.docprocessor.domain.document.model.ListMarker(
                                text = "a.", level = 1, ordered = true, numId = "odt-ordered",
                                format = "lowerLetter"
                            )
                        ),
                        BlockNode.ListItem(
                            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("checked")))),
                            marker = com.tosin.docprocessor.domain.document.model.ListMarker(
                                text = "☑", level = 0, ordered = false, numId = "odt-checkbox",
                                isCheckbox = true, isChecked = true
                            )
                        )
                    )
                )
            )
        )

        OdtFeature.TABLES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Table(
                    style = TableStyle(
                        borders = CellBorders(top = Border(widthPoints = 1.0, color = "000000")),
                        shading = Shading(fill = "D9E2F3")
                    ),
                    gridColumns = listOf(72.0, 144.0),
                    rows = listOf(
                        BlockNode.TableRow(
                            isHeader = true,
                            cells = listOf(
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("h1")))),
                                    style = CellStyle(shading = Shading(fill = "EEEEEE"))
                                ),
                                BlockNode.TableCell(blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("h2")))))
                            )
                        ),
                        BlockNode.TableRow(
                            cells = listOf(
                                BlockNode.TableCell(
                                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("wide")))),
                                    style = CellStyle(gridSpan = 2, verticalMerge = VerticalMerge.RESTART)
                                ),
                                BlockNode.TableCell(
                                    blocks = listOf(
                                        BlockNode.Paragraph(listOf(InlineNode.Text("nested"))),
                                        BlockNode.Table(
                                            rows = listOf(
                                                BlockNode.TableRow(
                                                    cells = listOf(
                                                        BlockNode.TableCell(
                                                            blocks = listOf(
                                                                BlockNode.Paragraph(listOf(InlineNode.Text("inner")))
                                                            )
                                                        )
                                                    )
                                                )
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        OdtFeature.FRAMES -> ParsedDocument(
            blocks = listOf(
                BlockNode.Figure(
                    resourceId = "odt-image",
                    altText = "Tiny PNG",
                    frameStyle = FrameStyle(
                        anchor = FrameAnchor.ANCHORED,
                        widthPoints = 72.0, heightPoints = 48.0,
                        wrapStyle = "parallel", rotationDegrees = 15.0
                    ),
                    caption = listOf(InlineNode.Text("Frame caption"))
                )
            ),
            resources = mapOf(
                "odt-image" to Resource(
                    id = "odt-image", logicalUri = "Pictures/odt.png",
                    mimeType = "image/png", contentHash = "conformance-png", bytes = tinyPng
                )
            )
        )

        OdtFeature.FIELDS -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Text("Page "),
                        InlineNode.Field("PAGE", "page-number", listOf(InlineNode.Text("2"))),
                        InlineNode.Text(" of "),
                        InlineNode.Field("NUMPAGES", "page-count", listOf(InlineNode.Text("9")))
                    )
                )
            )
        )

        OdtFeature.SECTIONS -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(listOf(InlineNode.Text("Body"))),
                BlockNode.SectionBreak(
                    SectionStyle(
                        index = 0,
                        masterPageName = "ConformancePage",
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
                com.tosin.docprocessor.domain.document.model.HeaderFooterStory(
                    kind = com.tosin.docprocessor.domain.document.model.HeaderFooterKind.HEADER,
                    variant = HeaderFooterVariant.DEFAULT,
                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("ODT header")))),
                    sectionIndices = setOf(0)
                )
            )
        )

        OdtFeature.NOTES_REVIEW -> ParsedDocument(
            blocks = listOf(
                BlockNode.Paragraph(
                    listOf(
                        InlineNode.Text("with note"),
                        InlineNode.NoteReference(
                            com.tosin.docprocessor.domain.document.model.NoteKind.FOOTNOTE, "fn1"
                        )
                    )
                ),
                BlockNode.RevisionBlock(
                    com.tosin.docprocessor.domain.document.model.RevisionKind.INSERTION,
                    author = "QA", date = "2026-01-01T00:00:00Z",
                    blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("inserted"))))
                )
            ),
            // WF-L13/L14: note bodies live in the notes map, not the block flow.
            notes = mapOf(
                "fn1" to BlockNode.NoteBody(
                    com.tosin.docprocessor.domain.document.model.NoteKind.FOOTNOTE, "fn1",
                    listOf(BlockNode.Paragraph(listOf(InlineNode.Text("footnote body"))))
                )
            )
        )

        OdtFeature.OPAQUE -> ParsedDocument(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("Opaque body")))),
            opaqueParts = listOf(
                OpaquePackagePart(
                    path = "custom/odt-conformance.bin",
                    mimeType = "application/x-odt-conformance",
                    bytes = byteArrayOf(1, 2, 3, 4)
                )
            )
        )
    }
}
