package com.tosin.docprocessor.domain.typography

/**
 * Selects the metric conversion used when document points/twips become Compose
 * `sp`/`dp`. Print mode preserves the physical page scale; mobile reflow uses a
 * readable, viewport-friendly curve.
 */
enum class TypographyMode {
    PRINT,
    MOBILE_REFLOW
}
