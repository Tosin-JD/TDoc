package com.tosin.docprocessor.domain.export

import com.tosin.docprocessor.domain.document.DocumentOutputTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** WF-S7 Phase A: capability policy reports supported vs unavailable formats. */
class ExportFormatCapabilityPolicyTest {

    @Test
    fun everyWritableTargetIsAdvertisedAsSupported() {
        DocumentOutputTarget.entries.forEach { target ->
            val capability = ExportFormatCapabilityPolicy.capability(target.name.lowercase())
            assertNotNull("missing capability for $target", capability)
            assertEquals(ExportFormatCapabilityPolicy.Availability.SUPPORTED, capability!!.availability)
            assertEquals(target, capability.target)
        }
    }

    @Test
    fun roadmapOnlyFormatsAreUnavailableWithReasons() {
        val unavailableIds = ExportFormatCapabilityPolicy.unavailable.map { it.id }.toSet()
        assertTrue("xps" in unavailableIds)
        assertTrue("epub" in unavailableIds)
        assertTrue("markdown" in unavailableIds)
        assertTrue("pdfa" in unavailableIds)
        assertTrue("tagged-pdf" in unavailableIds)

        ExportFormatCapabilityPolicy.unavailable.forEach { capability ->
            assertEquals(ExportFormatCapabilityPolicy.Availability.UNAVAILABLE, capability.availability)
            assertTrue(capability.reason.isNotBlank())
            assertNull(capability.target)
        }
    }

    @Test
    fun unavailableReasonResolvesIdsExtensionsAndMimes() {
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("xps"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason(".oxps"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("application/oxps"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("application/epub+zip"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("epub"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("pdfa"))
        assertNotNull(ExportFormatCapabilityPolicy.unavailableReason("tagged-pdf"))
    }

    @Test
    fun supportedAndUnknownTokensHaveNoUnavailableReason() {
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("docx"))
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("application/pdf"))
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("txt"))
        // ".md"/".markdown" stay on the plain-text writer; only the id is unavailable.
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("md"))
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("markdown"))
        assertNull(ExportFormatCapabilityPolicy.unavailableReason(""))
        assertNull(ExportFormatCapabilityPolicy.unavailableReason("definitely-not-a-format"))
    }

    @Test
    fun mimeParametersAreIgnored() {
        assertNotNull(
            ExportFormatCapabilityPolicy.unavailableReason("application/epub+zip; charset=binary")
        )
    }
}
