package com.tosin.docprocessor.benchmark

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Deterministic, dependency-free fixtures for the benchmark harness.
 *
 * The benchmark module deliberately does **not** depend on `:app` (an Android
 * application cannot be a library dependency, and touching app sources is out
 * of scope for this work). These fixtures therefore generate seeded text and
 * minimal ZIP payloads. They exercise I/O and collection costs with a fixed
 * workload, but they are NOT valid DOCX/ODT files and they do NOT exercise the
 * production parsers/writers. See docs/profiling.md for the boundary and for
 * the app-side stages that still need a device-side hook.
 */
enum class FixtureSize(val paragraphs: Int, val approximatePages: Int) {
    SMALL(100, 5),
    MEDIUM(500, 25),
    LARGE(1_000, 50),
    LARGE_DOCUMENT(10_000, 500),
}

enum class FixtureFormat(val mimeType: String, val mainEntry: String) {
    ODT("application/vnd.oasis.opendocument.text", "content.xml"),
    DOCX(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "word/document.xml",
    ),
}

data class BenchmarkFixture(
    val name: String,
    val paragraphs: List<String>,
    val expectedElementCount: Int,
    val approximatePages: Int,
    val contentHash: String,
    val plainTextBytes: Long,
) {
    val plainText: String get() = paragraphs.joinToString("\n")
}

object BenchmarkFixtures {

    private const val FIXTURE_MANIFEST_ENTRY = "benchmark-fixture.properties"
    private const val TEXT_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789 "

    fun create(size: FixtureSize): BenchmarkFixture {
        val paragraphs = List(size.paragraphs) { index -> seededParagraph(index, size.paragraphs) }
        val text = paragraphs.joinToString("\n")
        return BenchmarkFixture(
            name = "${size.name.lowercase(Locale.US)}-${size.paragraphs}",
            paragraphs = paragraphs,
            expectedElementCount = size.paragraphs,
            approximatePages = size.approximatePages,
            contentHash = sha256(text),
            plainTextBytes = text.toByteArray(Charsets.UTF_8).size.toLong(),
        )
    }

    /** Stable pseudo-random text; no [Random] so results are reproducible. */
    fun seededText(seed: Int, length: Int): String {
        require(length >= 0) { "length must be non-negative" }
        var state = (((seed.toLong() * 2_654_435_761L) + 1L) and 0x7fff_ffffL) or 1L
        val out = StringBuilder(length)
        repeat(length) {
            state = (state * 1_103_515_245L + 12_345L) and 0x7fff_ffffL
            out.append(TEXT_ALPHABET[(state ushr 7).toInt() % TEXT_ALPHABET.length])
        }
        return out.toString()
    }

    fun seededParagraph(index: Int, salt: Int): String {
        val label = "p" + index.toString().padStart(6, '0')
        return "$label: ${seededText(seed = index * 31 + salt, length = 96)}"
    }

    /**
     * Builds a deterministic ZIP payload with the entry layout the real
     * formats use, plus a manifest used by [verifyPackage]. This is a timing
     * fixture only; it is not a spec-compliant office document.
     */
    fun createPackage(fixture: BenchmarkFixture, format: FixtureFormat): ByteArray {
        val paragraphXml = when (format) {
            FixtureFormat.ODT -> fixture.paragraphs.joinToString("") { "<text:p>$it</text:p>" }
            FixtureFormat.DOCX -> fixture.paragraphs.joinToString("") {
                "<w:p><w:r><w:t xml:space=\"preserve\">$it</w:t></w:r></w:p>"
            }
        }
        val mainXml = when (format) {
            FixtureFormat.ODT -> """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0">
<office:body><office:text>$paragraphXml</office:text></office:body>
</office:document-content>"""
            FixtureFormat.DOCX -> """<?xml version="1.0" encoding="UTF-8"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$paragraphXml</w:body></w:document>"""
        }
        val entries = LinkedHashMap<String, ByteArray>()
        entries[FIXTURE_MANIFEST_ENTRY] = manifest(fixture).toByteArray(Charsets.UTF_8)
        when (format) {
            FixtureFormat.ODT -> {
                entries["mimetype"] = format.mimeType.toByteArray(Charsets.UTF_8)
                entries[format.mainEntry] = mainXml.toByteArray(Charsets.UTF_8)
            }
            FixtureFormat.DOCX -> {
                entries["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="xml" ContentType="application/xml"/></Types>""".toByteArray(Charsets.UTF_8)
                entries[format.mainEntry] = mainXml.toByteArray(Charsets.UTF_8)
            }
        }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(entryFor(name, bytes, format))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** Re-opens the generated ZIP and validates the manifest and required entries. */
    fun verifyPackage(bytes: ByteArray, fixture: BenchmarkFixture, format: FixtureFormat): Boolean {
        val names = HashSet<String>()
        var manifestText: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                names += entry.name
                val content = zip.readBytes()
                if (entry.name == FIXTURE_MANIFEST_ENTRY) {
                    manifestText = String(content, Charsets.UTF_8)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val manifest = manifestText ?: return false
        val fields = manifest.lineSequence().associate { line ->
            val split = line.indexOf('=')
            if (split > 0) line.substring(0, split) to line.substring(split + 1) else "" to ""
        }
        return names.contains(format.mainEntry) &&
            (format == FixtureFormat.DOCX || names.contains("mimetype")) &&
            (format == FixtureFormat.ODT || names.contains("[Content_Types].xml")) &&
            fields["fixture"] == fixture.name &&
            fields["elements"] == fixture.expectedElementCount.toString() &&
            fields["contentHash"] == fixture.contentHash
    }

    private fun manifest(fixture: BenchmarkFixture): String = buildString {
        append("fixture=").append(fixture.name).append('\n')
        append("elements=").append(fixture.expectedElementCount).append('\n')
        append("contentHash=").append(fixture.contentHash).append('\n')
    }

    private fun entryFor(name: String, bytes: ByteArray, format: FixtureFormat): ZipEntry {
        // ODT stores `mimetype` first and uncompressed; mirror that convention
        // so write/read costs resemble the real container even in the fixture.
        if (format == FixtureFormat.ODT && name == "mimetype") {
            val crc = CRC32().apply { update(bytes) }
            return ZipEntry(name).apply {
                method = ZipEntry.STORED
                size = bytes.size.toLong()
                compressedSize = size
                crc.value.let { this.crc = it }
            }
        }
        return ZipEntry(name)
    }

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
