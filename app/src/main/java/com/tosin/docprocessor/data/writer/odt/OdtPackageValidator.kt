package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.data.writer.common.PackageXmlParser
import com.tosin.docprocessor.data.writer.common.describeForDiagnostics
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Post-write structural validation for ODT packages (WF-A28). Checks the ODF
 * invariants LibreOffice relies on: `mimetype` first and stored, manifest
 * completeness, well-formed XML and media references.
 */
object OdtPackageValidator {

    private val requiredXmlParts = listOf("content.xml", "styles.xml", "meta.xml")
    private val manifestNs = "urn:oasis:names:tc:opendocument:xmlns:manifest:1.0"
    private val drawNs = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
    private val xlinkNs = "http://www.w3.org/1999/xlink"

    fun validate(bytes: ByteArray): List<PackageIssue> =
        validate(bytes, PackageXmlParser.newFactory())

    /** Test seam: lets a caller supply a factory that mimics a restricted platform. */
    internal fun validate(bytes: ByteArray, factory: DocumentBuilderFactory): List<PackageIssue> {
        val orderedEntries = unzipOrdered(bytes)
        val issues = mutableListOf<PackageIssue>()
        val entryNames = orderedEntries.map { it.name }.toSet()
        val entries = orderedEntries.associate { it.name to it.bytes }

        val first = orderedEntries.firstOrNull()
        if (first == null || first.name != "mimetype") {
            issues += PackageIssue.error(
                "MIMETYPE_NOT_FIRST",
                "ODF packages must store 'mimetype' as the first ZIP entry."
            )
        } else if (first.method != ZipEntry.STORED) {
            issues += PackageIssue.error(
                "MIMETYPE_NOT_STORED",
                "The 'mimetype' entry must be stored uncompressed."
            )
        }
        if ("mimetype" !in entryNames) {
            issues += PackageIssue.error("MISSING_MIMETYPE", "Package has no 'mimetype' entry.")
        } else {
            val expected = OdtPackageConstants.MIME_TYPE.toByteArray(Charsets.UTF_8)
            if (!entries.getValue("mimetype").contentEquals(expected)) {
                issues += PackageIssue.error(
                    "MIMETYPE_CONTENT_MISMATCH",
                    "The 'mimetype' entry does not contain the ODT media type."
                )
            }
        }

        requiredXmlParts.forEach { name ->
            if (name !in entryNames) {
                issues += PackageIssue.error(
                    "MISSING_REQUIRED_PART",
                    "Required ODT part '$name' is missing."
                )
            }
        }
        if ("META-INF/manifest.xml" !in entryNames) {
            issues += PackageIssue.error(
                "MISSING_MANIFEST",
                "Package has no 'META-INF/manifest.xml' entry."
            )
        }
        if (issues.any { it.severity == PackageIssue.Severity.ERROR }) return issues

        val manifest = parseXml(
            entries.getValue("META-INF/manifest.xml"),
            "META-INF/manifest.xml",
            factory,
            issues
        )
        val manifestPaths = mutableSetOf<String>()
        if (manifest != null) {
            val fileEntries = manifest.getElementsByTagNameNS(manifestNs, "file-entry")
            for (index in 0 until fileEntries.length) {
                val path = (fileEntries.item(index) as? Element)
                    ?.getAttribute("manifest:full-path")
                    ?.takeIf { it.isNotBlank() }
                if (path != null) manifestPaths += path.removePrefix("/")
            }
        }
        entryNames.forEach { name ->
            // mimetype is implied by the format; the manifest does not list itself.
            if (name != "mimetype" && name != "META-INF/manifest.xml" && name !in manifestPaths) {
                issues += PackageIssue.error(
                    "MANIFEST_ENTRY_MISSING",
                    "Package part '$name' has no manifest file-entry."
                )
            }
        }

        entryNames.filter { it.endsWith(".xml") }.forEach { name ->
            parseXml(entries.getValue(name), name, factory, issues)
        }

        validateMediaReferences(entries, entryNames, factory, issues)
        return issues
    }

    /** `draw:image` xlink:href values must resolve to entries in the package. */
    private fun validateMediaReferences(
        entries: Map<String, ByteArray>,
        entryNames: Set<String>,
        factory: DocumentBuilderFactory,
        issues: MutableList<PackageIssue>
    ) {
        val content = entries["content.xml"] ?: return
        val document = parseXml(content, "content.xml", factory, issues) ?: return
        val images = document.getElementsByTagNameNS(drawNs, "image")
        for (index in 0 until images.length) {
            val href = (images.item(index) as? Element)
                ?.getAttributeNS(xlinkNs, "href")
                ?.takeIf { it.isNotBlank() }
                ?: continue
            if (href.startsWith("http://") || href.startsWith("https://")) continue
            val resolved = href.removePrefix("./")
            if (resolved !in entryNames) {
                issues += PackageIssue.error(
                    "MEDIA_REFERENCE_MISSING",
                    "content.xml references media '$href' which is not in the package."
                )
            }
        }
        // Referenced text:p content sanity: content.xml must contain office:text.
        val officeText = document.getElementsByTagNameNS(
            "urn:oasis:names:tc:opendocument:xmlns:office:1.0", "text"
        )
        if (officeText.length == 0) {
            issues += PackageIssue.warning(
                "EMPTY_OFFICE_TEXT",
                "content.xml has no office:text body."
            )
        }
    }

    private fun parseXml(
        bytes: ByteArray,
        partName: String,
        factory: DocumentBuilderFactory,
        issues: MutableList<PackageIssue>
    ): Document? = runCatching {
        PackageXmlParser.parse(bytes, factory)
    }.getOrElse { error ->
        issues += PackageIssue.error(
            "MALFORMED_XML",
            "Package part '$partName' is not well-formed XML: ${error.describeForDiagnostics()}"
        )
        null
    }

    private data class OrderedEntry(val name: String, val bytes: ByteArray, val method: Int)

    private fun unzipOrdered(bytes: ByteArray): List<OrderedEntry> {
        val entries = mutableListOf<OrderedEntry>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry: ZipEntry = zip.nextEntry ?: break
                entries += OrderedEntry(entry.name, zip.readBytes(), entry.method)
            }
        }
        return entries
    }
}
