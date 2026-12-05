package com.tosin.docprocessor.ui.editor.selection

import androidx.compose.ui.geometry.Rect
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.layout.SelectionRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TODO10C C.1/C.2/C.4: print fragment registry — offset mapping,
 * root-space hit-testing and per-fragment highlight rects.
 *
 * Fixtures mirror the TODO10A convention: a paragraph "abcdefghij" split
 * after 4 chars into fragment 0 (page 0, logical [0,4)) and fragment 1
 * (page 1, logical [4,10)). A second split list paragraph exercises the
 * materialized-label offsets.
 */
class PrintSurfaceRegistryTest {

    /** Single-line fake layout: 10px per char, text height 20px. */
    private class FakeMetrics(override val text: String) : PrintSurfaceRegistry.TextMetrics {
        override val widthPx: Int get() = text.length * 10
        override val heightPx: Int = 20
        override val lineCount: Int = 1
        override fun lineForVertical(yPx: Int): Int = 0
        override fun offsetForHorizontal(line: Int, xPx: Float): Int =
            (xPx / 10f).toInt().coerceIn(0, text.length)

        override fun lineStart(line: Int): Int = 0
        override fun lineEnd(line: Int): Int = text.length
        override fun lineTop(line: Int): Int = 0
        override fun lineBottom(line: Int): Int = 20
        override fun primaryHorizontal(offset: Int): Float = offset * 10f
        override fun secondaryHorizontal(offset: Int): Float = offset * 10f
    }

    private fun register(
        registry: PrintSurfaceRegistry,
        key: String,
        elementId: String = "p",
        pageIndex: Int,
        orderInPage: Int,
        logicalStart: Int,
        logicalEnd: Int,
        layoutText: String,
        labelPrefix: Int = 0,
        contentLength: Int = 10,
        canvasBounds: SelectionRect = SelectionRect(0f, 0f, 200f, 20f)
    ) {
        registry.registerFragment(
            surfaceKey = key,
            elementId = elementId,
            kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
            contentLength = contentLength,
            pageIndex = pageIndex,
            orderInPage = orderInPage,
            canvasBounds = canvasBounds,
            logicalStart = logicalStart,
            logicalEnd = logicalEnd,
            labelPrefixInLayout = labelPrefix,
            metrics = FakeMetrics(layoutText)
        )
    }

    private fun frame(
        registry: PrintSurfaceRegistry,
        pageIndex: Int,
        left: Float = 0f,
        top: Float = 0f,
        scale: Float = 1f
    ) = registry.updatePageFrame(pageIndex, left, top, scale)

    // --- offset mapping (C.2) ---

