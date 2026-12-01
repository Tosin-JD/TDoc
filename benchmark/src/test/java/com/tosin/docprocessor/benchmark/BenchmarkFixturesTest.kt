package com.tosin.docprocessor.benchmark

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Host-side checks that fixture generation is deterministic and verifiable. */
class BenchmarkFixturesTest {

    @Test
    fun fixtureContentIsDeterministic() {
        val first = BenchmarkFixtures.create(FixtureSize.MEDIUM)
        val second = BenchmarkFixtures.create(FixtureSize.MEDIUM)

        assertEquals(first.contentHash, second.contentHash)
        assertEquals(first.paragraphs, second.paragraphs)
        assertEquals(FixtureSize.MEDIUM.paragraphs, first.expectedElementCount)
        assertEquals(first.paragraphs.size, first.expectedElementCount)
        assertEquals(first.plainTextBytes, second.plainTextBytes)
    }

    @Test
    fun seededTextIsStable() {
        assertEquals(BenchmarkFixtures.seededText(42, 128), BenchmarkFixtures.seededText(42, 128))
        assertFalse(BenchmarkFixtures.seededText(42, 128) == BenchmarkFixtures.seededText(43, 128))
    }

    @Test
    fun packagesRoundTripForBothFormats() {
        val fixture = BenchmarkFixtures.create(FixtureSize.SMALL)
        FixtureFormat.entries.forEach { format ->
            val bytes = BenchmarkFixtures.createPackage(fixture, format)
            assertTrue(bytes.isNotEmpty())
            assertTrue(BenchmarkFixtures.verifyPackage(bytes, fixture, format))
            assertArrayEquals(bytes, BenchmarkFixtures.createPackage(fixture, format))
        }
    }

    @Test
    fun tamperedPackageFailsVerification() {
        val fixture = BenchmarkFixtures.create(FixtureSize.SMALL)
        val otherFixture = BenchmarkFixtures.create(FixtureSize.LARGE)
        val mismatched = BenchmarkFixtures.createPackage(otherFixture, FixtureFormat.ODT)

        assertFalse(BenchmarkFixtures.verifyPackage(mismatched, fixture, FixtureFormat.ODT))
    }
}
