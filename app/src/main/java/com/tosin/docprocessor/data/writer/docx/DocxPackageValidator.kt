package com.tosin.docprocessor.data.writer.docx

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
 * Post-write structural validation for DOCX packages (WF-A27). Checks the OPC
 * invariants Word/LibreOffice rely on: required parts, well-formed XML,
 * content-type coverage and relationship target existence.
 */
object DocxPackageValidator {

    private val requiredEntries = listOf(
        "[Content_Types].xml",
        "_rels/.rels",
        "word/document.xml"
    )

    private val relationshipsNs = "http://schemas.openxmlformats.org/package/2006/relationships"
    private val contentTypesNs = "http://schemas.openxmlformats.org/package/2006/content-types"

    fun validate(bytes: ByteArray): List<PackageIssue> =
        validate(bytes, PackageXmlParser.newFactory())

    /** Test seam: lets a caller supply a factory that mimics a restricted platform. */
    internal fun validate(bytes: ByteArray, factory: DocumentBuilderFactory): List<PackageIssue> {
        val entries = unzip(bytes)
        val issues = mutableListOf<PackageIssue>()

        requiredEntries.forEach { name ->
            if (name !in entries) {
                issues += PackageIssue.error(
                    "MISSING_REQUIRED_PART",
                    "Required package part '$name' is missing."
                )
            }
        }
        if (issues.any { it.severity == PackageIssue.Severity.ERROR && it.code == "MISSING_REQUIRED_PART" }) {
            return issues
        }

        val contentTypes =
            entries["[Content_Types].xml"]?.let { parseXml(it, "content types", factory, issues) }
        if (contentTypes != null) {
            validateContentTypeCoverage(contentTypes, entries.keys, issues)
        }

        entries.filterKeys { it.endsWith(".rels") }.forEach { (relsPath, bytes) ->
            val rels = parseXml(bytes, relsPath, factory, issues) ?: return@forEach
            validateRelationships(rels, relsPath, entries.keys, issues)
        }

        entries.filterKeys { it.endsWith(".xml") }.forEach { (path, bytes) ->
            parseXml(bytes, path, factory, issues)
        }

        return issues
    }

    private fun validateContentTypeCoverage(
        contentTypes: org.w3c.dom.Document,
        entryNames: Set<String>,
        issues: MutableList<PackageIssue>
    ) {
        val defaults = mutableSetOf<String>()
        val overrides = mutableSetOf<String>()
        val nodes = contentTypes.getElementsByTagNameNS(contentTypesNs, "*")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            when (element.localName) {
                "Default" -> element.getAttribute("Extension")?.lowercase()?.let(defaults::add)
                "Override" -> element.getAttribute("PartName")
                    ?.removePrefix("/")
                    ?.let(overrides::add)
            }
        }
        entryNames.forEach { name ->
            if (name == "[Content_Types].xml") return@forEach
            val covered = name in overrides ||
                name.substringAfterLast('.', "").lowercase() in defaults
            if (!covered) {
                issues += PackageIssue.warning(
                    "CONTENT_TYPE_MISSING",
                    "Package part '$name' has no content-type default or override."
                )
            }
        }
    }

    private fun validateRelationships(
        rels: org.w3c.dom.Document,
        relsPath: String,
        entryNames: Set<String>,
        issues: MutableList<PackageIssue>
    ) {
        // "word/_rels/document.xml.rels" describes targets relative to "word/";
        // "_rels/.rels" at the package root owns "".
        val ownerDir = if (relsPath == "_rels/.rels") "" else relsPath.substringBefore("/_rels/")
        val nodes = rels.getElementsByTagNameNS(relationshipsNs, "Relationship")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            val target = element.getAttribute("Target") ?: continue
            if (target.isBlank() || target.startsWith("http://") || target.startsWith("https://")) continue
            val resolved = resolveTarget(ownerDir, target)
            if (resolved !in entryNames) {
                issues += PackageIssue.error(
                    "RELATIONSHIP_TARGET_MISSING",
                    "Relationship target '$target' in '$relsPath' does not exist in the package."
                )
            }
        }
    }

    private fun resolveTarget(ownerDir: String, target: String): String {
        val raw = if (target.startsWith("/")) target.removePrefix("/") else {
            val base = if (ownerDir.isEmpty()) "" else "$ownerDir/"
            base + target
        }
        val segments = mutableListOf<String>()
        raw.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments += segment
            }
        }
        return segments.joinToString("/")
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

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry: ZipEntry = zip.nextEntry ?: break
                entries[entry.name] = zip.readBytes()
            }
        }
        return entries
    }
}
