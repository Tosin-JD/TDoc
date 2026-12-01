package com.tosin.docprocessor.benchmark

import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

/** Small pure-Kotlin statistics helpers shared by the timing harnesses. */
object TimingStats {

    fun median(values: List<Long>): Long = percentile(values, 0.5)

    /** Linear-interpolated percentile. Input is not mutated. */
    fun percentile(values: List<Long>, fraction: Double): Long {
        require(values.isNotEmpty()) { "at least one sample is required" }
        require(fraction in 0.0..1.0) { "fraction must be in 0.0..1.0" }
        val sorted = values.sorted()
        val position = fraction * (sorted.size - 1)
        val lower = floor(position).toInt()
        val upper = ceil(position).toInt()
        if (lower == upper) return sorted[lower]
        val weight = position - lower
        return sorted[lower] + ((sorted[upper] - sorted[lower]) * weight).toLong()
    }

    fun formatMs(nanos: Long): String = "%.3f ms".format(Locale.US, nanos / 1_000_000.0)
}
