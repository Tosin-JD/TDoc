package com.tosin.docprocessor.data.parser.internal.models

import com.tosin.docprocessor.domain.document.model.style.CellBorders
import com.tosin.docprocessor.domain.document.model.style.TextAlignment

data class HyperlinkInfo(
    val address: String? = null,
    val anchor: String? = null,
    val tooltip: String? = null,
    val docLocation: String? = null
) {
    val isExternal: Boolean
        get() = !address.isNullOrBlank()

    val isEmail: Boolean
        get() = address?.startsWith("mailto:", ignoreCase = true) == true
}

/**
 * Editor/projection model for one list paragraph (WF-F1–F17).
 *
 * The first five fields are the historical parser projection and are produced
 * by every importer. The remaining fields carry the information required by
 * list *editing* (identity, templates, restart/continue, legal numbering and
 * checkbox lists). They all have defaults so existing callers stay source
 * compatible; missing values mean "unspecified" and renderers fall back to
 * format defaults.
 *
 * Markers are never stored in [com.tosin.docprocessor.domain.model.DocumentElement.Paragraph.spans]:
 * the visible label lives in `Paragraph.listLabel` and is (re)computed by
 * [com.tosin.docprocessor.domain.editor.ListNumberingPolicy].
 */
data class ListInfo(
    val level: Int = 0,
    val format: String? = null,
    val levelText: String? = null,
    val startOverride: Int? = null,
    val bulletFont: String? = null,
    /** Stable list identity (DOCX `w:numId`, ODF list name/style, or generated UUID). */
    val listId: String? = null,
    /** Multilevel template identity; resolves to a ListTemplate when available. */
    val templateId: String? = null,
    /** Legal (1, 1.1, 1.1.1) numbering; requires all level placeholders to be substituted. */
    val isLegal: Boolean = false,
    /** Checkbox list item (content-control style, no numeric counter). */
    val isCheckbox: Boolean = false,
    /** Checked state for [isCheckbox] items. */
    val isChecked: Boolean = false,
    /** Restart counting at this item; exported as `w:lvlOverride`/`text:restart`. */
    val restart: Boolean = false,
    /** Continue numbering from the last value of this other list identity. */
    val continueFromListId: String? = null,
    /** Marker suffix used when no explicit level text is available (usually "."). */
    val suffix: String = ".",
    /** Optional authored bullet/marker font size in points (WF-F7). */
    val bulletSizePoints: Float? = null,
    /** `w:lvl/w:pPr/w:ind` resolved indent in points (WF-S1). */
    val indentPoints: Double? = null,
    val indentHangingPoints: Double? = null,
    /** `w:lvl/w:rPr` marker styling (WF-S2). */
    val markerColor: String? = null,
    val markerBold: Boolean? = null,
    val markerItalic: Boolean? = null
)

data class EdgeInsets(
    val top: Int? = null,
    val right: Int? = null,
    val bottom: Int? = null,
    val left: Int? = null
)

