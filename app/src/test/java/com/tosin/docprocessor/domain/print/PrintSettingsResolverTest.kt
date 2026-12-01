package com.tosin.docprocessor.domain.print

import com.tosin.docprocessor.domain.model.layout.PageDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintSettingsResolverTest {

    private val base = PageDimensions.Default // A4 portrait, 1" margins

    @Test
    fun `document defaults keep base dimensions`() {
        val dims = PrintSettingsResolver.effectiveDimensions(PrintSettings(), base)
        assertEquals(base.width, dims.width, 0.01f)
        assertEquals(base.height, dims.height, 0.01f)
        assertEquals(base.marginTop, dims.marginTop, 0.01f)
        assertFalse(PrintSettingsResolver.requiresRepagination(PrintSettings(), base))
    }

    @Test
    fun `paper size and landscape swap dimensions`() {
        val settings = PrintSettings(
            paperSize = PaperSizePresets.LETTER,
            orientation = PrintOrientation.LANDSCAPE
        )
        val dims = PrintSettingsResolver.effectiveDimensions(settings, base)
        assertEquals(792f, dims.width, 0.5f)
        assertEquals(612f, dims.height, 0.5f)
        assertTrue(PrintSettingsResolver.requiresRepagination(settings, base))
    }

    @Test
    fun `none margins zero out margins`() {
        val dims = PrintSettingsResolver.effectiveDimensions(
            PrintSettings(marginMode = MarginMode.NONE), base
        )
        assertEquals(0f, dims.marginTop, 0.01f)
        assertEquals(0f, dims.marginLeft, 0.01f)
    }

    @Test
    fun `custom margins are applied and clamped`() {
        val dims = PrintSettingsResolver.effectiveDimensions(
            PrintSettings(
                marginMode = MarginMode.CUSTOM,
                customMargins = PrintMarginValues(topPt = 100f, leftPt = -5f)
            ), base
        )
        assertEquals(100f, dims.marginTop, 0.01f)
        assertEquals(0f, dims.marginLeft, 0.01f) // negative clamped to 0
    }

    @Test
    fun `validation catches bad margins and scale`() {
        val problems = PrintSettingsResolver.validate(
            PrintSettings(
                marginMode = MarginMode.CUSTOM,
                customMargins = PrintMarginValues(topPt = -1f),
                scalePercent = 5,
                copies = 0
            )
        )
        assertTrue(problems.any { it.contains("top margin") })
        assertTrue(problems.any { it.contains("scale") })
        assertTrue(problems.any { it.contains("Copies") })
    }

    @Test
    fun `presets expose pt dimensions`() {
        assertEquals(595.27f, PaperSizePresets.A4.widthPt, 0.01f)
        assertEquals(841.89f, PaperSizePresets.A4.heightPt, 0.01f)
        assertTrue(PaperSizePresets.ALL.size >= 4)
    }
}
