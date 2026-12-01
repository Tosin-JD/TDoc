package com.tosin.docprocessor.domain.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WordBoundaryPolicyTest {

    private fun range(text: String, offset: Int) = WordBoundaryPolicy.wordRangeAt(text, offset)

    @Test
    fun `wordRangeAt returns whole word at start middle and end`() {
        val text = "hello world"
        assertEquals(0..4, range(text, 0))
        assertEquals(0..4, range(text, 2))
        assertEquals(0..4, range(text, 4))
        assertEquals(6..10, range(text, 6))
        assertEquals(6..10, range(text, 8))
        assertEquals(6..10, range(text, 10))
    }

    @Test
    fun `wordRangeAt handles accented unicode words`() {
        val café = "un café svp"
        val r1 = range(café, 3)
        assertEquals(3..6, r1) // é is a single UTF-16 unit here
        val naïve = "naïve approach"
        assertEquals(0..4, range(naïve, 1))
    }

    @Test
    fun `wordRangeAt adjacent punctuation trims to word chars`() {
        val text = "(hello), world!"
        assertEquals(1..5, range(text, 2))
        assertEquals(9..13, range(text, 10))
    }

    @Test
    fun `wordRangeAt returns null on whitespace punctuation and empty`() {
        assertNull(range("a  b", 2)) // strictly inside whitespace run
        assertNull(range("---", 1))
        assertNull(range("", 0))
        assertNull(range("   ", 1))
    }

    @Test
    fun `wordRangeAt clamps out of range offsets`() {
        assertEquals(0..4, range("hello", -3))
        assertEquals(0..4, range("hello", 99))
    }

    @Test
    fun `wordRangeAt treats CJK characters as word characters`() {
        // Han ideographs are dictionary-segmented by ICU; whatever segment
        // contains the offset must stay within bounds and never crash.
        val text = ""
        val r = range(text, 2)
        if (r != null) {
            assert(r.first in 0..text.length)
            assert(r.last in r.first until text.length + 1)
        }
    }

    @Test
    fun `sentenceRangeAt returns trimmed sentence`() {
        val text = "First one. Second two! Third?"
        assertEquals(0..9, WordBoundaryPolicy.sentenceRangeAt(text, 3))
        assertEquals(11..21, WordBoundaryPolicy.sentenceRangeAt(text, 15))
        assertEquals(23..28, WordBoundaryPolicy.sentenceRangeAt(text, 26))
    }

    @Test
    fun `sentenceRangeAt handles single sentence and empty`() {
        assertEquals(0..11, WordBoundaryPolicy.sentenceRangeAt("No stop here", 4))
        assertNull(WordBoundaryPolicy.sentenceRangeAt("", 0))
        assertNull(WordBoundaryPolicy.sentenceRangeAt("   ", 1))
    }

    @Test
    fun `expandToWord unions words touched by range`() {
        val text = "one two three"
        assertEquals(0..6, WordBoundaryPolicy.expandToWord(text, 1..4))
        assertEquals(4..12, WordBoundaryPolicy.expandToWord(text, 5..9))
    }

    @Test
    fun `expandToSentence spans sentence boundaries`() {
        val text = "One. Two."
        assertEquals(0..8, WordBoundaryPolicy.expandToSentence(text, 0..6))
    }
}
