package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.style.HorizontalRuleStyle
import com.tosin.docprocessor.domain.document.model.style.RuleAnchor
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class HorizontalRulePolicyTest {

    private fun paragraph(text: String) = DocumentElement.Paragraph(
        spans = listOf(TextSpan(text))
    )

    @Test
    fun `inserts rule after target paragraph`() {
        val elements = listOf(paragraph("hello"), paragraph("world"))
        val next = HorizontalRulePolicy.insert(elements, 0)
        assertEquals(3, next.size)
        assertTrue(next[1] is DocumentElement.HorizontalRule)
    }

    @Test
    fun `caret mid paragraph splits then inserts rule`() {
        val elements = listOf(paragraph("hello world"))
        val next = HorizontalRulePolicy.insert(elements, 0, caretOffset = 5)
        assertEquals(3, next.size)
        assertTrue(next[1] is DocumentElement.HorizontalRule)
        assertEquals("hello", (next[0] as DocumentElement.Paragraph).spans.single().text)
        assertEquals(" world", (next[2] as DocumentElement.Paragraph).spans.single().text)
    }

    @Test
    fun `caret at boundaries does not split`() {
        val elements = listOf(paragraph("hello"))
        val atStart = HorizontalRulePolicy.insert(elements, 0, caretOffset = 0)
        val atEnd = HorizontalRulePolicy.insert(elements, 0, caretOffset = 5)
        assertEquals(2, atStart.size)
        assertEquals(2, atEnd.size)
        assertTrue(atStart[1] is DocumentElement.HorizontalRule)
        assertTrue(atEnd[1] is DocumentElement.HorizontalRule)
    }

    @Test
    fun `out of range index returns same list`() {
        val elements = listOf(paragraph("hello"))
        assertSame(elements, HorizontalRulePolicy.insert(elements, -1))
        assertSame(elements, HorizontalRulePolicy.insert(elements, 10))
        assertSame(
            emptyList<DocumentElement>(),
            HorizontalRulePolicy.insert(emptyList(), 0)
        )
    }

    @Test
    fun `custom style is carried onto the element`() {
        val elements = listOf(paragraph("hello"))
        val style = HorizontalRuleStyle(
            thicknessPoints = 2.0,
            widthFraction = 0.5,
            color = "#FF0000",
            anchor = RuleAnchor.CENTER
        )
        val next = HorizontalRulePolicy.insert(elements, 0, style = style)
        val rule = next[1] as DocumentElement.HorizontalRule
        assertEquals(style, rule.style)
    }
}
