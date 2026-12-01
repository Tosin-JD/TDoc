package com.tosin.docprocessor.data.parser.common

import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.style.ParagraphStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-L11: caption attachment for figures, tables and equations. */
class CaptionAttacherTest {

    private fun captionPara(text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text)),
        style = ParagraphStyle(styleId = "Caption")
    )

    private fun bodyPara(text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text))
    )

    @Test
    fun `caption paragraph attaches to preceding figure`() {
        val figure = BlockNode.Figure()
        val result = CaptionAttacher.attach(listOf(figure, captionPara("Figure 1: A cat")))
        assertEquals(1, result.size)
        assertEquals(
            "Figure 1: A cat",
            (result[0] as BlockNode.Figure).caption
                .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
    }

    @Test
    fun `caption paragraph attaches to preceding table`() {
        val table = BlockNode.Table(rows = emptyList())
        val result = CaptionAttacher.attach(listOf(table, captionPara("Table 1: Data")))
        assertEquals(1, result.size)
        assertEquals(
            "Table 1: Data",
            (result[0] as BlockNode.Table).caption
                .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
    }

    @Test
    fun `caption paragraph attaches to preceding equation`() {
        val equation = BlockNode.Equation(linear = "x^2")
        val result = CaptionAttacher.attach(listOf(equation, captionPara("Equation 1: Pythagoras")))
        assertEquals(1, result.size)
        assertEquals(
            "Equation 1: Pythagoras",
            (result[0] as BlockNode.Equation).caption
                .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        )
    }

    @Test
    fun `non-caption paragraph stays in flow`() {
        val table = BlockNode.Table(rows = emptyList())
        val result = CaptionAttacher.attach(listOf(table, bodyPara("plain text")))
        assertEquals(2, result.size)
        assertTrue((result[0] as BlockNode.Table).caption.isEmpty())
    }

    @Test
    fun `caption after non-captionable block stays in flow`() {
        val result = CaptionAttacher.attach(listOf(bodyPara("intro"), captionPara("Caption text")))
        assertEquals(2, result.size)
    }
}
