package com.tosin.docprocessor.testing

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Opt-in generator for the self-generated corpus. Default unit-test runs are a
 * no-op; set `-Dtdoc.writeConformanceFixtures=true` (or the
 * `TDOC_WRITE_CONFORMANCE_FIXTURES=true` env var) to rewrite fixtures,
 * manifest.json and SOURCES.md after a reviewed generator change.
 */
class ConformanceFixtureGeneratorTest {

    @Test
    fun `writes deterministic corpus when explicitly requested`() {
        val enabled = listOf(
            System.getProperty("tdoc.writeConformanceFixtures"),
            System.getenv("TDOC_WRITE_CONFORMANCE_FIXTURES")
        ).any { it?.equals("true", ignoreCase = true) == true }
        if (!enabled) return

        ConformanceFixtureGenerator.writeToResources()
        val root = File("src/test/resources/conformance")
        assertTrue(File(root, "manifest.json").isFile)
        assertTrue(File(root, "SOURCES.md").isFile)
        assertTrue(File(root, "docx").listFiles()?.isNotEmpty() == true)
        assertTrue(File(root, "odt").listFiles()?.isNotEmpty() == true)
    }
}
