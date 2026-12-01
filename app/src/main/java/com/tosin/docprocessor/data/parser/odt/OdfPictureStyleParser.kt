package com.tosin.docprocessor.data.parser.odt

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction
import com.tosin.docprocessor.domain.document.model.style.EffectLevel
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeEffects
import org.w3c.dom.Element

/** Best-effort ODF graphic-property extraction for pictures (WF-I14). */
object OdfPictureStyleParser {

    fun parse(frame: Element, styleElement: Element? = null): PictureStyle? {
        val properties = listOfNotNull(
            styleElement?.firstNs(Ns.STYLE, "graphic-properties"),
            styleElement?.takeIf { it.localName == "graphic-properties" },
            frame.firstNs(Ns.STYLE, "graphic-properties")
        )
        val border = parseBorder(frame, properties)
        val effects = parseEffects(properties)
        val corrections = parseCorrections(properties)
        if (border == null && effects == null && corrections == null) return null
        return PictureStyle(border = border, effects = effects, corrections = corrections)
    }

    private fun parseBorder(frame: Element, properties: List<Element>): BorderStyle? {
        val color = properties.firstNotNullOfOrNull { it.attrNs(Ns.SVG, "stroke-color") }
            ?: frame.attrNs(Ns.DRAW, "stroke-color")
        val widthRaw = properties.firstNotNullOfOrNull { it.attrNs(Ns.SVG, "stroke-width") }
            ?: frame.attrNs(Ns.SVG, "stroke-width")
        val width = widthRaw?.removeSuffix("pt")?.removeSuffix("in")?.toDoubleOrNull()
            ?.let { if (widthRaw?.endsWith("in") == true) it * 72.0 else it }
        if (color == null && width == null) return null
        return BorderStyle(widthPoints = width ?: 1.0, color = color)
    }

    private fun parseEffects(properties: List<Element>): ShapeEffects? {
        val shadow = properties.any { prop ->
            val value = prop.attrNs(Ns.STYLE, "shadow") ?: prop.attrNs(Ns.DRAW, "shadow")
            value != null && value != "none"
        }
        if (!shadow) return null
        return ShapeEffects(shadow = EffectLevel(enabled = true))
    }

    private fun parseCorrections(properties: List<Element>): Correction? {
        fun value(local: String): Int? = properties.firstNotNullOfOrNull { prop ->
            prop.attrNs(Ns.DRAW, local)?.removeSuffix("%")?.toDoubleOrNull()?.let { (it / 100.0 * 100.0).toInt() }
        }
        val brightness = value("luminance") ?: 0
        val contrast = value("contrast") ?: 0
        val saturation = value("saturation") ?: 0
        val correction = Correction.coerce(brightness, contrast, saturation, 0)
        return correction.takeUnless { it.isNeutral }
    }

    private fun Element.descendantGraphicProperties(): List<Element> =
        descendantsNs(Ns.STYLE, "graphic-properties")
}
