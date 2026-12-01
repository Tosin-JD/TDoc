package com.tosin.docprocessor.data.parser.rtf

import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.TextAlignment
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign

/**
 * Character formatting properties. Immutable so group push/pop is a cheap copy.
 * Indices refer into the document's `\fonttbl`/`\colortbl` and are resolved to
 * concrete values by [RtfStyleResolver] when runs are materialised.
 */
data class RtfCharProps(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: UnderlineKind = UnderlineKind.NONE,
    val underlineColorIndex: Int? = null,
    val strike: Boolean = false,
    val verticalAlign: VerticalAlign? = null,
    val fontIndex: Int? = null,
    val fontSizeHalfPoints: Int? = null,
    val colorIndex: Int? = null,
    val highlightIndex: Int? = null,
    val shadingColorIndex: Int? = null,
    val rightToLeft: Boolean? = null,
    val caps: Boolean? = null,
    val smallCaps: Boolean? = null,
    val hidden: Boolean? = null,
    val letterSpacingPoints: Double? = null
)

/**
 * Paragraph formatting properties. Lengths are kept in RTF native units
 * (twips for `\li`/`\ri`/`\fi`/`\sa`/`\sb`, twips or percent for `\sl`)
 * until [RtfStyleResolver] converts them.
 */
data class RtfParaProps(
    val alignment: TextAlignment? = null,
    val indentLeftTwips: Int? = null,
    val indentRightTwips: Int? = null,
    val firstLineTwips: Int? = null,
    val spaceBeforeTwips: Int? = null,
    val spaceAfterTwips: Int? = null,
    val lineSpacingTwips: Int? = null,
    val lineSpacingMult: Int? = null,
    val keepNext: Boolean = false,
    val keepLines: Boolean = false,
    val pageBreakBefore: Boolean = false,
    val widowControl: Boolean = false,
    val inTable: Boolean = false,
    val listLevel: Int? = null,
    val listBullet: Boolean = false,
    val listFormat: Int? = null,
    val listStart: Int? = null
)

data class RtfStyleDef(
    val index: Int,
    val isCharacter: Boolean = false,
    val name: String = "",
    val basedOn: Int? = null,
    val next: Int? = null,
    val charProps: RtfCharProps = RtfCharProps(),
    val paraProps: RtfParaProps = RtfParaProps()
)

/**
 * Resolves RTF font/color tables and converts [RtfCharProps]/[RtfParaProps]
 * into the format-neutral style model. Pure and JVM-testable.
 */
