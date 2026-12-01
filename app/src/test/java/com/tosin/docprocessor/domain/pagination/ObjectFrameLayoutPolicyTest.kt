package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class ObjectFrameLayoutPolicyTest {

    @Test
    fun `defaults to editor object size when no frame authored`() {
        val size = ObjectFrameLayoutPolicy.size(null, availableWidthPt = 500f)
        assertEquals(ObjectFrameLayoutPolicy.DEFAULT_WIDTH_PT, size.widthPt, 0.001f)
        assertEquals(ObjectFrameLayoutPolicy.DEFAULT_HEIGHT_PT, size.heightPt, 0.001f)
    }

    @Test
    fun `authored width and height are honored`() {
        val frame = FrameStyle(widthPoints = 200.0, heightPoints = 100.0)
        val size = ObjectFrameLayoutPolicy.size(frame, availableWidthPt = 500f)
        assertEquals(200f, size.widthPt, 0.001f)
        assertEquals(100f, size.heightPt, 0.001f)
    }

    @Test
    fun `single authored dimension derives the other from default aspect`() {
        val wide = ObjectFrameLayoutPolicy.size(
            FrameStyle(widthPoints = 300.0), availableWidthPt = 500f
        )
        assertEquals(300f, wide.widthPt, 0.001f)
        assertEquals(300f * ObjectFrameLayoutPolicy.DEFAULT_ASPECT, wide.heightPt, 0.001f)

        val tall = ObjectFrameLayoutPolicy.size(
            FrameStyle(heightPoints = 90.0), availableWidthPt = 500f
        )
        assertEquals(90f, tall.heightPt, 0.001f)
        assertEquals(90f / ObjectFrameLayoutPolicy.DEFAULT_ASPECT, tall.widthPt, 0.001f)
    }

    @Test
    fun `oversized objects scale down uniformly without distortion`() {
        val frame = FrameStyle(widthPoints = 1000.0, heightPoints = 500.0)
        val size = ObjectFrameLayoutPolicy.size(frame, availableWidthPt = 250f)
        assertEquals(250f, size.widthPt, 0.001f)
        assertEquals(125f, size.heightPt, 0.001f)
    }

    @Test
    fun `height cap shrinks the box preserving aspect`() {
        val frame = FrameStyle(widthPoints = 200.0, heightPoints = 200.0)
        val size = ObjectFrameLayoutPolicy.size(frame, availableWidthPt = 500f, maxHeightPt = 50f)
        assertEquals(50f, size.heightPt, 0.001f)
        assertEquals(50f, size.widthPt, 0.001f)
    }

    @Test
    fun `small objects are never upscaled`() {
        val frame = FrameStyle(widthPoints = 50.0, heightPoints = 50.0)
        val size = ObjectFrameLayoutPolicy.size(frame, availableWidthPt = 500f)
        assertEquals(50f, size.widthPt, 0.001f)
        assertEquals(50f, size.heightPt, 0.001f)
    }

    @Test
    fun `non positive authored values fall back to defaults`() {
        val frame = FrameStyle(widthPoints = 0.0, heightPoints = -5.0)
        val size = ObjectFrameLayoutPolicy.size(frame, availableWidthPt = 500f)
        assertEquals(ObjectFrameLayoutPolicy.DEFAULT_WIDTH_PT, size.widthPt, 0.001f)
        assertEquals(ObjectFrameLayoutPolicy.DEFAULT_HEIGHT_PT, size.heightPt, 0.001f)
    }

    @Test
    fun `narrow column scales default object down`() {
        val size = ObjectFrameLayoutPolicy.size(null, availableWidthPt = 72f)
        assertEquals(72f, size.widthPt, 0.001f)
        assertEquals(48f, size.heightPt, 0.001f)
    }
}
