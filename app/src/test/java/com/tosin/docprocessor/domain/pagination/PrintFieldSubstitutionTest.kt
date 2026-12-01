package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import com.tosin.docprocessor.domain.document.model.InlineNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM tests for cached-value-only field rewriting in the print pass. */
class PrintFieldSubstitutionTest {

    private fun pageField(cached: String) = InlineNode.Field(
        kind = "PAGE",
        instruction = "PAGE",
        result = listOf(InlineNode.Text(cached)),
        isSimple = true
    )

    @Test
    fun `spans without fields are left alone`() {
        assertNull(PrintFieldSubstitution.bodySpans(listOf(TextSpan("plain text"))) {
            listOf(InlineNode.Text("unused"))
        })
    }

    @Test
    fun `only cached field spans are rewritten`() {
        val field = pageField("1")
        val spans = listOf(
            TextSpan("cached: "),
            TextSpan("1", richInline = field),
            TextSpan("static", richInline = field)
        )
        val result = PrintFieldSubstitution.bodySpans(spans) {
            listOf(InlineNode.Text("7"))
        }

        assertNotNull(result)
        val (rewritten, changed) = result!!
        assertTrue(changed)
        assertEquals("cached: ", rewritten[0].text)
        assertEquals("7", rewritten[1].text)
        assertEquals("static", rewritten[2].text)
    }

    @Test
    fun `empty cached result falls back to the field instruction`() {
        val field = InlineNode.Field(kind = "PAGE", instruction = "PAGE", result = emptyList())
        val spans = listOf(TextSpan("PAGE", richInline = field))
        val result = PrintFieldSubstitution.bodySpans(spans) {
            listOf(InlineNode.Text("3"))
        }

        assertNotNull(result)
        val (rewritten, changed) = result!!
        assertTrue(changed)
        assertEquals("3", rewritten[0].text)
    }

    @Test
    fun `unchanged field text is not reported as a change`() {
        val field = pageField("1")
        val spans = listOf(TextSpan("1", richInline = field))
        val result = PrintFieldSubstitution.bodySpans(spans) {
            listOf(InlineNode.Text("1"))
        }

        assertNotNull(result)
        assertFalse(result!!.second)
        assertEquals("1", result.first[0].text)
    }
}
