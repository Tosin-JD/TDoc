package com.tosin.docprocessor.data.writer.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xml.sax.SAXParseException
import javax.xml.XMLConstants
import javax.xml.parsers.ParserConfigurationException

class PackageXmlParserTest {

    /**
     * Mirrors org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl, which
     * throws ParserConfigurationException naming the feature URI.
     */
    private class AndroidLikeSink(
        private val unsupported: Set<String>
    ) : PackageXmlParser.XmlFeatureSink {
        val attempted = mutableListOf<String>()
        var baseSettingsApplied = false

        override fun baseSettings() {
            baseSettingsApplied = true
        }

        override fun setFeature(name: String, value: Boolean) {
            attempted += name
            if (name in unsupported) throw ParserConfigurationException(name)
        }

        override fun xIncludeAware(value: Boolean) {
            throw UnsupportedOperationException("isXIncludeAware is not implemented")
        }
    }

    @Test
    fun `hardening survives Android unsupported features`() {
        val sink = AndroidLikeSink(
            unsupported = setOf(
                XMLConstants.FEATURE_SECURE_PROCESSING,
                "http://apache.org/xml/features/disallow-doctype-decl"
            )
        )

        PackageXmlParser.applyHardening(sink) // must not throw

        assertTrue(sink.attempted.contains(XMLConstants.FEATURE_SECURE_PROCESSING))
        assertTrue(
            sink.attempted.contains("http://apache.org/xml/features/disallow-doctype-decl")
        )
        assertTrue(sink.baseSettingsApplied)
    }

    @Test
    fun `hardening still enables every feature the platform supports`() {
        val sink = AndroidLikeSink(unsupported = emptySet())

        PackageXmlParser.applyHardening(sink)

        assertTrue(
            sink.attempted.contains("http://xml.org/sax/features/external-general-entities")
        )
        assertTrue(
            sink.attempted.contains("http://xml.org/sax/features/external-parameter-entities")
        )
    }

    @Test
    fun `parse returns document for well formed part`() {
        val bytes = """<?xml version="1.0" encoding="UTF-8"?>
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>"""
            .trimIndent().toByteArray()

        val document = PackageXmlParser.parse(bytes)

        assertEquals("Types", document.documentElement.localName)
    }

    @Test
    fun `parse still rejects genuinely malformed xml`() {
        val failure = runCatching {
            PackageXmlParser.parse("<Types><unclosed>".toByteArray())
        }.exceptionOrNull()

        assertTrue(failure is SAXParseException)
    }
}
