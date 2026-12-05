package com.tosin.docprocessor.ui.editor.layouts.print

import android.graphics.RectF
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.editor.DocumentSelection
import com.tosin.docprocessor.domain.model.DocumentElement
import com.tosin.docprocessor.domain.model.layout.PositionedElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * TODO10A A.1/A.2/A.3: fragment-aware print editing helpers.
 *
 * Fixture: a list paragraph "7. abcdefghij" (label `"7. "` = 3 chars,
 * 10 content chars) split after 4 content characters. The rendered stream is
 * `"7. abcdefghij"` (13 chars): fragment 0 owns rendered `[0, 7)` covering
 * master `[0, 4)`; fragment 1 owns rendered `[7, 13)` covering master
 * `[4, 10)`.
 */
class PrintFragmentResolverTest {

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

    private fun positioned(
        element: DocumentElement,
        fragmentIndex: Int,
        isFragment: Boolean,
        charStart: Int,
        charEnd: Int
    ) = PositionedElement(
        elementId = element.id,
        element = element,
        pageIndex = if (fragmentIndex == 0) 0 else 1,
        bounds = RectF(10f, 20f, 200f, 60f),
        logicalElementId = "p1",
        fragmentIndex = fragmentIndex,
        isFragment = isFragment,
        charStart = charStart,
        charEnd = charEnd
    )

    private val frag0 = positioned(frag0Element, 0, true, 0, 7)
    private val frag1 = positioned(frag1Element, 1, true, 7, 13)

    // --- key() ---

    @Test
    fun `key distinguishes fragments of the same logical element`() {
        assertEquals(
            "p1#f0@0-7",
            PrintFragmentResolver.key(frag0)
        )
        assertEquals(
            "p1#f1@7-13",
            PrintFragmentResolver.key(frag1)
        )
    }

    @Test
    fun `key is stable for identical fragment geometry`() {
        val again = positioned(frag0Element, 0, true, 0, 7)
        assertEquals(PrintFragmentResolver.key(frag0), PrintFragmentResolver.key(again))
    }

    // --- labelOffset() ---

    @Test
    fun `labelOffset is non-zero for every fragment of a split list paragraph`() {
        assertEquals(3, PrintFragmentResolver.labelOffset(frag0, logicalListParagraph))
        assertEquals(3, PrintFragmentResolver.labelOffset(frag1, logicalListParagraph))
    }

    @Test
    fun `labelOffset is zero for an unsplit list paragraph and non-list text`() {
        val unsplit = positioned(
            DocumentElement.Paragraph(
                id = "p2",
                spans = listOf(TextSpan("item")),
                listLabel = "•"
            ),
            0, false, 0, 4
        )
        val plain = positioned(
            DocumentElement.Paragraph(id = "p3", spans = listOf(TextSpan("plain"))),
            0, false, 0, 5
        )
        val plainLogical = DocumentElement.Paragraph(
            id = "p3", spans = listOf(TextSpan("plain"))
        )
        assertEquals(0, PrintFragmentResolver.labelOffset(unsplit, unsplit.element))
        assertEquals(0, PrintFragmentResolver.labelOffset(plain, plainLogical))
    }

    // --- labelPrefixInLayout() / logicalContentStart() ---

    @Test
    fun `label prefix exists only at the start of the rendered stream`() {
        assertEquals(3, PrintFragmentResolver.labelPrefixInLayout(frag0, logicalListParagraph))
        assertEquals(0, PrintFragmentResolver.labelPrefixInLayout(frag1, logicalListParagraph))
    }

    @Test
    fun `unsplit list paragraph still carries the label inside its layout text`() {
        val unsplit = positioned(
            DocumentElement.Paragraph(
                id = "p2",
                spans = listOf(TextSpan("item")),
                listLabel = "•"
            ),
            0, false, 0, 4
        )
        // renderSpans() prepends "• " to the StaticLayout even though the
        // editable field shows the marker separately.
        assertEquals(2, PrintFragmentResolver.labelPrefixInLayout(unsplit, unsplit.element))
        assertEquals(0, PrintFragmentResolver.logicalContentStart(unsplit, unsplit.element))
    }

    @Test
    fun `logicalContentStart maps rendered offsets into master coordinates`() {
        assertEquals(0, PrintFragmentResolver.logicalContentStart(frag0, logicalListParagraph))
        assertEquals(4, PrintFragmentResolver.logicalContentStart(frag1, logicalListParagraph))
    }

    // --- layoutOffsetToDocument() ---

    @Test
    fun `layout offset converts to document offset for split list fragments`() {
        // frag0 field/layout text is "7. abcd": offset 3 is the first content
        // char 'a' → document offset 0.
        assertEquals(
            0,
            PrintFragmentResolver.layoutOffsetToDocument(frag0, logicalListParagraph, 3)
        )
        assertEquals(
            2,
            PrintFragmentResolver.layoutOffsetToDocument(frag0, logicalListParagraph, 5)
        )
        // Offsets inside the materialized label clamp to the content start.
        assertEquals(
            0,
            PrintFragmentResolver.layoutOffsetToDocument(frag0, logicalListParagraph, 1)
        )
        // frag1 layout text is "efghij": offset 0 → master offset 4.
        assertEquals(
            4,
            PrintFragmentResolver.layoutOffsetToDocument(frag1, logicalListParagraph, 0)
        )
        assertEquals(
            6,
            PrintFragmentResolver.layoutOffsetToDocument(frag1, logicalListParagraph, 2)
        )
    }

