package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.domain.document.ParseResult
import com.tosin.docprocessor.domain.model.DocumentFormat
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

/** Format of a conformance corpus case. */
enum class CorpusFormat(val extension: String) {
    DOCX("docx"),
    ODT("odt")
}

/** One corpus file (or deterministic in-memory hostile case). */
data class CorpusCase(
    val name: String,
    val format: CorpusFormat,
    val bytes: ByteArray,
    val path: String = "",
    val category: String = "feature",
    val origin: String = "self-generated"
) {
    val fileName: String get() = "$name.${format.extension.lowercase()}"
}

/** Result row written to build/conformance-report.txt. */
data class ConformanceCaseResult(val name: String, val passed: Boolean, val detail: String)

/** Shared runner/config for WF-U13's corpus and WF-U9/U10's round-trip hooks. */
object ConformanceRunner {

    const val RESOURCE_ROOT = "conformance"
    private const val UPDATE_PROPERTY = "tdoc.updateConformance"
    private const val UPDATE_ENV = "TDOC_UPDATE_CONFORMANCE"
    private const val REPORT_PATH = "build/conformance-report.txt"

    /**
     * `-Dtdoc.updateConformance=true` regenerates expected JSON. Gradle does not
     * forward every -D flag to forked test JVMs, so the matching
     * `TDOC_UPDATE_CONFORMANCE=true` environment variable is honoured too (CI
     * can use either mechanism).
     */
    val updateEnabled: Boolean
        get() = System.getProperty(UPDATE_PROPERTY)?.equals("true", ignoreCase = true) == true ||
            System.getenv(UPDATE_ENV)?.equals("true", ignoreCase = true) == true

    /** Persisted corpus files, verified against the resource manifest. */
    fun corpusCases(classLoader: ClassLoader = ConformanceRunner::class.java.classLoader!!): List<CorpusCase> {
        val manifestStream = classLoader.getResourceAsStream("$RESOURCE_ROOT/manifest.json")
            ?: error("Missing conformance resource manifest: $RESOURCE_ROOT/manifest.json")
        val manifest = JSONObject(manifestStream.use { it.readBytes().toString(Charsets.UTF_8) })
        val files = manifest.getJSONArray("files")
        return (0 until files.length()).map { index ->
            val entry = files.getJSONObject(index)
            val name = entry.getString("name")
            val path = entry.getString("path")
            val format = CorpusFormat.valueOf(entry.getString("format").uppercase())
            val bytes = classLoader.getResourceAsStream("$RESOURCE_ROOT/$path")
                ?.use { it.readBytes() }
                ?: error("Missing conformance fixture: $RESOURCE_ROOT/$path")
            val expectedHash = entry.getString("sha256")
            check(sha256Hex(bytes) == expectedHash) {
                "Conformance fixture hash mismatch for $path (expected $expectedHash)"
            }
            CorpusCase(
                name = name,
                format = format,
                bytes = bytes,
                path = path,
                category = entry.optString("category", "feature"),
                origin = entry.optString("origin", "self-generated")
            )
        }
    }

    /**
     * Hostile/edge cases kept in memory: they exercise WF-U1 safety without
     * committing deliberately dangerous binaries to the repository.
     */
    fun inMemoryCases(): List<CorpusCase> = listOf(
        CorpusCase(
            name = "hostile-xxe-docx",
            format = CorpusFormat.DOCX,
            category = "hostile",
            bytes = DeterministicZip.write(
                docxBaseEntries(
                    """
                    <w:p><w:r><w:t>safe &amp; &xxe;</w:t></w:r></w:p>
                    """.trimIndent()
                ) + ("word/document.xml" to (
                    "<?xml version=\"1.0\"?>" +
                        "<!DOCTYPE w:document [" +
                        "<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>" +
                        docxDocumentBody("<w:p><w:r><w>t>safe &amp; &xxe;</w:t></w:r></w:p>")
                    ).toByteArray())
            )
        ),
        CorpusCase(
            name = "hostile-zip-slip-docx",
            format = CorpusFormat.DOCX,
            category = "hostile",
            bytes = DeterministicZip.write(
                docxBaseEntries("<w:p><w:r><w:t>zip slip</w:t></w:r></w:p>") +
                    ("../escaped.txt" to "must never be extracted".toByteArray())
            )
        ),
        CorpusCase(
            name = "hostile-malformed-odt",
            format = CorpusFormat.ODT,
            category = "hostile",
            bytes = DeterministicZip.write(
                odtBaseEntries("<office:text><text:p>unclosed".toByteArray()),
                storedNames = setOf("mimetype")
            )
        ),
        CorpusCase(
            name = "hostile-encrypted-odt",
            format = CorpusFormat.ODT,
            category = "hostile",
            bytes = DeterministicZip.write(
                odtBaseEntries("<office:text><text:p>secret</text:p></office:text>".toByteArray()).toMutableMap()
                    .also { entries ->
                        entries["META-INF/manifest.xml"] = """
                            <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0"
                                xmlns:encryption="urn:oasis:names:tc:opendocument:xmlns:encryption:1.0">
                              <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
                              <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"
                                  manifest:encryption-data="present"/>
                            </manifest:manifest>
                        """.trimIndent().toByteArray()
                    },
                storedNames = setOf("mimetype")
            )
        ),
        CorpusCase(
            name = "edge-empty-docx-body",
            format = CorpusFormat.DOCX,
            category = "edge",
            bytes = DeterministicZip.write(docxBaseEntries(""))
        ),
        CorpusCase(
            name = "edge-unicode-odt",
            format = CorpusFormat.ODT,
            category = "edge",
            bytes = DeterministicZip.write(
                odtBaseEntries(
                    "<office:text><text:p>Unicode ✓ — 日本語 😀</text:p></office:text>".toByteArray()
                ),
                storedNames = setOf("mimetype")
            )
        )
    )

