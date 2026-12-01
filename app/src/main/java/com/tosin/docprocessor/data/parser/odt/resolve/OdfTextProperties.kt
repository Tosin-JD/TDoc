package com.tosin.docprocessor.data.parser.odt.resolve

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.Shading
import com.tosin.docprocessor.domain.document.model.style.StrikeKind
import com.tosin.docprocessor.domain.document.model.style.TextStyle
import com.tosin.docprocessor.domain.document.model.style.UnderlineKind
import com.tosin.docprocessor.domain.document.model.style.VerticalAlign
import org.w3c.dom.Element

/**
 * Parses ODF `style:*` property containers into domain styles.
 *
 * This object handles `style:text-properties` → [TextStyle].
 */
object OdfTextProperties {

    /** Reads `style:text-properties` from [styleElement]; defaults when absent. */
    fun parse(styleElement: Element): TextStyle {
        val props = styleElement.firstNs(Ns.STYLE, "text-properties") ?: return TextStyle()
        val fontFamily = props.attrNs(Ns.FO, "font-family")?.substringBefore(',')?.trim()
        val asianFamily = props.attrNs(Ns.STYLE, "font-family-asian")?.substringBefore(',')?.trim()
        val complexFamily = props.attrNs(Ns.STYLE, "font-family-complex")?.substringBefore(',')?.trim()
        return TextStyle(
            fontAscii = fontFamily,
            fontHAnsi = fontFamily,
            fontEastAsia = asianFamily,
            fontComplexScript = complexFamily,
            fontSizePoints = Units.parseOdfLength(props.attrNs(Ns.FO, "font-size")),
            bold = when (props.attrNs(Ns.FO, "font-weight")) {
                "bold", "700", "800", "900" -> true
                "normal", "400" -> false
                else -> null
            },
            italic = when (props.attrNs(Ns.FO, "font-style")) {
                "italic", "oblique" -> true
                "normal" -> false
                else -> null
            },
            underline = underline(props.attrNs(Ns.STYLE, "text-underline-style")),
            underlineColor = props.attrNs(Ns.STYLE, "text-underline-color"),
            strike = when (props.attrNs(Ns.STYLE, "text-line-through-style")) {
                null, "none" -> null
                else -> true
            },
            strikeKind = when (props.attrNs(Ns.STYLE, "text-line-through-style")) {
                "double" -> StrikeKind.DOUBLE
                "wave", "wavy" -> StrikeKind.WAVE
                null, "none" -> null
                else -> StrikeKind.SINGLE
            },
            verticalAlign = verticalAlign(props.attrNs(Ns.STYLE, "text-position")),
            color = props.attrNs(Ns.FO, "color"),
            highlight = props.attrNs(Ns.STYLE, "text-background-color"),
            shading = props.attrNs(Ns.FO, "background-color")?.let { Shading(fill = it) },
            caps = when (props.attrNs(Ns.FO, "text-transform")) {
                "uppercase" -> true
                "lowercase", "capitalize" -> false
                else -> null
            },
            letterSpacingPoints = Units.parseOdfLength(props.attrNs(Ns.FO, "letter-spacing")),
            language = props.attrNs(Ns.FO, "language"),
            direction = props.attrNs(Ns.FO, "direction")
                ?: props.attrNs(Ns.STYLE, "writing-mode")
        )
    }

    private fun underline(value: String?): UnderlineKind? = when (value) {
        null, "none" -> null
        "double" -> UnderlineKind.DOUBLE
        "dotted" -> UnderlineKind.DOTTED
        "dash", "long-dash", "dot-dash", "dot-dot-dash" -> UnderlineKind.DASHED
        "wave" -> UnderlineKind.WAVE
        else -> UnderlineKind.SINGLE
    }

    private fun verticalAlign(position: String?): VerticalAlign? {
        val probe = position?.substringBefore(' ')?.lowercase() ?: return null
        return when {
            probe.startsWith("super") || (probe.toIntOrNull()?.let { it > 0 } == true) -> VerticalAlign.SUPERSCRIPT
            probe.startsWith("sub") || (probe.toIntOrNull()?.let { it < 0 } == true) -> VerticalAlign.SUBSCRIPT
            else -> VerticalAlign.BASELINE
        }
    }
}
