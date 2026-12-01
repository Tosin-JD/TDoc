package com.tosin.docprocessor.data.parser.docx

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction
import com.tosin.docprocessor.domain.document.model.style.EffectLevel
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeEffects
import org.w3c.dom.Element

/** Best-effort DrawingML picture style extraction (WF-I14). */
object DocxPictureStyleParser {

    data class Geometry(
        val cropLeft: Double?,
        val cropTop: Double?,
        val cropRight: Double?,
        val cropBottom: Double?,
        val flipHorizontal: Boolean,
        val flipVertical: Boolean
    )

    /** Reads `a:srcRect` and `a:xfrm` mirror flags (WF-I8/I9). */
    fun geometry(drawing: Element): Geometry {
        val srcRect = drawing.descendantsNs(Ns.A, "srcRect").firstOrNull()
        fun crop(name: String): Double? = srcRect?.attrNs(Ns.A, name)
            ?.toDoubleOrNull()?.takeIf { it > 0.0 }?.div(100_000.0)
        val xfrm = drawing.descendantsNs(Ns.A, "xfrm").firstOrNull()
        return Geometry(
            cropLeft = crop("l"),
            cropTop = crop("t"),
            cropRight = crop("r"),
            cropBottom = crop("b"),
            flipHorizontal = xfrm?.attrNs(Ns.A, "flipH") == "1",
            flipVertical = xfrm?.attrNs(Ns.A, "flipV") == "1"
        )
    }

    fun parse(drawing: Element): PictureStyle? {
        val border = parseBorder(drawing)
        val effects = parseEffects(drawing)
        val corrections = parseCorrections(drawing)
        if (border == null && effects == null && corrections == null) return null
        return PictureStyle(border = border, effects = effects, corrections = corrections)
    }

    private fun parseBorder(drawing: Element): BorderStyle? {
        val line = drawing.descendantsNs(Ns.A, "ln").firstOrNull() ?: return null
        val widthEmu = line.attrNs(Ns.A, "w")?.toLongOrNull()?.takeIf { it > 0 }
        val color = line.firstNs(Ns.A, "solidFill")
            ?.firstNs(Ns.A, "srgbClr")?.attrNs(Ns.A, "val")
        val dashValue = line.firstNs(Ns.A, "prstDash")?.attrNs(Ns.A, "val")?.lowercase()
        val style = when (dashValue) {
            "dash", "lgdash", "sysdash" -> BorderLineStyle.DASHED
            "dot", "sysdot" -> BorderLineStyle.DOTTED
            else -> BorderLineStyle.SINGLE
        }
        if (widthEmu == null && color == null) return null
        return BorderStyle(
            widthPoints = widthEmu?.let { it / 12_700.0 } ?: 1.0,
            color = color,
            style = style
        )
    }

    private fun parseEffects(drawing: Element): ShapeEffects? {
        val effectList = drawing.descendantsNs(Ns.A, "effectLst").firstOrNull() ?: return null
        val shadow = effectList.firstNs(Ns.A, "outerShdw") != null
        val glow = effectList.firstNs(Ns.A, "glow") != null
        val reflection = effectList.firstNs(Ns.A, "reflection") != null
        val softEdges = effectList.firstNs(Ns.A, "softEdge") != null
        val bevel = effectList.firstNs(Ns.A, "bevelT") != null
        val threeD = effectList.firstNs(Ns.A, "sp3d") != null
        if (!shadow && !glow && !reflection && !softEdges && !bevel && !threeD) return null
        return ShapeEffects(
            shadow = EffectLevel(enabled = shadow),
            glow = EffectLevel(enabled = glow),
            reflection = EffectLevel(enabled = reflection),
            softEdges = EffectLevel(enabled = softEdges),
            bevel = EffectLevel(enabled = bevel),
            threeD = EffectLevel(enabled = threeD)
        )
    }

    private fun parseCorrections(drawing: Element): Correction? {
        val blip = drawing.descendantsNs(Ns.A, "blip").firstOrNull() ?: return null
        val brightness = blip.firstNs(Ns.A, "lum")?.attrNs(Ns.A, "lum")?.toLongOrNull()
            ?.let { (it / 1_000.0).toInt() } ?: 0
        val contrast = blip.firstNs(Ns.A, "contrast")?.attrNs(Ns.A, "contrast")?.toLongOrNull()
            ?.let { (it / 1_000.0).toInt() } ?: 0
        val saturation = blip.firstNs(Ns.A, "sat")?.attrNs(Ns.A, "sat")?.toLongOrNull()
            ?.let { (it / 1_000.0).toInt() } ?: 0
        val correction = Correction.coerce(brightness, contrast, saturation, 0)
        return correction.takeUnless { it.isNeutral }
    }
}
