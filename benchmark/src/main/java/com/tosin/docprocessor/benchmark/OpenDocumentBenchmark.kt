package com.tosin.docprocessor.benchmark

import android.util.Log
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule

/**
 * Cold/warm launch of the installed TDoc release build.
 *
 * Macrobenchmark reports time-to-first-frame and frame timing. Because this
 * module cannot link against `:app`, the assertion checks that the target app
 * reached the foreground and that the generated workload is internally
 * consistent; it cannot assert the production parser's element count. That
 * assertion belongs in the app-side StageTiming test described in
 * docs/profiling.md.
 */
class OpenDocumentBenchmark(
    private val targetPackage: String = BenchmarkTarget.PACKAGE_NAME,
) {

    /** Exposed so the thin androidTest wrapper can register it with JUnit4. */
    @get:Rule
    val rule: MacrobenchmarkRule = MacrobenchmarkRule()

    fun measureColdOpen(size: FixtureSize = FixtureSize.MEDIUM) =
        measureOpen("cold", StartupMode.COLD, size)

    fun measureWarmOpen(size: FixtureSize = FixtureSize.MEDIUM) =
        measureOpen("warm", StartupMode.WARM, size)

    private fun measureOpen(label: String, mode: StartupMode, size: FixtureSize) {
        val fixture = BenchmarkFixtures.create(size)
        check(fixture.expectedElementCount == fixture.paragraphs.size) {
            "Fixture element count mismatch for ${fixture.name}"
        }
        check(fixture.contentHash.isNotBlank()) { "Fixture hash must not be blank" }

        rule.measureRepeated(
            packageName = targetPackage,
            metrics = listOf(StartupTimingMetric(), FrameTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = mode,
            iterations = BenchmarkTarget.DEFAULT_ITERATIONS,
        ) {
            startActivityAndWait()
            BenchmarkUi.assertAppInForeground(targetPackage)
        }

        Log.i(
            BenchmarkTarget.TAG,
            "open[$label] fixture=${fixture.name} elements=${fixture.expectedElementCount} " +
                "approxPages=${fixture.approximatePages} bytes=${fixture.plainTextBytes} " +
                "hash=${fixture.contentHash.take(12)} (metrics emitted by Macrobenchmark)",
        )
    }
}
