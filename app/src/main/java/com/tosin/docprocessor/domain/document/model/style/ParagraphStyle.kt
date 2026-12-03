package com.tosin.docprocessor.domain.document.model.style

enum class TextAlignment { START, END, CENTER, JUSTIFIED, DISTRIBUTED }

data class TabStop(
    val positionPoints: Double,
    val alignment: String? = null,
    val leader: String? = null
)

data class DropCap(
    /** Lines the cap spans (OOXML `w:lines`; derived for ODT). */
    val lines: Int = 3,
    /** Gap between cap and text, points (OOXML `w:distance`). */
    val distancePoints: Double? = null,
    /** `drop` | `margin`; rendering treats both the same in v1. */
    val kind: String = "drop",
    /** ODT `style:drop-cap-length` resolved to points, when authored. */
    val lengthPoints: Double? = null
)

data class ParagraphStyle(
    val styleId: String? = null,
    val styleName: String? = null,
    val basedOn: String? = null,
    val next: String? = null,
    val alignment: TextAlignment? = null,
    val indentationStartPoints: Double? = null,
    val indentationEndPoints: Double? = null,
    val firstLineIndentPoints: Double? = null,
    val hangingIndentPoints: Double? = null,
    val spaceBeforePoints: Double? = null,
    val spaceAfterPoints: Double? = null,
    val lineSpacing: Double? = null,
    val lineSpacingRule: String? = null,
    val keepNext: Boolean? = null,
    val keepLines: Boolean? = null,
    val pageBreakBefore: Boolean? = null,
    val widowControl: Boolean? = null,
    val outlineLevel: Int? = null,
    val tabs: List<TabStop> = emptyList(),
    /** ODF only: master page bound to paragraphs carrying this style. */
    val masterPageName: String? = null,
    val borders: List<Border> = emptyList(),
    val shading: Shading? = null,
    /** Suppress repeated before/after spacing between same-style paragraphs. */
    val contextualSpacing: Boolean? = null,
    val beforeAutospacing: Boolean? = null,
    val afterAutospacing: Boolean? = null,
    /** Explicit automatic-hyphenation opt-in; null means inherit/default. */
    val autoHyphenate: Boolean? = null,
    /** Hyphenation suppression zone measured from the line end, in points. */
    val hyphenationZonePoints: Double? = null,
    /** `w:snapToGrid` — snap lines to the document grid (P-05); null = inherit. */
    val snapToGrid: Boolean? = null,
    val defaultRunStyle: TextStyle? = null,
    /** Paragraph direction token (`rtl`/`ltr`/`auto`); null = unspecified. */
    val direction: String? = null,
    /** Linked character style id for `w:link` (WF-E16). */
    val linkedStyleId: String? = null,
    val uiPriority: Int? = null,
    val qFormat: Boolean? = null,
    val dropCap: DropCap? = null
) {
    fun mergedWith(other: ParagraphStyle): ParagraphStyle = ParagraphStyle(
        styleId = other.styleId ?: styleId,
        styleName = other.styleName ?: styleName,
        basedOn = other.basedOn ?: basedOn,
        next = other.next ?: next,
        alignment = other.alignment ?: alignment,
        indentationStartPoints = other.indentationStartPoints ?: indentationStartPoints,
        indentationEndPoints = other.indentationEndPoints ?: indentationEndPoints,
        firstLineIndentPoints = other.firstLineIndentPoints ?: firstLineIndentPoints,
        hangingIndentPoints = other.hangingIndentPoints ?: hangingIndentPoints,
        spaceBeforePoints = other.spaceBeforePoints ?: spaceBeforePoints,
        spaceAfterPoints = other.spaceAfterPoints ?: spaceAfterPoints,
        lineSpacing = other.lineSpacing ?: lineSpacing,
        lineSpacingRule = other.lineSpacingRule ?: lineSpacingRule,
        keepNext = other.keepNext ?: keepNext,
        keepLines = other.keepLines ?: keepLines,
        pageBreakBefore = other.pageBreakBefore ?: pageBreakBefore,
        widowControl = other.widowControl ?: widowControl,
        outlineLevel = other.outlineLevel ?: outlineLevel,
        tabs = if (other.tabs.isNotEmpty()) other.tabs else tabs,
        masterPageName = other.masterPageName ?: masterPageName,
        borders = if (other.borders.isNotEmpty()) other.borders else borders,
        shading = other.shading ?: shading,
        contextualSpacing = other.contextualSpacing ?: contextualSpacing,
        beforeAutospacing = other.beforeAutospacing ?: beforeAutospacing,
        afterAutospacing = other.afterAutospacing ?: afterAutospacing,
        autoHyphenate = other.autoHyphenate ?: autoHyphenate,
        hyphenationZonePoints = other.hyphenationZonePoints ?: hyphenationZonePoints,
        snapToGrid = other.snapToGrid ?: snapToGrid,
        direction = other.direction ?: direction,
        dropCap = other.dropCap ?: dropCap,
        defaultRunStyle = when {
            defaultRunStyle == null -> other.defaultRunStyle
            other.defaultRunStyle == null -> defaultRunStyle
            else -> defaultRunStyle.mergedWith(other.defaultRunStyle)
        }
    )
}
