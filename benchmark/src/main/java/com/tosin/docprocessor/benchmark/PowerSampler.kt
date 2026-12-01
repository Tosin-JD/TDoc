package com.tosin.docprocessor.benchmark

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/** One battery/thermal observation. [thermalStatus] is null on API < 29. */
data class PowerSample(
    val elapsedMs: Long,
    val batteryLevel: Int,
    val charging: Boolean,
    val plugged: Int,
    val thermalStatus: Int?,
)

/** Plain aggregates; no Android types so this is JVM-unit-testable. */
data class PowerAggregation(
    val sampleCount: Int,
    val validBatterySamples: Int,
    val startBatteryLevel: Int?,
    val endBatteryLevel: Int?,
    val batteryDelta: Int?,
    val maxThermalStatus: Int?,
    val chargingSamples: Int,
    val firstElapsedMs: Long?,
    val lastElapsedMs: Long?,
) {
    val batteryDeltaIsRepresentative: Boolean
        get() = batteryDelta != null && chargingSamples == 0

    fun summary(): String = buildString {
        append("samples=$sampleCount validBattery=$validBatterySamples ")
        append("battery=$startBatteryLevel->$endBatteryLevel ")
        append("delta=${batteryDelta ?: "n/a"} ")
        append("chargingSamples=$chargingSamples ")
        append("maxThermal=${maxThermalStatus ?: "n/a"} ")
        append("elapsed=${firstElapsedMs ?: "n/a"}..${lastElapsedMs ?: "n/a"}ms")
    }
}

/** Pure aggregation: invalid readings are ignored, never clamped. */
object PowerAggregationEngine {
    fun aggregate(samples: List<PowerSample>): PowerAggregation {
        val usable = samples.filter { it.elapsedMs >= 0 }
        val batterySamples = usable.filter { it.batteryLevel in 0..100 }
        val thermalValues = usable.mapNotNull { it.thermalStatus }.filter { it >= 0 }
        val start = batterySamples.firstOrNull()?.batteryLevel
        val end = batterySamples.lastOrNull()?.batteryLevel

        return PowerAggregation(
            sampleCount = samples.size,
            validBatterySamples = batterySamples.size,
            startBatteryLevel = start,
            endBatteryLevel = end,
            batteryDelta = if (start != null && end != null) end - start else null,
            maxThermalStatus = thermalValues.maxOrNull(),
            chargingSamples = usable.count { it.charging },
            firstElapsedMs = usable.minByOrNull { it.elapsedMs }?.elapsedMs,
            lastElapsedMs = usable.maxByOrNull { it.elapsedMs }?.elapsedMs,
        )
    }
}

/**
 * Instrumentation-only power sampler. Battery status comes from the sticky
 * ACTION_BATTERY_CHANGED broadcast; thermal status uses the stable API 29+
 * [PowerManager.getCurrentThermalStatus]. Receivers and scheduled work are
 * always released in [stop], which [sample] calls from a `finally` block.
 */
class PowerSampler(
    private val context: Context,
    private val intervalMs: Long = 1_000L,
) {
    private val powerManager: PowerManager? = context.getSystemService(PowerManager::class.java)
    private val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "tdoc-power-sampler").apply { isDaemon = true }
    }
    private val samples = Collections.synchronizedList(ArrayList<PowerSample>())
    private val lock = Any()

    private var receiver: BroadcastReceiver? = null
    private var scheduled: ScheduledFuture<*>? = null
    private var startElapsedMs = 0L
    private var running = false

    init {
        require(intervalMs > 0) { "intervalMs must be positive" }
    }

    fun start() {
        synchronized(lock) {
            if (running) return
            startElapsedMs = SystemClock.elapsedRealtime()
            samples.clear()

            val broadcastReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = record(intent)
            }
            receiver = broadcastReceiver
            // registerReceiver with a nullable receiver returns the sticky
            // ACTION_BATTERY_CHANGED intent, giving an immediate first reading.
            val sticky = context.registerReceiver(broadcastReceiver, batteryFilter)
            if (sticky != null) record(sticky)

            scheduled = executor.scheduleAtFixedRate(
                { readStickyBattery()?.let(::record) },
                intervalMs,
                intervalMs,
                TimeUnit.MILLISECONDS,
            )
            running = true
        }
    }

    /** Stops sampling and returns the raw observations collected so far. */
    fun stop(): List<PowerSample> = synchronized(lock) {
        if (!running) return@synchronized snapshot()
        scheduled?.cancel(false)
        scheduled = null
        val activeReceiver = receiver
        try {
            if (activeReceiver != null) context.unregisterReceiver(activeReceiver)
        } finally {
            receiver = null
            readStickyBattery()?.let(::record)
            running = false
        }
        snapshot()
    }

    /** Runs [block] with sampling around it and returns its result + aggregates. */
    inline fun <T> sample(block: () -> T): Pair<T, PowerAggregation> {
        start()
        val result = try {
            block()
        } finally {
            stop()
        }
        return result to PowerAggregationEngine.aggregate(snapshot())
    }

    fun snapshot(): List<PowerSample> = synchronized(samples) { samples.toList() }

    /** Releases the sampler thread; call once a profiling session is finished. */
    fun close() {
        stop()
        executor.shutdownNow()
    }

    private fun readStickyBattery(): Intent? = context.registerReceiver(null, batteryFilter)

    private fun record(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        val status = intent.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN,
        )
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            powerManager?.currentThermalStatus
        } else {
            null
        }
        samples += PowerSample(
            elapsedMs = SystemClock.elapsedRealtime() - startElapsedMs,
            batteryLevel = batteryPercent,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || plugged != 0,
            plugged = plugged,
            thermalStatus = thermal,
        )
    }
}
