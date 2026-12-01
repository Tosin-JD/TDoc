package com.tosin.docprocessor.benchmark

import android.content.Context
import android.util.Log
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule

enum class PowerScenario { COLD_OPEN, SCROLL, EDIT, EXPORT, IDLE }

data class PowerScenarioResult(
    val scenario: PowerScenario,
    val profile: DeviceProfile,
    val aggregation: PowerAggregation,
    val workloadCompleted: Boolean,
)

/**
 * Instrumented battery/thermal profiling scenarios.
 *
 * Each scenario asserts both that its workload completed and that sampling
 * produced usable observations. Results are logged for manual transcription
 * into docs/profiling.md; there are no hard CI gates on power/thermal numbers.
 */
class PowerProfileBenchmark(
    private val context: Context,
    private val targetPackage: String = BenchmarkTarget.PACKAGE_NAME,
) {

    @get:Rule
    val rule: MacrobenchmarkRule = MacrobenchmarkRule()

    fun runScenario(scenario: PowerScenario): PowerScenarioResult {
        val profile = DeviceProfile.detect(context)
        val sampler = PowerSampler(context, intervalMs = SAMPLE_INTERVAL_MS)
        val (completed, aggregation) = try {
            sampler.sample { runWorkload(scenario) }
        } finally {
            sampler.close()
        }

        check(completed) { "Power workload $scenario did not complete" }
        check(aggregation.sampleCount >= 2) {
            "Expected at least two power samples for $scenario, got ${aggregation.sampleCount}"
        }
        Log.i(
            BenchmarkTarget.TAG,
            "power scenario=${scenario.name} profile=${profile.summary} " +
                "nearest=${profile.closestCommitted().name} ${aggregation.summary()} " +
                "thermalAvailable=${profile.thermalSupported}",
        )
        return PowerScenarioResult(scenario, profile, aggregation, completed)
    }

    private fun runWorkload(scenario: PowerScenario): Boolean = when (scenario) {
        PowerScenario.COLD_OPEN -> {
            measureAppFrames(StartupMode.COLD, 2, swipe = false)
            true
        }
        PowerScenario.SCROLL -> {
            measureAppFrames(StartupMode.WARM, 2, swipe = true)
            true
        }
        PowerScenario.EDIT -> EditBenchmark().runEditWorkload().paragraphCount > 0
        PowerScenario.EXPORT -> SaveExportBenchmark()
            .runSave(FixtureSize.MEDIUM, context.cacheDir)
            .isNotEmpty()
        PowerScenario.IDLE -> {
            // Baseline drift: app already open, no work performed.
            Thread.sleep(IDLE_DURATION_MS)
            true
        }
    }

    private fun measureAppFrames(mode: StartupMode, iterations: Int, swipe: Boolean) {
        rule.measureRepeated(
            packageName = targetPackage,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = mode,
            iterations = iterations,
        ) {
            startActivityAndWait()
            BenchmarkUi.assertAppInForeground(targetPackage)
            if (swipe) repeat(SCROLL_SWIPES) { BenchmarkUi.swipeUp() }
        }
    }

    private companion object {
        const val SAMPLE_INTERVAL_MS = 1_000L
        const val IDLE_DURATION_MS = 3_000L
        const val SCROLL_SWIPES = 10
    }
}
