package com.tosin.docprocessor.data.parser.docx.mapper

import com.tosin.docprocessor.data.parser.common.Ns
import com.tosin.docprocessor.data.parser.common.OpaqueFragmentCapture.capture
import com.tosin.docprocessor.data.parser.common.attrNs
import com.tosin.docprocessor.data.parser.common.descendantsNs
import com.tosin.docprocessor.data.parser.common.firstNs
import com.tosin.docprocessor.data.parser.common.rAttr
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.SourceAnchor
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import org.w3c.dom.Element

/** Maps DrawingML (`w:drawing`) and legacy VML (`w:pict`) into domain nodes. */
class DocxDrawingMapper(
    private val context: DocxMapContext,
    private val blockMapper: DocxBlockMapper? = null
) {

    private val frameParser = DocxDrawingFrameParser(context)
    private val chartAndDiagramMapper = DocxChartAndDiagramMapper(context)
    private val vmlMapper = DocxVmlMapper(context, frameParser)

    /** Parses a `w:drawing` element into an inline drawing/chart/shape node. */
    fun parseDrawing(drawing: Element): InlineNode {
        val anchorNode = drawing.firstNs(Ns.WP, "inline") ?: drawing.firstNs(Ns.WP, "anchor")
        val docPr = drawing.descendantsNs(Ns.WP, "docPr").firstOrNull()
        val extent = drawing.descendantsNs(Ns.WP, "extent").firstOrNull()

        val chart = drawing.descendantsNs("http://schemas.openxmlformats.org/drawingml/2006/chart", "chart")
            .firstOrNull()
        val isChart = chart != null
        val diagram = drawing.descendantsNs("http://schemas.openxmlformats.org/drawingml/2006/diagram", "relIds")
            .isNotEmpty() || drawing.descendantsNs(
            "http://schemas.openxmlformats.org/drawingml/2006/diagram", "dataModelExt"
        ).isNotEmpty()

        val blip = drawing.descendantsNs(Ns.A, "blip").firstOrNull()
        val pic = drawing.descendantsNs(Ns.PIC, "pic").isNotEmpty()
        val graphicFrame = drawing.descendantsNs(Ns.A, "graphic").firstOrNull()

        if (isChart || diagram) {
            return parseChartOrDiagram(drawing, anchorNode, extent, isChart, chart, diagram)
        }

        if (blip == null || (!pic && graphicFrame == null)) {
            return parseShapeOrTextBox(drawing, anchorNode, extent)
        }

        // D-04: an SVG-only `a:blip` stores its image in `a:extLst/asvg:svgBlip`.
        val svgBlip = blip?.descendantsNs(Ns.ASVG, "svgBlip")?.firstOrNull()
        val embedId = blip?.rAttr("embed") ?: svgBlip?.rAttr("embed")
        val linkId = blip?.rAttr("link") ?: svgBlip?.rAttr("link")
        val relationship = (embedId ?: linkId)?.let { context.relationships()[it] }
        val resourceId = relationship?.let { rel ->
            if (rel.isExternal) {
                context.resources.add(rel.target, isExternal = true)
            } else {
                context.resources.add(rel.target, bytes = context.opc.part(rel.target))
            }
        }

        val rotationRaw = drawing.descendantsNs(Ns.A, "xfrm").firstOrNull()?.attrNs(Ns.A, "rot")?.toIntOrNull()
        context.diagnostics.info("w:drawing", "Mapped drawing/image")

        return InlineNode.Drawing(
            frameStyle = frameParser.drawingFrameStyle(drawing, anchorNode, extent)
                .copy(rotationDegrees = rotationRaw?.let { it / 60_000.0 }),
            resourceId = resourceId,
            altText = docPr?.getAttribute("descr")?.takeIf { it.isNotBlank() }
                ?: docPr?.getAttribute("title")?.takeIf { it.isNotBlank() },
            title = docPr?.getAttribute("title")?.takeIf { it.isNotBlank() },
            anchor = SourceAnchor(context.part, "w:drawing")
        )
    }

    /** Parses a legacy VML `w:pict` element. */
    fun parseVmlPicture(pict: Element): InlineNode = vmlMapper.parseVmlPicture(pict, blockMapper)

    private fun parseChartOrDiagram(
        drawing: Element,
        anchorNode: Element?,
        extent: Element?,
        isChart: Boolean,
        chart: Element?,
        diagram: Boolean
    ): InlineNode {
        val frame = frameParser.drawingFrameStyle(drawing, anchorNode, extent)
        val anchor = SourceAnchor(context.part, "w:drawing")
        if (isChart) {
            chartAndDiagramMapper.parseChart(drawing)?.let { parsed ->
                context.diagnostics.info("w:drawing", "Mapped chart ${parsed.chartType.name.lowercase()}")
                return InlineNode.Chart(
                    chartType = parsed.chartType,
                    title = parsed.title,
                    categories = parsed.categories,
                    series = parsed.series,
                    frameStyle = frame,
                    anchor = anchor
                )
            }
        }
        if (diagram) {
            chartAndDiagramMapper.parseSmartArt(drawing)?.let { art ->
                context.diagnostics.info("w:drawing", "Mapped smartart diagram")
                return InlineNode.SmartArt(
                    layout = art.layout,
                    nodes = art.nodes,
                    connectors = art.connectors,
                    frameStyle = frame,
                    anchor = anchor
                )
            }
        }
        context.diagnostics.preserve("w:drawing", "[chart/smartart]")
        val chartTitle = chart?.rAttr("id")
            ?.let { context.relationships()[it]?.target }
            ?.let(context.opc::document)
            ?.documentElement
            ?.descendantsNs(CHART_NS, "title")
            ?.firstOrNull()
            ?.textContent?.trim()?.takeIf { it.isNotEmpty() }
        return InlineNode.Opaque(
            capture(
                drawing,
                anchor,
                reason = when {
                    isChart && chartTitle != null -> "chart not rendered; title: $chartTitle"
                    isChart -> "chart not rendered"
                    else -> "smartart not rendered"
                }
            )
        )
    }

    private fun parseShapeOrTextBox(drawing: Element, anchorNode: Element?, extent: Element?): InlineNode {
        val shapeType = presetShapeType(drawing)
        val txbxContent = drawing.descendantsNs(Ns.W, "txbxContent").firstOrNull()
        if (shapeType != null) {
            context.diagnostics.info("w:drawing", "Mapped shape ${shapeType.name.lowercase()}")
            return InlineNode.Shape(
                shapeType = shapeType,
                frameStyle = frameParser.drawingFrameStyle(drawing, anchorNode, extent),
                text = txbxContent?.textContent?.trim()?.takeIf { it.isNotEmpty() },
                anchor = SourceAnchor(context.part, "w:drawing")
            )
        }
        if (txbxContent != null && blockMapper != null) {
            context.diagnostics.info("w:drawing", "Mapped shape with text box")
            return vmlMapper.textBox(
                txbxContent,
                frameParser.drawingFrameStyle(drawing, anchorNode, extent),
                "w:txbxContent",
                blockMapper
            )
        }
        context.diagnostics.preserve("w:drawing", "[shape]")
        return InlineNode.Opaque(capture(drawing, SourceAnchor(context.part, "w:drawing"), "shape not rendered"))
    }

    /**
     * Resolves the preset geometry of a DrawingML shape. `a:prstGeom` carries
     * the preset name; `a:custGeom` (freeform) and `wps:wsp` without geometry
     * degrade to [ShapeType.FREEFORM]/[ShapeType.RECTANGLE]. Returns null when
     * the drawing declares no shape geometry at all.
     */
    private fun presetShapeType(drawing: Element): ShapeType? {
        val prst = drawing.descendantsNs(Ns.A, "prstGeom").firstOrNull()?.getAttribute("prst")
        if (!prst.isNullOrBlank()) return ShapeType.fromOoxmlPreset(prst)
        if (drawing.descendantsNs(Ns.A, "custGeom").isNotEmpty()) return ShapeType.FREEFORM
        val wsp = drawing.descendantsNs(Ns.WPS, "wsp").firstOrNull()
            ?: drawing.descendantsNs("urn:schemas-microsoft-com:office:word", "sp").firstOrNull()
        if (wsp != null) {
            // A wordprocessing shape always has spPr geometry; without a preset
            // name the safest editable projection is a plain rectangle.
            return ShapeType.RECTANGLE
        }
        return null
    }

    private companion object {
        const val CHART_NS = "http://schemas.openxmlformats.org/drawingml/2006/chart"
    }
}
