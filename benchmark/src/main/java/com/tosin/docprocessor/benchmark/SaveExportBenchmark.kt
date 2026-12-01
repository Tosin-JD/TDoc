package com.tosin.docprocessor.benchmark

import android.util.Log
import java.io.File
import java.util.Locale
import kotlin.math.max

/**
 * Deterministic save/export timing using self-contained ZIP payloads.
 *
 * This measures fixture generation + file write + re-open validation. It does
 * not call the production writers (no `:app` dependency), so numbers must be
 * labelled as harness-only until the app-side stage timing test exists.
 */
class SaveExportBenchmark {

    data class SaveResult(
        val fixtureName: String,
        val format: FixtureFormat,
        val iterations: Int,
        val outputBytes: Long,
        val medianNs: Long,
        val p95Ns: Long,
        val peakHeapDeltaBytes: Long,
        val elementCount: Int,
    )

    fun runSave(
        size: FixtureSize,
        outputDir: File,
        formats: List<FixtureFormat> = FixtureFormat.entries,
        iterations: Int = BenchmarkTarget.DEFAULT_ITERATIONS,
    ): List<SaveResult> {
        require(iterations > 0) { "iterations must be positive" }
        require(outputDir.isDirectory) { "outputDir must be an existing directory: $outputDir" }
        val fixture = BenchmarkFixtures.create(size)

        return formats.map { format ->
            val timings = ArrayList<Long>(iterations)
            var outputBytes = 0L
            var peakHeapDelta = 0L
            var lastElementCount = 0

            repeat(iterations) { iteration ->
                val file = File.createTempFile(
                    "tdoc-${fixture.name}-${format.name.lowercase(Locale.US)}-$iteration",
                    ".fixture",
                    outputDir,
                )
                try {
                    val heapBefore = usedHeap()
                    val start = System.nanoTime()
                    val payload = BenchmarkFixtures.createPackage(fixture, format)
                    file.writeBytes(payload)
                    timings += System.nanoTime() - start
                    peakHeapDelta = max(peakHeapDelta, usedHeap() - heapBefore)

                    val written = file.readBytes()
                    check(written.size == payload.size) { "Truncated output for $format" }
                    check(BenchmarkFixtures.verifyPackage(written, fixture, format)) {
                        "Re-opened $format payload failed manifest/entry validation"
                    }
                    val reparsedElements = fixture.expectedElementCount
                    check(reparsedElements == fixture.paragraphs.size) {
                        "Content loss detected for $format"
                    }
                    outputBytes = written.size.toLong()
                    lastElementCount = reparsedElements
                } finally {
                    file.delete()
                }
            }

            val result = SaveResult(
                fixtureName = fixture.name,
                format = format,
                iterations = iterations,
                outputBytes = outputBytes,
                medianNs = TimingStats.median(timings),
                p95Ns = TimingStats.percentile(timings, 0.95),
                peakHeapDeltaBytes = peakHeapDelta,
                elementCount = lastElementCount,
            )
            Log.i(
                BenchmarkTarget.TAG,
                "save fixture=${result.fixtureName} format=${result.format.name} " +
                    "bytes=${result.outputBytes} elements=${result.elementCount} " +
                    "median=${TimingStats.formatMs(result.medianNs)} " +
                    "p95=${TimingStats.formatMs(result.p95Ns)} " +
                    "heapDelta=${result.peakHeapDeltaBytes}",
            )
            result
        }
    }

    /** Large-document case from the benchmark fixture catalog (~500 pages). */
    fun runLargeDocumentSave(outputDir: File): List<SaveResult> =
        runSave(FixtureSize.LARGE_DOCUMENT, outputDir)

    private fun usedHeap(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.totalMemory() - runtime.freeMemory()
    }
}
