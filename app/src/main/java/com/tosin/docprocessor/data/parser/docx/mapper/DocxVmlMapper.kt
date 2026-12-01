package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture.capture
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.rAttr
import com.tosin.docprocessor.data.parser.common.wFirst
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import org.w3c.dom.Element

/** Maps legacy VML pictures/shapes and drawing text boxes. */
internal class DocxVmlMapper(
    private val context: DocxMapContext,
    private val frameParser: DocxDrawingFrameParser
) {

    /** Maps a `w:pict` element to an image, shape, text box, or opaque node. */
    fun parseVmlPicture(pict: Element, blockMapper: DocxBlockMapper?): InlineNode {
        val shape = pict.descendantsNs(Ns.VML, "shape").firstOrNull()
        val textbox = pict.descendantsNs(Ns.VML, "textbox").firstOrNull()
        val txbxContent = textbox?.wFirst("txbxContent")
        if (txbxContent != null && blockMapper != null) {
            context.diagnostics.info("w:pict", "Mapped VML text box")
            return textBox(txbxContent, frameParser.vmlFrameStyle(shape, textbox), "v:textbox", blockMapper)
        }
        val imagedata = pict.descendantsNs(Ns.VML, "imagedata").firstOrNull()
        val relId = imagedata?.rAttr("id") ?: imagedata?.rAttr("embed")
        val relationship = relId?.let { context.relationships()[it] }
        val resourceId = relationship?.let { rel ->
            context.resources.add(rel.target, bytes = context.opc.part(rel.target))
        }
        if (resourceId == null) {
            val vmlType = vmlShapeType(pict)
            if (vmlType != null) {
                context.diagnostics.info("w:pict", "Mapped VML shape ${vmlType.name.lowercase()}")
                return InlineNode.Shape(
                    shapeType = vmlType,
                    frameStyle = frameParser.vmlFrameStyle(shape, textbox),
                    text = txbxContent?.textContent?.trim()?.takeIf { it.isNotEmpty() },
                    anchor = SourceAnchor(context.part, "w:pict")
                )
            }
            context.diagnostics.preserve("w:pict", "[vml]")
            return InlineNode.Opaque(capture(pict, SourceAnchor(context.part, "w:pict"), "VML shape not rendered"))
        }
        // D-03: VML images carry geometry in `style="width:…;height:…"` on the
        // shape (or imagedata when no shape wrapper exists).
        return InlineNode.Drawing(
            frameStyle = frameParser.vmlFrameStyle(shape ?: imagedata, null),
            resourceId = resourceId,
            altText = shape?.getAttribute("alt")?.takeIf { it.isNotBlank() },
            title = shape?.getAttribute("title")?.takeIf { it.isNotBlank() },
            anchor = SourceAnchor(context.part, "w:pict")
        )
    }

    /**
     * Maps `w:txbxContent` blocks into an [InlineNode.TextBox], capping nesting
     * depth so hostile/broken documents can't overflow the stack (F7).
     */
    fun textBox(
        boxContent: Element,
        frameStyle: FrameStyle,
        construct: String,
        mapper: DocxBlockMapper
    ): InlineNode {
        if (context.textBoxDepth >= TEXT_BOX_DEPTH_CAP) {
            context.diagnostics.warning(construct, "text box nesting exceeds $TEXT_BOX_DEPTH_CAP; preserved opaque")
            return InlineNode.Opaque(
                capture(boxContent, SourceAnchor(context.part, construct), "text box nesting too deep")
            )
        }
        context.textBoxDepth++
        try {
            return InlineNode.TextBox(
                blocks = mapper.parseBlocks(boxContent),
                frameStyle = frameStyle,
                anchor = SourceAnchor(context.part, construct)
            )
        } finally {
            context.textBoxDepth--
        }
    }

    /** Maps basic VML shape elements (`v:rect`, `v:oval`, …) to preset types. */
    private fun vmlShapeType(pict: Element): ShapeType? {
        for ((local, type) in VML_SHAPE_TYPES) {
            if (pict.descendantsNs(Ns.VML, local).isNotEmpty()) return type
        }
        return null
    }

    private companion object {
        /** Maximum nesting of text boxes inside text boxes (guards the recursion). */
        const val TEXT_BOX_DEPTH_CAP = 8

        /** VML element names mapped to preset shape types (checked in order). */
        val VML_SHAPE_TYPES = linkedMapOf(
            "rect" to ShapeType.RECTANGLE,
            "roundrect" to ShapeType.ROUNDED_RECTANGLE,
            "oval" to ShapeType.ELLIPSE,
            "circle" to ShapeType.ELLIPSE,
            "line" to ShapeType.LINE,
            "polyline" to ShapeType.FREEFORM,
            "polygon" to ShapeType.FREEFORM,
            "shape" to ShapeType.FREEFORM
        )
    }
}