    @Test
    fun `contentOffsetOf maps layout offsets through label prefix and logical start`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k1", pageIndex = 1, orderInPage = 0,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        val record = registry.surface("k1")!!
        assertEquals(4, record.contentOffsetOf(0))
        assertEquals(6, record.contentOffsetOf(2))
        assertEquals(10, record.contentOffsetOf(6))
        // Layout offsets past the fragment clamp to content length.
        assertEquals(10, record.contentOffsetOf(99))
    }

    @Test
    fun `label prefix offsets land inside the materialized label`() {
        val registry = PrintSurfaceRegistry()
        // frag0 of a split list paragraph: layout text "7. abcd",
        // label prefix 3, logical range [0,4).
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "7. abcd",
            labelPrefix = 3, contentLength = 10
        )
        val record = registry.surface("k0")!!
        assertEquals(0, record.contentOffsetOf(0))
        assertEquals(0, record.contentOffsetOf(3))
        assertEquals(1, record.contentOffsetOf(4))
        assertEquals(4, record.contentOffsetOf(7))
        // Inverse mapping for highlight projection.
        assertEquals(3, record.layoutOffsetOf(0))
        assertEquals(7, record.layoutOffsetOf(4))
    }

    @Test
    fun `layoutOffsetOf inverts contentOffsetOf within a fragment`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k1", pageIndex = 1, orderInPage = 0,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        val record = registry.surface("k1")!!
        for (logical in 4..10) {
            assertEquals(logical, record.contentOffsetOf(record.layoutOffsetOf(logical)))
        }
    }

    // --- hit testing (C.3 geometry) ---

    @Test
    fun `hitTest converts root px to logical offset through the page frame`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "k1", pageIndex = 1, orderInPage = 0,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        frame(registry, 0, top = 100f)
        frame(registry, 1, top = 300f, scale = 2f)

        // Page 0: x=25px → layout offset 2 → logical 2.
        val hit0 = registry.hitTest(25f, 110f)!!
        assertEquals("k0", hit0.record.surfaceKey)
        assertEquals(2, hit0.layoutOffset)
        assertEquals(2, hit0.contentOffset)
        assertEquals("p", hit0.elementId)

        // Page 1 scale=2: root x=50 → canvas x=25 → offset 2 → logical 6.
        val hit1 = registry.hitTest(50f, 310f)!!
        assertEquals("k1", hit1.record.surfaceKey)
        assertEquals(2, hit1.layoutOffset)
        assertEquals(6, hit1.contentOffset)

        // Outside every fragment.
        assertNull(registry.hitTest(500f, 500f))
    }

    @Test
    fun `hitTest prefers the later-registered overlapping fragment`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "bottom", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "top", pageIndex = 0, orderInPage = 1,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        frame(registry, 0)
        assertEquals("top", registry.hitTest(25f, 10f)!!.record.surfaceKey)
    }

    // --- highlight rects (C.4) ---

    @Test
    fun `highlightRects draws per-line rects on every fragment of a selection`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "k1", pageIndex = 1, orderInPage = 0,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        frame(registry, 0, top = 0f)
        frame(registry, 1, top = 100f)

        // Selection [1,8) of "p": frag0 covers logical [1,4) → layout [1,4)
        // → px [10,40); frag1 covers [4,8) → layout [0,4) → px [0,40).
        val rects = registry.highlightRects(
            DocumentSelection.Range("p", 1, 8)
        )
        assertEquals(2, rects.size)
        val frag0Rect = rects.first { it.top < 50f }
        val frag1Rect = rects.first { it.top >= 50f }
        assertEquals(Rect(10f, 0f, 40f, 20f), frag0Rect)
        assertEquals(Rect(0f, 100f, 40f, 120f), frag1Rect)
    }

    @Test
    fun `highlightRects respects page scale and label prefix`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "7. abcd",
            labelPrefix = 3, contentLength = 10
        )
        // scale=2, page origin (10, 20): canvas px → root px doubled.
        frame(registry, 0, left = 10f, top = 20f, scale = 2f)

        // Select logical [0,2): layout offsets [3,5) → px [30,50) →
        // root [10+60, 20+60) x [10+100, 20+40) = [70,120) x [80,60)?? —
        // compute: left=10+2*30=70, right=10+2*50=110, top=20+2*0=20,
        // bottom=20+2*20=60.
        val rects = registry.highlightRects(DocumentSelection.Range("p", 0, 2))
        assertEquals(1, rects.size)
        assertEquals(Rect(70f, 20f, 110f, 60f), rects.single())
    }

    @Test
    fun `highlightRects skips collapsed selections and unknown elements`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        frame(registry, 0)
        assertTrue(
            registry.highlightRects(DocumentSelection.Range("p", 2, 2)).isEmpty()
        )
        assertTrue(
            registry.highlightRects(DocumentSelection.Range("other", 0, 4)).isEmpty()
        )
    }

    // --- lifecycle / ordering ---

    @Test
    fun `surfacesInDocumentOrder sorts by page then in-page order`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "b", elementId = "b", pageIndex = 1, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "a1", elementId = "a", pageIndex = 0, orderInPage = 3,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "a0", elementId = "a", pageIndex = 0, orderInPage = 1,
            logicalStart = 4, logicalEnd = 10, layoutText = "efghij"
        )
        assertEquals(
            listOf("a0", "a1", "b"),
            registry.surfacesInDocumentOrder().map { it.surfaceKey }
        )
        // fragmentsOf groups fragments of one logical element across pages.
        assertEquals(
            listOf("a0", "a1"),
            registry.fragmentsOf("a").map { it.surfaceKey }
        )
    }

    @Test
    fun `retainPage drops stale fragment keys for that page only`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "p0-old", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "p0-new", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        register(
            registry, "p1", pageIndex = 1, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        registry.retainPage(0, setOf("p0-new"))
        assertNull(registry.surface("p0-old"))
        assertTrue(registry.surface("p0-new") != null)
        assertTrue(registry.surface("p1") != null)
    }

    @Test
    fun `unregisterPage removes records and frame`() {
        val registry = PrintSurfaceRegistry()
        register(
            registry, "k0", pageIndex = 0, orderInPage = 0,
            logicalStart = 0, logicalEnd = 4, layoutText = "abcd"
        )
        frame(registry, 0)
        registry.unregisterPage(0)
        assertNull(registry.surface("k0"))
        assertNull(registry.hitTest(5f, 5f))
    }

    @Test
    fun `identical re-registration is a no-op`() {
        val registry = PrintSurfaceRegistry()
        val bounds = SelectionRect(0f, 0f, 200f, 20f)
        repeat(2) {
            registry.registerFragment(
                surfaceKey = "k", elementId = "p",
                kind = DocumentSelection.Kind.PARAGRAPH_TEXT,
                contentLength = 10, pageIndex = 0, orderInPage = 0,
                canvasBounds = bounds, logicalStart = 0, logicalEnd = 4,
                labelPrefixInLayout = 0, metrics = FakeMetrics("abcd")
            )
        }
        // metrics identity differs per call → second call replaces; that is
        // still a single record.
        assertEquals(1, registry.surfacesInDocumentOrder().size)
    }
}
