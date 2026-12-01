package com.tosin.docprocessor.benchmark

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlin.math.abs

/**
 * Plain device metadata used to label profiling runs. Detection only uses
 * stable platform APIs; on API < 29 thermal support is reported as false.
 */
data class DeviceProfile(
    val name: String,
    val ramClassMb: Int,
    val abi: String,
    val apiLevel: Int,
    val thermalSupported: Boolean,
) {
    val summary: String
        get() = "$name (ramClass=${ramClassMb}MB, abi=$abi, api=$apiLevel, " +
            "thermal=${if (thermalSupported) "yes" else "no"})"

    /** Nearest committed reference profile, for comparing against a real device. */
    fun closestCommitted(): DeviceProfile = COMMITTED.minByOrNull { candidate ->
        abs(candidate.apiLevel - apiLevel) + abs(candidate.ramClassMb - ramClassMb) / 1_024
    } ?: LOW_END_API_26

    companion object {
        val LOW_END_API_26 = DeviceProfile(
            name = "low-end reference (2 GB / API 26)",
            ramClassMb = 2_048,
            abi = "arm64-v8a",
            apiLevel = 26,
            thermalSupported = false,
        )

        val MID_RANGE_API_33 = DeviceProfile(
            name = "mid-range reference (4 GB / API 33)",
            ramClassMb = 4_096,
            abi = "arm64-v8a",
            apiLevel = 33,
            thermalSupported = true,
        )

        val COMMITTED: List<DeviceProfile> = listOf(LOW_END_API_26, MID_RANGE_API_33)

        fun detect(context: Context): DeviceProfile {
            val activityManager = context.getSystemService(ActivityManager::class.java)
            val powerManager = context.getSystemService(PowerManager::class.java)
            val ramClassMb = activityManager?.memoryClass ?: 0
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
            val apiLevel = Build.VERSION.SDK_INT
            val thermalSupported = apiLevel >= Build.VERSION_CODES.Q && powerManager != null
            return DeviceProfile(
                name = "detected-api$apiLevel-${ramClassMb}MB-$abi",
                ramClassMb = ramClassMb,
                abi = abi,
                apiLevel = apiLevel,
                thermalSupported = thermalSupported,
            )
        }
    }
}
