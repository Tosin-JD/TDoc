package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.matchesNs
import com.tosin.docprocessor.domain.document.model.Units
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import org.w3c.dom.Element

/** Parses DrawingML/VML frame geometry, wrap, and paint metadata. */
internal class DocxDrawingFrameParser(private val context: DocxMapContext) {

    /** Extent, anchor kind, absolute position, wrap style, z-order and paint colours of a drawing. */
    fun drawingFrameStyle(drawing: Element, anchorNode: Element?, extent: Element?): FrameStyle {
        val isInline = anchorNode != null && anchorNode.matchesNs(Ns.WP, "inline")
        val positionH = anchorNode?.firstNs(Ns.WP, "positionH")
        val positionV = anchorNode?.firstNs(Ns.WP, "positionV")
        val (fill, stroke) = drawingPaintColors(drawing)
        val geometry = com.tosin.docprocessor.data.parser.docx.DocxPictureStyleParser.geometry(drawing)
        return FrameStyle(
            anchor = if (isInline) FrameAnchor.INLINE else FrameAnchor.ANCHORED,
            // wp:extent/posOffset values are unprefixed attributes → no namespace.
            widthPoints = Units.emuToPoints(extent?.unprefixedLong("cx")),
            heightPoints = Units.emuToPoints(extent?.unprefixedLong("cy")),
            positionXPoints = if (isInline) null else Units.emuToPoints(
                positionH?.firstNs(Ns.WP, "posOffset")?.textContent?.trim()?.toLongOrNull()
            ),
            positionYPoints = if (isInline) null else Units.emuToPoints(
                positionV?.firstNs(Ns.WP, "posOffset")?.textContent?.trim()?.toLongOrNull()
            ),
            wrapStyle = wrapStyleOf(anchorNode),
            zOrder = anchorNode?.unprefixedLong("relativeHeight")?.toInt(),
            behindDoc = anchorNode?.takeIf { !isInline }
                ?.getAttribute("behindDoc")?.let { it == "1" || it.equals("true", true) || it.equals("on", true) },
            allowOverlap = anchorNode?.getAttribute("allowOverlap")?.let {
                it == "1" || it.equals("true", true) || it.equals("on", true)
            },
            wrapDistanceTopPoints = anchorNode?.emuAttrPoints("distT"),
            wrapDistanceBottomPoints = anchorNode?.emuAttrPoints("distB"),
            wrapDistanceLeftPoints = anchorNode?.emuAttrPoints("distL"),
            wrapDistanceRightPoints = anchorNode?.emuAttrPoints("distR"),
            fillColor = fill,
            strokeColor = stroke,
            cropLeft = geometry.cropLeft,
            cropTop = geometry.cropTop,
            cropRight = geometry.cropRight,
            cropBottom = geometry.cropBottom,
            flipHorizontal = geometry.flipHorizontal,
            flipVertical = geometry.flipVertical,
            pictureStyle = com.tosin.docprocessor.data.parser.docx.DocxPictureStyleParser.parse(drawing)
        )
    }

    /** VML shape geometry comes from its `style` attribute (`width:…;height:…`). */
    fun vmlFrameStyle(shape: Element?, textbox: Element?): FrameStyle {
        val styleText = shape?.getAttribute("style")?.takeIf { it.isNotBlank() }
            ?: textbox?.getAttribute("style")?.takeIf { it.isNotBlank() }
        val (vmlFill, vmlStroke) = vmlPaintColors(styleText)
        return FrameStyle(
            anchor = FrameAnchor.ANCHORED,
            widthPoints = vmlLength(styleText, "width"),
            heightPoints = vmlLength(styleText, "height"),
            fillColor = vmlFill,
            strokeColor = vmlStroke
        )
    }

    /**
     * Best-effort shape paint colours: DrawingML `a:spPr` solid fills (shape
     * fill and `a:ln` outline) resolved through the theme palette, plus VML
     * `fillcolor`/`strokecolor` style attributes. Gradients and pattern fills
     * contribute their first solid colour only.
     */
    fun drawingPaintColors(drawing: Element): Pair<String?, String?> {
        val spPr = drawing.descendantsNs(Ns.A, "spPr").firstOrNull()
        val dmlFill = solidFillColor(spPr?.firstNs(Ns.A, "solidFill"))
        val dmlStroke = solidFillColor(spPr?.firstNs(Ns.A, "ln")?.firstNs(Ns.A, "solidFill"))

        val vmlShape = drawing.descendantsNs(Ns.VML, "shape").firstOrNull()
        val vmlStyle = vmlShape?.getAttribute("style")
        val (vmlFill, vmlStroke) = vmlPaintColors(vmlStyle)

        return (dmlFill ?: vmlFill) to (dmlStroke ?: vmlStroke)
    }