    @Test
    fun `layout offset converts for unsplit and non-list elements`() {
        val unsplit = positioned(
            DocumentElement.Paragraph(
                id = "p2",
                spans = listOf(TextSpan("item")),
                listLabel = "•"
            ),
            0, false, 0, 4
        )
        // Layout text is "• item"; offset 2 → document offset 0.
        assertEquals(0, PrintFragmentResolver.layoutOffsetToDocument(unsplit, unsplit.element, 2))
        assertEquals(2, PrintFragmentResolver.layoutOffsetToDocument(unsplit, unsplit.element, 4))

        val plainFrag = positioned(
            DocumentElement.Paragraph(id = "p3", spans = listOf(TextSpan("cdef"))),
            1, true, 4, 8
        )
        val plainLogical = DocumentElement.Paragraph(
            id = "p3", spans = listOf(TextSpan("abcdefgh"))
        )
        assertEquals(
            4,
            PrintFragmentResolver.layoutOffsetToDocument(plainFrag, plainLogical, 0)
        )
        assertEquals(
            6,
            PrintFragmentResolver.layoutOffsetToDocument(plainFrag, plainLogical, 2)
        )
    }

    @Test
    fun `layout offset converts for section headers`() {
        val header = DocumentElement.SectionHeader(id = "h1", text = "Heading", level = 1)
        val positionedHeader = PositionedElement(
            elementId = "h1",
            element = header,
            pageIndex = 0,
            bounds = RectF(10f, 20f, 200f, 60f),
            logicalElementId = "h1",
            charStart = 0,
            charEnd = 0
        )
        assertEquals(
            4,
            PrintFragmentResolver.layoutOffsetToDocument(positionedHeader, header, 4)
        )
    }

    // --- resolve() ---

    @Test
    fun `resolve picks the fragment containing the active offset`() {
        assertEquals(frag0, PrintFragmentResolver.resolve(listOf(frag0, frag1), 0, logicalListParagraph))
        assertEquals(frag0, PrintFragmentResolver.resolve(listOf(frag0, frag1), 3, logicalListParagraph))
        // Boundary offset belongs to the later fragment.
        assertEquals(frag1, PrintFragmentResolver.resolve(listOf(frag0, frag1), 4, logicalListParagraph))
        assertEquals(frag1, PrintFragmentResolver.resolve(listOf(frag0, frag1), 9, logicalListParagraph))
    }

    @Test
    fun `resolve returns last fragment at the document end offset`() {
        assertEquals(frag1, PrintFragmentResolver.resolve(listOf(frag0, frag1), 10, logicalListParagraph))
    }

    @Test
    fun `resolve prefers fragment zero when no offset is known`() {
        assertEquals(frag0, PrintFragmentResolver.resolve(listOf(frag0, frag1), null, logicalListParagraph))
        assertEquals(frag1, PrintFragmentResolver.resolve(listOf(frag1), null, logicalListParagraph))
    }

    @Test
    fun `resolve falls back to the first candidate for out-of-range offsets`() {
        assertEquals(frag0, PrintFragmentResolver.resolve(listOf(frag0, frag1), 99, logicalListParagraph))
        assertEquals(frag0, PrintFragmentResolver.resolve(listOf(frag0, frag1), -1, logicalListParagraph))
    }

    @Test
    fun `resolve returns null for no candidates`() {
        assertNull(PrintFragmentResolver.resolve(emptyList(), 3, logicalListParagraph))
    }

    // --- elementBoundsToPxRect (A.3) ---

    @Test
    fun `element bounds convert to renderer pixel space per component`() {
        val rect = elementBoundsToPxRect(10f, 20f, 110f, 70f) { it * 2.5f }
        assertEquals(Rect(25f, 50f, 275f, 175f), rect)
    }

    // --- fieldSelectionFor collapse rule (A.4) ---

    @Test
    fun `field selection collapses stale range when document selection does not cover the field`() {
        val current = TextFieldValue(
            text = "abcd",
            selection = TextRange(1, 3)
        )
        // Selection targets another element entirely.
        val foreign = fieldSelectionFor(
            selection = DocumentSelection.Range("other", 0, 2),
            elementId = "p1",
            current = current,
            offsetBase = 0
        )
        assertEquals(TextRange(1), foreign?.selection)

        // No document selection at all.
        val cleared = fieldSelectionFor(
            selection = null,
            elementId = "p1",
            current = current,
            offsetBase = 0
        )
        assertEquals(TextRange(1), cleared?.selection)

        // An already-collapsed field is left alone.
        val collapsed = TextFieldValue("abcd", selection = TextRange(2))
        assertNull(
            fieldSelectionFor(null, "p1", collapsed, 0)
        )
    }

    @Test
    fun `field selection still projects a covering range unchanged`() {
        val current = TextFieldValue("abcdefghij", selection = TextRange(9))
        val result = fieldSelectionFor(
            selection = DocumentSelection.Range("p1", 2, 5),
            elementId = "p1",
            current = current,
            offsetBase = 0
        )
        assertEquals(TextRange(2, 5), result?.selection)
    }

    @Test
    fun `field selection ignores updates during IME composition`() {
        val composing = TextFieldValue(
            AnnotatedString("abc"),
            selection = TextRange(1, 3),
            composition = TextRange(1, 3)
        )
        assertNull(
            fieldSelectionFor(
                selection = DocumentSelection.Range("p1", 0, 2),
                elementId = "p1",
                current = composing,
                offsetBase = 0
            )
        )
    }
}
