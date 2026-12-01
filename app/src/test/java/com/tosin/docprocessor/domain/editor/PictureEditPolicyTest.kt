package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.domain.document.model.style.BorderLineStyle
import com.tosin.docprocessor.domain.document.model.style.BorderStyle
import com.tosin.docprocessor.domain.document.model.style.Correction
import com.tosin.docprocessor.domain.document.model.style.FrameAnchor
import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import com.tosin.docprocessor.domain.document.model.style.PictureStyle
import com.tosin.docprocessor.domain.document.model.style.PictureWrapKind
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureEditPolicyTest {

    private val image = DocumentElement.Image(
        id = "img-1",
        sourceUri = "/tmp/photo.png",
        altText = "old alt",
        caption = null,
        frameStyle = FrameStyle()
    )

    @Test
    fun `wrap parsing accepts docx and odf vocabularies`() {
        assertEquals(PictureWrapKind.INLINE, PictureWrapKind.fromString(null))
        assertEquals(PictureWrapKind.INLINE, PictureWrapKind.fromString("inline"))
        assertEquals(PictureWrapKind.SQUARE, PictureWrapKind.fromString("square"))
        assertEquals(PictureWrapKind.SQUARE, PictureWrapKind.fromString("parallel"))
        assertEquals(PictureWrapKind.TIGHT, PictureWrapKind.fromString(" Tight "))
        assertEquals(PictureWrapKind.THROUGH, PictureWrapKind.fromString("through"))
        assertEquals(PictureWrapKind.TOP_AND_BOTTOM, PictureWrapKind.fromString("topAndBottom"))
        assertEquals("topAndBottom", PictureWrapKind.TOP_AND_BOTTOM.asString())
        assertTrue(PictureWrapKind.SQUARE.isFloating)
    }

    @Test
    fun `update applies geometry metadata and picture style in one step`() {
        val style = PictureStyle(
            border = BorderStyle(widthPoints = 2.0, color = "#336699", style = BorderLineStyle.DASHED),
            corrections = Correction.coerce(140, -20, 30, 0)
        )
        val format = PictureFormat(
            altText = "  new alt  ",
            caption = "  Figure 1  ",
            wrapKind = PictureWrapKind.SQUARE,
            anchor = FrameAnchor.ANCHORED,
            widthPoints = 144.0,
            heightPoints = 96.0,
            positionXPoints = 12.0,
            positionYPoints = 18.0,
            rotationDegrees = 30.0,
            zOrder = 4,
            border = style.border,
            corrections = style.corrections
        )

        val updated = PictureEditPolicy.update(listOf(image), "img-1", format).single() as DocumentElement.Image

        assertEquals("new alt", updated.altText)
        assertEquals("Figure 1", updated.caption)
        assertEquals(PictureWrapKind.SQUARE, updated.wrapKind)
        assertEquals("square", updated.frameStyle.wrapStyle)
        assertEquals(FrameAnchor.ANCHORED, updated.frameStyle.anchor)
        assertEquals(144.0, updated.frameStyle.widthPoints)
        assertEquals(30.0, updated.frameStyle.rotationDegrees)
        assertEquals(4, updated.frameStyle.zOrder)
        assertEquals(BorderLineStyle.DASHED, updated.frameStyle.border?.style)
        assertEquals(100, updated.frameStyle.corrections?.brightness)
    }

    @Test
    fun `crop and flip are coerced and persisted`() {
        val format = PictureFormat(
            cropLeft = 0.25,
            cropTop = 2.0,
            cropRight = 0.4,
            cropBottom = -0.4,
            flipHorizontal = true,
            fillColor = " #336699 "
        )
        val frame = format.toFrameStyle()
        assertEquals(0.25, frame.cropLeft!!, 0.00001)
        assertEquals(0.95, frame.cropTop!!, 0.00001)
        assertEquals(0.4, frame.cropRight!!, 0.00001)
        assertNull(frame.cropBottom)
        assertTrue(frame.flipHorizontal)
        assertEquals("#336699", frame.fillColor)

        val updated = PictureEditPolicy.update(listOf(image), "img-1", format).single() as DocumentElement.Image
        assertEquals(frame, updated.frameStyle)
    }

    @Test
    fun `inline wrap forces inline anchor and blank metadata clears`() {
        val floating = image.copy(
            frameStyle = FrameStyle(
                anchor = FrameAnchor.ANCHORED,
                wrapStyle = "square",
                positionXPoints = 20.0
            ),
            wrapKind = PictureWrapKind.SQUARE
        )
        val updated = PictureEditPolicy.update(
            listOf(floating),
            "img-1",
            PictureFormat(wrapKind = PictureWrapKind.TOP_AND_BOTTOM, altText = "   ")
        ).single() as DocumentElement.Image

        assertEquals(FrameAnchor.ANCHORED, updated.frameStyle.anchor)
        assertEquals(PictureWrapKind.TOP_AND_BOTTOM, updated.wrapKind)
        assertNull(updated.altText)

        val inline = PictureEditPolicy.updateWrap(
            listOf(floating), "img-1", PictureWrapKind.INLINE
        ).single() as DocumentElement.Image
        assertEquals(FrameAnchor.INLINE, inline.frameStyle.anchor)
    }

    @Test
    fun `unknown target leaves list untouched`() {
        val elements = listOf(image)
        assertSame(elements, PictureEditPolicy.update(elements, "missing", PictureFormat()))
        assertSame(elements, PictureEditPolicy.updateWrap(elements, "missing", PictureWrapKind.TIGHT))
    }

    @Test
    fun `edits drawings through their frame style`() {
        val drawing = DocumentElement.Drawing(
            id = "drawing-1",
            info = com.tosin.docprocessor.data.parser.internal.models.DrawingInfo(
                kind = "shape",
                isInline = true
            )
        )
        val updated = PictureEditPolicy.update(
            listOf(drawing),
            "drawing-1",
            PictureFormat(wrapKind = PictureWrapKind.THROUGH, widthPoints = 72.0)
        ).single() as DocumentElement.Drawing

        assertEquals(false, updated.info.isInline)
        assertEquals("through", updated.info.frameStyle.wrapStyle)
        assertEquals(914_400L, updated.info.widthEmu)
    }
}
