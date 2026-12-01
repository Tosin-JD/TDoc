package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossSelectionPolicyTest {

    private fun para(id: String, text: String) =
        DocumentElement.Paragraph(id = id, spans = listOf(TextSpan(text)))

    private fun heading(id: String, text: String) =
        DocumentElement.SectionHeader(id = id, text = text, level = 1)

    @Test
    fun `flatOffsets map element offsets into shared space`() {
        val elements = listOf(para("a", "abc"), para("b", "defgh"))
        val blocks = CrossSelectionPolicy.textBlocks(elements)
        val starts = CrossSelectionPolicy.flatStarts(blocks)
        assertTrue(starts.contentEquals(intArrayOf(0, 3)))
        assertEquals(4, CrossSelectionPolicy.flatOffsetOf(blocks, starts, "b", 1))
        assertNull(CrossSelectionPolicy.flatOffsetOf(blocks, starts, "zzz", 0))
    }

    @Test
    fun `locate maps flat offsets back to blocks`() {
        val elements = listOf(para("a", "abc"), para("b", "defgh"))
        val blocks = CrossSelectionPolicy.textBlocks(elements)
        val starts = CrossSelectionPolicy.flatStarts(blocks)
        val at2 = CrossSelectionPolicy.locate(blocks, starts, 2)!!
        assertEquals("a", at2.first.elementId)
        assertEquals(2, at2.second)
        val at3 = CrossSelectionPolicy.locate(blocks, starts, 3)!!
        assertEquals("b", at3.first.elementId)
        assertEquals(0, at3.second)
        val atEnd = CrossSelectionPolicy.locate(blocks, starts, 99)!!
        assertEquals("b", atEnd.first.elementId)
        assertEquals(5, atEnd.second)
    }

    @Test
    fun `selectionBetween single block returns Range`() {
        val elements = listOf(para("a", "hello"))
        val sel = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 1),
            CrossSelectionPolicy.Anchor("a", 4)
        )
        assertEquals(DocumentSelection.Range("a", 1, 4), sel)
    }

    @Test
    fun `selectionBetween multi paragraph returns Parts`() {
        val elements = listOf(para("a", "abc"), para("b", "defg"), para("c", "hi"))
        val sel = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 1),
            CrossSelectionPolicy.Anchor("c", 1)
        ) as DocumentSelection.Parts
        assertEquals(
            listOf(
                DocumentSelection.Range("a", 1, 3),
                DocumentSelection.Range("b", 0, 4),
                DocumentSelection.Range("c", 0, 1)
            ),
            sel.parts
        )
    }

    @Test
    fun `selectionBetween reversed anchor focus normalizes`() {
        val elements = listOf(para("a", "abc"), para("b", "defg"))
        val forward = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 0),
            CrossSelectionPolicy.Anchor("b", 2)
        )
        val backward = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("b", 2),
            CrossSelectionPolicy.Anchor("a", 0)
        )
        assertEquals(forward, backward)
    }

    @Test
    fun `selectionBetween heading paragraph spans blocks`() {
        val elements = listOf(heading("h", "Title"), para("p", "body"))
        val sel = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("h", 2),
            CrossSelectionPolicy.Anchor("p", 2)
        ) as DocumentSelection.Parts
        assertEquals(DocumentSelection.Kind.HEADING_TEXT, sel.parts[0].kind)
        assertEquals("h" to 5, sel.parts[0].elementId to sel.parts[0].end)
        assertEquals(DocumentSelection.Range("p", 0, 2), sel.parts[1])
    }

    @Test
    fun `selectionBetween skips empty non-text blocks`() {
        val elements = listOf(
            para("a", "ab"),
            DocumentElement.Image(id = "img", sourceUri = "x", altText = "pic"),
            para("b", "cd")
        )
        val sel = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 0),
            CrossSelectionPolicy.Anchor("b", 2)
        ) as DocumentSelection.Parts
        // Image occupies no flat space; only the two paragraphs appear.
        assertEquals(listOf("a", "b"), sel.parts.map { it.elementId })
    }

    @Test
    fun `selectionBetween collapsed anchors return collapsed Range`() {
        val elements = listOf(para("a", "abc"), para("b", "de"))
        val sel = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 1),
            CrossSelectionPolicy.Anchor("b", 0)
        )
        // flat 1 vs flat 3 → not collapsed
        assertTrue(sel is DocumentSelection.Parts || sel is DocumentSelection.Range)
        val collapsed = CrossSelectionPolicy.selectionBetween(
            elements,
            CrossSelectionPolicy.Anchor("a", 1),
            CrossSelectionPolicy.Anchor("a", 1)
        )
        assertEquals(DocumentSelection.Range("a", 1, 1), collapsed)
    }

    @Test
    fun `normalize sorts parts and merges same-element ranges`() {
        val elements = listOf(para("a", "abc"), para("b", "de"))
        val parts = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("b", 1, 0),
                DocumentSelection.Range("a", 2, 0),
                DocumentSelection.Range("a", 0, 1)
            )
        )
        val normalized = CrossSelectionPolicy.normalize(parts, elements)
        assertEquals(
            DocumentSelection.Parts(
                listOf(
                    DocumentSelection.Range("a", 0, 2),
                    DocumentSelection.Range("b", 0, 1)
                )
            ),
            normalized
        )
    }

    @Test
    fun `slices returns per-element map`() {
        val sel = DocumentSelection.Parts(
            listOf(
                DocumentSelection.Range("a", 0, 2),
                DocumentSelection.Range("b", 1, 3)
            )
        )
        val slices = CrossSelectionPolicy.slices(sel)
        assertEquals(DocumentSelection.Range("a", 0, 2), slices["a"])
        assertEquals(DocumentSelection.Range("b", 1, 3), slices["b"])
        assertNull(slices["c"])
    }
}
