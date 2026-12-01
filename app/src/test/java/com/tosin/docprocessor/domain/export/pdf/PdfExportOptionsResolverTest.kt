package com.tosin.docprocessor.domain.export.pdf

import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.print.MarginMode
import com.tosin.docprocessor.domain.print.PaperSizePresets
import com.tosin.docprocessor.domain.print.PrintMarginValues
import com.tosin.docprocessor.domain.print.PrintOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfExportOptionsResolverTest {

    private val base = PageDimensions.Default

    @Test
    fun `defaults keep document geometry`() {
        val options = PdfExportOptions()
        assertFalse(PdfExportOptionsResolver.requiresRepagination(options, base))
        val dims = PdfExportOptionsResolver.effectiveDimensions(options, base)
        assertEquals(base.width, dims.width, 0.01f)
    }

    @Test
    fun `paper size override repaginates`() {
        val options = PdfExportOptions(paperSize = PaperSizePresets.LETTER)
        assertTrue(PdfExportOptionsResolver.requiresRepagination(options, base))
        val dims = PdfExportOptionsResolver.effectiveDimensions(options, base)
        assertEquals(612f, dims.width, 0.01f)
        assertEquals(792f, dims.height, 0.01f)
    }

    @Test
    fun `orientation alone swaps document dimensions`() {
        val options = PdfExportOptions(orientation = PrintOrientation.LANDSCAPE)
        val dims = PdfExportOptionsResolver.effectiveDimensions(options, base)
        assertEquals(base.height, dims.width, 0.01f)
        assertEquals(base.width, dims.height, 0.01f)
    }

    @Test
    fun `custom margins apply without paper override`() {
        val options = PdfExportOptions(
            marginMode = MarginMode.CUSTOM,
            customMargins = PrintMarginValues(topPt = 36f)
        )
        val dims = PdfExportOptionsResolver.effectiveDimensions(options, base)
        assertEquals(36f, dims.marginTop, 0.01f)
        assertEquals(base.marginLeft, dims.marginLeft, 0.01f)
    }

    @Test
    fun `non geometry options do not repaginate`() {
        val options = PdfExportOptions(
            includeHeadersFooters = false,
            imageQuality = PdfImageQuality.LOW,
            pageRange = "1-2",
            archivalMode = PdfArchivalMode.BEST_EFFORT_ARCHIVAL
        )
        assertFalse(PdfExportOptionsResolver.requiresRepagination(options, base))
    }

    @Test
    fun `negative margins are validation problems`() {
        val options = PdfExportOptions(
            marginMode = MarginMode.CUSTOM,
            customMargins = PrintMarginValues(leftPt = -10f)
        )
        assertTrue(PdfExportOptionsResolver.validate(options).isNotEmpty())
    }
}
