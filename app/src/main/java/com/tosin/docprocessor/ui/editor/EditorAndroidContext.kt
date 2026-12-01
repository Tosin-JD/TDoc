package com.tosin.docprocessor.ui.editor

import android.content.Context

/**
 * Nullable application context seam for [EditorViewModel].
 *
 * Hilt provides a non-null value in production; the test/harness constructor
 * supplies `null` so JVM unit tests never touch Android framework stubs for
 * printing, PDF export, or image loading.
 */
data class EditorAndroidContext(val value: Context?)
