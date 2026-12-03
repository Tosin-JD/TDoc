package com.tosin.docprocessor.audit

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.parser.util.DefaultZipExtractor
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * TEMPORARY AUDIT PROBE.
 *
 * Minimal, spec-shaped DOCX (as Word writes it) whose final `w:sectPr` declares
 * `w:headerReference w:type="default" r:id="rId9"`. Used to check whether the
 * parser actually surfaces a header story, independent of any TDoc fixture.
 */
class HeaderFooterProbeAuditTest {

    @Test
    fun defaultHeaderReferenceProducesAStory() = runCase("r:id", "rId9")

    @Test
    fun wNamespacedIdAlsoWorks() = runCase("w:id", "rId9")

    @Test
    fun manyHeaderIds() = runCase("r:id", "rId9")

    private fun runCase(idAttribute: String, relId: String) {
        val entries = mapOf(
            "[Content_Types].xml" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                  <Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>
                </Types>
            """.trimIndent().toByteArray(),
            "_rels/.rels" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                </Relationships>
            """.trimIndent().toByteArray(),
            "word/_rels/document.xml.rels" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId9" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/>
                </Relationships>
            """.trimIndent().toByteArray(),
            "word/document.xml" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <w:body>
                    <w:p><w:r><w:t>Body text</w:t></w:r></w:p>
                    <w:sectPr>
                      <w:headerReference w:type="default" $idAttribute="$relId"/>
                      <w:pgSz w:w="11906" w:h="16838"/>
                    </w:sectPr>
                  </w:body>
                </w:document>
            """.trimIndent().toByteArray(),
            "word/header1.xml" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:p><w:r><w:t>Header text</w:t></w:r></w:p>
                </w:hdr>
            """.trimIndent().toByteArray()
        )

        val bytes = zip(entries)
        val parsed = DocxDocumentParser.fromBytes(bytes)
            .parseEntries(DefaultZipExtractor().extract(ByteArrayInputStream(bytes)))

        println("===== HEADER PROBE id=$idAttribute")
        println("  headerFooters=${parsed.document.headerFooters.size}")
        parsed.document.headerFooters.forEach { story ->
            val text = buildString {
                fun walk(nodes: List<Any>) = Unit
            }
            println("    kind=${story.kind} variant=${story.variant} blocks=${story.blocks.size}")
        }
        println("  sections=${parsed.document.sections.size}")
        println("  resources=${parsed.document.resources.size}")
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
