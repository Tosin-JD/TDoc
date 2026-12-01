package com.tosin.docprocessor.domain.pagination

import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Test

/** JVM tests for the pure styled-run split used by paragraph fragmentation. */
class TextSpanSplitPolicyTest {

    @Test
    fun `split preserves styling and offsets across span boundaries`() {
        val spans = listOf(
            TextSpan("hello ", isBold = true),
            TextSpan("world", isItalic = true),
            TextSpan("!", isUnderline = true)
        )
        val (first, second) = TextSpanSplitPolicy.split(spans, 8)

        assertEquals(listOf("hello ", "wo"), first.map { it.text })
        assertEquals(listOf("rld", "!"), second.map { it.text })
        assertEquals(true, first[0].isBold)
        assertEquals(true, first[1].isItalic)
        assertEquals(true, second[0].isItalic)
        assertEquals(true, second[1].isUnderline)
    }

    @Test
    fun `split at zero puts everything in the second fragment`() {
        val spans = listOf(TextSpan("abc"), TextSpan("def"))
        val (first, second) = TextSpanSplitPolicy.split(spans, 0)

        assertEquals(emptyList<TextSpan>(), first)
        assertEquals(spans, second)
    }

    @Test
    fun `split past the end puts everything in the first fragment`() {
        val spans = listOf(TextSpan("abc"), TextSpan("def"))
        val (first, second) = TextSpanSplitPolicy.split(spans, 99)

        assertEquals(spans, first)
        assertEquals(emptyList<TextSpan>(), second)
    }

    @Test
    fun `split at a span boundary keeps runs whole`() {
        val spans = listOf(TextSpan("abc"), TextSpan("def"))
        val (first, second) = TextSpanSplitPolicy.split(spans, 3)

        assertEquals(listOf("abc"), first.map { it.text })
        assertEquals(listOf("def"), second.map { it.text })
    }
}