    /** Parses `fillcolor:`/`strokecolor:` entries out of a VML `style` attribute. */
    fun vmlPaintColors(styleText: String?): Pair<String?, String?> {
        if (styleText.isNullOrBlank()) return null to null
        var fill: String? = null
        var stroke: String? = null
        styleText.split(';').map { it.trim() }.forEach { entry ->
            val (key, value) = entry.split(':', limit = 2).let { it.getOrNull(0) to it.getOrNull(1) }
            when {
                key.equals("fillcolor", true) -> fill = value?.trim()?.takeIf { it.isNotEmpty() }
                key.equals("strokecolor", true) -> stroke = value?.trim()?.takeIf { it.isNotEmpty() }
            }
        }
        return fill to stroke
    }

    /**
     * Resolves an `a:solidFill` to a concrete colour (`srgbClr` or themed
     * `schemeClr`), applying `lumMod`/`lumOff`/`tint`/`shade` modifiers (R-07).
     */
    private fun solidFillColor(solidFill: Element?): String? {
        solidFill ?: return null
        val srgb = solidFill.firstNs(Ns.A, "srgbClr")
        val scheme = solidFill.firstNs(Ns.A, "schemeClr")
        val colorEl = srgb ?: scheme ?: return null
        var hex = when {
            srgb != null -> srgb.getAttribute("val").takeIf { it.isNotEmpty() }
            else -> scheme?.getAttribute("val")
                ?.takeIf { it.isNotEmpty() }
                ?.let { context.theme.color(it) }
        } ?: return null
        hex = applyColorModifiers(hex, colorEl)
        return hex
    }

    /**
     * Applies DrawingML colour modifiers in document order. Modifier values are
     * in 1000ths of a percent (`50000` = 50%). Approximated per RGB channel:
     * lumMod scales, lumOff offsets toward white, tint lightens, shade darkens.
     */
    private fun applyColorModifiers(hex: String, colorEl: Element): String {
        val rgb = hex.removePrefix("#").takeIf { it.length == 6 }?.toIntOrNull(16)
            ?: return hex
        val channels = intArrayOf((rgb shr 16) and 0xff, (rgb shr 8) and 0xff, rgb and 0xff)
        val children = colorEl.childNodes
        for (i in 0 until children.length) {
            val mod = children.item(i) as? Element ?: continue
            val factor = mod.getAttribute("val").toLongOrNull()?.let { it / 100000.0 }
                ?: continue
            when (mod.localName) {
                "lumMod" -> for (c in channels.indices) {
                    channels[c] = (channels[c] * factor).toInt().coerceIn(0, 255)
                }

                "lumOff" -> for (c in channels.indices) {
                    channels[c] = (channels[c] + 255.0 * factor).toInt().coerceIn(0, 255)
                }

                "tint" -> for (c in channels.indices) {
                    channels[c] = (channels[c] + (255 - channels[c]) * factor)
                        .toInt().coerceIn(0, 255)
                }

                "shade" -> for (c in channels.indices) {
                    channels[c] = (channels[c] * (1.0 - factor)).toInt().coerceIn(0, 255)
                }
            }
        }
        return channels.joinToString("") { "%02X".format(it) }
    }

    private fun wrapStyleOf(anchorNode: Element?): String? {
        val children = anchorNode?.childNodes ?: return null
        for (index in 0 until children.length) {
            val child = children.item(index) as? Element ?: continue
            val local = child.localName ?: continue
            when (local) {
                "wrapNone" -> return "none"
                "wrapSquare" -> return "square"
                "wrapTight" -> return "tight"
                "wrapThrough" -> return "through"
                "wrapTopAndBottom" -> return "topAndBottom"
            }
        }
        return null
    }

    private fun Element.unprefixedLong(local: String): Long? =
        getAttribute(local).takeIf { it.isNotEmpty() }?.toLongOrNull()

    /** `wp:anchor` distance attributes are EMU integers on the anchor element. */
    private fun Element.emuAttrPoints(local: String): Double? =
        unprefixedLong(local)?.let(Units::emuToPoints)

    private fun vmlLength(styleText: String?, key: String): Double? {
        val entry = styleText?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("$key:") } ?: return null
        return Units.parseOdfLength(entry.removePrefix("$key:").trim())
    }
}