data class SectionProperties(
    val sectionIndex: Int,
    val source: String,
    val type: String? = null,
    val pageWidth: Int? = null,
    val pageHeight: Int? = null,
    val margins: EdgeInsets = EdgeInsets(),
    val gutter: Int? = null,
    val headerEdge: Int? = null,
    val footerEdge: Int? = null,
    val orientation: String? = null,
    val columnCount: Int? = null,
    /** Column gap in twips (DOCX `w:cols@w:space`, ODT column gap). */
    val columnSpacing: Int? = null,
    /** Explicit column widths in twips when the layout is not equal-width. */
    val columnWidths: List<Int?> = emptyList(),
    val pageNumberStart: Int? = null,
    /** `w:vAlign`/ODF vertical alignment of the page body (`top`/`center`/`both`). */
    val verticalAlign: String? = null,
    /** Document-authored page background colour (`w:background`/ODF `fo:background-color`). */
    val pageBackground: String? = null,
    /** Document-authored page borders (`w:pgBorders`/ODF `fo:border`). */
    val pageBorders: CellBorders? = null,
    /** `w:pgBorders@w:offsetFrom`: `page` or `text` (default `text`). */
    val pageBorderOffset: String? = null,
    /** Line numbering: number every `lineNumberingCountBy`-th line (WF-J13). */
    val lineNumberingCountBy: Int? = null,
    val lineNumberingStart: Int? = null,
    /** Distance from the left margin edge to numbers, in twips. */
    val lineNumberingDistance: Int? = null,
    /** `continuous` / `newPage` / `newSection` (WF-J13). */
    val lineNumberingRestart: String? = null,
    /** `w:titlePg`: first page of the section uses a distinct header/footer. */
    val hasDifferentFirstPage: Boolean = false,
    /** `w:evenAndOddHeaders`: odd/even pages use distinct header/footer. */
    val hasDifferentEvenOdd: Boolean = false,
    /** `w:pgNumType/@w:fmt` numeral format (WF-K10). */
    val pageNumberFormat: com.tosin.docprocessor.domain.document.model.style.PageNumberFormat =
        com.tosin.docprocessor.domain.document.model.style.PageNumberFormat.DECIMAL,
    /** Authored page-number band/alignment (WF-K9). */
    val pageNumberPlacement:
    com.tosin.docprocessor.domain.document.model.style.PageNumberPlacement? = null,
    /** Extra gap between header band and body, in twips (WF-K13). */
    val headerSpacing: Int? = null,
    /** Extra gap between footer band and body, in twips (WF-K13). */
    val footerSpacing: Int? = null,
    /** `w:footnotePr`/`w:endnotePr@w:pos` note placement (WF-H7). */
    val notePlacement: String? = null,
    /** Authored header separator border (WF-K13). */
    val headerBorder:
    com.tosin.docprocessor.domain.document.model.style.HeaderFooterBorder? = null,
    /** Authored footer separator border (WF-K13). */
    val footerBorder:
    com.tosin.docprocessor.domain.document.model.style.HeaderFooterBorder? = null,
    /** Document grid type: `default` / `lines` / `linesAndChars` (WF-J14). */
    val docGridType: String? = null,
    /** `w:docGrid@w:linePitch` in twips. */
    val docGridLinePitch: Int? = null,
    /** `w:docGrid@w:charSpace` in twips. */
    val docGridCharSpace: Int? = null,
    val headerReferences: List<HeaderFooterReference> = emptyList(),
    val footerReferences: List<HeaderFooterReference> = emptyList()
)

data class HeaderFooterReference(
    val relationshipId: String? = null,
    val type: String? = null
)

/** One authored paragraph inside a header/footer story (WF-H6). */
data class HeaderFooterParagraph(
    val style: ParagraphStyle = ParagraphStyle(),
    val spans: List<TextSpan> = emptyList()
)

data class HeaderFooterContent(
    val kind: HeaderFooterKind,
    val variant: String,
    /**
     * Section indices (`SectionProperties.sectionIndex`) that reference this
     * story. Empty means the story is unscoped and applies to every section
     * (legacy documents and formats without per-section references).
     */
    val sectionIndices: Set<Int> = emptySet(),
    val text: String,
    /** Styled runs of the header/footer story; empty for legacy/plain content. */
    val spans: List<TextSpan> = emptyList(),
    /** Rich story blocks preserved for export and rich layout (WF-K1/K12). */
    val blocks: List<com.tosin.docprocessor.domain.document.model.BlockNode> = emptyList(),
    /**
     * Per-paragraph styled runs (WF-H6): real [ParagraphStyle] + spans so the
     * print binder can stack authored paragraphs instead of one flattened
     * 10pt layout. Empty for legacy/plain stories.
     */
    val paragraphs: List<HeaderFooterParagraph> = emptyList(),
    /** Field occurrences inside the story with cached display text (WF-K3). */
    val fieldOccurrences:
    List<com.tosin.docprocessor.domain.document.model.HeaderFooterFieldOccurrence> =
        emptyList(),
    /**
     * `true` when this section inherits its header/footer from the previous
     * section (WF-K7). Only meaningful for section-scoped stories.
     */
    val linkedToPrevious: Boolean = false,
    val paragraphCount: Int,
    val tableCount: Int,
    val elementSummaries: List<String> = emptyList(),
    val containsWatermark: Boolean = false,
    val watermarkDescriptions: List<String> = emptyList()
)

