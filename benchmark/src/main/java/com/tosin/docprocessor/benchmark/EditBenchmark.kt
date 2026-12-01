package com.tosin.docprocessor.benchmark

import android.util.Log
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import org.junit.Rule
import java.util.ArrayDeque
import kotlin.math.ceil

/**
 * Editing workload plus a frame-timing pass against the installed app.
 *
 * The in-process part appends 100..1,000 deterministic paragraphs and compares
 * full vs incremental pagination estimates. It is a harness proxy: it cannot
 * call `EditorViewModel.applyMutation` or `ThumbTextField` without an app
 * dependency. The Macrobenchmark part still uses the real app UI for dropped
 * frames during print-layout scrolling.
 */
class EditBenchmark(
    private val targetPackage: String = BenchmarkTarget.PACKAGE_NAME,
) {

    @get:Rule
    val rule: MacrobenchmarkRule = MacrobenchmarkRule()

    data class EditResult(
        val paragraphCount: Int,
        val finalHash: String,
        val undoDepth: Int,
        val editMedianNs: Long,
        val editP95Ns: Long,
        val fullPaginateMedianNs: Long,
        val incrementalPaginateMedianNs: Long,
    )

    fun runEditWorkload(
        minParagraphs: Int = 100,
        maxParagraphs: Int = 1_000,
    ): EditResult {
        val fixture = BenchmarkFixtures.create(FixtureSize.LARGE)
        require(fixture.paragraphs.size in minParagraphs..maxParagraphs) {
            "Fixture size ${fixture.paragraphs.size} outside $minParagraphs..$maxParagraphs"
        }

        val document = ArrayList<String>(fixture.paragraphs.size)
        val undoStack = ArrayDeque<Int>()
        val editTimes = ArrayList<Long>(fixture.paragraphs.size)
        val fullTimes = ArrayList<Long>(fixture.paragraphs.size)
        val incrementalTimes = ArrayList<Long>(fixture.paragraphs.size)
        var cumulativeLines = 0

        fixture.paragraphs.forEach { paragraph ->
            val editStart = System.nanoTime()
            document += paragraph
            undoStack.addLast(document.size)
            editTimes += System.nanoTime() - editStart

            val fullStart = System.nanoTime()
            val fullPages = pagesForLines(document.sumOf(::linesFor))
            fullTimes += System.nanoTime() - fullStart

            val incrementalStart = System.nanoTime()
            cumulativeLines += linesFor(paragraph)
            val incrementalPages = pagesForLines(cumulativeLines)
            incrementalTimes += System.nanoTime() - incrementalStart

            check(fullPages == incrementalPages) {
                "Full/incremental pagination diverged at ${document.size} paragraphs"
            }
        }

        val finalText = document.joinToString("\n")
        val finalHash = BenchmarkFixtures.sha256(finalText)
        check(finalHash == fixture.contentHash) { "Final text differs from fixture" }
        check(undoStack.size == fixture.expectedElementCount) { "Undo history is incomplete" }
        check(undoStack.peekLast() == document.size) { "Undo snapshot does not match final state" }

        val result = EditResult(
            paragraphCount = document.size,
            finalHash = finalHash,
            undoDepth = undoStack.size,
            editMedianNs = TimingStats.median(editTimes),
            editP95Ns = TimingStats.percentile(editTimes, 0.95),
            fullPaginateMedianNs = TimingStats.median(fullTimes),
            incrementalPaginateMedianNs = TimingStats.median(incrementalTimes),
        )
        Log.i(
            BenchmarkTarget.TAG,
            "edit paragraphs=${result.paragraphCount} undo=${result.undoDepth} " +
                "editMedian=${TimingStats.formatMs(result.editMedianNs)} " +
                "editP95=${TimingStats.formatMs(result.editP95Ns)} " +
                "fullPaginate=${TimingStats.formatMs(result.fullPaginateMedianNs)} " +
                "incrementalPaginate=${TimingStats.formatMs(result.incrementalPaginateMedianNs)} " +
                "finalHash=${finalHash.take(12)}",
        )
        return result
    }

    /** Measures dropped frames while scrolling the app's print layout. */
    fun measureScrollFrames(size: FixtureSize = FixtureSize.LARGE_DOCUMENT) {
        val fixture = BenchmarkFixtures.create(size)
        check(fixture.approximatePages >= 500) { "Scroll fixture should be a long document" }

        rule.measureRepeated(
            packageName = targetPackage,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.DEFAULT,
            startupMode = StartupMode.WARM,
            iterations = 3,
        ) {
            startActivityAndWait()
            BenchmarkUi.assertAppInForeground(targetPackage)
            repeat(SCROLL_SWIPES) { BenchmarkUi.swipeUp() }
        }

        Log.i(
            BenchmarkTarget.TAG,
            "scroll fixture=${fixture.name} pages=${fixture.approximatePages} " +
                "swipes=$SCROLL_SWIPES (frame metrics emitted by Macrobenchmark)",
        )
    }

    private fun linesFor(text: String): Int = 1 + ceil(text.length / 90.0).toInt()

    private fun pagesForLines(lines: Int): Int = (lines + LINES_PER_PAGE - 1) / LINES_PER_PAGE

    private companion object {
        const val LINES_PER_PAGE = 45
        const val SCROLL_SWIPES = 12
    }
}
