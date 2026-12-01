package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import kotlin.math.roundToLong

/**
 * Shared XML fragments for picture wrap/geometry/style (WF-I10–I14).
 *
 * Kept pure and format-specific: DOCX maps to DrawingML `wp:anchor`/
 * `wp:inline`, ODF maps to `draw:frame` plus automatic graphic styles.
 */
object PictureXmlSupport {

    private const val DEFAULT_WIDTH_EMU = 952_500L
    private const val DEFAULT_HEIGHT_EMU = 635_000L
    private const val EMU_PER_POINT = 12_700.0 // 914400 EMU/in ÷ 72 pt/in

    fun emu(value: Double?, default: Long): Long =
        value?.takeIf { it.isFinite() && it > 0.0 }?.let { (it * EMU_PER_POINT).roundToLong() }
            ?: default

    fun docxExtent(frame: FrameStyle): Pair<Long, Long> =
        emu(frame.widthPoints, DEFAULT_WIDTH_EMU) to emu(frame.heightPoints, DEFAULT_HEIGHT_EMU)

    /** Colour value for DrawingML (`srgbClr@val`) without a leading `#`. */
    fun docxColor(value: String?): String? = value?.trim()
        ?.removePrefix("#")
        ?.takeIf { it.matches(Regex("[0-9a-fA-F]{6}|[0-9a-fA-F]{8}")) }
        ?.uppercase()

    fun docxWrapElement(kind: PictureWrapKind): String = when (kind) {
        PictureWrapKind.INLINE -> ""
        PictureWrapKind.SQUARE -> """<wp:wrapSquare wrapText="bothSides"/>"""
        PictureWrapKind.TIGHT -> """<wp:wrapTight wrapText="bothSides"><wp:wrapPolygon edited="0"><wp:start x="0" y="0"/><wp:lineTo x="0" y="21600"/><wp:lineTo x="21600" y="21600"/><wp:lineTo x="21600" y="0"/><wp:lineTo x="0" y="0"/></wp:wrapPolygon></wp:wrapTight>"""
        PictureWrapKind.THROUGH -> """<wp:wrapThrough wrapText="bothSides"><wp:wrapPolygon edited="0"><wp:start x="0" y="0"/><wp:lineTo x="0" y="21600"/><wp:lineTo x="21600" y="21600"/><wp:lineTo x="21600" y="0"/><wp:lineTo x="0" y="0"/></wp:wrapPolygon></wp:wrapThrough>"""
        PictureWrapKind.TOP_AND_BOTTOM -> """<wp:wrapTopAndBottom/>"""
    }

    /** DrawingML `a:srcRect` crop insets, in 1/1000 percent (WF-I8). */
    fun docxCrop(frame: FrameStyle): String {
        fun pct(value: Double?) = ((value ?: 0.0) * 100_000.0).toLong().coerceIn(0L, 95_000L)
        val left = pct(frame.cropLeft)
        val top = pct(frame.cropTop)
        val right = pct(frame.cropRight)
        val bottom = pct(frame.cropBottom)
        if (left == 0L && top == 0L && right == 0L && bottom == 0L) return ""
        return """<a:srcRect l="$left" t="$top" r="$right" b="$bottom"/>"""
    }