    fun allCases(): List<CorpusCase> = corpusCases() + inMemoryCases()

    /** Resolves and parses a case through the app's own format detection + parsers. */
    suspend fun parse(case: CorpusCase): ParseResult {
        val format = DocumentFormatResolver.resolve(
            fileName = case.fileName,
            reportedMime = null,
            magic = case.bytes.copyOfRange(0, minOf(case.bytes.size, 4)),
            zipEntries = DocumentFormatResolver.sniffZipEntries(case.bytes),
            odfMimetype = DocumentFormatResolver.sniffMimetypeValue(case.bytes)
        )
        val bytes = ByteArrayInputStream(case.bytes)
        return when (format) {
            DocumentFormat.ODT -> OdtDocumentParser.fromBytes(case.bytes).parseWithReport(bytes).getOrThrow()
            DocumentFormat.DOCX -> DocxDocumentParser.fromBytes(case.bytes).parseWithReport(bytes).getOrThrow()
            else -> when (case.format) {
                CorpusFormat.ODT -> OdtDocumentParser.fromBytes(case.bytes).parseWithReport(bytes).getOrThrow()
                CorpusFormat.DOCX -> DocxDocumentParser.fromBytes(case.bytes).parseWithReport(bytes).getOrThrow()
            }
        }
    }

    fun expectedPath(name: String): String = "$RESOURCE_ROOT/expected/$name.json"

    fun readExpected(name: String, classLoader: ClassLoader = ConformanceRunner::class.java.classLoader!!): String? =
        classLoader.getResourceAsStream(expectedPath(name))?.use { it.readBytes().toString(Charsets.UTF_8) }

    fun writeExpected(name: String, json: String): File {
        val dir = File("src/test/resources/conformance/expected")
        dir.mkdirs()
        val file = File(dir, "$name.json")
        file.writeText(json)
        return file
    }

    fun writeReport(results: List<ConformanceCaseResult>): File {
        val file = File(REPORT_PATH)
        file.parentFile?.mkdirs()
        file.writeText(
            buildString {
                appendLine("# TDoc parser conformance report")
                appendLine("# Generated by ParserConformanceTest; not committed")
                appendLine("total=${results.size} passed=${results.count { it.passed }}")
                results.forEach { result ->
                    appendLine("${if (result.passed) "PASS" else "FAIL"} ${result.name} ${result.detail}")
                }
            }
        )
        return file
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    // --- minimal in-memory package builders -----------------------------------

    private fun docxDocumentBody(body: String) = """
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>$body</w:body>
        </w:document>
    """.trimIndent()

    private fun docxBaseEntries(body: String): Map<String, ByteArray> = mapOf(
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
        "word/document.xml" to docxDocumentBody(body).toByteArray()
    )

    private fun odtBaseEntries(contentBody: ByteArray): Map<String, ByteArray> = mapOf(
        "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(),
        "META-INF/manifest.xml" to """
            <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0">
              <manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/>
              <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
            </manifest:manifest>
        """.trimIndent().toByteArray(),
        "content.xml" to (
            """<?xml version="1.0" encoding="UTF-8"?>
            <office:document-content
                xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
                xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
              <office:body>${contentBody.decodeToString()}</office:body>
            </office:document-content>
            """.trimIndent().toByteArray()
            ),
        "styles.xml" to """
            <office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0">
              <office:styles/>
            </office:document-styles>
        """.trimIndent().toByteArray()
    )
}
