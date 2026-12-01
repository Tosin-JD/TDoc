package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.writer.common.PictureXmlSupport
import com.tosin.docprocessor.data.writer.common.XmlTextSanitizer
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.ShapeType
import com.tosin.docprocessor.domain.document.model.style.TextStyle

internal class DocxGraphicSerializer(
    private val state: DocxSerializationState,
    private val runText: (String, TextStyle) -> String
) {

    fun image(
        resourceId: String?,
        alt: String?,
        caption: String,
        imageIds: Map<String, String>,
        frameStyle: FrameStyle = FrameStyle()
    ): String {
        val relationshipId = resourceId?.let(imageIds::get)
        if (relationshipId == null) return caption.takeIf { it.isNotBlank() }?.let {
            runText(it, TextStyle())
        }.orEmpty()
        val drawingId = state.drawingIds.incrementAndGet()
        val (cx, cy) = PictureXmlSupport.docxExtent(frameStyle)
        val description = alt?.takeIf { it.isNotBlank() } ?: caption
        val docPr = """<wp:docPr id="$drawingId" name="Image" descr="${DocxXmlSupport.attr(description.orEmpty())}"/>"""
        val graphic =
            """<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic>
            <pic:nvPicPr><pic:cNvPr id="$drawingId" name="image"/><pic:cNvPicPr/></pic:nvPicPr>
            <pic:blipFill><a:blip r:embed="$relationshipId">${PictureXmlSupport.docxCorrections(frameStyle)}</a:blip>${
                PictureXmlSupport.docxCrop(frameStyle)
            }<a:stretch><a:fillRect/></a:stretch></pic:blipFill>
            <pic:spPr><a:xfrm${
                frameStyle.rotationDegrees?.let { """ rot="${(it * 60_000.0).toLong()}"""" }.orEmpty()
            }${PictureXmlSupport.docxFlip(frameStyle)}><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom>${
                PictureXmlSupport.docxPictureStyle(frameStyle)
            }</pic:spPr>
            </pic:pic></a:graphicData></a:graphic>"""
        val extent = """<wp:extent cx="$cx" cy="$cy"/>"""

        val drawing = if (frameStyle.wrapKind.isFloating) {
            val positionH = frameStyle.positionXPoints?.let {
                """<wp:positionH relativeFrom="page"><wp:posOffset>${(it * 12_700.0).toLong()}</wp:posOffset></wp:positionH>"""
            }.orEmpty()
            val positionV = frameStyle.positionYPoints?.let {
                """<wp:positionV relativeFrom="page"><wp:posOffset>${(it * 12_700.0).toLong()}</wp:posOffset></wp:positionV>"""
            }.orEmpty()
            val zOrder = frameStyle.zOrder ?: 0
            """<wp:anchor distT="0" distB="0" distL="0" distR="0" simplePos="0" relativeHeight="$zOrder" behindDoc="0" locked="0" layoutInCell="1" allowOverlap="1">
                <wp:simplePos x="0" y="0"/>$positionH$positionV$extent
                ${PictureXmlSupport.docxWrapElement(frameStyle.wrapKind)}$docPr
                <wp:cNvGraphicFramePr/>${graphic}</wp:anchor>"""
        } else {
            """<wp:inline distT="0" distB="0" distL="0" distR="0">$extent$docPr<wp:cNvGraphicFramePr/>${graphic}</wp:inline>"""
        }
        return "<w:r><w:drawing>$drawing</w:drawing></w:r>"
    }

    /** DrawingML preset shape with optional text (WF-I15/I16). */
    fun shape(
        shapeType: ShapeType,
        text: String?,
        frameStyle: FrameStyle
    ): String {
        val drawingId = state.drawingIds.incrementAndGet()
        val (cx, cy) = PictureXmlSupport.docxExtent(frameStyle)
        val fill = frameStyle.fillColor?.removePrefix("#")?.let {
            """<a:solidFill><a:srgbClr val="${DocxXmlSupport.attr(it)}"/></a:solidFill>"""
        }.orEmpty()
        val textBody = text?.takeIf { it.isNotBlank() }?.let {
            """<wps:txbx><w:txbxContent><w:p><w:r><w:t>${XmlTextSanitizer.escapeText(it)}</w:t></w:r></w:p></w:txbxContent></wps:txbx>"""
        }.orEmpty()
        val rotation = frameStyle.rotationDegrees?.let { """ rot="${(it * 60_000.0).toLong()}"""" }.orEmpty()
        return """<w:p><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0">
            <wp:extent cx="$cx" cy="$cy"/>
            <wp:docPr id="$drawingId" name="Shape" descr="${DocxXmlSupport.attr(text ?: shapeType.name)}"/>
            <wp:cNvGraphicFramePr/>
            <a:graphic><a:graphicData uri="http://schemas.microsoft.com/office/word/2010/wordprocessingShape">
            <wps:wsp><wps:cNvSpPr txBox="1"/><wps:spPr>
            <a:xfrm$rotation><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>
            <a:prstGeom prst="${shapeType.ooxmlPreset()}"><a:avLst/></a:prstGeom>
            $fill${PictureXmlSupport.docxPictureStyle(frameStyle)}
            </wps:spPr>$textBody</wps:wsp>
            </a:graphicData></a:graphic>
            </wp:inline></w:drawing></w:r></w:p>"""
    }

    fun chartLabel(type: String, title: String?): String =
        listOfNotNull(title, "($type)").joinToString(" ")
}
