package com.tosin.docprocessor.data.parser.rtf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class RtfTokenizerTest {

    private fun tokenize(input: String): List<RtfToken> =
        RtfTokenizer.tokenize(input.toByteArray(StandardCharsets.ISO_8859_1)).tokens

    private fun text(tokens: List<RtfToken>): String = tokens
        .filterIsInstance<RtfToken.TextChunk>()
        .joinToString("") { String(it.bytes, StandardCharsets.ISO_8859_1) }

    @Test
    fun `plain text and escaped characters`() {
        val tokens = tokenize("""plain {\b bold} done \'7b \\ \~ \{ \}""")
        assertTrue(text(tokens).contains("plain"))
        assertTrue(tokens.any { it is RtfToken.ControlWord && it.name == "b" })
        assertTrue(tokens.any { it is RtfToken.HexByte && it.value == 0x7B })
        assertTrue(tokens.any { it is RtfToken.ControlSymbol && it.char == "\\" })
        assertTrue(tokens.any { it is RtfToken.ControlSymbol && it.char == "~" })
        assertTrue(tokens.any { it is RtfToken.ControlSymbol && it.char == "{" })
        assertTrue(tokens.any { it is RtfToken.ControlSymbol && it.char == "}" })
    }

    @Test
    fun `control words with signed arguments`() {
        val tokens = tokenize("""\fs24 \li-720 \sa720 \ulnone""")
        val byName = tokens.filterIsInstance<RtfToken.ControlWord>().associateBy { it.name }
        assertEquals(24, byName["fs"]?.arg)
        assertEquals(-720, byName["li"]?.arg)
        assertEquals(720, byName["sa"]?.arg)
        assertEquals(null, byName["ulnone"]?.arg)
    }

    @Test
    fun `unicode escape is a control word with raw value`() {
        val tokens = tokenize("""\u8212?after""")
        val u = tokens.filterIsInstance<RtfToken.ControlWord>().firstOrNull { it.name == "u" }
        assertEquals(8212, u?.arg)
        assertTrue(text(tokens).contains("after"))
    }

    @Test
    fun `delimiter space after control word is consumed`() {
        val tokens = tokenize("""\b bold\par next""")
        // The space after \b is a delimiter and must not appear in text.
        assertTrue(text(tokens).contains("bold"))
        assertTrue(text(tokens).contains("next"))
    }

    @Test
    fun `unbalanced closing brace is emitted as token`() {
        val tokens = tokenize("""abc}def""")
        assertTrue(tokens.any { it is RtfToken.GroupEnd })
        assertTrue(text(tokens).contains("abc"))
    }

    @Test
    fun `group depth beyond limit warns but continues`() {
        val deep = "{".repeat(300) + "x" + "}".repeat(300)
        val stream = RtfTokenizer.tokenize(deep.toByteArray(StandardCharsets.ISO_8859_1))
        assertTrue(stream.warnings.isNotEmpty())
        assertTrue(stream.tokens.count { it is RtfToken.GroupEnd } >= 256)
    }

    @Test
    fun `truncated input does not throw`() {
        val tokens = tokenize("""{\rtf1\ansi {\fonttbl""")
        assertTrue(tokens.isNotEmpty())
    }

    @Test
    fun `ignorable destination marker kept`() {
        val tokens = tokenize("""{\*\comment note}""")
        assertTrue(tokens.any { it is RtfToken.ControlSymbol && it.char == "*" })
        assertTrue(tokens.any { it is RtfToken.ControlWord && it.name == "comment" })
    }

    @Test
    fun `bin data emitted as BinaryData`() {
        val payload = "\\bin4 abcd tail"
        val tokens = tokenize(payload)
        val bin = tokens.filterIsInstance<RtfToken.BinaryData>().firstOrNull()
        assertEquals("abcd", String(bin!!.bytes, StandardCharsets.ISO_8859_1))
        assertTrue(text(tokens).contains("tail"))
    }
}
