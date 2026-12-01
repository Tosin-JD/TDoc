package com.tosin.docprocessor.data.parser.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class PlainTextDecoderTest {

    private fun decode(bytes: ByteArray) = PlainTextDecoder.decode(bytes)

    // region basic encodings

    @Test
    fun `utf-8 plain text decodes without warnings`() {
        val result = decode("héllo wörld".toByteArray(Charsets.UTF_8))
        assertEquals("héllo wörld", result.text)
        assertEquals("UTF-8", result.charset)
        assertTrue(result.warnings.isEmpty())
        assertFalse(result.looksBinary)
    }

    @Test
    fun `utf-8 bom is stripped`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "hello".toByteArray(Charsets.UTF_8)
        val result = decode(bytes)
        assertEquals("hello", result.text)
        assertEquals("UTF-8", result.charset)
    }

    @Test
    fun `utf-16le and be bom decode non-ascii text`() {
        val text = "héllo wörld — "
        val le = decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            text.toByteArray(Charset.forName("UTF-16LE")))
        assertEquals(text, le.text)
        assertEquals("UTF-16LE", le.charset)

        val be = decode(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) +
            text.toByteArray(Charset.forName("UTF-16BE")))
        assertEquals(text, be.text)
        assertEquals("UTF-16BE", be.charset)
    }

    @Test
    fun `utf-16 surrogate pairs decode correctly`() {
        val text = "emoji \uD83D\uDE00 end"
        val result = decode(
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
                text.toByteArray(Charset.forName("UTF-16LE"))
        )
        assertEquals(text, result.text)
    }

    @Test
    fun `utf-32 bom decodes`() {
        val text = "hi →"
        val leBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0x00, 0x00) +
            text.codePoints().toArray().flatMap { cp ->
                listOf(
                    (cp and 0xFF).toByte(),
                    ((cp shr 8) and 0xFF).toByte(),
                    ((cp shr 16) and 0xFF).toByte(),
                    ((cp shr 24) and 0xFF).toByte()
                )
            }.toByteArray()
        val result = decode(leBytes)
        assertEquals(text, result.text)
        assertEquals("UTF-32LE", result.charset)
    }

    @Test
    fun `utf-16 without bom is detected by nul heuristic`() {
        val text = "hello world, this is plain ascii text"
        val le = decode(text.toByteArray(Charset.forName("UTF-16LE")))
        assertEquals(text, le.text)
        assertEquals("UTF-16LE", le.charset)

        val be = decode(text.toByteArray(Charset.forName("UTF-16BE")))
        assertEquals(text, be.text)
        assertEquals("UTF-16BE", be.charset)
    }

    @Test
    fun `utf-8 with non-ascii content is not mistaken for utf-16`() {
        // Multi-byte UTF-8 has few NULs; must not trigger the UTF-16 heuristic.
        val text = "のテキストです。".repeat(10)
        val result = decode(text.toByteArray(Charsets.UTF_8))
        assertEquals(text, result.text)
        assertEquals("UTF-8", result.charset)
    }

    // endregion

    // region fallbacks

    @Test
    fun `invalid utf-8 falls back to windows-1252 with warning`() {
        // 0xE9 alone is 'é' in cp1252 but invalid UTF-8.
        val bytes = byteArrayOf('c'.code.toByte(), 'a'.code.toByte(), 'f'.code.toByte(), 0xE9.toByte())
        val result = decode(bytes)
        assertEquals("caf\u00E9", result.text)
        assertEquals("windows-1252", result.charset)
        assertTrue(result.warnings.any { it.contains("Windows-1252") })
    }

    @Test
    fun `cp1252 smart quotes and dashes decode`() {
        val bytes = "“quote” — dash".toByteArray(Charset.forName("windows-1252"))
        val result = decode(bytes)
        assertEquals("“quote” — dash", result.text)
        assertEquals("windows-1252", result.charset)
    }

    @Test
    fun `empty input decodes to empty utf-8`() {
        val result = decode(ByteArray(0))
        assertEquals("", result.text)
        assertEquals("UTF-8", result.charset)
        assertFalse(result.looksBinary)
    }

    // endregion

    // region binary detection

    @Test
    fun `binary bytes renamed txt are flagged as binary-looking`() {
        // PNG signature + IHDR-ish payload: invalid UTF-8, decodes to control soup.
        val bytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01
        ) + ByteArray(256) { (it * 13 % 256).toByte() }
        val result = decode(bytes)
        assertTrue(result.looksBinary)
    }

    @Test
    fun `decoded control characters trip looksBinary`() {
        // 0x01-0x08 repeated: valid single-byte text shape but mostly controls.
        val bytes = ByteArray(100) { 0x01.toByte() }
        val result = decode(bytes)
        assertTrue(result.looksBinary)
    }

    // endregion

    // region newline preservation

    @Test
    fun `decoder preserves raw newlines for the parser to split`() {
        val text = "a\r\nb\rc\nd"
        val result = decode(text.toByteArray(Charsets.UTF_8))
        assertEquals(text, result.text)
    }

    // endregion
}
