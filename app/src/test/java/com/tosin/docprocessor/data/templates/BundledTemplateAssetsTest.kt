package com.tosin.docprocessor.data.templates

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.domain.model.MimeTypes
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File

/**
 * Merge gate for the bundled template assets: every manifest entry must map to
 * a real package file, resolve to the declared format, and parse through the
 * app's own parsers with zero ERROR diagnostics. Runs on the JVM — Gradle unit
 * tests use the module directory as the working directory, so
 * `src/main/assets/templates` is read straight from disk.
 */
class BundledTemplateAssetsTest {

    private val assetsDir = File("src/main/assets/templates")

    private fun manifestTemplates(): List<Pair<String, JSONObject>> {
        val manifest = JSONObject(File(assetsDir, "manifest.json").readText())
        val array = manifest.getJSONArray("templates")
        return (0 until array.length()).map { index ->
            val entry = array.getJSONObject(index)
            entry.getString("id") to entry
        }
    }

    @Test
    fun `manifest parses and every entry maps to a real asset file`() {
        assertTrue(assetsDir.isDirectory)
        val entries = manifestTemplates()
        assertTrue("expected at least 2 templates, got ${entries.size}", entries.size >= 2)

        val ids = entries.map { it.first }
        assertEquals(ids.size, ids.toSet().size)

        entries.forEach { (id, entry) ->
            listOf("name", "file", "mimeType").forEach { field ->
                assertTrue("template '$id' has blank '$field'", entry.getString(field).isNotBlank())
            }
            val file = File("src/main/assets", entry.getString("file"))
            assertTrue("template '$id' asset missing: ${entry.getString("file")}", file.isFile)
            assertTrue(
                "template '$id' asset suspiciously large: ${file.length()} bytes",
                file.length() < 1024 * 1024
            )
            if (entry.has("thumbnail")) {
                val thumb = File("src/main/assets", entry.getString("thumbnail"))
                assertTrue("template '$id' thumbnail missing: ${entry.getString("thumbnail")}", thumb.isFile)
                assertTrue(
                    "template '$id' thumbnail suspiciously large: ${thumb.length()} bytes",
                    thumb.length() < 256 * 1024
                )
            }
        }
    }

    @Test
    fun `every bundled package resolves to its declared format and parses cleanly`() = runTest {
        val templates = TemplateCatalogLoader(
            readManifest = { File(assetsDir, "manifest.json").readText() },
            assetExists = { path -> File("src/main/assets", path).isFile }
        ).load()
        assertTrue("manifest produced no templates", templates.isNotEmpty())

        templates.forEach { template ->
            val bytes = File("src/main/assets", template.assetPath).readBytes()

            val magic = bytes.copyOfRange(0, minOf(bytes.size, 1024))
            val isZip = DocumentFormatResolver.isZipPackage(magic)
            val format = DocumentFormatResolver.resolve(
                fileName = template.suggestedFileName,
                reportedMime = template.mimeType,
                magic = magic,
                zipEntries = if (isZip) DocumentFormatResolver.sniffZipEntries(bytes) else null,
                odfMimetype = if (isZip) DocumentFormatResolver.sniffMimetypeValue(bytes) else null
            )
            val expected = if (template.mimeType == MimeTypes.ODT) DocumentFormat.ODT else DocumentFormat.DOCX
            assertEquals("${template.id}: format mismatch", expected, format)

            val result = when (format) {
                DocumentFormat.DOCX -> DocxDocumentParser.fromBytes(bytes, null)
                    .parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
                DocumentFormat.ODT -> OdtDocumentParser.fromBytes(bytes, null)
                    .parseWithReport(ByteArrayInputStream(bytes)).getOrThrow()
                else -> error("unexpected format $format for ${template.id}")
            }
            val errors = result.diagnostics.filter {
                it.severity == ParseDiagnostic.Severity.ERROR
            }
            assertTrue(
                "${template.id} parsed with errors: $errors",
                errors.isEmpty()
            )
            assertTrue("${template.id} produced no content", result.content.isNotEmpty())
        }
    }

    @Test
    fun `both docx and odt variants exist for each logical template`() {
        val entries = manifestTemplates()
        val groups = entries.groupBy { (id, entry) ->
            // "letter-docx" / "letter-odt" share the prefix before the format suffix.
            id.removeSuffix("-docx").removeSuffix("-odt") to entry.getString("name")
        }
        groups.values.forEach { group ->
            val mimes = group.map { it.second.getString("mimeType") }.toSet()
            assertTrue(
                "template group ${group.first().second.getString("name")} lacks format coverage: $mimes",
                mimes.size == 2
            )
        }
    }
}
