package com.tosin.docprocessor.benchmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Host-side checks for the pure aggregation half of PowerSampler. */
class PowerAggregationTest {

    @Test
    fun aggregatesBatteryDeltaAndMaxThermal() {
        val samples = listOf(
            sample(elapsed = 0, level = 80, thermal = 0),
            sample(elapsed = 1_000, level = 77, thermal = 1),
            sample(elapsed = 2_000, level = 71, thermal = 2),
            sample(elapsed = 3_000, level = 65, thermal = 1),
        )

        val result = PowerAggregationEngine.aggregate(samples)

        assertEquals(4, result.sampleCount)
        assertEquals(4, result.validBatterySamples)
        assertEquals(80, result.startBatteryLevel)
        assertEquals(65, result.endBatteryLevel)
        assertEquals(-15, result.batteryDelta)
        assertEquals(2, result.maxThermalStatus)
        assertEquals(0, result.chargingSamples)
        assertEquals(0L, result.firstElapsedMs)
        assertEquals(3_000L, result.lastElapsedMs)
        assertTrue(result.batteryDeltaIsRepresentative)
    }

    @Test
    fun invalidReadingsAreIgnored() {
        val samples = listOf(
            sample(elapsed = -1, level = 90, thermal = 5), // negative elapsed discarded
            sample(elapsed = 0, level = -1, thermal = -1), // bad battery/thermal
            sample(elapsed = 1_000, level = 101, thermal = 3), // out-of-range battery
            sample(elapsed = 2_000, level = 50, thermal = 1),
        )

        val result = PowerAggregationEngine.aggregate(samples)

        assertEquals(4, result.sampleCount)
        assertEquals(1, result.validBatterySamples)
        assertEquals(0, result.batteryDelta)
        // Thermal is validated independently of battery validity.
        assertEquals(3, result.maxThermalStatus)
    }

    @Test
    fun missingThermalStatusIsNull() {
        val samples = listOf(
            sample(elapsed = 0, level = 60, thermal = null),
            sample(elapsed = 1_000, level = 58, thermal = null),
        )

        val result = PowerAggregationEngine.aggregate(samples)

        assertNull(result.maxThermalStatus)
        assertEquals(-2, result.batteryDelta)
    }

    @Test
    fun chargingSamplesAreFlaggedAsNonRepresentative() {
        val samples = listOf(
            sample(elapsed = 0, level = 40, charging = false),
            sample(elapsed = 1_000, level = 45, charging = true, plugged = 2),
        )

        val result = PowerAggregationEngine.aggregate(samples)

        assertEquals(1, result.chargingSamples)
        assertEquals(5, result.batteryDelta)
        assertFalse(result.batteryDeltaIsRepresentative)
    }

    @Test
    fun emptyInputProducesNullAggregates() {
        val result = PowerAggregationEngine.aggregate(emptyList())

        assertEquals(0, result.sampleCount)
        assertNull(result.startBatteryLevel)
        assertNull(result.endBatteryLevel)
        assertNull(result.batteryDelta)
        assertNull(result.maxThermalStatus)
        assertNull(result.firstElapsedMs)
        assertNull(result.lastElapsedMs)
        assertFalse(result.batteryDeltaIsRepresentative)
    }

    @Test
    fun summaryContainsKeyFields() {
        val summary = PowerAggregationEngine
            .aggregate(listOf(sample(elapsed = 0, level = 50, thermal = 0)))
            .summary()

        assertTrue(summary.contains("samples=1"))
        assertTrue(summary.contains("maxThermal=0"))
    }

    private fun sample(
        elapsed: Long,
        level: Int,
        thermal: Int? = null,
        charging: Boolean = false,
        plugged: Int = 0,
    ) = PowerSample(
        elapsedMs = elapsed,
        batteryLevel = level,
        charging = charging,
        plugged = plugged,
        thermalStatus = thermal,
    )
}
