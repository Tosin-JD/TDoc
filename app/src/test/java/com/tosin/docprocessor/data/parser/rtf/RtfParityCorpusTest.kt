package com.tosin.docprocessor.data.parser.rtf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Golden parity net for the RTF parser refactor: every corpus fixture must keep
 * producing exactly the same document structure, styles, resources and
 * diagnostics as the pre-refactor implementation.
 */
class RtfParityCorpusTest {

    @Test
    fun `model dump matches golden for every corpus fixture`() {
        val dir = File("src/test/resources/rtf")
        assertTrue("corpus directory missing: ${dir.absolutePath}", dir.isDirectory)
        val fixtures = dir.listFiles { f -> f.extension == "rtf" }.orEmpty().sortedBy { it.name }
        assertTrue("corpus must not be empty", fixtures.isNotEmpty())

        fixtures.forEach { fixture ->
            val golden = File(dir, "golden/${fixture.nameWithoutExtension}.txt")
            assertTrue("missing golden for ${fixture.name}", golden.isFile)
            val actual = RtfParityDump.dump(
                RtfDocumentParser().parseBytes(fixture.readBytes())
            )
            if (System.getProperty("tdoc.updateGolden") == "true" ||
                System.getenv("TDOC_UPDATE_GOLDEN") == "1"
            ) {
                golden.writeText(actual)
                return@forEach
            }
            assertEquals("golden mismatch: ${fixture.name}", golden.readText(), actual)
        }
    }
}
