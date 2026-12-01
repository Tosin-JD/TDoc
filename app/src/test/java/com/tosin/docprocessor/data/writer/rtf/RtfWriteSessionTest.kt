package com.tosin.docprocessor.data.writer.rtf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the warning snapshot/reset boundary and the load-bearing dedup quirk. */
class RtfWriteSessionTest {

    @Test
    fun `warnings are snapshotted and cleared by reset`() {
        val session = RtfWriteSession()
        session.warnOnce("a", "First warning message that is longer than twenty characters.")

        val snapshot = session.warnings
        session.warnOnce("b", "Second warning message that is also longer than twenty characters.")

        assertEquals(1, snapshot.size)
        assertEquals(2, session.warnings.size)
        session.reset()
        assertTrue(session.warnings.isEmpty())
        assertEquals(1, snapshot.size)
    }

    @Test
    fun `dedup uses the first twenty characters and ignores the key`() {
        val session = RtfWriteSession()
        val message = "RTF list numbering is approximated with literal markers."

        session.warnOnce("one", message)
        session.warnOnce("two", "$message (again)")
        session.warnOnce("one", "Completely different diagnostic text.")

        assertEquals(2, session.warnings.size)
        assertEquals(message, session.warnings[0])
        assertEquals("Completely different diagnostic text.", session.warnings[1])
        assertTrue(session.warnings.none { it.contains("(again)") })
    }

    @Test
    fun `all eleven writer warning messages are preserved`() {
        val session = RtfWriteSession()
        val messages = listOf(
            "RTF list numbering is approximated with literal markers.",
            "Text boxes were flattened to plain paragraphs.",
            "Vector shapes were flattened to text.",
            "Footnotes/endnotes are not written back to RTF and were dropped.",
            "Some unsupported content was simplified when saving as RTF.",
            "Inline text boxes were flattened to text.",
            "Vector shapes were flattened to text.",
            "Some unsupported content was simplified when saving as RTF.",
            "An image reference could not be resolved and was skipped.",
            "An image had no embedded data and was skipped.",
            "Only PNG/JPEG images are written to RTF; other images were skipped."
        )
        messages.forEachIndexed { index, message -> session.warnOnce("key$index", message) }

        assertEquals(
            listOf(
                messages[0], messages[1], messages[2], messages[3], messages[4],
                messages[5], messages[8], messages[9], messages[10]
            ),
            session.warnings
        )
    }
}
