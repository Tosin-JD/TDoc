package com.tosin.docprocessor.benchmark

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until

/** Shared UiAutomator helpers for cross-app Macrobenchmark interactions. */
internal object BenchmarkUi {
    fun device(): UiDevice =
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    fun assertAppInForeground(packageName: String) {
        val visible = device().wait(
            Until.hasObject(By.pkg(packageName).depth(0)),
            10_000,
        )
        check(visible) { "Target app $packageName did not reach the foreground" }
    }

    fun swipeUp() {
        val device = device()
        val x = device.displayWidth / 2
        device.swipe(
            x,
            (device.displayHeight * 0.75).toInt(),
            x,
            (device.displayHeight * 0.25).toInt(),
            12,
        )
    }
}
