package com.tosin.docprocessor

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.TDocCrashHandler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class TDocApplication : Application() {

    @Inject
    lateinit var crashReporter: CrashReporter

    // Forces the configured singleton (explicit pixel/cache budgets) to be
    // installed into DocumentImageLoaders before any renderer asks for it.
    @Inject
    lateinit var documentImageLoader: DocumentImageLoader

    override fun onCreate() {
        super.onCreate()
        // Diagnostics must never delay or block startup.
        try {
            val version = appVersion()
            crashReporter.initialize(version)
            TDocCrashHandler.install(crashReporter, version)
        } catch (ignored: Throwable) {
            // No-op fallback: the app remains usable without reporting.
        }
    }

    @Suppress("DEPRECATION")
    private fun appVersion(): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            // The flag-based overload does not exist below API 33.
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: "unknown"
    } catch (ignored: Exception) {
        "unknown"
    }
}
