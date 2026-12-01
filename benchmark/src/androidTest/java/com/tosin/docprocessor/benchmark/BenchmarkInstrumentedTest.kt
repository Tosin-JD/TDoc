package com.tosin.docprocessor.benchmark

import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Thin JUnit4 wrappers around the harness in `src/main`. They exist so the
 * benchmark classes can be shared with host-side checks while still being
 * discoverable by `connectedReleaseAndroidTest`.
 *
 * Requires the release build of com.tosin.docprocessor installed on a physical
 * device; see docs/profiling.md.
 */
@RunWith(AndroidJUnit4::class)
class OpenDocumentBenchmarkTest {
    private val harness = OpenDocumentBenchmark()

    @get:Rule
    val rule: MacrobenchmarkRule get() = harness.rule

    @Test
    fun coldOpen() = harness.measureColdOpen()

    @Test
    fun warmOpenLargeDocument() = harness.measureWarmOpen(FixtureSize.LARGE_DOCUMENT)
}

@RunWith(AndroidJUnit4::class)
class EditBenchmarkTest {
    private val harness = EditBenchmark()

    @get:Rule
    val rule: MacrobenchmarkRule get() = harness.rule

    @Test
    fun editOneThousandParagraphs() {
        val result = harness.runEditWorkload()
        assertEquals(FixtureSize.LARGE.paragraphs, result.paragraphCount)
        assertEquals(result.paragraphCount, result.undoDepth)
        assertTrue(result.finalHash.isNotBlank())
    }

    @Test
    fun printLayoutScrollFrames() = harness.measureScrollFrames()
}

@RunWith(AndroidJUnit4::class)
class SaveExportBenchmarkTest {
    @Test
    fun saveAndReopenMediumDocument() {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val results = SaveExportBenchmark().runSave(FixtureSize.MEDIUM, cacheDir)
        assertEquals(FixtureFormat.entries.size, results.size)
        assertTrue(results.all { it.elementCount == FixtureSize.MEDIUM.paragraphs })
    }

    @Test
    fun saveLargeDocument() {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val results = SaveExportBenchmark().runLargeDocumentSave(cacheDir)
        assertTrue(results.isNotEmpty())
        assertTrue(results.all { it.outputBytes > 0 })
    }
}

@RunWith(AndroidJUnit4::class)
class PowerProfileBenchmarkTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val harness = PowerProfileBenchmark(context)

    @get:Rule
    val rule: MacrobenchmarkRule get() = harness.rule

    @Test
    fun coldOpenPower() = assertProfile(PowerScenario.COLD_OPEN)

    @Test
    fun scrollPower() = assertProfile(PowerScenario.SCROLL)

    @Test
    fun editPower() = assertProfile(PowerScenario.EDIT)

    @Test
    fun exportPower() = assertProfile(PowerScenario.EXPORT)

    @Test
    fun idleControl() = assertProfile(PowerScenario.IDLE)

    private fun assertProfile(scenario: PowerScenario) {
        val result = harness.runScenario(scenario)
        assertTrue(result.workloadCompleted)
        assertTrue(result.aggregation.sampleCount >= 2)
        assertEquals(scenario, result.scenario)
    }
}
