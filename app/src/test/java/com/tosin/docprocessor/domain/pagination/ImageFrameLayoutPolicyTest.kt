package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.domain.document.model.style.FrameStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFrameLayoutPolicyTest {

    @Test
    fun `falls back to base scaling when no authored geometry exists`() {
        val result = ImageFrameLayoutPolicy.scale(
            intrinsicWidth = 200f,
            intrinsicHeight = 100f,
            availableWidth = 100f,
            maxHeight = 1000f,
            frameStyle = FrameStyle()
        )
        assertEquals(100f, result.displayWidth, 0.001f)
        assertEquals(50f, result.displayHeight, 0.001f)
    }

    @Test
    fun `authored width and height form a bounding box without distortion`() {
        val result = ImageFrameLayoutPolicy.scale(
            intrinsicWidth = 200f,
            intrinsicHeight = 100f,
            availableWidth = 1000f,
            maxHeight = 1000f,
            frameStyle = FrameStyle(widthPoints = 120.0, heightPoints = 80.0)
        )
        assertEquals(120f, result.displayWidth, 0.001f)
        assertEquals(60f, result.displayHeight, 0.001f)
    }

    @Test
    fun `authored box is clamped to available width`() {
        val result = ImageFrameLayoutPolicy.scale(
            intrinsicWidth = 200f,
            intrinsicHeight = 100f,
            availableWidth = 50f,
            maxHeight = 1000f,
            frameStyle = FrameStyle(widthPoints = 120.0)
        )
        assertEquals(50f, result.displayWidth, 0.001f)
        assertEquals(25f, result.displayHeight, 0.001f)
    }
}
