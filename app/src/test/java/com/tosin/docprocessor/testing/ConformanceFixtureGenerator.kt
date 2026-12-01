package com.tosin.docprocessor.testing

import com.tosin.docprocessor.data.writer.docx.DocxFeature
import com.tosin.docprocessor.data.writer.docx.DocxRoundTripFixtureFactory
import com.tosin.docprocessor.data.writer.odt.OdtFeature
import com.tosin.docprocessor.data.writer.odt.OdtRoundTripFixtureFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Self-generated, license-clean conformance corpus (WF-U13). */
object ConformanceFixtureGenerator {

    const val GENERATOR_VERSION = "tdoc-conformance-generator/1.0"
    const val LICENSE = "GPL-3.0-or-later (project test fixtures)"

    data class GeneratedFixture(
        val case: CorpusCase,
        val description: String,
        val category: String = "feature"
    )

    fun generate(): List<GeneratedFixture> {
        val docx = DocxFeature.values().map { feature ->
            val entries = DocxRoundTripFixtureFactory.writeEntries(
                DocxRoundTripFixtureFactory.build(feature).document
            )
            GeneratedFixture(
                case = CorpusCase(
                    name = "docx-${feature.name.lowercase()}",
                    format = CorpusFormat.DOCX,
                    bytes = DeterministicZip.write(entries),
                    category = "feature"
                ),
                description = "DOCX ${feature.description}"
            )
        }
        val odt = OdtFeature.values().map { feature ->
            val entries = OdtRoundTripFixtureFactory.writeEntries(
                OdtRoundTripFixtureFactory.build(feature).document
            )
            GeneratedFixture(
                case = CorpusCase(
                    name = "odt-${feature.name.lowercase()}",
                    format = CorpusFormat.ODT,
                    bytes = DeterministicZip.write(entries, storedNames = setOf("mimetype")),
                    category = "feature"
                ),
                description = "ODT ${feature.description}"
            )
        }
        val variants = listOf(
            GeneratedFixture(
                case = CorpusCase(
                    name = "docx-macro-enabled",
                    format = CorpusFormat.DOCX,
                    bytes = DeterministicZip.write(
                        DocxRoundTripFixtureFactory.writeEntries(
                            DocxRoundTripFixtureFactory.build(DocxFeature.RUNS).document
                        ) + ("word/vbaProject.bin" to byteArrayOf(0x01, 0x02, 0x03)),
                    ),
                    category = "variant"
                ),
                description = "Macro marker part; must warn, never execute or re-emit macros",
                category = "variant"
            ),
            GeneratedFixture(
                case = CorpusCase(
                    name = "docx-strict-variant",
                    format = CorpusFormat.DOCX,
                    bytes = DeterministicZip.write(
                        strictNamespaces(
                            DocxRoundTripFixtureFactory.writeEntries(
                                DocxRoundTripFixtureFactory.build(DocxFeature.PARAGRAPHS).document
                            )
                        )
                    ),
                    category = "variant"
                ),
                description = "Strict OOXML (purl.oclc.org) namespace variant of the paragraph fixture",
                category = "variant"
            )
        )
        return docx + odt + variants
    }

    /** Writes corpus files, a machine-readable manifest and the provenance table. */
    fun writeToResources(root: File = File("src/test/resources/conformance")) {
        val docxDir = File(root, "docx").also { it.mkdirs() }
        val odtDir = File(root, "odt").also { it.mkdirs() }
        File(root, "expected").mkdirs()

        val fixtures = generate()
        fixtures.forEach { fixture ->
            val dir = if (fixture.case.format == CorpusFormat.DOCX) docxDir else odtDir
            File(dir, fixture.case.fileName).writeBytes(fixture.case.bytes)
        }

        val manifest = JSONObject().apply {
            put("generatorVersion", GENERATOR_VERSION)
            put("license", LICENSE)
            put(
                "files",
                JSONArray(
                    fixtures.map { fixture ->
                        JSONObject().apply {
                            put("name", fixture.case.name)
                            put("format", fixture.case.format.name)
                            put("path", "${fixture.case.format.name.lowercase()}/${fixture.case.fileName}")
                            put("sha256", ConformanceRunner.sha256Hex(fixture.case.bytes))
                            put("origin", "self-generated")
                            put("category", fixture.category)
                        }
                    }
                )
            )
        }
        File(root, "manifest.json").writeText(manifest.toString(2))

        File(root, "SOURCES.md").writeText(buildString {
            appendLine("# Conformance corpus sources")
            appendLine()
            appendLine("All files below are **self-generated** by TDoc's own in-memory")
            appendLine("package writers and `DeterministicZip` in test code; no third-party")
            appendLine("or downloaded documents are included. Regenerate with")
            appendLine("`TDOC_WRITE_CONFORMANCE_FIXTURES=true` (or the equivalent")
            appendLine("`-Dtdoc.writeConformanceFixtures=true` system property) and review the")
            appendLine("expected JSON diff afterwards.")
            appendLine()
            appendLine("- Generator version: `$GENERATOR_VERSION`")
            appendLine("- License: `$LICENSE` (same as the project test sources)")
            appendLine("- Origin: TDoc unit-test fixture factories (`DocxRoundTripFixtureFactory`, `OdtRoundTripFixtureFactory`)")
            appendLine()
            appendLine("| File | Category | SHA-256 | Description |")
            appendLine("|---|---|---|---|")
            fixtures.forEach { fixture ->
                appendLine(
                    "| `${fixture.case.format.name.lowercase()}/${fixture.case.fileName}` | " +
                        "${fixture.category} | `${ConformanceRunner.sha256Hex(fixture.case.bytes)}` | " +
                        "${fixture.description} |"
                )
            }
            appendLine()
            appendLine("Hostile and edge cases (XXE, ZIP-slip, malformed XML, encrypted ODT,")
            appendLine("empty body, Unicode) are built in memory by `ConformanceRunner.inMemoryCases()`")
            appendLine("so dangerous payloads are never committed as binaries. Their expected")
            appendLine("summaries live in `expected/`.")
        })
    }

    private fun strictNamespaces(entries: Map<String, ByteArray>): Map<String, ByteArray> =
        entries.mapValues { (name, bytes) ->
            if (!name.endsWith(".xml") && !name.endsWith(".rels")) return@mapValues bytes
            bytes.toString(Charsets.UTF_8)
                .replace(
                    "http://schemas.openxmlformats.org/wordprocessingml/2006/main",
                    "http://purl.oclc.org/ooxml/wordprocessingml/main"
                )
                .replace(
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
                    "http://purl.oclc.org/ooxml/officeDocument/relationships"
                )
                .toByteArray(Charsets.UTF_8)
        }
}
