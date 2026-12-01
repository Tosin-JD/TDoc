package com.tosin.docprocessor.data.parser.docx

/** Shared DOCX package-entry builder and namespace constant for parser tests. */
internal val DOCX_W_NS = """xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main""""

internal fun docxPackageEntries(
    documentXml: String,
    stylesXml: String? = null,
    numberingXml: String? = null
): Map<String, ByteArray> {
    val map = linkedMapOf(
        "[Content_Types].xml" to """
            <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
              <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
              <Default Extension="xml" ContentType="application/xml"/>
              <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
            </Types>
        """.trimIndent().toByteArray(),
        "_rels/.rels" to """
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
            </Relationships>
        """.trimIndent().toByteArray(),
        "word/document.xml" to documentXml.toByteArray()
    )
    if (stylesXml != null) map["word/styles.xml"] = stylesXml.toByteArray()
    if (numberingXml != null) map["word/numbering.xml"] = numberingXml.toByteArray()
    return map
}
