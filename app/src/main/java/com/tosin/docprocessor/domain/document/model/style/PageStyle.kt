package com.tosin.docprocessor.domain.document.model.style

enum class PageOrientation { PORTRAIT, LANDSCAPE }

/** How a section break starts the following section (WF-J9). */
enum class SectionBreakType(val docxValue: String) {
    NEXT_PAGE("nextPage"),
    CONTINUOUS("continuous"),
    EVEN_PAGE("evenPage"),
    ODD_PAGE("oddPage"),
    NEXT_COLUMN("nextColumn");

    companion object {
        /** Tolerant mapping for DOCX `w:type` and ODF section-break values. */
        fun fromString(value: String?): SectionBreakType = when (value?.trim()?.lowercase()) {
            "continuous", "same-page", "samepage" -> CONTINUOUS
            "evenpage", "even-page", "even" -> EVEN_PAGE
            "oddpage", "odd-page", "odd" -> ODD_PAGE
            "nextcolumn", "next-column", "next column" -> NEXT_COLUMN
            else -> NEXT_PAGE
        }
    }
}

/** Restart behaviour for page line numbering (WF-J13). */
enum class LineNumberRestart {
    CONTINUOUS,
    NEW_PAGE,
    NEW_SECTION;

    companion object {
        fun fromString(value: String?): LineNumberRestart = when (value?.trim()?.lowercase()) {
            "newpage", "new-page", "page" -> NEW_PAGE
            "newsection", "new-section", "section" -> NEW_SECTION
            else -> CONTINUOUS
        }
    }
}

/** Document line-numbering spec (WF-J13); distances in points. */
data class LineNumbering(
    val countBy: Int = 1,
    val start: Int = 1,
    val distancePoints: Double? = null,
    val restart: LineNumberRestart = LineNumberRestart.CONTINUOUS
) {
    init {
        require(countBy > 0) { "countBy must be > 0" }
    }
}

/** Document grid type (WF-J14). */
enum class DocumentGridType {
    DEFAULT,
    LINES,
    LINES_AND_CHARS;

    companion object {
        fun fromString(value: String?): DocumentGridType = when (value?.trim()?.lowercase()) {
            "lines" -> LINES
            "linesandchars", "lines-and-chars", "lines_and_chars" -> LINES_AND_CHARS
            else -> DEFAULT
        }
    }
}

/** Document grid pitch spec (WF-J14); distances in points. */
data class DocumentGrid(
    val type: DocumentGridType = DocumentGridType.DEFAULT,
    val linePitchPoints: Double? = null,
    val charSpacePoints: Double? = null
)

data class PageMargins(
    val topPoints: Double? = null,
    val rightPoints: Double? = null,
    val bottomPoints: Double? = null,
    val leftPoints: Double? = null,
    val headerPoints: Double? = null,
    val footerPoints: Double? = null,
    val gutterPoints: Double? = null
)

data class PageStyle(
    val widthPoints: Double? = null,
    val heightPoints: Double? = null,
    val orientation: PageOrientation? = null,
    val margins: PageMargins = PageMargins(),
    val columns: Int? = null,
    val columnSpacingPoints: Double? = null,
    /** Explicit column widths when the layout is not equal-width. */
    val columnWidths: List<Double?> = emptyList(),
    /** Vertical alignment of the page body: `top` / `center` / `both`. */
    val verticalAlign: String? = null,
    val pageBorders: CellBorders? = null,
    /** `w:pgBorders@w:offsetFrom`: `page` or `text` (default `text`). */
    val pageBorderOffset: String? = null,
    val lineNumberingStep: Int? = null,
    /** Full line-numbering spec; preferred over [lineNumberingStep] when set. */
    val lineNumbering: LineNumbering? = null,
    /** Document grid pitch (WF-J14). */
    val docGrid: DocumentGrid? = null,
    /** Footnote/endnote placement relative to the body (`topBottom`, `pageBottom`). */
    val notePlacement: String? = null,
    /** Page background color (hex or CSS name) when declared. */
    val background: String? = null,
    /** Logical resource id for a page background image. */
    val backgroundImageResourceId: String? = null,
    /** Extra gap between the header band and the body, in points (WF-K13). */
    val headerSpacingPoints: Double? = null,
    /** Extra gap between the footer band and the body, in points (WF-K13). */
    val footerSpacingPoints: Double? = null,
    /** Authored header separator border (WF-K13); null = theme default line. */
    val headerBorder: HeaderFooterBorder? = null,
    /** Authored footer separator border (WF-K13); null = theme default line. */
    val footerBorder: HeaderFooterBorder? = null
)

enum class HeaderFooterVariant { DEFAULT, FIRST, EVEN }

data class SectionStyle(
    val index: Int = 0,
    val type: String? = null,
    val page: PageStyle = PageStyle(),
    val pageNumberStart: Int? = null,
    val pageNumberFormat: PageNumberFormat = PageNumberFormat.DECIMAL,
    /** Authored page-number band/alignment (WF-K9); null = no authored placement. */
    val pageNumberPlacement: PageNumberPlacement? = null,
    val hasDifferentFirstPage: Boolean = false,
    val hasDifferentEvenOdd: Boolean = false,
    /** ODF master-page name associated with this section. */
    val masterPageName: String? = null
)
