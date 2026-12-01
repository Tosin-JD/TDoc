package com.tosin.docprocessor.data.parser.util

/**
 * Single source of truth for untrusted office package limits.
 *
 * Both ZIP entry extraction and package validators use these values so a
 * package can never pass one boundary and fail another.
 */
object OfficePackageLimits {
    const val MAX_ENTRIES: Int = 4_096
    const val MAX_ENTRY_BYTES: Long = 32L * 1024 * 1024
    const val MAX_TOTAL_BYTES: Long = 128L * 1024 * 1024
}
