package com.tosin.docprocessor.audit

import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.testing.ConformanceSummary
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * TEMPORARY AUDIT HARNESS — not part of the product test suite.
 *
 * Runs the real rich DOCX parser over documents that were NOT produced by
 * TDoc's own writers, which is the one thing the conformance corpus cannot
 * prove (every committed fixture is self-generated, so round-trip is partly
 * circular). Prints a summary per file so the audit can quote actual numbers.
 *
 * Reads from a directory supplied by `-Dtdoc.audit.dir`, so no third-party
 * document is committed to the repository.
 */
class RealWorldInteropAuditTest {

    @Test
    fun parseExternalDocuments() {
        val dir = System.getProperty("tdoc.audit.dir") ?: System.getenv("TDOC_AUDIT_DIR")
        assumeTrue("tdoc.audit.dir not set", dir != null)
        val files = File(dir!!).listFiles { f -> f.extension.equals("docx", true) }
            ?.sortedBy { it.name }
            .orEmpty()
        assumeTrue("no .docx files in $dir", files.isNotEmpty())

        for (file in files) {
            val bytes = file.readBytes()
            val started = System.nanoTime()
            val result = runCatching {
                DocxDocumentParser.fromBytes(bytes).parseEntries(
                    com.tosin.docprocessor.data.parser.util.DefaultZipExtractor().extract(
                        java.io.ByteArrayInputStream(bytes)
                    )
                )
            }
            val elapsedMs = (System.nanoTime() - started) / 1_000_000.0

            println("===== AUDIT ${file.name} (${bytes.size} bytes)")
            result.fold(
                onSuccess = { parsed ->
                    val summary = ConformanceSummary.from(parsed, "docx")
                    println("  ok in ${"%.1f".format(elapsedMs)} ms")
                    println("  compatibility=${summary.compatibility}")
                    println("  blocks=${summary.blockCount} sections=${summary.sectionCount}")
                    println("  headerFooter=${summary.headerFooterCount} comments=${summary.commentCount} notes=${summary.noteCount}")
                    println("  textLength=${summary.textLength} opaque=${summary.opaqueNodeCount}")
                    println("  resources=${summary.resourceCount} mediaParts=${summary.mediaPartCount} parts=${summary.packagePartCount}")
                    println("  elementTypes=${summary.elementTypeCounts}")
                    println("  styles=${summary.styleIds.take(20)}")
                    println("  diagnostics=${summary.diagnostics.take(25)}")
                },
                onFailure = { failure ->
                    println("  PARSE FAILED in ${"%.1f".format(elapsedMs)} ms")
                    println("  ${failure::class.qualifiedName}: ${failure.message}")
                    failure.stackTrace.take(6).forEach { println("    at $it") }
                }
            )
        }
    }
}
