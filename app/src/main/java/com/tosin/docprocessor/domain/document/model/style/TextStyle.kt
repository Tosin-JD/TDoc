package com.tosin.docprocessor.domain.document.model.style

enum class VerticalAlign { BASELINE, SUPERSCRIPT, SUBSCRIPT }

enum class UnderlineKind { NONE, SINGLE, DOUBLE, DOTTED, DASHED, WAVE, WAVY_DOUBLE }

enum class StrikeKind { SINGLE, DOUBLE, WAVE }

data class Border(
    val style: String? = null,
    val widthPoints: Double? = null,
    val color: String? = null,
    val space: Double? = null,
    /** Edge this border applies to (`top`/`left`/`bottom`/`right`/`between`/`bar`). */
    val side: String? = null
)

/** Consumer-resolved `auto` border colour marker; it is not a literal colour. */
const val OOXML_AUTO_BORDER_COLOR = "auto"

data class Shading(
    val fill: String? = null,
    val color: String? = null,
    val pattern: String? = null,
    /**
     * Theme colour references from `w:shd` (`themeFill`/`themeColor` + tint/
     * shade modifiers, R-07). Resolved to concrete [fill]/[color] at parse time
     * when a theme is available; retained for export fidelity otherwise.
     */
    val themeFill: String? = null,
    val themeFillTint: String? = null,
    val themeFillShade: String? = null,
    val themeColor: String? = null,
    val themeColorTint: String? = null,
    val themeColorShade: String? = null
)

/**
 * Character/run formatting. `null` means "not specified here" (may still be
 * inherited); explicit `false` is distinct from absent.
 */
data class TextStyle(
    val fontAscii: String? = null,
    val fontHAnsi: String? = null,
    val fontEastAsia: String? = null,
    val fontComplexScript: String? = null,
    val fontSizePoints: Double? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    /** `w:bCs`/`w:iCs`/`w:szCs` — complex-script variants of the Latin props (R-04). */
    val boldComplexScript: Boolean? = null,
    val italicComplexScript: Boolean? = null,
    val fontSizeComplexScriptPoints: Double? = null,
    val underline: UnderlineKind? = null,
    val underlineColor: String? = null,
    val strike: Boolean? = null,
    val strikeKind: StrikeKind? = null,
    val strikeColor: String? = null,
    val verticalAlign: VerticalAlign? = null,
    val color: String? = null,
    val colorTheme: String? = null,
    val colorThemeTint: String? = null,
    val colorThemeShade: String? = null,
    val highlight: String? = null,
    val shading: Shading? = null,
    val caps: Boolean? = null,
    val smallCaps: Boolean? = null,
    val letterSpacingPoints: Double? = null,
    val kerningPoints: Double? = null,
    val positionPoints: Double? = null,
    val language: String? = null,
    val rightToLeft: Boolean? = null,
    val direction: String? = null,
    val hidden: Boolean? = null,
    /** Text effects (R-06): `w:shadow`, `w:outline`, `w:emboss`, `w:imprint`. */
    val shadow: Boolean? = null,
    val outline: Boolean? = null,
    val emboss: Boolean? = null,
    val imprint: Boolean? = null,
    /** `w:snapToGrid` run-level opt-out of document-grid snapping (P-05). */
    val snapToGrid: Boolean? = null,
    /** Named character style identity (WF-D30); exports as `w:rStyle`. */
    val characterStyleId: String? = null,
    val characterStyleName: String? = null,
    /** Parent character style id for `w:basedOn` inheritance (WF-D30). */
    val basedOn: String? = null,
    val uiPriority: Int? = null,
    val qFormat: Boolean? = null
) {
    /** Overlay [other] on top of this style (other wins where specified). */
    fun mergedWith(other: TextStyle): TextStyle = TextStyle(
        fontAscii = other.fontAscii ?: fontAscii,
        fontHAnsi = other.fontHAnsi ?: fontHAnsi,
        fontEastAsia = other.fontEastAsia ?: fontEastAsia,
        fontComplexScript = other.fontComplexScript ?: fontComplexScript,
        fontSizePoints = other.fontSizePoints ?: fontSizePoints,
        bold = other.bold ?: bold,
        italic = other.italic ?: italic,
        boldComplexScript = other.boldComplexScript ?: boldComplexScript,
        italicComplexScript = other.italicComplexScript ?: italicComplexScript,
        fontSizeComplexScriptPoints = other.fontSizeComplexScriptPoints ?: fontSizeComplexScriptPoints,
        underline = other.underline ?: underline,
        underlineColor = other.underlineColor ?: underlineColor,
        strike = other.strike ?: strike,
        strikeKind = other.strikeKind ?: strikeKind,
        strikeColor = other.strikeColor ?: strikeColor,
        verticalAlign = other.verticalAlign ?: verticalAlign,
        color = other.color ?: color,
        colorTheme = other.colorTheme ?: colorTheme,
        colorThemeTint = other.colorThemeTint ?: colorThemeTint,
        colorThemeShade = other.colorThemeShade ?: colorThemeShade,
        highlight = other.highlight ?: highlight,
        shading = other.shading ?: shading,
        caps = other.caps ?: caps,
        smallCaps = other.smallCaps ?: smallCaps,
        letterSpacingPoints = other.letterSpacingPoints ?: letterSpacingPoints,
        kerningPoints = other.kerningPoints ?: kerningPoints,
        positionPoints = other.positionPoints ?: positionPoints,
        language = other.language ?: language,
        rightToLeft = other.rightToLeft ?: rightToLeft,
        direction = other.direction ?: direction,
        hidden = other.hidden ?: hidden,
        shadow = other.shadow ?: shadow,
        outline = other.outline ?: outline,
        emboss = other.emboss ?: emboss,
        imprint = other.imprint ?: imprint,
        snapToGrid = other.snapToGrid ?: snapToGrid,
        characterStyleId = other.characterStyleId ?: characterStyleId,
        characterStyleName = other.characterStyleName ?: characterStyleName
    )
}
