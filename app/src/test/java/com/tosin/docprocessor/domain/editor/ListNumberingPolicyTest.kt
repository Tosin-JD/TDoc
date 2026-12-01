package com.tosin.docprocessor.domain.editor

import com.tosin.docprocessor.data.parser.internal.models.ListInfo
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.formatting.ListNumberFormat
import com.tosin.docprocessor.domain.model.DocumentElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * WF-F1–F5 and WF-F10–F13 coverage for the pure numbering projection.
 * Every assertion works on `listLabel`; text spans are never modified.
 */
class ListNumberingPolicyTest {

    private fun item(
        id: String,
        text: String,
        listId: String,
        level: Int = 0,
        format: String = "decimal",
        label: String? = "placeholder",
        levelText: String? = "%${level + 1}.",
        startOverride: Int? = null,
        restart: Boolean = false,
        continueFrom: String? = null,
        isLegal: Boolean = false,
        isCheckbox: Boolean = false,
        isChecked: Boolean = false
    ) = DocumentElement.Paragraph(
        id = id,
        spans = listOf(TextSpan(text)),
        listLabel = label,
        listInfo = ListInfo(
            level = level,
            format = format,
            levelText = levelText,
            startOverride = startOverride,
            listId = listId,
            isLegal = isLegal,
            isCheckbox = isCheckbox,
            isChecked = isChecked,
            restart = restart,
            continueFromListId = continueFrom
        )
    )

    private fun labels(elements: List<DocumentElement>) =
        ListNumberingPolicy.renderLabels(elements).map { (it as DocumentElement.Paragraph).listLabel }

    @Test
    fun `WF-F1 F2 sequential labels are derived per list identity`() {
        val elements = listOf(
            item("a", "one", "numbers"),
            item("b", "two", "numbers"),
            item("c", "other", "other"),
            item("d", "three", "numbers")
        )
        assertEquals(listOf("1.", "2.", "1.", "3."), labels(elements))
    }

    @Test
    fun `WF-F4 letter and roman formats are rendered from metadata`() {
        val elements = listOf(
            item("a", "one", "letters", format = "lowerLetter"),
            item("b", "two", "letters", format = "lowerLetter"),
            item("c", "three", "letters", format = "lowerLetter")
        )
        assertEquals(listOf("a.", "b.", "c."), labels(elements))

        val roman = listOf(
            item("r1", "one", "roman", format = "upperRoman"),
            item("r2", "two", "roman", format = "upperRoman")
        )
        assertEquals(listOf("I.", "II."), labels(roman))
        assertEquals("01", ListNumberingPolicy.formatNumber(1, ListNumberFormat.DECIMAL_ZERO))
        assertEquals("first", ListNumberingPolicy.formatNumber(1, ListNumberFormat.ORDINAL_TEXT))
        assertEquals("twenty-first", ListNumberingPolicy.formatNumber(21, ListNumberFormat.ORDINAL_TEXT))
    }

    @Test
    fun `WF-F5 start override and restart reset the counter`() {
        val elements = listOf(
            item("a", "one", "list", startOverride = 5),
            item("b", "two", "list"),
            item("c", "three", "list", restart = true),
            item("d", "four", "list")
        )
        assertEquals(listOf("5.", "6.", "1.", "2."), labels(elements))
    }

    @Test
    fun `WF-F11 continuation seeds once from the previous list`() {
        val elements = listOf(
            item("a", "one", "first"),
            item("b", "two", "first"),
            item("c", "three", "second", continueFrom = "first"),
            item("d", "four", "second", continueFrom = "first")
        )
        assertEquals(listOf("1.", "2.", "3.", "4."), labels(elements))
        assertEquals(2, ListNumberingPolicy.lastValue(elements, "first", 0))
    }

    @Test
    fun `WF-F13 legal labels substitute every level placeholder`() {
        val elements = listOf(
            item("a", "one", "legal", isLegal = true),
            item("b", "child", "legal", level = 1, isLegal = true),
            item("c", "child2", "legal", level = 1, isLegal = true),
            item("d", "two", "legal", isLegal = true),
            item("e", "child", "legal", level = 1, isLegal = true)
        )
        assertEquals(
            listOf("1.", "1.1.", "1.2.", "2.", "2.1."),
            labels(elements)
        )
    }

    @Test
    fun `WF-F14 checkbox labels reflect checked state without touching text`() {
        val elements = listOf(
            item("a", "todo", "checks", isCheckbox = true),
            item("b", "done", "checks", isCheckbox = true, isChecked = true)
        )
        val rendered = ListNumberingPolicy.renderLabels(elements)
        assertEquals(listOf("☐", "☑"), rendered.map { (it as DocumentElement.Paragraph).listLabel })
        assertEquals("todo", TextSpanPolicy.text((rendered[0] as DocumentElement.Paragraph).spans))
    }

    @Test
    fun `WF-F3 nested counters restart under a new parent`() {
        val elements = listOf(
            item("a", "parent", "tree"),
            item("b", "child", "tree", level = 1, format = "lowerLetter", levelText = "%2."),
            item("c", "parent", "tree"),
            item("d", "child", "tree", level = 1, format = "lowerLetter", levelText = "%2.")
        )
        assertEquals(listOf("1.", "a.", "2.", "a."), labels(elements))
    }

    @Test
    fun `WF-F1 continuation fragments keep a null label and do not advance counters`() {
        val elements = listOf(
            item("a", "one", "list"),
            item("fragment", "continued", "list", label = null)
        )
        val rendered = ListNumberingPolicy.renderLabels(elements)
        assertEquals("1.", (rendered[0] as DocumentElement.Paragraph).listLabel)
        assertNull((rendered[1] as DocumentElement.Paragraph).listLabel)
    }
}
