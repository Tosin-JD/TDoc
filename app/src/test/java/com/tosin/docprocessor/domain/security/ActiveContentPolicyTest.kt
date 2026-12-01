package com.tosin.docprocessor.domain.security

import com.tosin.docprocessor.domain.document.model.OpaquePackagePart
import com.tosin.docprocessor.domain.security.activecontent.ActiveContentPolicy
import com.tosin.docprocessor.domain.security.activecontent.ActiveContentType
import com.tosin.docprocessor.domain.security.activecontent.MacroOpenDecision
import com.tosin.docprocessor.domain.security.activecontent.MacroOpenPolicy
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class ActiveContentPolicyTest {

    private fun part(path: String, mime: String? = null) = OpaquePackagePart(
        path = path, mimeType = mime, bytes = byteArrayOf()
    )

    @Test
    fun `clean document produces no findings and allows edit`() {
        val assessment = ActiveContentPolicy.assess(
            emptyList(),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"
        )
        assertFalse(assessment.hasFindings)
        val result = MacroOpenPolicy.decide(assessment)
        assertEquals(MacroOpenDecision.ALLOW_EDIT, result.decision)
    }

    @Test
    fun `macro-enabled mime triggers confirmation`() {
        val assessment = ActiveContentPolicy.assess(
            emptyList(),
            "application/vnd.ms-word.document.macroEnabled.main+xml"
        )
        assertTrue(assessment.macroEnabledSource)
        val result = MacroOpenPolicy.decide(assessment)
        assertEquals(MacroOpenDecision.REQUIRE_CONFIRMATION, result.decision)
        assertTrue(result.message.contains("macros", ignoreCase = true))
    }

    @Test
    fun `vba project part is detected and stripped`() {
        val assessment = ActiveContentPolicy.assess(
            listOf(part("word/vbaProject.bin", "application/vnd.ms-office.vbaProject")),
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.macroEnabled.main+xml"
        )
        assertTrue(assessment.findings.any { it.type == ActiveContentType.VBA_MACRO })
        assertTrue(assessment.willStripOnSave.contains("word/vbaProject.bin"))
        assertEquals(MacroOpenDecision.REQUIRE_CONFIRMATION, MacroOpenPolicy.decide(assessment).decision)
    }

    @Test
    fun `ole object and script parts classified`() {
        val ole = ActiveContentPolicy.classifyPart(
            part(
                "word/embeddings/oleObject1.bin",
                "application/vnd.openxmlformats-officedocument.oleObject"
            )
        )
        assertEquals(ActiveContentType.ACTIVEX_OLE, ole?.type)
        val script = ActiveContentPolicy.classifyPart(part("Scripts/proj.xba", "application/vnd.sun.star.script"))
        assertEquals(ActiveContentType.ODF_SCRIPT, script?.type)
    }

    @Test
    fun `encrypted input is blocked`() {
        val result = MacroOpenPolicy.decide(ActiveContentPolicy.assess(emptyList(), null), isEncrypted = true)
        assertEquals(MacroOpenDecision.BLOCK, result.decision)
    }

    @Test
    fun `decision never offers to enable macros`() {
        val assessment = ActiveContentPolicy.assess(
            listOf(part("word/vbaProject.bin")), "application/vnd.ms-word.document.macroEnabled.main+xml"
        )
        val result = MacroOpenPolicy.decide(assessment)
        assertFalse(result.message.contains("enable macros", ignoreCase = true))
    }
}
