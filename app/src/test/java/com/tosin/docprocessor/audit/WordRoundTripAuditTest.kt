package com.tosin.docprocessor.audit

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.writer.docx.DocxDocumentWriter
import com.tosin.docprocessor.data.parser.util.DefaultZipExtractor
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * TEMPORARY AUDIT PROBE.
 *
 * Parses a document written by Microsoft Word, re-serialises it with TDoc's own
 * DOCX writer, and compares package part names. This measures real round-trip
 * fidelity on a file TDoc did not author — the committed conformance corpus is
 * entirely self-generated, so it cannot show this class of loss.
 */
class WordRoundTripAuditTest {

    @Test
    fun wordDocumentSurvivesTDocRoundTrip() = runTest {
        val dir = System.getenv("TDOC_AUDIT_DIR")
        assumeTrue("TDOC_AUDIT_DIR not set", dir != null)
        val file = File(dir!!, "My Document.docx")
        assumeTrue("missing ${file.path}", file.exists())

        val original = file.readBytes()
        val originalParts = partsOf(original).toSortedSet()

        val parsed = DocxDocumentParser.fromBytes(original)
            .parseEntries(DefaultZipExtractor().extract(ByteArrayInputStream(original)))

        val output = ByteArrayOutputStream()
        DocxDocumentWriter().write(parsed.document, output)
        val written = output.toByteArray()
        val writtenParts = partsOf(written).toSortedSet()

        println("===== WORD ROUND TRIP: ${file.name}")
        println("  original parts (${originalParts.size}):")
        originalParts.forEach { println("    $it") }
        println("  written parts (${writtenParts.size}):")
        writtenParts.forEach { println("    $it") }
        println("  DROPPED: ${(originalParts - writtenParts).sorted()}")
        println("  ADDED:   ${(writtenParts - originalParts).sorted()}")
        println("  headerFooters parsed: ${parsed.document.headerFooters.size}")
        println("  sections parsed: ${parsed.document.sections.size}")

        val reparsed = DocxDocumentParser.fromBytes(written)
            .parseEntries(DefaultZipExtractor().extract(ByteArrayInputStream(written)))
        println("  reparsed headerFooters: ${reparsed.document.headerFooters.size}")
        println("  reparsed blocks: ${reparsed.document.blocks.size} (was ${parsed.document.blocks.size})")
    }

    private fun partsOf(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                names += entry.name
                entry = zip.nextEntry
            }
        }
        return names
    }
}
