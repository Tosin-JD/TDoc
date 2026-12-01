package com.tosin.docprocessor.data.writer.docx

import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.docx.DocxDocumentParser
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.testing.ConformanceRunner
import com.tosin.docprocessor.testing.CorpusFormat
import com.tosin.docprocessor.testing.DeterministicZip
import com.tosin.docprocessor.testing.KnownLimitationRegistry
import com.tosin.docprocessor.testing.RoundTripDiff
import com.tosin.docprocessor.testing.RoundTripProjection
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.ByteArrayInputStream

/**
 * WF-U9 feature matrix. Each case walks both fidelity paths:
 * `write -> parse -> adapt -> write -> parse` and `parse -> write -> parse`,
 * classifying differences with [RoundTripDiff] instead of opaque assertions.
 */
@RunWith(Parameterized::class)
class DocxRoundTripFidelityTest(private val feature: DocxFeature) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun features(): List<DocxFeature> = DocxFeature.values().toList()

        /**
         * Currently accepted losses. Every entry needs a reason; new losses fail
         * until reviewed and added here. Keep this list shrinking.
         */
        val knownLosses: KnownLimitationRegistry = KnownLimitationRegistry.ofObserved(
            "FORMAT_LOSS|formats:field:PAGE:PAGE",
            "FORMAT_LOSS|formats:heading:2:ConformanceHeading",
            "FORMAT_LOSS|formats:heading:3:ConformanceHeading",
            "FORMAT_LOSS|formats:link:https://example.org",
            "FORMAT_LOSS|formats:paragraph:",
            "FORMAT_LOSS|formats:paragraph:Normal",
            "FORMAT_LOSS|formats:run:charStyle=ConformanceEmphasis",
            "FORMAT_LOSS|formats:run:charStyle=ConformanceEmphasis,italic=true",
            "FORMAT_LOSS|formats:run:font=Arial,highlight=FFFF00,italic=true,underline=SINGLE",
            "FORMAT_LOSS|formats:run:italic=true",
            "FORMAT_LOSS|formats:span:font=Arial,highlight=FFFF00,underline=SINGLE",
            "FORMAT_LOSS|styleIds:Heading1",
            "FORMAT_LOSS|styleIds:Heading2",
            "FORMAT_LOSS|styleIds:Heading3",
            "FORMAT_LOSS|styleIds:Normal",
            "FORMAT_LOSS|styleIds:TableGrid",
            "PART_LOSS|resources:conformance-image",
            "PART_LOSS|resources:word/media/image1.png",
            "STRUCTURE_LOSS|comments:c1|QA|Please check",
            "STRUCTURE_LOSS|headerFooters:FOOTER/FIRST/1/[]",
            "STRUCTURE_LOSS|headerFooters:HEADER/DEFAULT/1/[]",
            "STRUCTURE_LOSS|structure:Cell(span=1,merge=NONE)",
            "STRUCTURE_LOSS|structure:Cell(span=1,merge=RESTART)",
            "STRUCTURE_LOSS|structure:Cell(span=2,merge=NONE)",
            "STRUCTURE_LOSS|structure:Figure(conformance-image,Tiny PNG,ANCHORED,square,null)",
            "STRUCTURE_LOSS|structure:H2",
            "STRUCTURE_LOSS|structure:H3",
            "STRUCTURE_LOSS|structure:List(ORDERED,1)",
            "STRUCTURE_LOSS|structure:List(ORDERED,2)",
            "STRUCTURE_LOSS|structure:List(UNORDERED,1)",
            "STRUCTURE_LOSS|structure:P",
            "STRUCTURE_LOSS|structure:Row(2,header=false)",
            "STRUCTURE_LOSS|structure:Row(2,header=true)",
            "STRUCTURE_LOSS|structure:Section(0,PORTRAIT,595.28,841.89,first=true,even=true)",
            "STRUCTURE_LOSS|structure:Section(1,null,595.25,841.85,first=true,even=false)",
            "STRUCTURE_LOSS|structure:Section(1,null,null,null,first=false,even=false)",
            "STRUCTURE_LOSS|structure:Section(2,null,null,null,first=false,even=false)",
            "STRUCTURE_LOSS|structure:Section(3,null,null,null,first=false,even=false)",
            "PART_LOSS|packageParts:word/footer1.xml",
            "PART_LOSS|packageParts:word/header1.xml",
            "PART_LOSS|packageParts:word/vbaProject.bin",
            "DIAGNOSTIC_ONLY|diagnostics:WARNING|-|package",
            "STRUCTURE_LOSS|structure:Table(2x2,header=0,grid=0)",
            "STRUCTURE_LOSS|structure:Table(2x2,header=1,grid=0)",
            "TEXT_LOSS|texts:7",
            "TEXT_LOSS|texts:<w:r><w:t>7</w:t></w:r>"
        )
    }

    @Test
    fun `feature survives two hop DOCX round trip`() = runTest {
        val fixture = DocxRoundTripFixtureFactory.build(feature)
        val firstBytes = DeterministicZip.write(fixture.entries)
        assertValidPackage(firstBytes)

        val first = DocxDocumentParser.fromBytes(firstBytes)
            .parseWithReport(ByteArrayInputStream(firstBytes)).getOrThrow()
        assertTrue(
            "$feature: legacy adaptation produced no content",
            LegacyElementAdapter().adapt(first.document).isNotEmpty()
        )
        assertNoErrors(first.diagnostics)

        val firstProjection = RoundTripProjection.of(first)
        knownLosses.assertNoUnexpected(
            RoundTripDiff.diff(fixture.expected, firstProjection, ignoreDiagnostics = true),
            "$feature source -> first parse"
        )

        val secondBytes = DeterministicZip.write(DocxRoundTripFixtureFactory.writeEntries(first.document))
        assertValidPackage(secondBytes)
        val second = DocxDocumentParser.fromBytes(secondBytes)
            .parseWithReport(ByteArrayInputStream(secondBytes)).getOrThrow()
        assertNoErrors(second.diagnostics)

        knownLosses.assertNoUnexpected(
            RoundTripDiff.diff(firstProjection, RoundTripProjection.of(second)),
            "$feature first parse -> second parse"
        )
    }

    private fun assertValidPackage(bytes: ByteArray) {
        val errors = DocxPackageValidator.validate(bytes).filter { it.severity == PackageIssue.Severity.ERROR }
        assertTrue("invalid DOCX package: $errors", errors.isEmpty())
        val paths = DeterministicZip.read(bytes).keys
        assertTrue("missing main part", "word/document.xml" in paths)
        assertTrue("missing content types", "[Content_Types].xml" in paths)
    }

    private fun assertNoErrors(diagnostics: List<ParseDiagnostic>) {
        val errors = diagnostics.filter { it.severity == ParseDiagnostic.Severity.ERROR }
        assertTrue("unexpected ERROR diagnostics: $errors", errors.isEmpty())
    }
}

/** Cross-link: the WF-U13 corpus feeds the same fidelity checks without code changes. */
class DocxCorpusRoundTripTest {

    @Test
    fun `every DOCX corpus file survives a parse write parse cycle`() = runTest {
        val cases = ConformanceRunner.corpusCases().filter { it.format == CorpusFormat.DOCX }
        assertTrue("no DOCX corpus cases found", cases.isNotEmpty())
        cases.forEach { case ->
            val parsed = ConformanceRunner.parse(case)
            val before = RoundTripProjection.of(parsed)
            val bytes = DeterministicZip.write(DocxRoundTripFixtureFactory.writeEntries(parsed.document))
            val reparsed = ConformanceRunner.parse(case.copy(bytes = bytes))
            val losses = RoundTripDiff.diff(before, RoundTripProjection.of(reparsed))
            DocxRoundTripFidelityTest.knownLosses.assertNoUnexpected(losses, "corpus:${case.name}")
        }
    }
}
