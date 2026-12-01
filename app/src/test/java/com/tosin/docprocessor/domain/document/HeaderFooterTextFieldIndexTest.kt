package com.tosin.docprocessor.domain.document

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.BlockNode
import com.tosin.docprocessor.domain.document.model.HeaderFooterFieldKind
import com.tosin.docprocessor.domain.document.model.InlineNode
import com.tosin.docprocessor.domain.editor.HeaderFooterFieldInsertionPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM tests for header/footer field text indexing: flattened story text,
 * field occurrence offsets, cached-field projection and field insertion.
 */
class HeaderFooterTextFieldIndexTest {

    private fun paragraph(text: String) = BlockNode.Paragraph(
        inlines = listOf(InlineNode.Text(text))
    )

    private fun pageField(kind: String, cached: String) = InlineNode.Field(
        kind = kind,
        instruction = kind,
        result = listOf(InlineNode.Text(cached)),
        isSimple = true
    )

    @Test
    fun `field occurrences record offsets into flattened story text`() {
        val blocks = listOf(
            BlockNode.Paragraph(
                inlines = listOf(
                    InlineNode.Text("Page "),
                    pageField("PAGE", "1"),
                    InlineNode.Text(" of "),
                    pageField("NUMPAGES", "3")
                )
            )
        )
        val occurrences = HeaderFooterFieldsPolicy.occurrencesOf(blocks)
        assertEquals(2, occurrences.size)
        assertEquals(HeaderFooterFieldKind.PAGE, occurrences[0].kind)
        assertEquals(5, occurrences[0].startOffset)
        assertEquals(6, occurrences[0].endOffset)
        assertEquals("Page 1 of 3", HeaderFooterFieldsPolicy.storyText(blocks))
    }

    @Test
    fun `evaluateBlocks substitutes per-page field values`() {
        val blocks = listOf(
            BlockNode.Paragraph(
                inlines = listOf(
                    InlineNode.Text("Page "),
                    pageField("PAGE", "1"),
                    InlineNode.Text(" of "),
                    pageField("NUMPAGES", "?")
                )
            )
        )
        val context = FieldEvaluator.FieldContext(pageNumber = 7, pageCount = 12)
        val evaluated = HeaderFooterFieldsPolicy.evaluateBlocks(blocks, context)
        val text = HeaderFooterFieldsPolicy.storyText(evaluated)
        assertEquals("Page 7 of 12", text)
    }

    @Test
    fun `withCachedFields keeps field text inline for flat spans`() {
        val blocks = listOf(
            BlockNode.Paragraph(
                inlines = listOf(InlineNode.Text("p."), pageField("PAGE", "4"))
            )
        )
        val flat = HeaderFooterFieldsPolicy.withCachedFields(blocks)
        val text = (flat[0] as BlockNode.Paragraph).inlines
            .filterIsInstance<InlineNode.Text>().joinToString("") { it.text }
        assertEquals("p.4", text)
    }

    @Test
    fun `insertFieldIntoBlocks embeds a real field node`() {
        val blocks = listOf(paragraph("Hello"))
        val (updated, caret) = HeaderFooterFieldInsertionPolicy.insertFieldIntoBlocks(
            blocks, offset = 5, HeaderFooterFieldInsertionPolicy.PageFieldKind.PAGE
        )
        val para = updated[0] as BlockNode.Paragraph
        val field = para.inlines.filterIsInstance<InlineNode.Field>().single()
        assertEquals("PAGE", field.kind)
        assertEquals(6, caret)
        assertEquals("Hello1", HeaderFooterFieldsPolicy.storyText(updated))
    }

    @Test
    fun `spansToBlocks preserves text for field insertion`() {
        val blocks = HeaderFooterFieldInsertionPolicy.spansToBlocks(
            listOf(TextSpan("A"), TextSpan("B", isBold = true))
        )
        val text = HeaderFooterFieldsPolicy.storyText(blocks)
        assertEquals("AB", text)
    }
}
