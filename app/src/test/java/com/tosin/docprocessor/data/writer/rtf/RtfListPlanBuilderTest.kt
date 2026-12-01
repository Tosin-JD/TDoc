package com.tosin.docprocessor.data.writer.rtf

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ListMarker
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import com.tosin.docprocessor.domain.document.model.style.ListKind
import com.tosin.docprocessor.domain.document.model.style.ListLevel
import com.tosin.docprocessor.domain.document.model.style.ListStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Pins identity grouping and the ASCII-only literal approximations. */
class RtfListPlanBuilderTest {

    private val builder = RtfListPlanBuilder()

    private fun marker(
        numId: String? = "nums",
        format: String? = null,
        suffix: String = ".",
        startOverride: Int? = null,
        text: String? = null
    ) = ListMarker(
        text = text,
        level = 0,
        ordered = true,
        numId = numId,
        format = format,
        suffix = suffix,
        startOverride = startOverride
    )

    private fun item(marker: ListMarker?, text: String = "x") = BlockNode.ListItem(
        blocks = listOf(BlockNode.Paragraph(listOf(InlineNode.Text(text)))),
        marker = marker
    )

    private fun list(vararg items: BlockNode.ListItem, style: ListStyle = ListStyle()) =
        BlockNode.ListBlock(kind = ListKind.ORDERED, style = style, items = items.toList())

    @Test
    fun `data-equal markers stay distinct by identity`() {
        val first = marker()
        val second = marker()
        assertEquals(first, second)

        val plan = builder.build(ParsedDocument(blocks = listOf(list(item(first), item(second)))))

        assertEquals(2, plan.literals.size)
        assertEquals("1.", plan.literals[first])
        assertEquals("2.", plan.literals[second])
    }

    @Test
    fun `authored marker text is used verbatim`() {
        val authored = marker(text = "7.")
        val literal = builder.build(ParsedDocument(blocks = listOf(list(item(authored)))))

        assertEquals(1, literal.literals.size)
        assertEquals("7.", literal.literals[authored])
    }

    @Test
    fun `alpha and roman literals stay ASCII only`() {
        val alpha = marker(numId = "alpha", format = "lowerLetter", suffix = ")", startOverride = 27)
        val roman = marker(numId = "roman", format = "upperRoman", startOverride = 4000)

        val plan = builder.build(ParsedDocument(blocks = listOf(list(item(alpha), item(roman)))))

        assertEquals("aa)", plan.literals[alpha])
        assertEquals("MMMCMXCIX.", plan.literals[roman])
    }

    @Test
    fun `unmarked list items get a synthesized marker`() {
        val bare = item(null)
        val style = ListStyle(
            styleId = "bullets",
            levels = mapOf(0 to ListLevel(level = 1, bulletChar = "•"))
        )

        val plan = builder.build(ParsedDocument(blocks = listOf(list(bare, style = style))))

        val synthesized = plan.synthesized[bare]
        assertNotNull(synthesized)
        assertEquals("bullets", synthesized!!.numId)
        assertEquals("•", plan.literals[synthesized])
    }
}
