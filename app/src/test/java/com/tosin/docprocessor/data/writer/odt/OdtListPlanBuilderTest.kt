package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Derivation of ODT list styles from authored list markers. */
class OdtListPlanBuilderTest {

    private val builder = OdtListPlanBuilder()

    private fun marker(
        numId: String,
        isCheckbox: Boolean = false,
        isChecked: Boolean = false,
        isLegal: Boolean = false,
        levelText: String? = "%1."
    ) = ListMarker(
        text = null,
        level = 0,
        ordered = true,
        numId = numId,
        isCheckbox = isCheckbox,
        isChecked = isChecked,
        isLegal = isLegal,
        levelText = levelText
    )

    private fun listBlock(marker: ListMarker, text: String) = BlockNode.ListBlock(
        kind = ListKind.ORDERED,
        items = listOf(
            BlockNode.ListItem(
                blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(text)))),
                marker = marker
            )
        )
    )

    @Test
    fun `checkbox variants of one numId stay distinct`() {
        val checked = marker("checks", isCheckbox = true, isChecked = true)
        val unchecked = marker("checks", isCheckbox = true, isChecked = false)
        val plan = builder.build(
            ParsedDocument(blocks = listOf(listBlock(checked, "done"), listBlock(unchecked, "todo")))
        )

        assertEquals(2, plan.styles.size)
        assertNotEquals(plan.styleOf(checked), plan.styleOf(unchecked))
        assertTrue(
            plan.styles.values.any { style ->
                style.levels.any { it.bulletChar == "☑" }
            }
        )
        assertTrue(
            plan.styles.values.any { style ->
                style.levels.any { it.bulletChar == "☐" }
            }
        )
    }

    @Test
    fun `legal markers synthesize ancestor placeholders`() {
        val plan = builder.build(
            ParsedDocument(blocks = listOf(listBlock(marker("legal", isLegal = true), "item")))
        )
        val firstLevel = plan.styles.values.single().levels.first()

        assertEquals("%1.%2.", firstLevel.prefix)
        assertEquals("", firstLevel.suffix)
    }

    @Test
    fun `items without a marker get a synthesized marker`() {
        val item = BlockNode.ListItem(
            blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("plain"))))
        )
        val list = BlockNode.ListBlock(
            kind = ListKind.UNORDERED,
            style = ListStyle(
                styleId = "bullets",
                levels = mapOf(0 to ListLevel(level = 1, bulletChar = "•"))
            ),
            items = listOf(item)
        )
        val plan = builder.build(ParsedDocument(blocks = listOf(list)))

        assertNotNull(plan.synthesized[item])
        assertEquals("bullets", plan.synthesized[item]?.numId)
        assertEquals("•", plan.synthesized[item]?.levelText)
        assertTrue(plan.styles.isNotEmpty())
    }
}
