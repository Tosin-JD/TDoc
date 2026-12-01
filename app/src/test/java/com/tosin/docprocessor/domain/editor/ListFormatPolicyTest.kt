package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ParagraphIndentation
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListFormatPatch
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-F6–F17 coverage for pure list structure mutations. */
class ListFormatPolicyTest {

    private fun para(
        id: String = "p",
        text: String = "text",
        indentation: ParagraphIndentation = ParagraphIndentation()
    ) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text)),
        style = com.tosin.docprocessor.data.parser.internal.models.ParagraphStyle(
            indentation = indentation
        )
    )

    private fun info(element: DocumentElement) =
        (element as DocumentElement.Paragraph).listInfo

    private fun label(element: DocumentElement) =
        (element as DocumentElement.Paragraph).listLabel

    @Test
    fun `WF-F6 createList attaches metadata and a derived marker`() {
        val original = para("a", "first")
        val result = ListFormatPolicy.createList(
            listOf(original), 0, ListFormatKind.BULLET
        )
        val paragraph = result[0] as DocumentElement.Paragraph
        assertEquals("•", label(paragraph))
        assertEquals(ListFormatKind.BULLET, ListNumberingPolicy.kindOf(info(paragraph)!!))
        assertTrue(info(paragraph)!!.listId!!.isNotBlank())
        assertEquals("first", TextSpanPolicy.text(paragraph.spans))
    }

    @Test
    fun `WF-F6 insertListParagraph appends a continued list item`() {
        val first = ListFormatPolicy.createList(listOf(para("a", "first")), 0, ListFormatKind.NUMBERED)
        val result = ListFormatPolicy.insertListParagraph(first, 0, ListFormatKind.NUMBERED, text = "second")
        assertEquals(2, result.size)
        assertEquals("1.", label(result[0]))
        assertEquals("2.", label(result[1]))
        assertEquals("second", TextSpanPolicy.text((result[1] as DocumentElement.Paragraph).spans))
    }

    @Test
    fun `WF-F8 number format patch re-renders labels`() {
        val numbered = ListFormatPolicy.apply(
            listOf(para("a"), para("b")), setOf(0, 1),
            ListFormatPatch(kind = ListFormatKind.NUMBERED, template = ListTemplate.NUMBERS)
        )
        val result = ListFormatPolicy.apply(
            numbered, setOf(0, 1),
            ListFormatPatch(kind = ListFormatKind.NUMBERED, numberFormat = ListNumberFormat.LOWER_ROMAN)
        )
        assertEquals(listOf("i.", "ii."), result.map(::label))
    }

    @Test
    fun `WF-F8 changing a bullet list to letters drops the stale bullet template`() {
        val bullet = ListFormatPolicy.createList(listOf(para("a"), para("b")), 0, ListFormatKind.BULLET)
        val result = ListFormatPolicy.apply(
            bullet, setOf(0, 1),
            ListFormatPatch(kind = ListFormatKind.NUMBERED, numberFormat = ListNumberFormat.LOWER_LETTER)
        )
        assertEquals(listOf("a.", "b."), result.map(::label))
        assertEquals(null, info(result[0])!!.templateId)
    }

    @Test
    fun `WF-F7 bullet symbol font and size are stored and preserved`() {
        val bullet = ListFormatPolicy.createList(listOf(para("a")), 0, ListFormatKind.BULLET)
        val result = ListFormatPolicy.apply(
            bullet, setOf(0),
            ListFormatPatch(kind = ListFormatKind.BULLET, bulletChar = "▪", bulletFont = "Symbol", bulletSizePoints = 14f)
        )
        assertEquals("▪", label(result[0]))
        assertEquals("▪", info(result[0])!!.levelText)
        assertEquals("Symbol", info(result[0])!!.bulletFont)
        assertEquals(14f, info(result[0])!!.bulletSizePoints)
    }

    @Test
    fun `WF-F9 template patch applies legal template and level`() {
        val result = ListFormatPolicy.apply(
            listOf(para("a"), para("b")), setOf(0, 1),
            ListFormatPatch(kind = ListFormatKind.LEGAL, template = ListTemplate.LEGAL)
        )
        assertEquals(listOf("1.", "2."), result.map(::label))
        assertEquals(ListTemplate.LEGAL.id, info(result[0])!!.templateId)
        assertEquals(ListFormatKind.LEGAL, ListNumberingPolicy.kindOf(info(result[0])!!))
    }

    @Test
    fun `WF-F12 and WF-F10 start value and restart are one history-ready mutation`() {
        val list = ListFormatPolicy.apply(
            listOf(para("a"), para("b"), para("c")), setOf(0, 1, 2),
            ListFormatPatch(kind = ListFormatKind.NUMBERED, template = ListTemplate.NUMBERS)
        )
        val started = ListFormatPolicy.apply(
            list, setOf(0), ListFormatPatch(startValue = 7, restart = true)
        )
        assertEquals(listOf("7.", "8.", "9."), started.map(::label))
        val restarted = ListFormatPolicy.apply(started, setOf(1), ListFormatPatch(restart = true))
        assertEquals(listOf("7.", "1.", "2."), restarted.map(::label))
    }

    @Test
    fun `WF-F11 continue patch seeds a new list from an earlier one`() {
        val first = ListFormatPolicy.apply(
            listOf(para("a"), para("b")), setOf(0, 1),
            ListFormatPatch(kind = ListFormatKind.NUMBERED, template = ListTemplate.NUMBERS)
        )
        val firstId = info(first[0])!!.listId!!
        val withNew = first + para("c")
        val result = ListFormatPolicy.apply(
            withNew, setOf(2),
            ListFormatPatch(
                kind = ListFormatKind.NUMBERED,
                template = ListTemplate.NUMBERS,
                continueFromListId = firstId
            )
        )
        assertEquals(listOf("1.", "2.", "3."), result.map(::label))
        assertEquals(firstId, info(result[2])!!.continueFromListId)
        assertNotEquals(firstId, info(result[2])!!.listId)
    }

    @Test
    fun `WF-F16 promote and demote clamp to nine levels`() {
        val list = ListFormatPolicy.createList(listOf(para("a")), 0, ListFormatKind.NUMBERED)
        val promoted = ListFormatPolicy.shiftLevel(list, setOf(0), -1)
        assertEquals(0, info(promoted[0])!!.level)
        val demoted = ListFormatPolicy.shiftLevel(list, setOf(0), 20)
        assertEquals(8, info(demoted[0])!!.level)
    }

    @Test
    fun `WF-F15 indent patch updates paragraph indentation without changing spans`() {
        val list = ListFormatPolicy.createList(listOf(para(text = "a")), 0, ListFormatKind.NUMBERED)
        val result = ListFormatPolicy.apply(list, setOf(0), ListFormatPatch(indentDeltaPoints = 18f))
        assertTrue((info(result[0])!!.level == 0))
        assertEquals(1080, (result[0] as DocumentElement.Paragraph).style.indentation.left)
        assertEquals("a", TextSpanPolicy.text((result[0] as DocumentElement.Paragraph).spans))
    }

    @Test
    fun `WF-F14 checkbox patch toggles state without mutating text`() {
        val list = ListFormatPolicy.createList(listOf(para(text = "a")), 0, ListFormatKind.CHECKBOX)
        assertEquals("☐", label(list[0]))
        val checked = ListFormatPolicy.setChecked(list, setOf(0), true)
        assertEquals("☑", label(checked[0]))
        assertEquals("a", TextSpanPolicy.text((checked[0] as DocumentElement.Paragraph).spans))
    }

    @Test
    fun `WF-F17 removeListFormatting clears list state and keeps text`() {
        val list = ListFormatPolicy.createList(listOf(para(text = "a")), 0, ListFormatKind.NUMBERED)
        val result = ListFormatPolicy.removeListFormatting(
            list, setOf(0), ListFormatPatch(kind = ListFormatKind.NONE, indentPoints = 0f)
        )
        val paragraph = result[0] as DocumentElement.Paragraph
        assertNull(label(paragraph))
        assertNull(info(paragraph))
        assertNull(paragraph.style.indentation.left)
        assertEquals("a", TextSpanPolicy.text(paragraph.spans))
    }

    @Test
    fun `formatting two independent lists does not merge their identities`() {
        val first = ListFormatPolicy.createList(listOf(para("a")), 0, ListFormatKind.NUMBERED)
        val second = ListFormatPolicy.createList(listOf(para("b")), 0, ListFormatKind.NUMBERED)
        val combined = first + second
        val result = ListFormatPolicy.apply(combined, setOf(0, 1), ListFormatPatch(bulletFont = "Arial"))
        assertNotEquals(info(result[0])!!.listId, info(result[1])!!.listId)
        assertEquals("Arial", info(result[0])!!.bulletFont)
        assertEquals("Arial", info(result[1])!!.bulletFont)
    }
}
