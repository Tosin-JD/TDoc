package com.tosin.docprocessor.data.parser.odt

/** Shared ODF namespace declarations and package-entry helpers for parser tests. */
internal val OdfTestNamespaces = """
    xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
    xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
    xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
    xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
    xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
    xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
    xmlns:xlink="http://www.w3.org/1999/xlink"
    xmlns:dc="http://purl.org/dc/elements/1.1/"
    xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
""".trimIndent()

internal fun odfEntries(contentXml: String): Map<String, ByteArray> = mapOf(
    "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
    "content.xml" to contentXml.toByteArray(),
    "styles.xml" to "<office:document-styles $OdfTestNamespaces><office:styles/></office:document-styles>".toByteArray()
)

internal fun parseOdtContent(contentXml: String) =
    OdtDocumentParser(odfEntries(contentXml)).parseEntries(odfEntries(contentXml))

internal fun parseOdtPackage(
    contentXml: String,
    stylesXml: String,
    extraEntries: Map<String, ByteArray> = emptyMap()
): com.tosin.docprocessor.domain.document.ParseResult {
    val packageEntries = odfEntries(contentXml).toMutableMap()
    packageEntries["styles.xml"] = stylesXml.toByteArray()
    packageEntries.putAll(extraEntries)
    return OdtDocumentParser(packageEntries).parseEntries(packageEntries)
}
