package com.tosin.docprocessor.domain.packaging

import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpaquePartPolicyTest {

    private fun part(path: String, mime: String? = null) =
        OpaquePackagePart(path = path, mimeType = mime, bytes = byteArrayOf(1))

    @Test
    fun `glossary parts are preserved`() {
        assertTrue(OpaquePartPolicy.isSafeToPreserve(part("word/glossary/document.xml")))
    }

    @Test
    fun `vbaProject is excluded`() {
        val decision = OpaquePartPolicy.decide(part("word/vbaProject.bin"))
        assertTrue(decision is OpaquePartPolicy.Decision.Exclude)
    }

    @Test
    fun `activeX parts are excluded`() {
        assertFalse(OpaquePartPolicy.isSafeToPreserve(part("word/activeX/activeX1.bin")))
        assertFalse(OpaquePartPolicy.isSafeToPreserve(part("word/activeX1.xml")))
    }

    @Test
    fun `customXml parts are preserved`() {
        assertTrue(
            OpaquePartPolicy.isSafeToPreserve(
                part("customXml/item1.xml", "application/xml")
            )
        )
    }

    @Test
    fun `OLE objects are excluded`() {
        assertFalse(OpaquePartPolicy.isSafeToPreserve(part("word/embeddings/oleObject1.bin")))
        assertFalse(
            OpaquePartPolicy.isSafeToPreserve(
                part("word/embeddings/oleObject1.bin", "application/vnd.openxmlformats-officedocument.oleObject")
            )
        )
    }

    @Test
    fun `macro-enabled mime types are excluded`() {
        assertFalse(
            OpaquePartPolicy.isSafeToPreserve(
                part("word/document.xml", "application/vnd.ms-word.document.macroEnabled.main+xml")
            )
        )
    }

    @Test
    fun `ODT script parts are excluded`() {
        assertFalse(
            OpaquePartPolicy.isSafeToPreserve(
                part("Scripts/python/script.py", "application/x-python")
            )
        )
    }

    @Test
    fun `decision is deterministic`() {
        val p = part("word/glossary/document.xml")
        assertEquals(OpaquePartPolicy.decide(p), OpaquePartPolicy.decide(p))
        assertEquals(OpaquePartPolicy.Decision.Preserve, OpaquePartPolicy.decide(p))
    }

    @Test
    fun `denylist covers known active content`() {
        listOf(
            "word/vbaProject.bin",
            "word/vbaData.xml",
            "word/activeX/control1.bin",
            "word/embeddings/oleObject1.bin",
            "word/macrosheet1.xml"
        ).forEach { path ->
            assertTrue("$path should be excluded", OpaquePartPolicy.decide(part(path)) is OpaquePartPolicy.Decision.Exclude)
        }
    }
}
