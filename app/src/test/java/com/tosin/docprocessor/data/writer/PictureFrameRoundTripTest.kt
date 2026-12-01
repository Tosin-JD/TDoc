package com.tosin.docprocessor.data.writer

import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.data.writer.docx.DocxXmlSerializer
import com.tosin.docprocessor.data.writer.odt.OdtXmlSerializer
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureFrameRoundTripTest {

    private val frame = FrameStyle(
        anchor = FrameAnchor.ANCHORED,
        wrapStyle = "square",
        widthPoints = 144.0,
        heightPoints = 72.0,
        positionXPoints = 12.0,
        positionYPoints = 24.0,
        rotationDegrees = 15.0,
        pictureStyle = PictureStyle(border = BorderStyle(color = "#123456"))
    )

    @Test
    fun `docx writer emits authored wrap and geometry`() {
        val document = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.Image(
                    id = "img-1",
                    sourceUri = "picture.png",
                    altText = "A picture",
                    caption = "Caption",
                    frameStyle = frame
                )
            )
        )
        val xml = DocxXmlSerializer().document(document, mapOf("picture.png" to "rId1"))
        assertTrue(xml.contains("wp:anchor"))
        assertTrue(xml.contains("wrapSquare"))
        assertTrue(xml.contains("cx=\"1828800\""))
        assertTrue(xml.contains("rot=\"900000\""))
    }

    @Test
    fun `odt writer emits authored frame geometry and wrap`() {
        val document = LegacyDocumentExportAdapter().adapt(
            listOf(
                DocumentElement.Image(
                    id = "img-1",
                    sourceUri = "picture.png",
                    altText = "A picture",
                    caption = "Caption",
                    frameStyle = frame
                )
            )
        )
        val xml = OdtXmlSerializer().content(document, mapOf("picture.png" to "Pictures/picture.png"))
        assertTrue(xml.contains("text:anchor-type=\"page\""))
        assertTrue(xml.contains("svg:width=\"144pt\""))
        assertTrue(xml.contains("draw:wrap-square"))
        assertTrue(xml.contains("rotate(15)"))
    }
}