class RtfStyleResolver(
    /** `\fN` → font family name, from `\fonttbl`. */
    val fonts: Map<Int, String> = emptyMap(),
    /**
     * `\cfN`/`\cbN`/`\ulcN` → 0xRRGGBB, from `\colortbl`. Entries may be null
     * (the "auto" slot) so indices stay aligned with the table.
     */
    val colors: List<Int?> = emptyList(),
    val defaultFontIndex: Int = 0
) {

    /** `\highlightN` uses Word's fixed 16-colour highlight palette, not `\colortbl`. */
    private val highlightPalette = listOf(
        0x000000, 0x000000, 0x0000FF, 0x00FFFF, 0x00FF00, 0xFF00FF,
        0xFF0000, 0xFFFF00, 0xFFFFFF, 0x00007F, 0x007F7F, 0x007F00,
        0x7F007F, 0x7F0000, 0x7F7F00, 0x7F7F7F, 0xC0C0C0
    )

    fun textStyle(props: RtfCharProps): TextStyle {
        val fontName = fonts[props.fontIndex ?: defaultFontIndex]
        val color = props.colorIndex?.let(::colorHex)
        val underlineColor = props.underlineColorIndex?.let(::colorHex)
        val shading = props.shadingColorIndex?.let { idx ->
            colorHex(idx)?.let { Shading(fill = it) }
        }
        return TextStyle(
            fontAscii = fontName,
            fontHAnsi = fontName,
            fontSizePoints = props.fontSizeHalfPoints?.let { it / 2.0 },
            bold = props.bold,
            italic = props.italic,
            underline = props.underline.takeIf { it != UnderlineKind.NONE },
            underlineColor = underlineColor,
            strike = props.strike,
            verticalAlign = props.verticalAlign,
            color = color,
            highlight = props.highlightIndex?.let { highlightPalette.getOrNull(it) }?.let(::hex),
            shading = shading,
            caps = props.caps,
            smallCaps = props.smallCaps,
            letterSpacingPoints = props.letterSpacingPoints,
            rightToLeft = props.rightToLeft,
            hidden = props.hidden
        )
    }

    fun paragraphStyle(props: RtfParaProps): ParagraphStyle {
        val firstLine = props.firstLineTwips
        return ParagraphStyle(
            alignment = props.alignment,
            indentationStartPoints = Units.twipsToPoints(props.indentLeftTwips),
            indentationEndPoints = Units.twipsToPoints(props.indentRightTwips),
            firstLineIndentPoints = firstLine?.takeIf { it >= 0 }?.let { Units.twipsToPoints(it) },
            hangingIndentPoints = firstLine?.takeIf { it < 0 }?.let { Units.twipsToPoints(-it) },
            spaceBeforePoints = Units.twipsToPoints(props.spaceBeforeTwips),
            spaceAfterPoints = Units.twipsToPoints(props.spaceAfterTwips),
            lineSpacing = lineSpacing(props),
            lineSpacingRule = if (props.lineSpacingTwips != null || props.lineSpacingMult != null) {
                "auto"
            } else null,
            keepNext = props.keepNext.takeIf { it },
            keepLines = props.keepLines.takeIf { it },
            pageBreakBefore = props.pageBreakBefore.takeIf { it },
            widowControl = props.widowControl.takeIf { it }
        )
    }

    /**
     * RTF `\slN` is single-spacing baseline in twips (240 ≈ single). `\slmultN`
     * is a percentage of single spacing. Both map onto the AUTO line-spacing
     * rule, matching how DOCX `lineRule="auto"` values are stored.
     */
    private fun lineSpacing(props: RtfParaProps): Double? {
        // `\slmult1` is Word's flag meaning "use the \sl value"; only a value
        // other than 1 acts as a percentage multiplier.
        props.lineSpacingMult?.let { mult ->
            if (mult != 1 && mult > 0) return mult / 100.0
        }
        props.lineSpacingTwips?.let { twips ->
            if (twips > 0) return twips / 240.0
        }
        if (props.lineSpacingMult != null && props.lineSpacingMult != 1 &&
            (props.lineSpacingMult ?: 0) > 0
        ) {
            return (props.lineSpacingMult ?: 0) / 100.0
        }
        return null
    }

    fun colorHex(index: Int): String? =
        colors.getOrNull(index)?.let(::hex)

    fun catalogue(styleDefs: List<RtfStyleDef>): com.tosin.docprocessor.domain.document.model.StyleCatalogue {
        val paragraphStyles = mutableMapOf<String, ParagraphStyle>()
        val textStyles = mutableMapOf<String, TextStyle>()

        styleDefs.forEach { def ->
            if (def.isCharacter) {
                val id = "cs${def.index}"
                val style = textStyle(def.charProps).copy(
                    characterStyleId = id,
                    characterStyleName = def.name.ifEmpty { id },
                    basedOn = def.basedOn?.let { "cs$it" }
                )
                textStyles[id] = style
                if (def.name.isNotEmpty()) {
                    textStyles[def.name] = style
                }
            } else {
                val id = "s${def.index}"
                val style = paragraphStyle(def.paraProps).copy(
                    styleId = id,
                    styleName = def.name.ifEmpty { id },
                    basedOn = def.basedOn?.let { "s$it" },
                    next = def.next?.let { "s$it" },
                    defaultRunStyle = textStyle(def.charProps)
                )
                paragraphStyles[id] = style
                if (def.name.isNotEmpty()) {
                    paragraphStyles[def.name] = style
                }
            }
        }

        return com.tosin.docprocessor.domain.document.model.StyleCatalogue(
            paragraphStyles = paragraphStyles,
            textStyles = textStyles
        )
    }

    fun fontName(index: Int): String? = fonts[index]

    companion object {
        fun hex(rgb: Int): String =
            "#%06X".format(rgb and 0xFFFFFF)
    }
}
