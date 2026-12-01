package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.EdgeInsets
import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.SectionProperties
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.domain.document.model.BreakKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.model.DocumentBreakType
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEditingPoliciesTest {

    private fun para(text: String, id: String = "p", vararg spans: TextSpan) =
        DocumentElement.Paragraph(
            id = id,
            spans = spans.ifEmpty { arrayOf(TextSpan(text)) }.toList()
        )

    private fun heading(text: String, level: Int = 1, id: String = "h") =
        DocumentElement.SectionHeader(id = id, text = text, level = level)

    @Test
    fun `span policy splits and merges styled ranges`() {
        val spans = listOf(
            TextSpan("Hello ", isBold = true),
            TextSpan("world")
        )
        val (before, after) = TextSpanPolicy.splitSpans(spans, 3)
        assertEquals("Hel", TextSpanPolicy.text(before))
        assertEquals("lo world", TextSpanPolicy.text(after))
        assertTrue(before[0].isBold)

        val merged = TextSpanPolicy.concat(before, after)
        assertEquals("Hello world", TextSpanPolicy.text(merged))
        assertEquals(2, merged.size)
        assertTrue(merged[0].isBold)
    }

    @Test
    fun `span policy handles emoji surrogate pairs by UTF-16 offset`() {
        val spans = listOf(TextSpan("a😀b"))
        val (before, after) = TextSpanPolicy.splitSpans(spans, 3)
        assertEquals("a😀", TextSpanPolicy.text(before))
        assertEquals("b", TextSpanPolicy.text(after))
    }

    @Test
    fun `paragraph split preserves list metadata on both sides`() {
        val source = para(
            "one two", id = "list",
            TextSpan("one "), TextSpan("two")
        ).copy(
            listLabel = "1.",
            listInfo = ListInfo(level = 0, format = "decimal")
        )
        val result = ParagraphSplitPolicy.splitBlockAtCaret(listOf(source), 0, 4)!!
        val first = result.elements[0] as DocumentElement.Paragraph
        val second = result.elements[1] as DocumentElement.Paragraph
        assertEquals("one ", TextSpanPolicy.text(first.spans))
        assertEquals("two", TextSpanPolicy.text(second.spans))
        assertEquals("1.", second.listLabel)
        assertEquals(source.listInfo, second.listInfo)
        assertEquals(2, result.elements.size)
    }

    @Test
    fun `heading split keeps same level`() {
        val result = ParagraphSplitPolicy.splitBlockAtCaret(listOf(heading("Title", level = 2)), 0, 2)!!
        val second = result.elements[1] as DocumentElement.SectionHeader
        assertEquals(2, second.level)
        assertEquals("tle", second.text)
    }

    @Test
    fun `fragment edit updates only the middle range`() {
        val master = listOf(TextSpan("alpha"), TextSpan("beta", isBold = true), TextSpan("gamma"))
        val merged = ParagraphFragmentEdit.mergeFragmentEdit(
            masterSpans = master,
            charStart = 5,
            charEnd = 9,
            fragmentSpans = listOf(TextSpan("BETA", isBold = true))
        )
        assertEquals("alphaBETAgamma", TextSpanPolicy.text(merged))
        assertTrue(merged.any { it.text == "BETA" && it.isBold })
        assertTrue(merged.any { it.text == "alpha" })
        assertTrue(merged.any { it.text == "gamma" })
    }

    @Test
    fun `paragraph merge preserves spans and reports junction offset`() {
        val first = para("Hello ", id = "a", TextSpan("Hello ", isBold = true))
        val second = para("world", id = "b", TextSpan("world"))
        val result = BlockMergePolicy.mergeBackward(listOf(first, second), 1)
        assertTrue(result is BlockMergePolicy.MergeResult.Merged)
        result as BlockMergePolicy.MergeResult.Merged
        assertEquals("a", result.caretElementId)
        assertEquals(6, result.caretOffset)
        val merged = result.elements.single() as DocumentElement.Paragraph
        assertEquals("Hello world", TextSpanPolicy.text(merged.spans))
        assertTrue(merged.spans.first().isBold)
    }

    @Test
    fun `heading merges into neighboring paragraph as body text`() {
        val p = para("intro ", id = "p")
        val h = heading("Title", id = "h")
        val backward = BlockMergePolicy.mergeBackward(listOf(p, h), 1)
        assertTrue(backward is BlockMergePolicy.MergeResult.Merged)
        backward as BlockMergePolicy.MergeResult.Merged
        val merged = backward.elements.single() as DocumentElement.Paragraph
        assertEquals("intro Title", TextSpanPolicy.text(merged.spans))
    }

    @Test
    fun `table blocks boundary merge`() {
        val p = para("text")
        val table = DocumentElement.Table(rows = listOf(listOf("cell")))
        assertEquals(
            BlockMergePolicy.MergeResult.Blocked,
            BlockMergePolicy.mergeBackward(listOf(p, table), 1)
        )
    }

    @Test
    fun `soft break policy inserts and removes newline`() {
        val spans = listOf(TextSpan("one"), TextSpan("two"))
        val withBreak = ParagraphBreakPolicy.insertSoftBreak(spans, 3)
        assertEquals(1, ParagraphBreakPolicy.countSoftBreaks(withBreak))
        assertEquals("one\ntwo", TextSpanPolicy.text(withBreak))
        val removed = ParagraphBreakPolicy.removeSoftBreak(withBreak, 4)
        assertEquals("onetwo", TextSpanPolicy.text(removed))
    }

    @Test
    fun `export adapter emits line break nodes for soft breaks`() {
        val document = LegacyDocumentExportAdapter().adapt(
            listOf(para("one\ntwo", spans = arrayOf(TextSpan("one\ntwo"))))
        )
        val paragraph = document.blocks.filterIsInstance<com.tosin.docprocessor.domain.document.model.BlockNode.Paragraph>().single()
        assertTrue(paragraph.inlines.any { it is InlineNode.Break && it.kind == BreakKind.LINE })
    }

    @Test
    fun `document break policy inserts page break and section`() {
        val elements = listOf(para("a"), para("b"))
        val withPage = DocumentBreakPolicy.insertBreak(elements, 0, DocumentBreakPolicy.BreakKind.PAGE)
        assertTrue(withPage[1] is DocumentElement.PageBreak)
        assertEquals(DocumentBreakType.PAGE, (withPage[1] as DocumentElement.PageBreak).kind)

        val withSection = DocumentBreakPolicy.insertBreak(elements, 0, DocumentBreakPolicy.BreakKind.SECTION)
        val section = withSection[1] as DocumentElement.Section
        assertEquals("nextPage", section.properties.type)
        assertEquals(1, section.properties.sectionIndex)
    }

    @Test
    fun `column break requires column layout`() {
        val single = listOf(para("a"))
        assertFalse(DocumentBreakPolicy.hasColumnLayout(single))
        assertEquals(single, DocumentBreakPolicy.insertBreak(single, 0, DocumentBreakPolicy.BreakKind.COLUMN))

        val section = DocumentElement.Section(
            properties = SectionProperties(sectionIndex = 1, source = "test", columnCount = 2)
        )
        val columns = listOf(section, para("a"))
        val result = DocumentBreakPolicy.insertBreak(columns, 1, DocumentBreakPolicy.BreakKind.COLUMN)
        assertEquals(DocumentBreakType.COLUMN, (result[2] as DocumentElement.PageBreak).kind)
    }

    @Test
    fun `outline policy reflects edited headings`() {
        val outline = DocumentOutlinePolicy.outline(listOf(heading("Intro", 1), para("body"), heading("Details", 2)))
        assertEquals(listOf("Intro" to 1, "Details" to 2), outline.map { it.text to it.level })
    }

    @Test
    fun `selection normalizes and reports containment`() {
        val selection = DocumentSelection("p", start = 5, end = 2)
        assertEquals(2, selection.min)
        assertEquals(5, selection.max)
        assertFalse(selection.collapsed)
        assertTrue(selection.contains(3))
        assertFalse(selection.contains(6))
    }

    @Test
    fun `caret math clamps offsets and drag ranges`() {
        assertEquals(0, CaretHandleMath.coerceOffset(-3, 4))
        assertEquals(4, CaretHandleMath.coerceOffset(9, 4))
        assertTrue(CaretHandleMath.isAtTextStart(0))
        assertTrue(CaretHandleMath.isAtTextEnd(4, 4))
        val range = CaretHandleMath.selectionAfterDrag(rawOffset = 1, textLength = 5, anchor = 4, movingStart = true)
        assertEquals(1..4, range)
    }
}
