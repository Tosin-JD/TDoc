package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PictureXmlSupport
import com.tosin.docprocessor.domain.document.model.style.FrameStyle

/** Emits `draw:frame` elements and registers their automatic graphic styles. */
internal class OdtGraphicSerializer(
    private val context: OdtSerializationContext,
    private val support: OdtXmlSupport
) {

    fun image(
        resourceId: String?,
        alt: String?,
        imagePaths: Map<String, String>,
        frameStyle: FrameStyle = FrameStyle()
    ): String {
        val path = resourceId?.let(imagePaths::get) ?: return alt?.let(support::text).orEmpty()
        val styleName = registerGraphicStyle(frameStyle)
        val styleAttribute = styleName?.let { """ draw:style-name="$it"""" }.orEmpty()
        val name = alt?.takeIf { it.isNotBlank() } ?: "Image"
        val wrap = PictureXmlSupport.odfWrapElement(frameStyle.wrapKind)
        return """<draw:frame draw:name="${support.attr(name)}" text:anchor-type="${PictureXmlSupport.odfAnchorType(frameStyle)}"${
            PictureXmlSupport.odfFrameAttributes(frameStyle)
        }$styleAttribute><draw:image xlink:href="$path" xlink:type="simple" xlink:show="embed" xlink:actuate="onLoad"/>$wrap</draw:frame>"""
    }

    /** ODF draw frame carrying geometry, wrap and nested text/shape content. */
    fun shapeFrame(
        frame: FrameStyle,
        content: String,
        element: String = "frame"
    ): String {
        val styleName = registerGraphicStyle(frame)
        val styleAttribute = styleName?.let { """ draw:style-name="$it"""" }.orEmpty()
        val wrap = PictureXmlSupport.odfWrapElement(frame.wrapKind)
        val attributes = buildString {
            append(""" text:anchor-type="${PictureXmlSupport.odfAnchorType(frame)}"""")
            append(PictureXmlSupport.odfFrameAttributes(frame))
            append(styleAttribute)
            frame.fillColor?.let { append(""" draw:fill-color="${support.attr(it)}"""") }
        }
        val inner = if (element == "frame") {
            """<draw:text-box>$content</draw:text-box>"""
        } else {
            """<draw:$element>$content</draw:$element>"""
        }
        return """<text:p><draw:frame $attributes>$inner$wrap</draw:frame></text:p>"""
    }

    /** Registers an automatic graphic style for authored border/fill/effects. */
    private fun registerGraphicStyle(frame: FrameStyle): String? {
        val properties = PictureXmlSupport.odfGraphicProperties(frame).trim()
        if (properties.isEmpty()) return null
        val existing = context.pictureGraphicStyles[properties]
        if (existing != null) return existing
        val name = "Picture_${context.pictureGraphicStyles.size + 1}"
        context.pictureGraphicStyles[properties] = name
        context.automaticStyleDefs +=
            """<style:style style:name="$name" style:family="graphic"><style:graphic-properties $properties/></style:style>"""
        return name
    }
}
