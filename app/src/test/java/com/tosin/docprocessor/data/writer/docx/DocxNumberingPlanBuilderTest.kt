package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxNumberingPlanBuilderTest {

    @Test
    fun `equal markers from different lists stay distinct`() {
        val first = marker()
        val second = marker()
        val document = ParsedDocument(blocks = listOf(listBlock(first), listBlock(second)))

        val plan = DocxNumberingPlanBuilder().build(document)

        assertEquals(2, plan.nums.size)
        assertNotEquals(plan.numIdsByMarker[first], plan.numIdsByMarker[second])
        assertTrue(plan.numIdsByMarker[first]!!.startsWith("auto:list:"))
    }

    @Test
    fun `checked state lives in the level glyph not the numId`() {
        val checked = marker(numId = "check-list", levelText = "☑", isCheckbox = true, isChecked = true)
        val unchecked = marker(numId = "check-unchecked", levelText = "☐", isCheckbox = true)
        val document = ParsedDocument(blocks = listOf(listBlock(checked), listBlock(unchecked)))

        val plan = DocxNumberingPlanBuilder().build(document)

        assertEquals("check-list", plan.numIdsByMarker[checked])
        assertEquals("check-unchecked", plan.numIdsByMarker[unchecked])
        val checkedNum = plan.nums.first { it.id == "check-list" }
        val uncheckedNum = plan.nums.first { it.id == "check-unchecked" }
        assertTrue(plan.abstracts.first { it.id == checkedNum.abstractId }.levels.any {
            it.format == "bullet" && it.levelText == "☑"
        })
        assertTrue(plan.abstracts.first { it.id == uncheckedNum.abstractId }.levels.any {
            it.format == "bullet" && it.levelText == "☐"
        })
    }

    @Test
    fun `authored numId wins over the deterministic fallback`() {
        val authored = marker(numId = "authored", format = "lowerRoman", levelText = "%1.")
        val fallback = marker(format = "lowerRoman", levelText = "%1.")
        val document = ParsedDocument(blocks = listOf(listBlock(authored), listBlock(fallback)))

        val plan = DocxNumberingPlanBuilder().build(document)

        assertEquals("authored", plan.numIdsByMarker[authored])
        assertTrue(plan.numIdsByMarker[fallback]!!.startsWith("auto:list:"))
    }

    @Test
    fun `synthesized legacy marker carries the authored style id`() {
        val item = BlockNode.ListItem(blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("a")))))
        val list = BlockNode.ListBlock(
            kind = ListKind.ORDERED,
            style = ListStyle(styleId = "synth-id"),
            items = listOf(item)
        )

        val plan = DocxNumberingPlanBuilder().build(ParsedDocument(blocks = listOf(list)))

        val synthesized = plan.synthesized[item]!!
        assertEquals("synth-id", synthesized.numId)
        assertEquals("synth-id", plan.numIdsByMarker[synthesized])
    }

    private fun marker(
        numId: String? = null,
        format: String = "bullet",
        levelText: String? = null,
        isCheckbox: Boolean = false,
        isChecked: Boolean = false
    ) = ListMarker(
        text = levelText,
        level = 0,
        ordered = format != "bullet",
        numId = numId,
        format = format,
        levelText = levelText,
        isCheckbox = isCheckbox,
        isChecked = isChecked
    )

    private fun listBlock(marker: ListMarker) = BlockNode.ListBlock(
        kind = if (marker.ordered) ListKind.ORDERED else ListKind.UNORDERED,
        items = listOf(
            BlockNode.ListItem(
                blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text("item")))),
                marker = marker
            )
        )
    )
}
