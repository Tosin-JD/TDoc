package com.tosin.docprocessor.domain.pagination

/** Shared heading-size fallback used by measurement and layout. */
internal object PrintHeadingFont {
    fun size(level: Int): Float = when (level) {
        1 -> 16f
        2 -> 13f
        3 -> 12f
        else -> 11f
    }
}
