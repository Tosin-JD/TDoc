package com.tosin.docprocessor.data.writer.common

import org.w3c.dom.Document
import org.xml.sax.EntityResolver
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Hardened DOM parsing for generated-package validation (WF-A27/A28).
 *
 * Android's JAXP implementation
 * (`org.apache.harmony.xml.parsers.DocumentBuilderFactoryImpl`) supports neither
 * [XMLConstants.FEATURE_SECURE_PROCESSING] nor the Xerces-only doctype features and
 * reports them with `ParserConfigurationException(<feature URI>)`. Hardening is
 * therefore applied best-effort: unsupported features are skipped so validation
 * still runs on every supported API level.
 */
internal object PackageXmlParser {

    private const val DISALLOW_DOCTYPE =
        "http://apache.org/xml/features/disallow-doctype-decl"
    private const val EXTERNAL_GENERAL_ENTITIES =
        "http://xml.org/sax/features/external-general-entities"
    private const val EXTERNAL_PARAMETER_ENTITIES =
        "http://xml.org/sax/features/external-parameter-entities"

    fun newFactory(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().also {
        applyHardening(DocumentBuilderFactorySink(it))
    }

    fun parse(
        bytes: ByteArray,
        factory: DocumentBuilderFactory = newFactory()
    ): Document = factory.newDocumentBuilder().apply {
        // Feature-independent floor: never resolve external entities, even on
        // Android builds where the secure-processing feature is unavailable.
        setEntityResolver(EmptyEntityResolver)
    }.parse(ByteArrayInputStream(bytes))

    /** Exposed for tests: records/throws per feature exactly like the platform factory. */
    internal fun applyHardening(features: XmlFeatureSink) {
        features.baseSettings()
        setFeatureSafely(features, XMLConstants.FEATURE_SECURE_PROCESSING, true)
        setFeatureSafely(features, DISALLOW_DOCTYPE, true)
        setFeatureSafely(features, EXTERNAL_GENERAL_ENTITIES, false)
        setFeatureSafely(features, EXTERNAL_PARAMETER_ENTITIES, false)
        runCatching { features.xIncludeAware(false) }
    }

    private fun setFeatureSafely(features: XmlFeatureSink, name: String, value: Boolean) {
        runCatching { features.setFeature(name, value) }
    }

    private object EmptyEntityResolver : EntityResolver {
        override fun resolveEntity(publicId: String?, systemId: String?): InputSource =
            InputSource(StringReader(""))
    }

    /** Minimal seam so the Android failure mode can be unit-tested on the JVM. */
    internal interface XmlFeatureSink {
        fun baseSettings()
        fun setFeature(name: String, value: Boolean)
        fun xIncludeAware(value: Boolean)
    }

    private class DocumentBuilderFactorySink(
        private val factory: DocumentBuilderFactory
    ) : XmlFeatureSink {
        override fun baseSettings() {
            factory.isNamespaceAware = true
            factory.isExpandEntityReferences = false
        }

        override fun setFeature(name: String, value: Boolean) = factory.setFeature(name, value)

        override fun xIncludeAware(value: Boolean) {
            factory.isXIncludeAware = value
        }
    }
}

/**
 * Parser configuration failures on Android carry only the feature URI as their
 * message; fall back to the exception type so diagnostics stay readable.
 */
internal fun Throwable.describeForDiagnostics(): String =
    message?.takeIf { it.isNotBlank() } ?: javaClass.simpleName
