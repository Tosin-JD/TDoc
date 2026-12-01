package com.tosin.docprocessor.benchmark

/**
 * Constants describing the app under test. The benchmark module is standalone:
 * it drives the installed release build through public Android APIs and never
 * links against app classes.
 */
object BenchmarkTarget {
    const val PACKAGE_NAME = "com.tosin.docprocessor"
    const val TAG = "TDocBenchmark"
    const val DEFAULT_ITERATIONS = 5
}