enum class HeaderFooterKind {
    HEADER,
    FOOTER
}

data class NoteInfo(
    val kind: NoteKind,
    val id: String,
    val text: String
)

enum class NoteKind {
    FOOTNOTE,
    ENDNOTE
}

data class CommentInfo(
    val id: String,
    val author: String? = null,
    val initials: String? = null,
    val date: String? = null,
    val text: String
)

data class BookmarkInfo(
    val id: String,
    val name: String,
    val boundary: BookmarkBoundary = BookmarkBoundary.START,
    val source: String? = null
)

enum class BookmarkBoundary {
    START,
    END
}

data class FieldInfo(
    val type: String,
    val instruction: String,
    val value: String? = null,
    val isSimpleField: Boolean = false,
    val arguments: Map<String, String> = emptyMap(),
    val source: String? = null
)

data class MetadataInfo(
    val kind: String,
    val title: String? = null,
    val summary: String,
    val attributes: Map<String, String> = emptyMap(),
    val children: List<MetadataInfo> = emptyList(),
    val source: String? = null
)

data class DrawingInfo(
    val kind: String,
    val isInline: Boolean,
    val widthEmu: Long? = null,
    val heightEmu: Long? = null,
    val altText: String? = null,
    val title: String? = null,
    val positionX: String? = null,
    val positionY: String? = null,
    val wrapStyle: String? = null,
    val hasChart: Boolean = false,
    val hasSmartArt: Boolean = false,
    val rotation: Int? = null,
    val effects: List<String> = emptyList(),
    val isGrouped: Boolean = false,
    val hasText: Boolean = false,
    /** Authored shape fill colour (hex/`rgb()`/named) when the drawing declares one. */
    val fillColor: String? = null,
    /** Authored shape outline colour when the drawing declares one. */
    val strokeColor: String? = null,
    /** Rich frame geometry/style projected to the legacy editing model. */
    val frameStyle: com.tosin.docprocessor.domain.document.model.style.FrameStyle =
        com.tosin.docprocessor.domain.document.model.style.FrameStyle()
)

data class EmbeddedObjectInfo(
    val kind: String,
    val programId: String? = null,
    val shapeId: String? = null,
    val description: String? = null
)

data class TableMetadata(
    val styleId: String? = null,
    val caption: String? = null,
    val description: String? = null,
    val shadingColor: String? = null,
    val borderSummary: String? = null,
    val cellMargins: EdgeInsets = EdgeInsets(),
    val rows: List<List<TableCellMetadata>> = emptyList(),
    /** Table-level borders (`w:tblBorders`) used as a fallback for cells without their own. */
    val borders: CellBorders = CellBorders(),
    /** Table-level default cell padding/margins in points (`w:tblCellMar`). */
    val cellMarginsPt: CellBorders? = null,
    /** Table alignment (`w:jc`) mapped to the document horizontal alignment. */
    val alignment: TextAlignment? = null
)

data class TableCellMetadata(
    val gridSpan: Int? = null,
    val horizontalMerge: String? = null,
    val verticalMerge: String? = null,
    val shadingColor: String? = null,
    val borderSummary: String? = null,
    val margins: EdgeInsets = EdgeInsets(),
    val nestedTableCount: Int = 0
)
