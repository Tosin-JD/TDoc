package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.document.model.ParsedDocument
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FidelityContractTest {

    private fun docWith(blocks: List<BlockNode>) = ParsedDocument(blocks = blocks)

    private val para = BlockNode.Paragraph(inlines = listOf(InlineNode.Text("hi")))

    @Test
    fun `plain paragraph exports loss-free to docx`() {
        assertTrue(FidelityContract.detectLosses(docWith(listOf(para)), DocumentOutputTarget.DOCX).isEmpty())
    }

    @Test
    fun `plain text export reports formatting loss`() {
        val styled = BlockNode.Paragraph(
            inlines = listOf(
                InlineNode.Text("hi", style = com.tosin.docprocessor.domain.document.model.style.TextStyle(bold = true))
            )
        )
        val losses = FidelityContract.detectLosses(docWith(listOf(styled)), DocumentOutputTarget.TXT)
        assertTrue(losses.isNotEmpty())
    }

    @Test
    fun `tables are flagged for txt`() {
        val table = BlockNode.Table(rows = emptyList())
        val losses = FidelityContract.detectLosses(docWith(listOf(table)), DocumentOutputTarget.TXT)
        assertTrue(losses.any { it.contains("Tables") })
    }

    @Test
    fun `equations flagged for rtf`() {
        val eq = BlockNode.Equation(latex = "x^2")
        val losses = FidelityContract.detectLosses(docWith(listOf(eq)), DocumentOutputTarget.RTF)
        assertTrue(losses.isNotEmpty())
    }

    @Test
    fun `every target has a contract`() {
        DocumentOutputTarget.entries.forEach {
            assertTrue(FidelityContract.lossyFeatures(it).isNotEmpty() || it == DocumentOutputTarget.DOCX)
        }
    }
}
