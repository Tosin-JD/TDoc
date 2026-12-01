package com.tosin.docprocessor.domain.document

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-L1: shared field-instruction parsing into kind + arguments. */
class FieldInstructionParserTest {

    @Test
    fun `plain kind with no arguments`() {
        val parsed = FieldInstructionParser.parse("PAGE")
        assertEquals("PAGE", parsed.kind)
        assertTrue(parsed.arguments.isEmpty())
    }

    @Test
    fun `toc switches map to arguments`() {
        val parsed = FieldInstructionParser.parse("""TOC \o "1-3" \h \z \u""")
        assertEquals("TOC", parsed.kind)
        assertEquals("1-3", parsed.arguments["o"])
        assertEquals("true", parsed.arguments["h"])
        assertEquals("true", parsed.arguments["z"])
        assertEquals("true", parsed.arguments["u"])
    }

    @Test
    fun `date format switch is captured`() {
        val parsed = FieldInstructionParser.parse("""DATE \@ "yyyy-MM-dd"""")
        assertEquals("DATE", parsed.kind)
        assertEquals("yyyy-MM-dd", parsed.arguments["@"])
    }

    @Test
    fun `styleref quoted positional becomes arg0`() {
        val parsed = FieldInstructionParser.parse("""STYLEREF "Heading 1"""")
        assertEquals("STYLEREF", parsed.kind)
        assertEquals("Heading 1", parsed.arguments["arg0"])
    }

    @Test
    fun `mergefield name becomes arg0`() {
        val parsed = FieldInstructionParser.parse("MERGEFIELD FirstName")
        assertEquals("MERGEFIELD", parsed.kind)
        assertEquals("FirstName", parsed.arguments["arg0"])
    }

    @Test
    fun `kind override strips matching prefix`() {
        val parsed = FieldInstructionParser.parse("PAGE \\* MERGEFORMAT", kindOverride = "PAGE")
        assertEquals("PAGE", parsed.kind)
        assertEquals("MERGEFORMAT", parsed.arguments["*"])
    }

    @Test
    fun `empty instruction yields override kind`() {
        val parsed = FieldInstructionParser.parse("", kindOverride = "PAGE")
        assertEquals("PAGE", parsed.kind)
        assertTrue(parsed.arguments.isEmpty())
    }

    @Test
    fun `unrecognised kind still parses`() {
        val parsed = FieldInstructionParser.parse("MYFIELD \\x 1")
        assertEquals("MYFIELD", parsed.kind)
        assertEquals("1", parsed.arguments["x"])
    }

    @Test
    fun `isLocked detects locked switch`() {
        assertTrue(FieldInstructionParser.isLocked("""PAGE \* \locked"""))
        assertTrue(FieldInstructionParser.isLocked("""PAGE \* locked"""))
        assertFalse(FieldInstructionParser.isLocked("PAGE \\* MERGEFORMAT"))
        assertFalse(FieldInstructionParser.isLocked("PAGE"))
    }

    @Test
    fun `kindOf convenience`() {
        assertEquals("NUMPAGES", FieldInstructionParser.kindOf("NUMPAGES"))
        assertNull(FieldInstructionParser.kindOf(""))
    }
}
