package com.tosin.docprocessor.core.perf

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import java.util.EnumMap
import kotlin.math.ceil

/**
 * In-process stage timer for the production pipeline (P5-T07).
 *
 * Records wall-clock durations for the coarse stages the profiling plan
 * gates on — [DiagnosticEvent.Stage.PARSE], [DiagnosticEvent.Stage.LAYOUT]
 * and [DiagnosticEvent.Stage.EXPORT] — so instrumented tests and on-device
 * diagnostics can report medians/p95 without a tracing dependency. Samples
 * are bounded; the recorder is safe to call from any thread.
 *
 * This is a measurement hook, not a benchmark: production thresholds are
 * enforced by the `:benchmark` module and `StageTimingInstrumentedTest`,
 * not here.
 */
object StageTimer {

    private const val MAX_SAMPLES_PER_STAGE = 512

    private val lock = Any()
    private val samples = EnumMap<DiagnosticEvent.Stage, ArrayDeque<Long>>(DiagnosticEvent.Stage::class.java)

    /** Times [block] and records the result under [stage]. */
    inline fun <T> measure(stage: DiagnosticEvent.Stage, block: () -> T): T {
        val start = System.nanoTime()
        try {
            return block()
        } finally {
            record(stage, System.nanoTime() - start)
        }
    }

    /** Suspend variant of [measure] for IO-bound stages (parse/write). */
    suspend inline fun <T> measureSuspend(
        stage: DiagnosticEvent.Stage,
        block: suspend () -> T
    ): T {
        val start = System.nanoTime()
        try {
            return block()
        } finally {
            record(stage, System.nanoTime() - start)
        }
    }

    /** Records an already-measured duration in nanoseconds. */
    fun record(stage: DiagnosticEvent.Stage, elapsedNanos: Long) {
        if (elapsedNanos < 0) return
        synchronized(lock) {
            val queue = samples.getOrPut(stage) { ArrayDeque(MAX_SAMPLES_PER_STAGE) }
            if (queue.size >= MAX_SAMPLES_PER_STAGE) queue.removeFirst()
            queue.addLast(elapsedNanos)
        }
    }

    /** Snapshot statistics for one stage, or null when nothing was recorded. */
    fun stats(stage: DiagnosticEvent.Stage): StageStats? = synchronized(lock) {
        val queue = samples[stage] ?: return null
        if (queue.isEmpty()) return null
        val sorted = queue.sorted()
        StageStats(
            count = sorted.size,
            minMillis = sorted.first() / NANOS_PER_MILLI,
            medianMillis = percentile(sorted, 0.5),
            p95Millis = percentile(sorted, 0.95),
            maxMillis = sorted.last() / NANOS_PER_MILLI
        )
    }

    /** All recorded stages with samples, for diagnostics dumps. */
    fun allStats(): Map<DiagnosticEvent.Stage, StageStats> = synchronized(lock) {
        DiagnosticEvent.Stage.entries.mapNotNull { stage ->
            stats(stage)?.let { stage to it }
        }.toMap()
    }

    fun reset() = synchronized(lock) { samples.clear() }

    private fun percentile(sortedNanos: List<Long>, fraction: Double): Double {
        if (sortedNanos.isEmpty()) return 0.0
        val rank = ceil(fraction * sortedNanos.size).toInt().coerceIn(1, sortedNanos.size) - 1
        return sortedNanos[rank] / NANOS_PER_MILLI
    }

    private const val NANOS_PER_MILLI = 1_000_000.0

    data class StageStats(
        val count: Int,
        val minMillis: Double,
        val medianMillis: Double,
        val p95Millis: Double,
        val maxMillis: Double
    ) {
        /** One-line Logcat/report form: `count=5 median=12.3ms p95=45.6ms max=78.9ms`. */
        override fun toString(): String =
            "count=$count median=${"%.1f".format(medianMillis)}ms " +
                    "p95=${"%.1f".format(p95Millis)}ms max=${"%.1f".format(maxMillis)}ms"
    }
}
