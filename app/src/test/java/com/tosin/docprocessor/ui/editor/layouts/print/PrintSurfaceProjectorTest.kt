package com.tosin.docprocessor.ui.editor.layouts.print

import android.graphics.RectF
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PageDimensions
import com.tosin.docprocessor.domain.model.layout.PageModel
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import com.tosin.docprocessor.ui.editor.selection.PrintSurfaceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TODO10C C.1/C.2: `PrintSurfaceProjector` turns positioned fragments into
 * registry specs with correct logical ranges, label prefixes and ordering.
 *
 * Fixture: the TODO10A split list paragraph "7. abcdefghij" — fragment 0
 * owns rendered [0,7) → logical [0,4) with a 3-char label prefix in its
 * layout text; fragment 1 owns rendered [7,13) → logical [4,10).
 */
class PrintSurfaceProjectorTest {

    private val frag0Element = DocumentElement.Paragraph(
        id = "p1",
        spans = listOf(TextSpan("7. "), TextSpan("abcd")),
        listLabel = null
    )
    private val frag1Element = DocumentElement.Paragraph(
        id = "p1",
        spans = listOf(TextSpan("efghij")),
        listLabel = null
    )
    private val logicalListParagraph = DocumentElement.Paragraph(
        id = "p1",
        spans = listOf(TextSpan("abcdefghij")),
        listLabel = "7."
    )
    private val header = DocumentElement.SectionHeader(id = "h1", text = "Title", level = 1)

    private fun positioned(
        element: DocumentElement,
        pageIndex: Int,
        fragmentIndex: Int,
        isFragment: Boolean,
        charStart: Int,
        charEnd: Int
    ) = PositionedElement(
        elementId = element.id,
        element = element,
        pageIndex = pageIndex,
        bounds = RectF(10f, 20f, 210f, 60f),
        logicalElementId = element.id,
        fragmentIndex = fragmentIndex,
        isFragment = isFragment,
        charStart = charStart,
        charEnd = charEnd
    )

    private val metrics = object : PrintSurfaceRegistry.TextMetrics {
        override val text = "x"
        override val widthPx = 10
        override val heightPx = 20
        override val lineCount = 1
        override fun lineForVertical(yPx: Int) = 0
        override fun offsetForHorizontal(line: Int, xPx: Float) = 0
        override fun lineStart(line: Int) = 0
        override fun lineEnd(line: Int) = 1
        override fun lineTop(line: Int) = 0
        override fun lineBottom(line: Int) = 20
        override fun primaryHorizontal(offset: Int) = 0f
        override fun secondaryHorizontal(offset: Int) = 0f
    }

    private fun pageOf(vararg elements: PositionedElement) = PageModel(
        index = elements.firstOrNull()?.pageIndex ?: 0,
        dimensions = PageDimensions.Default,
        elements = elements.toList()
    )

    private val ptToPx: (Float) -> Float = { it * 2f }

    @Test
    fun `split list paragraph projects label-aware logical ranges`() {
        val frag0 = positioned(frag0Element, 0, 0, true, 0, 7)
        val frag1 = positioned(frag1Element, 1, 1, true, 7, 13)
        val page0 = pageOf(frag0)
        val page1 = PageModel(1, PageDimensions.Default, listOf(frag1))
        val elements = listOf(logicalListParagraph)

        val specs0 = PrintSurfaceProjector.forPage(page0, elements, ptToPx) { metrics }
        val specs1 = PrintSurfaceProjector.forPage(page1, elements, ptToPx) { metrics }

        assertEquals(1, specs0.size)
        assertEquals(1, specs1.size)
        val s0 = specs0.single()
        val s1 = specs1.single()

        assertEquals("p1", s0.elementId)
        assertEquals(DocumentSelection.Kind.PARAGRAPH_TEXT, s0.kind)
        assertEquals(10, s0.contentLength)
        assertEquals(0, s0.logicalStart)
        assertEquals(4, s0.logicalEnd)
        assertEquals(3, s0.labelPrefixInLayout)

        assertEquals(4, s1.logicalStart)
        assertEquals(10, s1.logicalEnd)
        assertEquals(0, s1.labelPrefixInLayout)

        // surfaceKey carries fragment identity + page (recomputed per pass).
        assertTrue(s0.surfaceKey.startsWith("print:p1#f0@0-7:0"))
        assertTrue(s1.surfaceKey.startsWith("print:p1#f1@7-13:1"))

        // pt bounds → canvas px conversion is covered by
        // elementBoundsToPxRect's primitive-based contract; RectF is stubbed
        // under local unit tests so positioned.bounds reads as zeroes here.
    }

    @Test
    fun `section header spans its whole logical text`() {
        val positionedHeader = PositionedElement(
            elementId = "h1", element = header, pageIndex = 0,
            bounds = RectF(10f, 20f, 210f, 60f),
            logicalElementId = "h1", charStart = 0, charEnd = 0
        )
        val specs = PrintSurfaceProjector.forPage(
            pageOf(positionedHeader), listOf(header), ptToPx
        ) { metrics }
        val spec = specs.single()
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, spec.kind)
        assertEquals(0, spec.logicalStart)
        assertEquals(5, spec.logicalEnd)
        assertEquals(5, spec.contentLength)
    }

    @Test
    fun `unsplit list paragraph keeps label prefix but zero label offset`() {
        val unsplitElement = DocumentElement.Paragraph(
            id = "p2", spans = listOf(TextSpan("item")), listLabel = "•"
        )
        val positionedPara = positioned(unsplitElement, 0, 0, false, 0, 4)
        val specs = PrintSurfaceProjector.forPage(
            pageOf(positionedPara), listOf(unsplitElement), ptToPx
        ) { metrics }
        val spec = specs.single()
        // charEnd=4 counts only spans; logical range is the full content.
        assertEquals(0, spec.logicalStart)
        assertEquals(4, spec.logicalEnd)
        // StaticLayout text is "• item" → 2-char label prefix inside layout.
        assertEquals(2, spec.labelPrefixInLayout)
    }

    @Test
    fun `non-text elements and layout-less fragments produce no specs`() {
        val image = DocumentElement.Image(id = "img", sourceUri = "x.png", altText = null)
        val positionedImage = PositionedElement(
            elementId = "img", element = image, pageIndex = 0,
            bounds = RectF(0f, 0f, 50f, 50f)
        )
        val fragNoLayout = positioned(frag0Element, 0, 0, true, 0, 7)
        val specs = PrintSurfaceProjector.forPage(
            pageOf(positionedImage, fragNoLayout),
            listOf(logicalListParagraph),
            ptToPx
        ) { null }
        assertTrue(specs.isEmpty())
    }

    @Test
    fun `body order follows page elements order including fragments`() {
        val a = DocumentElement.Paragraph(id = "a", spans = listOf(TextSpan("aaa")))
        val b0 = DocumentElement.Paragraph(id = "b", spans = listOf(TextSpan("bb")))
        val p0 = positioned(a, 0, 0, false, 0, 3)
        val p1 = positioned(b0, 0, 0, false, 0, 2)
        val p2 = positioned(b0, 0, 0, false, 0, 2)
        val specs = PrintSurfaceProjector.forPage(
            pageOf(p0, p1, p2), listOf(a, b0), ptToPx
        ) { metrics }
        assertEquals(listOf(0, 1, 2), specs.map { it.orderInPage })
        assertEquals(listOf("a", "b", "b"), specs.map { it.elementId })
    }
}
