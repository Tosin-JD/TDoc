package com.tosin.docprocessor.ui.editor.renderer

import androidx.compose.ui.text.AnnotatedString
import com.tosin.docprocessor.data.parser.internal.models.TextSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hidden-run offset alignment for [AnnotatedStringMappers.toTextSpans]
 * (TODO6 RC-g / WF-D16): the editable field only contains visible text, so
 * edit offsets must be translated before touching the model spans.
 */
class AnnotatedStringMappersHiddenTextTest {

    private fun text(spans: List<TextSpan>): String = spans.joinToString("") { it.text }

    @Test
    fun `hidden runs stay aligned when showHiddenText is false`() {
        val source = listOf(
            TextSpan("AB"),
            TextSpan("HID", isHidden = true),
            TextSpan("CD")
        )
        // Field shows "ABCD"; user types "x" at visible offset 2.
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("ABxCD"), source, showHiddenText = false
        )
        // Full model text keeps the hidden run; "x" joins the preceding run.
        assertEquals("ABxHIDCD", text(result))
        val hidden = result.first { it.text == "HID" }
        assertTrue(hidden.isHidden)
        assertFalse(result.first { it.text.contains('x') }.isHidden)
    }

    @Test
    fun `deletion spanning a hidden run removes the hidden text too`() {
        val source = listOf(
            TextSpan("AB"),
            TextSpan("HID", isHidden = true),
            TextSpan("CD")
        )
        // User deletes visible "BC" -> field text "AD".
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("AD"), source, showHiddenText = false
        )
        assertEquals("AD", text(result))
        assertTrue(result.none { it.isHidden })
    }

    @Test
    fun `hidden runs are editable as ordinary text when shown`() {
        val source = listOf(TextSpan("AB"), TextSpan("HID", isHidden = true))
        val result = AnnotatedStringMappers.toTextSpans(
            AnnotatedString("ABHID!"), source, showHiddenText = true
        )
        assertEquals("ABHID!", text(result))
        // "!" is typed at the end -> inherits the last (hidden) run's style.
        val bang = result.last()
        assertTrue(bang.isHidden)
    }
}
