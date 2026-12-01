package com.tosin.docprocessor.domain.model.layout

/**
 * Defines the boundary for the layout engine using Points (pt).
 * 1 inch = 72 points.
 */
data class PageDimensions(
    val width: Float = 612f,   // Standard Letter (8.5" x 72)
    val height: Float = 792f,  // Standard Letter (11" x 72)
    val marginLeft: Float = 72f,
    val marginTop: Float = 72f,
    val marginRight: Float = 72f,
    val marginBottom: Float = 72f,
    val headerHeight: Float = 0f,
    val footerHeight: Float = 0f,
    /** Distance from the top edge of the sheet to the top of header content (Word: `w:pgMar w:header`). */
    val headerEdgePt: Float = 36f,
    /** Distance from the bottom edge of the sheet to the bottom of footer content (Word: `w:pgMar w:footer`). */
    val footerEdgePt: Float = 36f,
    /** Document-authored page background colour (hex/`rgb()`/named); null = theme page colour. */
    val pageBackground: String? = null,
    /** Document-authored page border colour (hex/named); null = theme edge only. */
    val pageBorderColor: String? = null,
    /** Vertical alignment of body content: `top` / `center` / `both` (WF-J11). */
    val verticalAlign: String? = null,
    /** Number of text columns; <= 1 means single-column flow (WF-J8). */
    val columnCount: Int = 1,
    /** Gap between columns in points (WF-J8). */
    val columnSpacingPt: Float = 0f,
    /** Explicit column widths in points; empty = equal widths (WF-J8). */
    val columnWidthsPt: List<Float> = emptyList(),
    /** Document-authored page borders (WF-J12); null = none. */
    val pageBorders: com.tosin.docprocessor.domain.document.model.style.CellBorders? = null,
    /** `w:pgBorders@w:offsetFrom`: `page` or `text` (default `text`). */
    val pageBorderOffset: String? = null,
    /** Line numbering spec resolved to points (WF-J13); null = disabled. */
    val lineNumbering: com.tosin.docprocessor.domain.document.model.style.LineNumbering? = null,
    /** Line-number distance from the left margin edge, in points (WF-J13). */
    val lineNumberingDistancePt: Float = 0f,
    /** Document grid line pitch in points; 0 = off (WF-J14). */
    val docGridLinePitchPt: Float = 0f,
    /** Document grid character spacing in points; 0 = off (WF-J14). */
    val docGridCharSpacePt: Float = 0f,
    /** First-page header/footer variant enabled for this section (WF-J10). */
    val hasDifferentFirstPage: Boolean = false,
    /** Odd/even header/footer variants enabled (WF-J10). */
    val hasDifferentEvenOdd: Boolean = false
) {
    val printableWidth: Float get() = width - marginLeft - marginRight
    val printableHeight: Float get() = height - marginTop - marginBottom

    /** Top of body content (below margin + header reservation) */
    val bodyTop: Float get() = maxOf(marginTop, headerEdgePt + headerHeight)

    /** Bottom of body content (above margin + footer reservation) */
    val bodyBottom: Float get() = minOf(height - marginBottom, height - footerEdgePt - footerHeight)

    /** Usable body height after header/footer reservation */
    val bodyHeight: Float get() = bodyBottom - bodyTop

    /** The rectangle for header content — sits between sheet edge and margin top */
    val headerRect: LayoutRect
        get() = LayoutRect(
            left = marginLeft,
            top = headerEdgePt,
            right = marginLeft + printableWidth,
            bottom = marginTop
        )

    /** The rectangle for footer content — sits between margin bottom and sheet edge */
    val footerRect: LayoutRect
        get() = LayoutRect(
            left = marginLeft,
            top = height - marginBottom,
            right = marginLeft + printableWidth,
            bottom = height - footerEdgePt
        )

    /** The rectangle for body content */
    val bodyRect: LayoutRect
        get() = LayoutRect(
            left = marginLeft,
            top = bodyTop,
            right = marginLeft + printableWidth,
            bottom = bodyBottom
        )

    companion object {
        val Letter = PageDimensions(width = 612f, height = 792f)
        val A4 = PageDimensions(width = 595.27f, height = 841.89f)
        val Default = A4
        val Legal = PageDimensions(width = 612f, height = 1008f)
        val Executive = PageDimensions(width = 540f, height = 720f)
    }
}
