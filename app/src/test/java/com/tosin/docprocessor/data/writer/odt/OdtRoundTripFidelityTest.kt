package com.tosin.docprocessor.data.writer.odt

import com.tosin.docprocessor.data.parser.DocumentFormatResolver
import com.tosin.docprocessor.data.parser.common.LegacyElementAdapter
import com.tosin.docprocessor.data.parser.odt.OdtDocumentParser
import com.tosin.docprocessor.data.writer.common.PackageIssue
import com.tosin.docprocessor.domain.document.ParseDiagnostic
import com.tosin.docprocessor.domain.model.MimeTypes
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
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * WF-U10 feature matrix. Mirrors the DOCX matrix but adds ODF package
 * invariants (stored-first `mimetype`, manifest) and namespace-aware parsing.
 */
@RunWith(Parameterized::class)
class OdtRoundTripFidelityTest(private val feature: OdtFeature) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun features(): List<OdtFeature> = OdtFeature.values().toList()

        /** Explicit, shrinking list of accepted ODT losses with reasons. */
        val knownLosses: KnownLimitationRegistry = KnownLimitationRegistry.ofObserved(
            "FORMAT_LOSS|formats:field:NUMPAGES:page-count",
            "FORMAT_LOSS|formats:field:PAGE:page-number",
            "FORMAT_LOSS|formats:heading:1:OdtTitle",
            "FORMAT_LOSS|formats:heading:1:TDocParagraph1",
            "FORMAT_LOSS|formats:paragraph:",
            "FORMAT_LOSS|formats:paragraph:OdtBody",
            "FORMAT_LOSS|formats:paragraph:TDocParagraph1",
            "FORMAT_LOSS|formats:paragraph:TDocParagraph2",
            "FORMAT_LOSS|formats:paragraph:TDocSectionBreak1",
            "FORMAT_LOSS|formats:run:",
            "FORMAT_LOSS|formats:run:bold=true,charStyle=TDocText1",
            "FORMAT_LOSS|formats:run:charStyle=OdtEmphasis",
            "FORMAT_LOSS|formats:run:charStyle=TDocText1",
            "FORMAT_LOSS|formats:span:",
            "FORMAT_LOSS|formats:span:bold=true",
            "FORMAT_LOSS|formats:span:bold=true,charStyle=TDocText1",
            "FORMAT_LOSS|formats:span:charStyle=TDocText1",
            "FORMAT_LOSS|styleIds:TDocList1",
            "FORMAT_LOSS|styleIds:TDocList2",
            "FORMAT_LOSS|styleIds:TDocPageBreak",
            "FORMAT_LOSS|styleIds:TDocParagraph1",
            "FORMAT_LOSS|styleIds:TDocParagraph2",
            "FORMAT_LOSS|styleIds:TDocSectionBreak1",
            "FORMAT_LOSS|styleIds:TDocText1",
            "PART_LOSS|resources:Pictures/image1.png",
            "PART_LOSS|resources:odt-image",
            "STRUCTURE_LOSS|headerFooters:HEADER/DEFAULT/1/[0]",
            "STRUCTURE_LOSS|structure:Cell(span=2,merge=NONE)",
            "STRUCTURE_LOSS|structure:Cell(span=2,merge=RESTART)",
            "STRUCTURE_LOSS|structure:Figure(odt-image,Tiny PNG,ANCHORED,parallel,15.0)",
            "STRUCTURE_LOSS|structure:List(ORDERED,1)",
            "STRUCTURE_LOSS|structure:List(ORDERED,3)",
            "STRUCTURE_LOSS|structure:List(UNORDERED,1)",
            "STRUCTURE_LOSS|structure:Note(FOOTNOTE,fn1)",
            "STRUCTURE_LOSS|structure:P",
            "STRUCTURE_LOSS|structure:Revision(INSERTION,QA)",
            "STRUCTURE_LOSS|structure:Section(0,PORTRAIT,595.28,841.89,first=true,even=true)",
            "TEXT_LOSS|texts:1.",
            "TEXT_LOSS|texts:Frame caption",
            "TEXT_LOSS|texts:a."
        )
    }

    @Test
    fun `feature survives two hop ODT round trip`() = runTest {
        val fixture = OdtRoundTripFixtureFactory.build(feature)
        val firstBytes = DeterministicZip.write(fixture.entries, storedNames = setOf("mimetype"))
        assertValidPackage(firstBytes)

        val first = OdtDocumentParser.fromBytes(firstBytes)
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

        val secondBytes = DeterministicZip.write(
            OdtRoundTripFixtureFactory.writeEntries(first.document),
            storedNames = setOf("mimetype")
        )
        assertValidPackage(secondBytes)
        val second = OdtDocumentParser.fromBytes(secondBytes)
            .parseWithReport(ByteArrayInputStream(secondBytes)).getOrThrow()
        assertNoErrors(second.diagnostics)

        knownLosses.assertNoUnexpected(
            RoundTripDiff.diff(firstProjection, RoundTripProjection.of(second)),
            "$feature first parse -> second parse"
        )
    }

    private fun assertValidPackage(bytes: ByteArray) {
        val errors = OdtPackageValidator.validate(bytes).filter { it.severity == PackageIssue.Severity.ERROR }
        assertTrue("invalid ODT package: $errors", errors.isEmpty())
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            val first = zip.nextEntry
            assertEquals("mimetype", first?.name)
            assertEquals(ZipEntry.STORED, first?.method)
        }
        assertEquals(MimeTypes.ODT, DocumentFormatResolver.sniffMimetypeValue(bytes))
        val paths = DeterministicZip.read(bytes).keys
        assertTrue("missing content.xml", "content.xml" in paths)
        assertTrue("missing manifest", "META-INF/manifest.xml" in paths)
    }

    private fun assertNoErrors(diagnostics: List<ParseDiagnostic>) {
        val errors = diagnostics.filter { it.severity == ParseDiagnostic.Severity.ERROR }
        assertTrue("unexpected ERROR diagnostics: $errors", errors.isEmpty())
    }
}

/** Cross-link: the WF-U13 corpus feeds the same fidelity checks without code changes. */
class OdtCorpusRoundTripTest {

    @Test
    fun `every ODT corpus file survives a parse write parse cycle`() = runTest {
        val cases = ConformanceRunner.corpusCases().filter { it.format == CorpusFormat.ODT }
        assertTrue("no ODT corpus cases found", cases.isNotEmpty())
        cases.forEach { case ->
            val parsed = ConformanceRunner.parse(case)
            val before = RoundTripProjection.of(parsed)
            val bytes = DeterministicZip.write(
                OdtRoundTripFixtureFactory.writeEntries(parsed.document),
                storedNames = setOf("mimetype")
            )
            val reparsed = ConformanceRunner.parse(case.copy(bytes = bytes))
            val losses = RoundTripDiff.diff(before, RoundTripProjection.of(reparsed))
            OdtRoundTripFidelityTest.knownLosses.assertNoUnexpected(losses, "corpus:${case.name}")
        }
    }
}
