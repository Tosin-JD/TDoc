package com.tosin.docprocessor.data.parser

import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.DocumentFormat
import com.tosin.docprocessor.testing.ConformanceCaseResult
import com.tosin.docprocessor.testing.ConformanceRunner
import com.tosin.docprocessor.testing.ConformanceSummary
import kotlinx.coroutines.test.runTest
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * WF-U13 corpus runner. Every committed corpus file and every in-memory hostile
 * case is parsed with the app's own format resolver + parsers and compared with
 * a readable JSON summary. Run with
 * `-Dtdoc.updateConformance=true` (or `TDOC_UPDATE_CONFORMANCE=true`) after a
 * reviewed parser change to regenerate expectations.
 */
@RunWith(Parameterized::class)
class ParserConformanceTest(private val caseName: String) {

    private val case = ConformanceRunner.allCases().first { it.name == caseName }

    companion object {
        private val results = mutableListOf<ConformanceCaseResult>()

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<String> = ConformanceRunner.allCases().map { it.name }

        @JvmStatic
        @AfterClass
        fun writeReport() {
            val report = ConformanceRunner.writeReport(results)
            println("Conformance report written to ${report.absolutePath}")
            results.clear()
        }
    }

    @Test
    fun `parsed summary matches expected JSON`() = runTest {
        val actual = parseSummary()
        val expectedJson = ConformanceRunner.readExpected(case.name)
        val actualJson = actual.toJson()

        when {
            expectedJson == null && ConformanceRunner.updateEnabled -> {
                ConformanceRunner.writeExpected(case.name, actualJson)
                results += ConformanceCaseResult(case.name, true, "baseline generated")
            }

            expectedJson == null -> {
                results += ConformanceCaseResult(case.name, false, "missing expected JSON")
                error("${case.name}: missing expected JSON; run with -Dtdoc.updateConformance=true")
            }

            ConformanceSummary.fromJson(expectedJson) == actual -> {
                results += ConformanceCaseResult(case.name, true, "match")
            }

            ConformanceRunner.updateEnabled -> {
                ConformanceRunner.writeExpected(case.name, actualJson)
                results += ConformanceCaseResult(case.name, true, "baseline updated")
            }

            else -> {
                results += ConformanceCaseResult(case.name, false, "summary mismatch")
                assertEquals(
                    "${case.name}: summary mismatch (run with -Dtdoc.updateConformance=true to review)",
                    ConformanceSummary.fromJson(expectedJson).toJson(),
                    actualJson
                )
            }
        }
    }

    @Test
    fun `feature corpus files parse without ERROR diagnostics`() = runTest {
        if (case.category != "feature") return@runTest // hostile/edge cases are graded by their summary
        val result = ConformanceRunner.parse(case)
        val errors = result.diagnostics.filter { it.severity == ParseDiagnostic.Severity.ERROR }
        assertTrue("${case.name}: ERROR diagnostics: $errors", errors.isEmpty())
    }

    @Test
    fun `persisted DOCX and ODT fixtures resolve to their declared format`() {
        if (case.path.isEmpty()) return
        val resolved = DocumentFormatResolver.resolve(
            fileName = case.fileName,
            reportedMime = null,
            magic = case.bytes.copyOfRange(0, minOf(case.bytes.size, 4)),
            zipEntries = DocumentFormatResolver.sniffZipEntries(case.bytes),
            odfMimetype = DocumentFormatResolver.sniffMimetypeValue(case.bytes)
        )
        val expected = if (case.format.name == "DOCX") DocumentFormat.DOCX else DocumentFormat.ODT
        assertEquals("${case.name}: format resolution", expected, resolved)
    }

    private suspend fun parseSummary(): ConformanceSummary = try {
        ConformanceSummary.from(ConformanceRunner.parse(case), case.format.name)
    } catch (e: Exception) {
        ConformanceSummary.failed(case.format.name, e)
    }
}
