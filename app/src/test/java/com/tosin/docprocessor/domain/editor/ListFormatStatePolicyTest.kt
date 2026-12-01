package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.ListFormatKind
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.formatting.ListTemplate
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-F6–F17 coverage for the read-only UI projection of list state. */
class ListFormatStatePolicyTest {

    private fun para(info: ListInfo? = null) = DocumentElement.Paragraph(
        id = info?.listId ?: "plain",
        spans = listOf(TextSpan("text")),
        listLabel = if (info == null) null else "marker",
        listInfo = info
    )

    @Test
    fun `empty and non-list selections return an inactive state`() {
        assertEquals(ListFormatState(), ListFormatStatePolicy.effective(listOf(para()), emptySet()))
        assertEquals(
            ListFormatState(hasSelection = true),
            ListFormatStatePolicy.effective(listOf(para()), setOf(0))
        )
    }

    @Test
    fun `a single list caret reports its effective format`() {
        val info = ListInfo(
            level = 1,
            format = "lowerRoman",
            levelText = "ii.",
            bulletFont = "Symbol",
            bulletSizePoints = 12f,
            listId = "list",
            templateId = ListTemplate.NUMBERS.id,
            startOverride = 4
        )
        val state = ListFormatStatePolicy.effective(listOf(para(info)), setOf(0))
        assertTrue(state.isList)
        assertEquals(ListFormatKind.NUMBERED, state.kind)
        assertEquals(1, state.level)
        assertEquals(ListNumberFormat.LOWER_ROMAN, state.numberFormat)
        assertEquals("Symbol", state.bulletFont)
        assertEquals(12f, state.bulletSizePoints)
        assertEquals(4, state.startValue)
        assertEquals(ListTemplate.NUMBERS.id, state.templateId)
        assertFalse(state.isMixed)
        assertFalse(state.hasSelection)
    }

    @Test
    fun `bullets expose the authored glyph font and size`() {
        val info = ListInfo(
            level = 0,
            format = "bullet",
            levelText = "▪",
            bulletFont = "Wingdings",
            bulletSizePoints = 16f,
            listId = "bullets"
        )
        val state = ListFormatStatePolicy.effective(listOf(para(info)), setOf(0))
        assertEquals(ListFormatKind.BULLET, state.kind)
        assertEquals("▪", state.bulletChar)
        assertEquals("Wingdings", state.bulletFont)
        assertEquals(16f, state.bulletSizePoints)
    }

    @Test
    fun `checkbox and legal metadata are surfaced to the sheet`() {
        val checkbox = ListFormatStatePolicy.effective(
            listOf(para(ListInfo(listId = "checks", isCheckbox = true, isChecked = true))), setOf(0)
        )
        assertEquals(ListFormatKind.CHECKBOX, checkbox.kind)
        assertTrue(checkbox.isCheckbox)
        assertTrue(checkbox.isChecked)

        val legal = ListFormatStatePolicy.effective(
            listOf(para(ListInfo(listId = "legal", format = "decimal", isLegal = true))), setOf(0)
        )
        assertEquals(ListFormatKind.LEGAL, legal.kind)
        assertTrue(legal.isLegal)
    }

    @Test
    fun `mixed kinds levels and list non-list selections are flagged`() {
        val elements = listOf(
            para(ListInfo(listId = "a", format = "decimal")),
            para(ListInfo(listId = "b", format = "bullet", level = 1)),
            para()
        )
        val mixed = ListFormatStatePolicy.effective(elements, setOf(0, 1))
        assertTrue(mixed.isMixed)
        assertNull(mixed.kind)
        assertNull(mixed.level)
        assertTrue(mixed.hasSelection)

        val withPlain = ListFormatStatePolicy.effective(elements, setOf(0, 2))
        assertTrue(withPlain.isMixed)
        assertTrue(withPlain.hasSelection)
    }

    @Test
    fun `uniform values across a multi-paragraph selection remain concrete`() {
        val elements = listOf(
            para(ListInfo(listId = "a", format = "decimal", level = 0)),
            para(ListInfo(listId = "a", format = "decimal", level = 0))
        )
        val state = ListFormatStatePolicy.effective(elements, setOf(0, 1))
        assertFalse(state.isMixed)
        assertEquals(ListFormatKind.NUMBERED, state.kind)
        assertEquals(0, state.level)
        assertTrue(state.hasSelection)
    }
}