    /** DrawingML `a:xfrm` mirror attributes (WF-I9). */
    fun docxFlip(frame: FrameStyle): String = buildString {
        if (frame.flipHorizontal) append(""" flipH="1"""")
        if (frame.flipVertical) append(""" flipV="1"""")
    }

    /** DrawingML `pic:spPr` children for border and visual effects. */
    fun docxPictureStyle(frame: FrameStyle): String = buildString {
        val border = frame.border
        if (border != null && border.style != BorderLineStyle.NONE && border.widthPoints > 0.0) {
            val width = (border.widthPoints * 12_700.0).roundToLong().coerceAtLeast(1L)
            append("""<a:ln w="$width" cap="flat" cmpd="${border.style.name.lowercase()}">""")
            val color = docxColor(border.color)
            if (color != null) {
                append("""<a:solidFill><a:srgbClr val="$color"/></a:solidFill>""")
            }
            val dash = when (border.style) {
                BorderLineStyle.DASHED -> "dash"
                BorderLineStyle.DOTTED -> "dot"
                BorderLineStyle.DOUBLE -> "lgDash"
                else -> "solid"
            }
            append("""<a:prstDash val="$dash"/></a:ln>""")
        }
        val effects = frame.effects
        if (effects != null && effects.hasAnyEnabled) {
            append("<a:effectLst>")
            if (effects.shadow.enabled) {
                append("""<a:outerShdw blurRad="40000" dist="23000" dir="5400000" algn="ctr" rotWithShape="0"><a:srgbClr val="000000"><a:alpha val="40000"/></a:srgbClr></a:outerShdw>""")
            }
            if (effects.glow.enabled) {
                val color = docxColor(effects.glow.color) ?: "FFFFFF"
                append("""<a:glow rad="40000"><a:srgbClr val="$color"><a:alpha val="40000"/></a:srgbClr></a:glow>""")
            }
            if (effects.reflection.enabled) {
                append("""<a:reflection blurRad="15000" stA="50000" endA="1000" endPos="40000" dir="5400000" sy="-100000" algn="ctr" rotWithShape="0"/>""")
            }
            if (effects.softEdges.enabled) {
                append("""<a:softEdge rad="40000"/>""")
            }
            if (effects.bevel.enabled || effects.threeD.enabled) {
                append("""<a:sp3d extrusionH="40000" contourW="10000" prstMaterial="plastic"><a:bevelT w="40000" h="40000" prst="circle"/></a:sp3d>""")
            }
            append("</a:effectLst>")
        }
    }

    /** DrawingML `a:blip` child carrying brightness/contrast/saturation. */
    fun docxCorrections(frame: FrameStyle): String {
        val correction = frame.corrections ?: return ""
        if (correction.isNeutral) return ""
        val brightness = ((correction.brightness / 100.0) * 100_000.0).roundToLong()
            .coerceIn(-100_000L, 100_000L)
        val contrast = (correction.contrast * 1_000L).coerceIn(-100_000L, 100_000L)
        val saturation = (correction.saturation * 1_000L).coerceIn(-100_000L, 100_000L)
        return buildString {
            if (brightness != 0L) append("""<a:lum lum="$brightness"/>""")
            if (contrast != 0L) append("""<a:contrast contrast="$contrast"/>""")
            if (saturation != 0L) append("""<a:sat sat="$saturation"/>""")
        }
    }

    /** ODF `draw:frame` geometry attributes (points). */
    fun odfFrameAttributes(frame: FrameStyle): String = buildString {
        frame.widthPoints?.let { append(""" svg:width="${decimal(it)}pt"""") }
        frame.heightPoints?.let { append(""" svg:height="${decimal(it)}pt"""") }
        if (frame.anchor != com.tosin.docprocessor.domain.document.model.style.FrameAnchor.INLINE) {
            frame.positionXPoints?.let { append(""" svg:x="${decimal(it)}pt"""") }
            frame.positionYPoints?.let { append(""" svg:y="${decimal(it)}pt"""") }
        }
        frame.rotationDegrees?.let { append(""" draw:transform="rotate(${decimal(it)})"""") }
        frame.zOrder?.let { append(""" draw:z-index="$it"""") }
        fun pct(value: Double?) = ((value ?: 0.0) * 100.0).toLong().coerceIn(0L, 95L)
        val left = pct(frame.cropLeft)
        val top = pct(frame.cropTop)
        val right = pct(frame.cropRight)
        val bottom = pct(frame.cropBottom)
        if (left != 0L || top != 0L || right != 0L || bottom != 0L) {
            append(""" draw:clip-path="rect($left%, $top%, $right%, $bottom%)"""")
        }
    }

    /** ODF automatic graphic-properties content for border, fill and effects. */
    fun odfGraphicProperties(frame: FrameStyle): String = buildString {
        val mirror = when {
            frame.flipHorizontal && frame.flipVertical -> "horizontal vertical"
            frame.flipHorizontal -> "horizontal"
            frame.flipVertical -> "vertical"
            else -> null
        }
        mirror?.let { append(""" style:mirror="$it" """) }
        frame.fillColor?.let { append(""" draw:fill-color="${attr(it)}" draw:fill="solid"""") }
        frame.strokeColor?.let { append(""" svg:stroke-color="${attr(it)}" svg:stroke-width="${decimal(frame.border?.widthPoints ?: 1.0)}pt"""") }
        val border = frame.border
        if (border != null && border.style != BorderLineStyle.NONE) {
            val color = attr(border.color ?: frame.strokeColor ?: "000000")
            append(""" svg:stroke-color="$color" svg:stroke-width="${decimal(border.widthPoints)}pt" """)
            if (border.style == BorderLineStyle.DASHED || border.style == BorderLineStyle.DOTTED) {
                append(""" style:stroke-linejoin="round" """)
            }
        }
        if (frame.effects?.shadow?.enabled == true) {
            append(""" style:shadow="0.02in 0.02in 0.02in #808080" """)
        }
    }

    fun odfWrapElement(kind: PictureWrapKind): String = when (kind) {
        PictureWrapKind.INLINE -> ""
        PictureWrapKind.SQUARE -> """<draw:wrap-square/>"""
        PictureWrapKind.TIGHT -> """<draw:wrap-tight/>"""
        PictureWrapKind.THROUGH -> """<draw:wrap-through/>"""
        PictureWrapKind.TOP_AND_BOTTOM -> """<draw:wrap-top-and-bottom/>"""
    }

    fun odfAnchorType(frame: FrameStyle): String = when {
        frame.wrapKind == PictureWrapKind.INLINE -> "as-char"
        frame.positionXPoints != null || frame.positionYPoints != null -> "page"
        else -> "paragraph"
    }

    private fun decimal(value: Double): String = value.toString().removeSuffix(".0")

    private fun attr(value: String) = XmlTextSanitizer.escapeAttribute(value)
}
