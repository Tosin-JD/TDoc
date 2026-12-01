package com.tosin.docprocessor.data.writer.common

import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureXmlSupportTest {

    @Test
    fun `docx extent converts authored points to emu`() {
        val (width, height) = PictureXmlSupport.docxExtent(
            FrameStyle(widthPoints = 72.0, heightPoints = 36.0)
        )
        assertEquals(914_400L, width)
        assertEquals(457_200L, height)
    }

    @Test
    fun `docx emits anchor wrap and style fragments for floating pictures`() {
        val frame = FrameStyle(
            anchor = FrameAnchor.ANCHORED,
            wrapStyle = "tight",
            positionXPoints = 10.0,
            positionYPoints = 20.0,
            rotationDegrees = 90.0,
            pictureStyle = PictureStyle(border = BorderStyle(widthPoints = 1.0, color = "#ff0000", style = BorderLineStyle.DASHED))
        )
        assertTrue(PictureXmlSupport.docxWrapElement(frame.wrapKind).contains("wrapTight"))
        val style = PictureXmlSupport.docxPictureStyle(frame)
        assertTrue(style.contains("w=\"12700\""))
        assertTrue(style.contains("FF0000"))
        assertTrue(style.contains("dash"))
    }

    @Test
    fun `odf emits geometry wrap and graphic properties`() {
        val frame = FrameStyle(
            anchor = FrameAnchor.ANCHORED,
            wrapStyle = "topAndBottom",
            widthPoints = 72.0,
            heightPoints = 36.0,
            positionXPoints = 5.0,
            rotationDegrees = 45.0,
            pictureStyle = PictureStyle(border = BorderStyle(color = "#123456"))
        )
        val attributes = PictureXmlSupport.odfFrameAttributes(frame)
        assertTrue(attributes.contains("svg:width=\"72pt\""))
        assertTrue(attributes.contains("svg:x=\"5pt\""))
        assertTrue(attributes.contains("rotate(45)"))
        assertTrue(PictureXmlSupport.odfWrapElement(frame.wrapKind).contains("wrap-top-and-bottom"))
        assertTrue(PictureXmlSupport.odfGraphicProperties(frame).contains("stroke-color=\"#123456\""))
        assertEquals("as-char", PictureXmlSupport.odfAnchorType(FrameStyle()))
    }
}
