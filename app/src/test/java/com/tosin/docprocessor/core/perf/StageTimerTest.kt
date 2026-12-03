package com.tosin.docprocessor.core.perf

import com.tosin.docprocessor.domain.diagnostics.DiagnosticEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM coverage for the production stage timer (P5-T07). */
class StageTimerTest {

    @Test
    fun recordsSamplesPerStage() {
        StageTimer.reset()
        StageTimer.record(DiagnosticEvent.Stage.PARSE, 1_000_000) // 1ms
        StageTimer.record(DiagnosticEvent.Stage.PARSE, 2_000_000) // 2ms
        StageTimer.record(DiagnosticEvent.Stage.PARSE, 3_000_000) // 3ms
        StageTimer.record(DiagnosticEvent.Stage.LAYOUT, 5_000_000) // 5ms

        val parse = StageTimer.stats(DiagnosticEvent.Stage.PARSE)!!
        assertEquals(3, parse.count)
        assertEquals(1.0, parse.minMillis, 0.001)
        assertEquals(3.0, parse.maxMillis, 0.001)
        assertEquals(2.0, parse.medianMillis, 0.001)

        val layout = StageTimer.stats(DiagnosticEvent.Stage.LAYOUT)!!
        assertEquals(1, layout.count)
        assertNull(StageTimer.stats(DiagnosticEvent.Stage.EXPORT))
    }

    @Test
    fun measureReturnsBlockResultAndRecords() {
        StageTimer.reset()
        val result = StageTimer.measure(DiagnosticEvent.Stage.RENDER) { 42 }
        assertEquals(42, result)
        assertEquals(1, StageTimer.stats(DiagnosticEvent.Stage.RENDER)!!.count)
    }

    @Test
    fun p95UsesNearestRank() {
        StageTimer.reset()
        repeat(100) { StageTimer.record(DiagnosticEvent.Stage.UI, it * 1_000_000L) }
        val stats = StageTimer.stats(DiagnosticEvent.Stage.UI)!!
        // Nearest-rank p95 of 0..99ms samples: rank 95 -> index 94 -> 94ms.
        assertEquals(94.0, stats.p95Millis, 0.001)
        assertEquals(0.0, stats.minMillis, 0.001)
        assertEquals(99.0, stats.maxMillis, 0.001)
    }

    @Test
    fun sampleWindowIsBounded() {
        StageTimer.reset()
        repeat(StageTimerSampleWindowProbe.OVER_LIMIT) {
            StageTimer.record(DiagnosticEvent.Stage.PARSE, 1_000_000L)
        }
        val stats = StageTimer.stats(DiagnosticEvent.Stage.PARSE)!!
        assertTrue(stats.count <= 512)
        assertEquals(512, stats.count)
    }

    @Test
    fun resetClearsAllStages() {
        StageTimer.reset()
        StageTimer.record(DiagnosticEvent.Stage.PARSE, 1_000_000L)
        StageTimer.reset()
        assertNull(StageTimer.stats(DiagnosticEvent.Stage.PARSE))
        assertTrue(StageTimer.allStats().isEmpty())
    }

    @Test
    fun negativeDurationsAreIgnored() {
        StageTimer.reset()
        StageTimer.record(DiagnosticEvent.Stage.PARSE, -5L)
        assertNull(StageTimer.stats(DiagnosticEvent.Stage.PARSE))
    }

    private object StageTimerSampleWindowProbe {
        const val OVER_LIMIT = 600
    }
}
